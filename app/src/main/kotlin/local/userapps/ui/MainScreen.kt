package local.userapps.ui

import android.app.Activity
import android.app.AlertDialog
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import android.widget.ArrayAdapter
import java.util.EnumSet
import local.userapps.catalog.BackupApp
import local.userapps.catalog.BackupCsv
import local.userapps.catalog.ListedApp
import local.userapps.catalog.ShownApp
import local.userapps.server.HomeText

class MainScreen(
    private val activity: Activity,
    private val onToggle: () -> Unit,
    private val onCopy: () -> Unit,
    private val onShare: () -> Unit,
    private val onSave: () -> Unit,
    private val onCache: () -> Unit,
    private val onSettings: () -> Unit,
    private val onBackup: (String) -> Unit,
    private val onOpen: (BackupApp) -> Unit,
) : AdapterView.OnItemSelectedListener {
    private val pin: TextView
    private val status: ImageView
    private val save: Button
    private val backups: Spinner
    private val apps: LinearLayout
    private val empty: TextView
    private var script = ""
    private var running = false
    private var caching = false
    private var names = emptyList<String>()
    private val marks = HashMap<String, TextView>()
    private val titles = HashMap<String, TextView>()
    private val rowViews = HashMap<String, View>()
    private val actions = HashMap<String, Button>()
    private val byPkg = HashMap<String, BackupApp>()
    private var auroraOnly = false
    private val known = HashMap<String, ListedApp>()
    private val picked: MutableSet<ListedApp> = EnumSet.allOf(ListedApp::class.java)
    private var queue = emptyList<Pair<String, ListedApp>>()
    private var at = 0
    private lateinit var tick: Runnable
    private lateinit var step: Runnable
    private var refresh: (() -> Unit)? = null

    init {
        pin = TextView(activity).apply {
            setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Large)
            letterSpacing = 0.15f
            isClickable = true
            isFocusable = true
            background = activity.resolveAttr(android.R.attr.selectableItemBackground)
            contentDescription = "Open in a browser"
            setOnClickListener { showInstruction() }
        }
        status = ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(activity.dp(24), activity.dp(24)).apply {
                marginEnd = activity.dp(12)
                gravity = Gravity.CENTER_VERTICAL
            }
        }
        save = Button(activity).apply {
            text = "Save"
            setOnClickListener { onSave() }
        }
        val menu = ImageButton(activity).apply {
            setImageResource(android.R.drawable.ic_menu_more)
            background = activity.resolveAttr(android.R.attr.selectableItemBackgroundBorderless)
            contentDescription = "Menu"
            layoutParams = LinearLayout.LayoutParams(activity.dp(48), activity.dp(48))
            setOnClickListener { showMenu(this) }
        }
        val top = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(status)
            addView(pin, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(save)
            addView(menu)
        }
        backups = Spinner(activity).apply { onItemSelectedListener = this@MainScreen }
        val filtersRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(filterButton("uninstalled", ListedApp.Absent), params)
            addView(filterButton("outdated", ListedApp.Newer), params)
            addView(filterButton("installed", ListedApp.Current), params)
        }
        val aurora = CheckBox(activity).apply {
            text = "Aurora only"
            isChecked = false
            setOnCheckedChangeListener { _, checked ->
                auroraOnly = checked
                for ((pkg, button) in actions) {
                    val app = byPkg[pkg] ?: continue
                    button.text = BackupCsv.storeLabel(app, auroraOnly)
                }
            }
        }
        apps = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        empty = TextView(activity).apply {
            text = "No apps in this backup."
            setTextColor(activity.styledColor(android.R.attr.textColorSecondary))
            visibility = View.GONE
        }
        tick = Runnable {
            refresh?.invoke()
            pin.postDelayed(tick, 1000)
        }
        step = Runnable {
            val item = queue.getOrNull(at) ?: return@Runnable
            at++
            paint(item.first, item.second)
            if (at < queue.size) pin.postDelayed(step, 12)
        }
        activity.setContentView(activity.screen(gapDp = 8) {
            addView(top)
            addView(backups)
            addView(filtersRow)
            addView(aurora)
            addView(empty)
            addView(apps)
        })
    }

    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
        names.getOrNull(position)?.let(onBackup)
    }

    override fun onNothingSelected(parent: AdapterView<*>?) {}

    fun script() = script

    private fun showInstruction() {
        val url = script.lineSequence().firstOrNull()?.removePrefix("# ")?.trim().orEmpty()
        if (!url.startsWith("https://")) {
            Toast.makeText(activity, "Server is not ready", Toast.LENGTH_SHORT).show()
            return
        }
        val text = TextView(activity).apply {
            this.text = "Open this link in a browser on the same network. Accept the certificate warning.\n\n$url"
            setTextIsSelectable(true)
            val pad = activity.dp(20)
            setPadding(pad, pad, pad, 0)
        }
        AlertDialog.Builder(activity)
            .setTitle("Open in a browser")
            .setView(text)
            .setPositiveButton("OK", null)
            .show()
    }

    fun auroraOnly() = auroraOnly

    fun show(home: HomeText) {
        pin.text = home.pin
        running = home.running
        status.setImageResource(when {
            home.status.startsWith("error") -> android.R.drawable.presence_busy
            home.running -> android.R.drawable.presence_online
            else -> android.R.drawable.presence_offline
        })
        status.contentDescription = home.status
        script = home.script
    }

    fun saving(busy: Boolean) {
        save.isEnabled = !busy
    }

    fun caching(busy: Boolean) {
        caching = busy
    }

    fun backups(files: List<String>) {
        names = files
        backups.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_item, files).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        backups.visibility = if (files.isEmpty()) View.GONE else View.VISIBLE
    }

    fun apps(rows: List<ShownApp>) {
        pin.removeCallbacks(step)
        marks.clear()
        titles.clear()
        rowViews.clear()
        actions.clear()
        byPkg.clear()
        known.clear()
        apps.removeAllViews()
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        for (app in rows) apps.addView(appRow(app))
    }

    fun reveal(next: List<Pair<String, ListedApp>>) {
        queue = next
        at = 0
        pin.removeCallbacks(step)
        pin.post(step)
    }

    fun watch(refresh: () -> Unit) {
        this.refresh = refresh
        pin.removeCallbacks(tick)
        pin.post(tick)
    }

    fun pause() {
        pin.removeCallbacks(tick)
    }

    private fun showMenu(anchor: View) {
        val popup = PopupMenu(activity, anchor)
        val ready = script.isNotEmpty()
        popup.menu.add(0, 1, 0, "Copy instruction").isEnabled = ready
        popup.menu.add(0, 2, 0, "Share instruction").isEnabled = ready
        popup.menu.add(0, 3, 0, "Settings")
        popup.menu.add(0, 4, 0, "Build cache").isEnabled = !caching
        popup.menu.add(0, 5, 0, if (running) "Stop server" else "Start server")
        popup.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> onCopy()
                2 -> onShare()
                3 -> onSettings()
                4 -> onCache()
                5 -> onToggle()
            }
            true
        }
        popup.show()
    }

    private fun appRow(row: ShownApp): View {
        val app = row.app
        val icon = ImageView(activity).apply {
            val size = activity.dp(40)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = activity.dp(12)
                gravity = Gravity.CENTER_VERTICAL
            }
            val bmp = row.icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            setImageDrawable(if (bmp == null) {
                activity.getDrawable(android.R.drawable.sym_def_app_icon)
            } else {
                BitmapDrawable(activity.resources, bmp)
            })
        }
        val title = TextView(activity).apply {
            text = app.name.ifEmpty { app.pkg }
            setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium)
        }
        titles[app.pkg] = title
        val version = TextView(activity).apply {
            text = app.version.ifEmpty { app.versionCode }
            setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Small)
            setTextColor(activity.styledColor(android.R.attr.textColorSecondary))
        }
        val state = TextView(activity).apply {
            setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Small)
        }
        marks[app.pkg] = state
        byPkg[app.pkg] = app
        val action = Button(activity).apply {
            text = BackupCsv.storeLabel(app, auroraOnly)
            setOnClickListener { onOpen(app) }
        }
        actions[app.pkg] = action
        return LinearLayout(activity).apply {
            rowViews[app.pkg] = this
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, activity.dp(8), 0, activity.dp(8))
            addView(icon)
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(title)
                addView(version)
                addView(state)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(action)
        }.also { showRow(app.pkg) }
    }

    private fun filterButton(label: String, mark: ListedApp) = CheckBox(activity).apply {
        text = label
        isChecked = true
        setOnCheckedChangeListener { _, checked ->
            if (checked) picked.add(mark) else picked.remove(mark)
            for (pkg in rowViews.keys) showRow(pkg)
        }
    }

    private fun showRow(pkg: String) {
        val view = rowViews[pkg] ?: return
        val mark = known[pkg]
        val open = picked.size == ListedApp.entries.size
        view.visibility = if (open || (mark != null && mark in picked)) View.VISIBLE else View.GONE
    }

    private fun paint(pkg: String, mark: ListedApp) {
        known[pkg] = mark
        showRow(pkg)
        val label = marks[pkg] ?: return
        val title = titles[pkg]
        val secondary = activity.styledColor(android.R.attr.textColorSecondary)
        when (mark) {
            ListedApp.Absent -> {
                label.text = "uninstalled"
                label.setTextColor(0xFFD32F2F.toInt())
                label.typeface = Typeface.DEFAULT_BOLD
                title?.setTextColor(0xFFD32F2F.toInt())
                title?.typeface = Typeface.DEFAULT_BOLD
            }
            ListedApp.Newer -> {
                label.text = "outdated"
                label.setTextColor(0xFFF9A825.toInt())
                label.typeface = Typeface.DEFAULT_BOLD
                title?.setTextColor(0xFFF9A825.toInt())
            }
            ListedApp.Current -> {
                label.text = "installed"
                label.setTextColor(secondary)
                label.typeface = Typeface.DEFAULT
                title?.setTextColor(activity.styledColor(android.R.attr.textColorPrimary))
                title?.typeface = Typeface.DEFAULT
            }
        }
    }
}
