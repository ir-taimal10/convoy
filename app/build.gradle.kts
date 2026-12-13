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

android {
    namespace = "com.convoy.auto"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.convoy.radio"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "DEFAULT_SERVER_URL", "\"$defaultServerUrl\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
