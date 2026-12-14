package com.convoy.auto.phone

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.convoy.auto.R
import com.google.android.material.button.MaterialButton

/**
 * Shared Waze-styled full-screen top-aligned sheet builder.
 * Every menu/modal occupies 100% width and full height from top (10dp below status bar)
 * with 24dp rounded top corners (#202124) and unified header: [<-] Title [X].
 */
object WazeSheetHelper {

    fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    fun show(
        context: Context,
        title: String,
        showBack: Boolean = false,
        onBack: (() -> Unit)? = null,
        buildBody: (dialog: Dialog, body: LinearLayout) -> Unit
    ): Dialog {
        val dialog = Dialog(context, R.style.Theme_ConvoyAuto_WazeSheet)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val backdrop = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(0, 0, 0, 0)
        }

        val sheet = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_waze_sheet)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(0, dp(context, 6), 0, dp(context, 16))
        }

        // Unified Waze Header aligned at top: [Back?] [Title] [Close X]
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 10))
        }

        if (showBack) {
            val btnBack = ImageButton(context).apply {
                setImageResource(R.drawable.ic_arrow_back)
                background = null
                setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10))
                setOnClickListener {
                    dialog.dismiss()
                    onBack?.invoke()
                }
            }
            header.addView(btnBack)
        }

        val tvTitle = TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(context, if (showBack) 6 else 12)
            }
        }
        header.addView(tvTitle)

        val btnClose = ImageButton(context).apply {
            setImageResource(R.drawable.ic_close_x)
            background = null
            setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10))
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(btnClose)

        sheet.addView(header)
        sheet.addView(divider(context))

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 20), dp(context, 16), dp(context, 20), dp(context, 24))
        }
        buildBody(dialog, body)

        val scroll = ScrollView(context).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(body)
        }
        sheet.addView(scroll)
        backdrop.addView(sheet)

        dialog.setContentView(backdrop)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        dialog.show()
        return dialog
    }

    fun divider(context: Context): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 1)
            )
            setBackgroundColor(ContextCompat.getColor(context, R.color.waze_divider))
        }
    }

    fun label(context: Context, text: String): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            textSize = 13f
            setPadding(dp(context, 4), dp(context, 10), 0, dp(context, 6))
        }
    }

    fun input(context: Context, hint: String, value: String = "", inputType: Int? = null): EditText {
        return EditText(context).apply {
            this.hint = hint
            setText(value)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6B7280"))
            textSize = 15f
            background = ContextCompat.getDrawable(context, R.drawable.bg_waze_input)
            setPadding(dp(context, 16), dp(context, 13), dp(context, 16), dp(context, 13))
            if (inputType != null) this.inputType = inputType
        }
    }

    fun pillButton(
        context: Context,
        text: String,
        bgColorRes: Int = R.color.waze_cyan,
        textColorRes: Int = R.color.waze_elevated,
        onClick: () -> Unit
    ): MaterialButton {
        return MaterialButton(context).apply {
            this.text = text
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, textColorRes))
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bgColorRes))
            cornerRadius = dp(context, 26)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 50)
            ).apply {
                topMargin = dp(context, 10)
            }
            setOnClickListener { onClick() }
        }
    }
}
