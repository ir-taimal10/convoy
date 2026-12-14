package com.convoy.auto.cash

import android.app.Dialog
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.convoy.auto.R
import com.convoy.auto.network.ConvoyRealtimeHub
import com.convoy.auto.phone.WazeSheetHelper
import com.google.android.material.button.MaterialButton
import java.io.File

class CashSheetsController(
    private val activity: ComponentActivity,
    private val hub: ConvoyRealtimeHub,
    private val onOpenSideMenu: () -> Unit
) {
    private var pendingPhotoCallback: ((String) -> Unit)? = null
    private var tempCameraUri: Uri? = null

    private val cameraLauncher = activity.registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = tempCameraUri
        if (success && uri != null) {
            handlePickedUri(uri)
        }
    }

    private val galleryLauncher = activity.registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            handlePickedUri(uri)
        }
    }

    private fun handlePickedUri(uri: Uri) {
        val savedPath = hub.cashClient.persistCompressedReceiptFromUri(uri)
        if (savedPath != null) {
            pendingPhotoCallback?.invoke(savedPath)
        } else {
            Toast.makeText(activity, "No se pudo procesar la imagen", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchCamera(onSaved: (String) -> Unit) {
        pendingPhotoCallback = onSaved
        val tempDir = File(activity.cacheDir, "receipt_temp").apply { mkdirs() }
        val photoFile = File(tempDir, "cam_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", photoFile)
        tempCameraUri = uri
        cameraLauncher.launch(uri)
    }

    private fun launchGallery(onSaved: (String) -> Unit) {
        pendingPhotoCallback = onSaved
        galleryLauncher.launch("image/*")
    }

    fun showScheduleTripSheet() {
        var selectedStatus = "ACTIVE"
        val currentSummary = hub.cashClient.getCurrentSummary()

        WazeSheetHelper.show(activity, title = "Programar viaje", showBack = true, onBack = onOpenSideMenu) { dialog, body ->
            if (currentSummary.activeTrip != null) {
                body.addView(TextView(activity).apply {
                    text = "Viaje en curso: ${currentSummary.activeTrip.routeLabel}"
                    setTextColor(ContextCompat.getColor(activity, R.color.waze_yellow))
                    textSize = 13f
                    setPadding(0, 0, 0, WazeSheetHelper.dp(activity, 8))
                })
            }

            body.addView(WazeSheetHelper.label(activity, "Origen"))
            val etOrigin = WazeSheetHelper.input(activity, "Ej. Bogotá")
            body.addView(etOrigin)

            body.addView(WazeSheetHelper.label(activity, "Destino"))
            val etDestination = WazeSheetHelper.input(activity, "Ej. Buenaventura")
            body.addView(etDestination)

            body.addView(WazeSheetHelper.label(activity, "Cliente"))
            val etClient = WazeSheetHelper.input(activity, "Ej. Transportes del Pacífico")
            body.addView(etClient)

            body.addView(WazeSheetHelper.label(activity, "Valor del flete"))
            val etFreight = WazeSheetHelper.input(activity, "Ej. 8500000", "", InputType.TYPE_CLASS_NUMBER)
            body.addView(etFreight)

            body.addView(WazeSheetHelper.label(activity, "Anticipo recibido en efectivo"))
            val etAdvance = WazeSheetHelper.input(activity, "Ej. 3000000", "", InputType.TYPE_CLASS_NUMBER)
            body.addView(etAdvance)

            body.addView(WazeSheetHelper.label(activity, "Notas"))
            val etNotes = WazeSheetHelper.input(activity, "Opcional")
            body.addView(etNotes)

            body.addView(WazeSheetHelper.label(activity, "Estado del viaje"))
            lateinit var btnActive: MaterialButton
            lateinit var btnScheduled: MaterialButton

            fun refreshStatusButtons() {
                val activeSelected = selectedStatus == "ACTIVE"
                btnActive.setBackgroundColor(
                    ContextCompat.getColor(activity, if (activeSelected) R.color.waze_cyan else R.color.waze_slate)
                )
                btnActive.setTextColor(
                    ContextCompat.getColor(activity, if (activeSelected) R.color.waze_elevated else R.color.white)
                )
                btnScheduled.setBackgroundColor(
                    ContextCompat.getColor(activity, if (!activeSelected) R.color.waze_cyan else R.color.waze_slate)
                )
                btnScheduled.setTextColor(
                    ContextCompat.getColor(activity, if (!activeSelected) R.color.waze_elevated else R.color.white)
                )
            }

            btnActive = WazeSheetHelper.pillButton(activity, "Iniciar viaje ahora", R.color.waze_cyan, R.color.waze_elevated) {
                selectedStatus = "ACTIVE"
                refreshStatusButtons()
            }
            btnScheduled = WazeSheetHelper.pillButton(activity, "Dejar programado", R.color.waze_slate, R.color.white) {
                selectedStatus = "SCHEDULED"
                refreshStatusButtons()
            }
            body.addView(btnActive)
            body.addView(btnScheduled)

            body.addView(WazeSheetHelper.pillButton(activity, "Guardar viaje", R.color.waze_green, R.color.waze_elevated) {
                val origin = etOrigin.text.toString().trim()
                val destination = etDestination.text.toString().trim()
                if (origin.isEmpty() || destination.isEmpty()) {
                    Toast.makeText(activity, "Ingresa origen y destino", Toast.LENGTH_SHORT).show()
                    return@pillButton
                }
                val freight = CopFormatter.parseAmount(etFreight.text.toString())
                val advance = CopFormatter.parseAmount(etAdvance.text.toString())
                val centralTransfer = maxOf(0.0, freight - advance)

                hub.cashClient.scheduleTrip(
                    origin = origin,
                    destination = destination,
                    clientName = etClient.text.toString(),
                    freightTotal = freight,
                    advanceAmount = advance,
                    centralTransferAmount = centralTransfer,
                    status = selectedStatus,
                    notes = etNotes.text.toString()
                ) {
                    Toast.makeText(activity, "Viaje guardado", Toast.LENGTH_SHORT).show()
                }
                dialog.dismiss()
            })
        }
    }

    fun showRegisterMovementSheet(isIncome: Boolean) {
        val title = if (isIncome) "Registrar ingreso" else "Registrar gasto"
        val categories = if (isIncome) {
            listOf("Giro Central", "Anticipo viaje", "Saldo cliente", "Otros")
        } else {
            listOf("Combustible", "Peaje", "Alimentación", "Alojamiento", "Mantenimiento", "Otros")
        }

        var selectedCategory = categories.first()
        var receiptPath = ""

        WazeSheetHelper.show(activity, title = title, showBack = true, onBack = onOpenSideMenu) { dialog, body ->
            val summary = hub.cashClient.getCurrentSummary()
            if (summary.activeTrip != null) {
                body.addView(TextView(activity).apply {
                    text = "Viaje: ${summary.activeTrip.routeLabel}"
                    setTextColor(ContextCompat.getColor(activity, R.color.waze_cyan))
                    textSize = 13f
                    setPadding(0, 0, 0, WazeSheetHelper.dp(activity, 6))
                })
            }

            body.addView(WazeSheetHelper.label(activity, "Categoría"))
            val categoryButtons = mutableListOf<Pair<String, MaterialButton>>()
            fun refreshCategoryButtons() {
                categoryButtons.forEach { (cat, btn) ->
                    val chosen = cat == selectedCategory
                    btn.setBackgroundColor(
                        ContextCompat.getColor(activity, if (chosen) R.color.waze_cyan else R.color.waze_slate)
                    )
                    btn.setTextColor(
                        ContextCompat.getColor(activity, if (chosen) R.color.waze_elevated else R.color.white)
                    )
                }
            }

            categories.chunked(2).forEach { pair ->
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                pair.forEachIndexed { idx, cat ->
                    val btn = WazeSheetHelper.pillButton(activity, cat, R.color.waze_slate, R.color.white) {
                        selectedCategory = cat
                        refreshCategoryButtons()
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            topMargin = WazeSheetHelper.dp(activity, 6)
                            marginEnd = if (idx == 0 && pair.size > 1) WazeSheetHelper.dp(activity, 6) else 0
                        }
                        minHeight = WazeSheetHelper.dp(activity, 42)
                        textSize = 13f
                    }
                    categoryButtons.add(cat to btn)
                    row.addView(btn)
                }
                body.addView(row)
            }
            refreshCategoryButtons()

            body.addView(WazeSheetHelper.label(activity, "Monto COP"))
            val etAmount = WazeSheetHelper.input(activity, "Ej. 180000", "", InputType.TYPE_CLASS_NUMBER)
            body.addView(etAmount)

            body.addView(WazeSheetHelper.label(activity, "Descripción"))
            val etDesc = WazeSheetHelper.input(
                activity,
                if (isIncome) "Ej. Transferencia de Central" else "Ej. Acpm Terpel La Línea"
            )
            body.addView(etDesc)

            body.addView(WazeSheetHelper.label(activity, if (isIncome) "Soporte opcional" else "Foto de factura"))
            val ivPreview = ImageView(activity).apply {
                visibility = View.GONE
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    WazeSheetHelper.dp(activity, 170)
                ).apply {
                    topMargin = WazeSheetHelper.dp(activity, 6)
                }
                setBackgroundColor(Color.parseColor("#111317"))
            }
            val tvPhotoState = TextView(activity).apply {
                text = "Sin foto adjunta"
                setTextColor(ContextCompat.getColor(activity, R.color.text_secondary))
                textSize = 13f
            }

            fun updatePhotoPreview(path: String) {
                receiptPath = path
                val bmp = BitmapFactory.decodeFile(path)
                if (bmp != null) {
                    ivPreview.setImageBitmap(bmp)
                    ivPreview.visibility = View.VISIBLE
                    tvPhotoState.text = "Factura adjunta lista para subir"
                    tvPhotoState.setTextColor(ContextCompat.getColor(activity, R.color.waze_green))
                }
            }

            body.addView(tvPhotoState)
            body.addView(ivPreview)

            body.addView(WazeSheetHelper.pillButton(activity, "Tomar foto de factura", R.color.waze_slate, R.color.waze_cyan) {
                launchCamera { savedPath -> updatePhotoPreview(savedPath) }
            })
            body.addView(WazeSheetHelper.pillButton(activity, "Elegir de galería", R.color.waze_slate, R.color.white) {
                launchGallery { savedPath -> updatePhotoPreview(savedPath) }
            })

            val saveColor = if (isIncome) R.color.waze_green else R.color.waze_yellow
            val saveText = if (isIncome) "Guardar ingreso" else "Guardar gasto"
            body.addView(WazeSheetHelper.pillButton(activity, saveText, saveColor, R.color.waze_elevated) {
                val amount = CopFormatter.parseAmount(etAmount.text.toString())
                if (amount <= 0.0) {
                    Toast.makeText(activity, "Ingresa un monto válido", Toast.LENGTH_SHORT).show()
                    return@pillButton
                }
                val desc = etDesc.text.toString().trim().ifEmpty { selectedCategory }
                hub.cashClient.recordMovement(
                    type = if (isIncome) "INCOME" else "EXPENSE",
                    category = selectedCategory,
                    amount = amount,
                    description = desc,
                    localReceiptPath = receiptPath
                ) { updatedSummary ->
                    Toast.makeText(
                        activity,
                        "Guardado • A bordo: ${CopFormatter.format(updatedSummary.cashOnBoard)}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                dialog.dismiss()
            })
        }
    }

    fun showMovementsSheet(typeFilter: String = "ALL", page: Int = 1) {
        hub.cashClient.fetchMovementsPage(typeFilter = typeFilter, page = page, limit = 10) { result ->
            val summary = hub.cashClient.getCurrentSummary()
            WazeSheetHelper.show(activity, title = "Movimientos", showBack = true, onBack = onOpenSideMenu) { dialog, body ->
                body.addView(TextView(activity).apply {
                    text = "A bordo: ${CopFormatter.format(summary.cashOnBoard)} • Pág ${result.page}/${result.totalPages}"
                    setTextColor(ContextCompat.getColor(activity, R.color.waze_cyan))
                    textSize = 14f
                    setTypeface(typeface, Typeface.BOLD)
                })

                val filterRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = WazeSheetHelper.dp(activity, 8)
                        bottomMargin = WazeSheetHelper.dp(activity, 8)
                    }
                }
                listOf("ALL" to "Todos", "INCOME" to "Ingresos", "EXPENSE" to "Gastos").forEachIndexed { idx, (key, label) ->
                    val selected = typeFilter.uppercase() == key
                    filterRow.addView(
                        WazeSheetHelper.pillButton(
                            activity,
                            label,
                            if (selected) R.color.waze_cyan else R.color.waze_slate,
                            if (selected) R.color.waze_elevated else R.color.white
                        ) {
                            dialog.dismiss()
                            showMovementsSheet(key, 1)
                        }.apply {
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = if (idx < 2) WazeSheetHelper.dp(activity, 6) else 0
                            }
                            minHeight = WazeSheetHelper.dp(activity, 40)
                            textSize = 13f
                        }
                    )
                }
                body.addView(filterRow)

                if (result.items.isEmpty()) {
                    body.addView(TextView(activity).apply {
                        text = "No hay movimientos registrados todavía."
                        setTextColor(ContextCompat.getColor(activity, R.color.text_secondary))
                        textSize = 14f
                        setPadding(0, WazeSheetHelper.dp(activity, 12), 0, WazeSheetHelper.dp(activity, 12))
                    })
                } else {
                    result.items.forEachIndexed { idx, mov ->
                        val isIncome = mov.type == "INCOME"
                        val row = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(0, WazeSheetHelper.dp(activity, 10), 0, WazeSheetHelper.dp(activity, 10))
                            setOnClickListener {
                                dialog.dismiss()
                                showMovementDetailSheet(mov) { showMovementsSheet(typeFilter, result.page) }
                            }
                        }

                        val topLine = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        topLine.addView(TextView(activity).apply {
                            text = mov.category
                            setTextColor(Color.WHITE)
                            textSize = 15f
                            setTypeface(typeface, Typeface.BOLD)
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        val sign = if (isIncome) "+" else "-"
                        val amtColor = if (isIncome) R.color.waze_green else R.color.waze_yellow
                        topLine.addView(TextView(activity).apply {
                            text = "$sign${CopFormatter.format(mov.amount)}"
                            setTextColor(ContextCompat.getColor(activity, amtColor))
                            textSize = 15f
                            setTypeface(typeface, Typeface.BOLD)
                        })
                        row.addView(topLine)

                        val metaParts = mutableListOf(CopFormatter.formatDate(mov.createdAt))
                        if (mov.tripRoute.isNotEmpty()) metaParts.add(mov.tripRoute)
                        if (mov.localReceiptPath.isNotEmpty() || mov.receiptUrl.isNotEmpty()) metaParts.add("Con factura")
                        if (mov.syncStatus == CashTrip.PENDING) metaParts.add("Pendiente sync")

                        if (mov.description.isNotEmpty()) {
                            row.addView(TextView(activity).apply {
                                text = mov.description
                                setTextColor(ContextCompat.getColor(activity, R.color.text_secondary))
                                textSize = 13f
                            })
                        }
                        row.addView(TextView(activity).apply {
                            text = metaParts.joinToString(" • ")
                            setTextColor(ContextCompat.getColor(activity, R.color.waze_cyan))
                            textSize = 12f
                        })

                        body.addView(row)
                        if (idx < result.items.lastIndex) {
                            body.addView(WazeSheetHelper.divider(activity))
                        }
                    }
                }

                if (result.page > 1) {
                    body.addView(WazeSheetHelper.pillButton(activity, "◀ Anterior", R.color.waze_slate, R.color.white) {
                        dialog.dismiss()
                        showMovementsSheet(typeFilter, result.page - 1)
                    })
                }
                if (result.page < result.totalPages) {
                    body.addView(WazeSheetHelper.pillButton(activity, "Siguiente ▶") {
                        dialog.dismiss()
                        showMovementsSheet(typeFilter, result.page + 1)
                    })
                }
            }
        }
    }

    private fun showMovementDetailSheet(mov: CashMovement, onBack: () -> Unit) {
        val isIncome = mov.type == "INCOME"
        val sign = if (isIncome) "+" else "-"
        WazeSheetHelper.show(activity, title = mov.category, showBack = true, onBack = onBack) { dialog, body ->
            body.addView(TextView(activity).apply {
                text = "$sign${CopFormatter.format(mov.amount)}"
                setTextColor(ContextCompat.getColor(activity, if (isIncome) R.color.waze_green else R.color.waze_yellow))
                textSize = 26f
                setTypeface(typeface, Typeface.BOLD)
            })
            body.addView(TextView(activity).apply {
                text = listOfNotNull(
                    CopFormatter.formatDate(mov.createdAt),
                    mov.tripRoute.takeIf { it.isNotEmpty() },
                    if (mov.createdBy == "CENTRAL") "Registrado por Central" else "Registrado por conductor"
                ).joinToString(" • ")
                setTextColor(ContextCompat.getColor(activity, R.color.text_secondary))
                textSize = 13f
                setPadding(0, WazeSheetHelper.dp(activity, 4), 0, WazeSheetHelper.dp(activity, 8))
            })
            if (mov.description.isNotEmpty()) {
                body.addView(TextView(activity).apply {
                    text = mov.description
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    setPadding(0, 0, 0, WazeSheetHelper.dp(activity, 10))
                })
            }

            if (mov.localReceiptPath.isNotEmpty() || mov.receiptUrl.isNotEmpty()) {
                val imageView = ImageView(activity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    adjustViewBounds = true
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    setBackgroundColor(Color.parseColor("#111317"))
                }
                body.addView(imageView)

                val localBmp = if (mov.localReceiptPath.isNotEmpty()) BitmapFactory.decodeFile(mov.localReceiptPath) else null
                if (localBmp != null) {
                    imageView.setImageBitmap(localBmp)
                } else if (mov.receiptUrl.isNotEmpty()) {
                    hub.cashClient.downloadReceiptBitmap(mov.receiptUrl) { bmp ->
                        if (bmp != null) imageView.setImageBitmap(bmp)
                    }
                }
            }

            body.addView(WazeSheetHelper.pillButton(activity, "Volver", R.color.waze_slate, R.color.white) {
                dialog.dismiss()
                onBack()
            })
        }
    }
}
