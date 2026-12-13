package local.userapps.ui

import android.app.Activity
import android.util.TypedValue
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** System theme already styles the widgets. This only stacks them and keeps the system bars clear. */
fun Activity.screen(gapDp: Int = 12, fill: LinearLayout.() -> Unit): ScrollView {
    val pad = dp(16)
    val gap = dp(gapDp)
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        fill()
        for (i in 1 until childCount) {
            (getChildAt(i).layoutParams as LinearLayout.LayoutParams).topMargin = gap
        }
    }
    return ScrollView(this).apply {
        addView(column)
        setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            column.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom)
            insets
        }
    }
}

fun Activity.dp(n: Int) = (n * resources.displayMetrics.density).toInt()

fun Activity.heading(text: String) = TextView(this).apply {
    this.text = text
    setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Small)
    setTextColor(styledColor(android.R.attr.textColorSecondary))
}

/** One settings row: title, summary underneath, ripple. Returns the summary so the caller can update it. */
fun Activity.settingsRow(title: String, summary: String, click: () -> Unit): TextView {
    val summaryView = TextView(this).apply {
        text = summary
        setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Small)
        setTextColor(styledColor(android.R.attr.textColorSecondary))
    }
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        isClickable = true
        isFocusable = true
        background = resolveAttr(android.R.attr.selectableItemBackground)
        setOnClickListener { click() }
        addView(TextView(this@settingsRow).apply {
            text = title
            setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium)
        })
        addView(summaryView)
    }
    return summaryView.also { it.tag = row }
}

fun rowOf(summary: TextView): LinearLayout = summary.tag as LinearLayout

fun Activity.styledColor(attr: Int): Int {
    val values = obtainStyledAttributes(intArrayOf(attr))
    val color = values.getColor(0, 0xFF888888.toInt())
    values.recycle()
    return color
}

fun Activity.resolveAttr(attr: Int) = TypedValue().let { value ->
    theme.resolveAttribute(attr, value, true)
    getDrawable(value.resourceId)
}
