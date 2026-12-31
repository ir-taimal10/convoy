import com.android.build.api.artifact.SingleArtifact
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val defaultServerUrl: String = (
    project.findProperty("CONVOY_SERVER_URL") as? String
        ?: localProps.getProperty("convoy.server.url")
        ?: "ws://190.66.84.199:8090"
    ).trim()

val enableAlwaysTrack: Boolean = (
    (project.findProperty("enable.always.track") as? String)
        ?: (project.findProperty("ENABLE_ALWAYS_TRACK") as? String)
        ?: localProps.getProperty("enable.always.track")
        ?: "false"
    ).trim().equals("true", ignoreCase = true)

val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val hasReleaseSigning = keystoreProps.getProperty("storeFile")?.isNotBlank() == true &&
    rootProject.file(keystoreProps.getProperty("storeFile")).exists()

android {
    namespace = "com.convoy.auto"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.my.convoy.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
        buildConfigField("String", "DEFAULT_SERVER_URL", "\"$defaultServerUrl\"")
        buildConfigField("boolean", "ENABLE_ALWAYS_TRACK", enableAlwaysTrack.toString())

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
        freeCompilerArgs += listOf("-Xjvm-default=all")
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    flavorDimensions += "formFactor"
    productFlavors {
        create("mobile") {
            dimension = "formFactor"
        }
        create("automotive") {
            dimension = "formFactor"
            minSdk = 29
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.location)

    // Android for Cars App Library (Official Android Auto & Automotive OS APIs)
    implementation(libs.androidx.car.app)
    "mobileImplementation"(libs.androidx.car.app.projected)
    "automotiveImplementation"(libs.androidx.car.app.automotive)

    // Real-Time Multi-User WebSockets & Networking
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}

val serverAssetsDir = rootProject.layout.projectDirectory.dir("../service-api/assets")

androidComponents {
    onVariants(selector().withFlavor("formFactor" to "mobile")) { variant ->
        val capName = variant.name.replaceFirstChar { it.uppercase() }
        val isRelease = variant.buildType == "release"
        val apkInputDir = variant.artifacts.get(SingleArtifact.APK)
        val stampFile = layout.buildDirectory.file("intermediates/server_apk_sync/${variant.name}.stamp")

        val copyTask = tasks.register("copy${capName}ApkToServer") {
            group = "distribution"
            description = "Copies the compiled $capName APK into service-api/assets/convoy.apk"
            inputs.dir(apkInputDir)
            outputs.file(stampFile)
            outputs.upToDateWhen { serverAssetsDir.file("convoy.apk").asFile.exists() }

            doLast {
                val apkDir = apkInputDir.get().asFile
                val apks = apkDir.listFiles { file ->
                    file.isFile && file.extension == "apk"
                }?.toList().orEmpty()

                val signedApk = apks.firstOrNull { !it.name.endsWith("-unsigned.apk") }
                if (signedApk == null) {
                    if (isRelease) {
                        logger.lifecycle("[Convoy] Skipping unsigned release APK copy to service-api/assets.")
                        return@doLast
                    }
                    throw GradleException("No APK found in ${apkDir.absolutePath}")
                }

                val targetDir = serverAssetsDir.asFile.canonicalFile
                targetDir.mkdirs()
                val targetFile = File(targetDir, "convoy.apk")
                signedApk.copyTo(targetFile, overwrite = true)

                val stamp = stampFile.get().asFile
                stamp.parentFile.mkdirs()
                stamp.writeText("${signedApk.name}:${targetFile.length()}:${System.currentTimeMillis()}\n")
                logger.lifecycle("[Convoy] Copied ${signedApk.name} -> ${targetFile.absolutePath}")
            }
        }

        if (isRelease) {
            copyTask.configure {
                mustRunAfter("copyMobileDebugApkToServer")
            }
        }

        tasks.matching { it.name == "assemble$capName" || it.name == "install$capName" }.configureEach {
            dependsOn(copyTask)
        }
    }
}
