package com.example.metrolauncher

import android.app.Activity
import android.app.ActivityOptions
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.AppOpsManager
import android.app.WallpaperManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.Collator
import java.util.Locale
import kotlin.random.Random

class MainActivity : Activity() {

    private lateinit var store: Store
    private var accent = 0
    private var apps: List<AppInfo> = emptyList()
    private val appMap = HashMap<String, AppInfo>()

    private lateinit var root: FrameLayout
    private lateinit var appPage: LinearLayout
    private lateinit var searchBox: EditText
    private lateinit var recents: FrameLayout
    private var query = ""
    private var exited = false
    private var batPct = -1
    private var batCharging = false

    private val batReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            readBattery(i)
        }
    }

    private fun readBattery(i: Intent?) {
        if (i == null) return
        val level = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
        batPct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        batCharging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
            status == android.os.BatteryManager.BATTERY_STATUS_FULL
        if (::grid.isInitialized) {
            grid.order.filter { it.tile.key == Metro.BATTERY }.forEach { it.setBattery(batPct, batCharging) }
        }
    }
    private lateinit var pager: PagerLayout
    private lateinit var scroll: ScrollView
    private lateinit var grid: TileGrid
    private lateinit var appList: ListView
    private lateinit var jump: FrameLayout
    private val appAdapter = AppAdapter()

    private var editKey: String? = null
    private var tilesReady = false
    private val handler = Handler(Looper.getMainLooper())

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            loadApps()
        }
    }

    // ---------------------------------------------------------------- yaşam döngüsü

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        accent = store.accent
        buildUi()
        applyBackground()

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(pkgReceiver, f, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(pkgReceiver, f)
        }

        val bf = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(batReceiver, bf, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(batReceiver, bf)
        }
        readBattery(registerReceiver(null, bf))
        loadApps()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(pkgReceiver)
        unregisterReceiver(batReceiver)
    }

    override fun onResume() {
        super.onResume()
        if (exited) {
            exited = false
            playEntrance(false)
        }
        handler.post(ticker)
        handler.postDelayed(flipper, 4000)
        NotifService.onChange = { updateBadges() }
        updateBadges()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacksAndMessages(null)
        NotifService.onChange = null
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // Ana ekran tuşuna basıldı: başlangıç ekranına dön
        if (intent?.hasCategory(Intent.CATEGORY_HOME) == true) {
            hideJump()
            hideRecents()
            exitEdit()
            if (pager.page != 0) pager.goTo(0) else scroll.smoothScrollTo(0, 0)
            playEntrance(false)
        }
    }

    @Deprecated("Geri tuşu")
    override fun onBackPressed() {
        when {
            recents.visibility == View.VISIBLE -> hideRecents()
            jump.visibility == View.VISIBLE -> hideJump()
            editKey != null -> exitEdit()
            pager.page == 1 -> pager.goTo(0)
            else -> scroll.smoothScrollTo(0, 0) // ana ekranda geri tuşu bir şey yapmaz
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            grid.order.forEach { it.updateClock() }
            handler.postDelayed(this, 20_000)
        }
    }

    /** Rastgele bir kutucuğu çevirir (canlı kutucuk efekti) */
    private val flipper = object : Runnable {
        override fun run() {
            if (editKey == null && pager.page == 0) {
                val c = grid.order.filter { it.app != null && it.tile.size > 0 && !it.flipped }
                if (c.isNotEmpty()) {
                    val v = c.random()
                    v.flip()
                    handler.postDelayed({ if (v.flipped) v.flip() }, 3200)
                }
            }
            handler.postDelayed(this, 5000L + Random.nextLong(3000L))
        }
    }

    // ---------------------------------------------------------------- arayüz

    private fun buildUi() {
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)

        pager = PagerLayout(this)
        pager.onPageChanged = { p ->
            if (p == 1) {
                exitEdit()
                appList.post { playListEntrance() }
            } else {
                resetSearch()
            }
        }
        pager.onProgress = { p -> applyParallax(p) }

        // --- sayfa 0: başlangıç ekranı
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setOnClickListener { if (editKey != null) exitEdit() }
        }
        grid = TileGrid(this).apply {
            setPadding(dp(8), dp(16), dp(8), dp(4))
            scroller = scroll
            onOrderChanged = {
                saveTiles()
                refreshEdit()
            }
            setOnClickListener { if (editKey != null) exitEdit() }
            setOnLongClickListener {
                showMainMenu()
                true
            }
        }
        col.addView(grid, LinearLayout.LayoutParams(MATCH, WRAP))

        val bottomRow = FrameLayout(this)
        bottomRow.addView(
            circleButton("≡") { showRecents() },
            FrameLayout.LayoutParams(dp(46), dp(46), Gravity.START).apply { marginStart = dp(16) }
        )
        bottomRow.addView(
            circleButton("→") { pager.goTo(1) },
            FrameLayout.LayoutParams(dp(46), dp(46), Gravity.END).apply { marginEnd = dp(16) }
        )
        col.addView(
            bottomRow,
            LinearLayout.LayoutParams(MATCH, WRAP).apply {
                topMargin = dp(20)
                bottomMargin = dp(32)
            }
        )
        scroll.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))

        // --- sayfa 1: uygulama listesi
        appList = ListView(this).apply {
            divider = null
            dividerHeight = 0
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            selector = ColorDrawable(0x22FFFFFF)
            setPadding(0, dp(16), 0, dp(24))
            clipToPadding = false
            adapter = appAdapter
            setOnItemClickListener { _, view, pos, _ ->
                when (val r = appAdapter.rows[pos]) {
                    is Row.Header -> showJump()
                    is Row.App -> launch(r.app.component, view)
                }
            }
            setOnItemLongClickListener { _, _, pos, _ ->
                val r = appAdapter.rows[pos]
                if (r is Row.App) {
                    showAppMenu(r.app)
                    true
                } else false
            }
        }

        searchBox = EditText(this).apply {
            hint = "ara"
            setHintTextColor(0xFF777777.toInt())
            setTextColor(Color.WHITE)
            typeface = Metro.LIGHT
            textSize = 18f
            setSingleLine(true)
            setBackgroundColor(0xFF1A1A1A.toInt())
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString() ?: ""
                    rebuildRows()
                }
            })
        }
        appPage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                searchBox,
                LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(16), dp(12), dp(16), 0) }
            )
            addView(appList, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }

        pager.addView(scroll, MATCH, MATCH)
        pager.addView(appPage, MATCH, MATCH)
        root.addView(pager, MATCH, MATCH)

        // --- harf atlama katmanı
        jump = FrameLayout(this).apply {
            setBackgroundColor(0xF2000000.toInt())
            visibility = View.GONE
            isClickable = true
            setOnClickListener { hideJump() }
        }
        root.addView(jump, MATCH, MATCH)

        recents = FrameLayout(this).apply {
            setBackgroundColor(0xF2000000.toInt())
            visibility = View.GONE
            isClickable = true
        }
        root.addView(recents, MATCH, MATCH)

        setContentView(root)
    }

    // ---------------------------------------------------------------- uygulamalar

    private fun loadApps() {
        Thread {
            val pm = packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = pm.queryIntentActivities(main, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map { ri ->
                    AppInfo(
                        ri.loadLabel(pm).toString(),
                        ComponentName(ri.activityInfo.packageName, ri.activityInfo.name),
                        ri.loadIcon(pm)
                    )
                }
            val collator = Collator.getInstance(Locale.getDefault())
            val sorted = list.sortedWith(Comparator<AppInfo> { a, b -> collator.compare(a.label, b.label) })
            runOnUiThread {
                apps = sorted
                appMap.clear()
                sorted.forEach { appMap[it.key] = it }
                rebuildRows()
                buildTiles()
            }
        }.start()
    }

    private fun letterOf(label: String): String {
        val ch = label.trim().firstOrNull() ?: return "#"
        return if (ch.isLetter()) ch.toString().uppercase(Locale.getDefault()) else "#"
    }

    private fun rebuildRows() {
        val rows = ArrayList<Row>()
        var last = ""
        val q = query.trim().lowercase(Locale.getDefault())
        val shown = if (q.isEmpty()) apps else apps.filter { it.label.lowercase(Locale.getDefault()).contains(q) }
        for (a in shown) {
            val l = letterOf(a.label)
            if (l != last) {
                rows.add(Row.Header(l))
                last = l
            }
            rows.add(Row.App(a))
        }
        appAdapter.rows = rows
        appAdapter.notifyDataSetChanged()
    }

    private fun launch(cn: ComponentName, v: View?) {
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(cn)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            val opts = if (v != null) ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width, v.height) else null
            startActivity(i, opts?.toBundle())
        } catch (e: Exception) {
            Toast.makeText(this, "Uygulama açılamadı", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppMenu(app: AppInfo) {
        val items = arrayOf("başlangıca sabitle", "kaldır", "uygulama bilgisi")
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(app.label)
            .setItems(items) { _, which ->
                val pkg = app.component.packageName
                when (which) {
                    0 -> pin(app)
                    1 -> try {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
                    } catch (e: Exception) {
                        Toast.makeText(this, "Kaldırılamadı", Toast.LENGTH_SHORT).show()
                    }
                    2 -> try {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                        )
                    } catch (e: Exception) {
                        Toast.makeText(this, "Açılamadı", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    // ---------------------------------------------------------------- kutucuklar

    private fun defaultTiles(): MutableList<Tile> {
        val list = mutableListOf(Tile(Metro.CLOCK, 2, 0))
        val probes = listOf(
            Intent(Intent.ACTION_DIAL) to 1,
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")) to 1,
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")) to 1,
            Intent(MediaStore.ACTION_IMAGE_CAPTURE) to 0,
            Intent(Settings.ACTION_SETTINGS) to 0
        )
        for ((intent, size) in probes) {
            val ri = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) ?: continue
            val app = apps.firstOrNull { it.component.packageName == ri.activityInfo.packageName } ?: continue
            if (list.none { it.key == app.key }) list.add(Tile(app.key, size, 0))
        }
        if (list.size < 4) {
            for (a in apps) {
                if (list.size >= 6) break
                if (list.none { it.key == a.key }) list.add(Tile(a.key, 0, 0))
            }
        }
        return list
    }

    private fun buildTiles() {
        if (apps.isEmpty()) return
        exitEdit()
        grid.clearTiles()
        val stored = store.loadTiles()
        val tiles = stored ?: defaultTiles()
        val alive = tiles.filter { builtIn(it.key) || appMap.containsKey(it.key) }
        alive.forEach { t -> makeTileView(t)?.let { grid.addTile(it) } }
        tilesReady = true
        if (stored == null || alive.size != tiles.size) saveTiles()
        updateBadges()
        playEntrance(true)
    }

    // ---------------------------------------------------------------- animasyonlar

    private fun builtIn(key: String) = key == Metro.CLOCK || key == Metro.DATE || key == Metro.BATTERY

    /** Windows Phone "turnstile": kutucuklar ekranın sol kenarından dönerek içeri girer. */
    private fun playEntrance(afterLayout: Boolean) {
        if (afterLayout) {
            grid.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    grid.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    playEntrance(false)
                }
            })
            return
        }
        grid.order.forEachIndexed { i, v ->
            v.animate().cancel()
            v.pivotX = -v.left.toFloat()
            v.pivotY = v.height / 2f
            v.rotationY = -65f
            v.alpha = 0f
            v.animate().rotationY(0f).alpha(1f)
                .setStartDelay(minOf(i * 28L, 280L)).setDuration(320)
                .setInterpolator(DecelerateInterpolator(1.4f))
                .withEndAction {
                    v.pivotX = v.width / 2f
                    v.pivotY = v.height / 2f
                    v.animate().setStartDelay(0)
                }
                .start()
        }
    }

    /** Uygulama açılırken kutucuklar sola doğru dönerek çıkar, sonra uygulama başlar. */
    private fun playExit(then: () -> Unit) {
        exited = true
        grid.order.forEachIndexed { i, v ->
            v.animate().cancel()
            v.pivotX = -v.left.toFloat()
            v.pivotY = v.height / 2f
            v.animate().rotationY(65f).alpha(0f)
                .setStartDelay(minOf(i * 12L, 120L)).setDuration(170)
                .start()
        }
        handler.postDelayed(then, 230)
    }

    private fun playListEntrance() {
        for (i in 0 until appList.childCount) {
            val c = appList.getChildAt(i)
            c.animate().cancel()
            c.alpha = 0f
            c.translationX = dp(48).toFloat()
            c.animate().alpha(1f).translationX(0f)
                .setStartDelay(minOf(i * 22L, 260L)).setDuration(260)
                .setInterpolator(DecelerateInterpolator(1.5f))
                .start()
        }
    }

    private fun pinBuiltIn(key: String) {
        if (grid.order.any { it.tile.key == key }) {
            Toast.makeText(this, "Zaten başlangıçta", Toast.LENGTH_SHORT).show()
            return
        }
        val v = makeTileView(Tile(key, 1, 0)) ?: return
        grid.addTile(v)
        saveTiles()
        pager.goTo(0)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun updateBadges() {
        if (!::grid.isInitialized) return
        val counts = NotifService.counts
        grid.order.forEach { v ->
            val pkg = v.app?.component?.packageName
            v.setBadge(if (pkg != null) counts[pkg] ?: 0 else 0)
        }
    }

    // ---------------------------------------------------------------- arka plan ve menü

    private fun applyBackground() {
        val wp = store.wallpaper
        Metro.translucent = wp
        if (wp) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            root.setBackgroundColor(Color.TRANSPARENT)
            appPage.setBackgroundColor(0xCC000000.toInt())
            try {
                WallpaperManager.getInstance(this).setWallpaperOffsetSteps(1f, 1f)
            } catch (e: Exception) {
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
            root.setBackgroundColor(Color.BLACK)
            appPage.setBackgroundColor(Color.BLACK)
        }
        grid.order.forEach { it.bind(accent) }
    }

    private fun applyParallax(p: Float) {
        if (!store.wallpaper) return
        val token = root.windowToken ?: return
        try {
            WallpaperManager.getInstance(this).setWallpaperOffsets(token, p, 0.5f)
        } catch (e: Exception) {
        }
    }

    private fun resetSearch() {
        if (!::searchBox.isInitialized) return
        if (searchBox.text.isNotEmpty()) searchBox.setText("")
        searchBox.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchBox.windowToken, 0)
    }

    private fun circleButton(glyph: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = glyph
        textSize = 22f
        typeface = Metro.LIGHT
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(dp(2), Color.WHITE)
        }
        setOnClickListener { onClick() }
    }

    // ---------------------------------------------------------------- son uygulamalar

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun recentPackages(): List<String> {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 24L * 3600L * 1000L, now)
        val last = HashMap<String, Long>()
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) last[e.packageName] = e.timeStamp
        }
        val valid = apps.map { it.component.packageName }.toSet()
        return last.entries
            .filter { it.key != packageName && it.key in valid }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(15)
    }

    private fun killApp(pkg: String) {
        try {
            (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).killBackgroundProcesses(pkg)
        } catch (e: Exception) {
        }
    }

    private fun showRecents() {
        if (!hasUsageAccess()) {
            AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("izin gerekli")
                .setMessage("Son uygulamaları listelemek için Metro Launcher'a \"kullanım erişimi\" izni vermelisin.")
                .setPositiveButton("ayarlar") { _, _ ->
                    try {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    } catch (e: Exception) {
                        Toast.makeText(this, "Ayar ekranı açılamadı", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("vazgeç", null)
                .show()
            return
        }

        val pkgs = recentPackages().toMutableList()
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(8), dp(24), dp(8), dp(16))

        val title = TextView(this)
        title.text = "son uygulamalar"
        title.textSize = 30f
        title.typeface = Metro.LIGHT
        title.setTextColor(Color.WHITE)
        title.setPadding(dp(16), 0, dp(16), dp(12))
        box.addView(title)

        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.addView(list)
        box.addView(sv, LinearLayout.LayoutParams(MATCH, 0, 1f))

        if (pkgs.isEmpty()) {
            val empty = TextView(this)
            empty.text = "son kullanılan uygulama yok"
            empty.textSize = 18f
            empty.typeface = Metro.LIGHT
            empty.setTextColor(0xFF999999.toInt())
            empty.setPadding(dp(16), dp(8), dp(16), dp(8))
            list.addView(empty)
        }

        for (pkg in pkgs.toList()) {
            val app = apps.firstOrNull { it.component.packageName == pkg } ?: continue
            val row = FrameLayout(this)
            val ar = AppRow(this)
            ar.bind(app, accent)
            ar.setOnClickListener {
                hideRecents()
                launch(app.component, ar)
            }
            row.addView(ar, FrameLayout.LayoutParams(MATCH, WRAP))
            val x = TextView(this)
            x.text = "✕"
            x.textSize = 20f
            x.setTextColor(Color.WHITE)
            x.gravity = Gravity.CENTER
            x.setOnClickListener {
                killApp(pkg)
                list.removeView(row)
                pkgs.remove(pkg)
            }
            row.addView(
                x,
                FrameLayout.LayoutParams(dp(56), dp(56), Gravity.END or Gravity.CENTER_VERTICAL)
                    .apply { marginEnd = dp(8) }
            )
            list.addView(row)
        }

        val closeAll = TextView(this)
        closeAll.text = "tümünü kapat"
        closeAll.textSize = 18f
        closeAll.typeface = Metro.LIGHT
        closeAll.setTextColor(Color.WHITE)
        closeAll.gravity = Gravity.CENTER
        closeAll.setPadding(dp(16), dp(12), dp(16), dp(12))
        closeAll.background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(dp(2), Color.WHITE)
        }
        closeAll.setOnClickListener {
            val n = pkgs.size
            pkgs.forEach { killApp(it) }
            Toast.makeText(this, "$n uygulama kapatıldı", Toast.LENGTH_SHORT).show()
            hideRecents()
        }
        box.addView(
            closeAll,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(16), dp(8), dp(16), dp(8)) }
        )

        recents.removeAllViews()
        recents.addView(box, FrameLayout.LayoutParams(MATCH, MATCH))
        recents.alpha = 0f
        recents.visibility = View.VISIBLE
        recents.animate().alpha(1f).setDuration(150).start()
    }

    private fun hideRecents() {
        if (recents.visibility != View.VISIBLE) return
        recents.animate().alpha(0f).setDuration(120).withEndAction { recents.visibility = View.GONE }.start()
    }

    private fun showMainMenu() {
        val wpLabel = if (store.wallpaper) "arka plan: siyah yap" else "arka plan: duvar kâğıdını göster"
        val items = arrayOf(
            "son uygulamalar", "vurgu rengi", wpLabel, "bildirim sayaçlarını aç",
            "tarih kutucuğu ekle", "pil kutucuğu ekle"
        )
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showRecents()
                    1 -> showAccentPicker()
                    2 -> {
                        store.wallpaper = !store.wallpaper
                        applyBackground()
                    }
                    3 -> try {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } catch (e: Exception) {
                        Toast.makeText(this, "Ayar ekranı açılamadı", Toast.LENGTH_SHORT).show()
                    }
                    4 -> pinBuiltIn(Metro.DATE)
                    5 -> pinBuiltIn(Metro.BATTERY)
                }
            }
            .show()
    }

    private fun makeTileView(t: Tile): TileView? {
        val app = if (builtIn(t.key)) null else appMap[t.key] ?: return null
        val v = TileView(this, t, app)
        v.bind(accent)
        if (t.key == Metro.BATTERY) v.setBattery(batPct, batCharging)

        v.setOnClickListener {
            when {
                editKey != null -> {
                    editKey = t.key
                    refreshEdit()
                }
                t.key == Metro.CLOCK -> openClock()
                t.key == Metro.DATE -> openCalendar()
                t.key == Metro.BATTERY -> openBattery()
                else -> playExit {
                    launch(app!!.component, null)
                    // Uygulama açılamazsa (onPause gelmezse) kutucukları geri getir
                    handler.postDelayed({
                        if (exited) {
                            exited = false
                            playEntrance(false)
                        }
                    }, 900)
                }
            }
        }
        v.setOnLongClickListener {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            editKey = t.key
            refreshEdit()
            grid.dragging = v
            v.alpha = 0.35f
            v.startDragAndDrop(ClipData.newPlainText("tile", t.key), View.DragShadowBuilder(v), null, 0)
            true
        }
        v.onUnpin = { unpin(v) }
        v.onResize = {
            t.size = (t.size + 1) % 3
            v.refreshContent()
            grid.requestLayout()
            saveTiles()
        }
        v.onColor = {
            val idx = Metro.palette.indexOf(t.color)
            t.color = Metro.palette[(idx + 1) % Metro.palette.size]
            v.bind(accent)
            saveTiles()
        }
        return v
    }

    private fun openClock() {
        try {
            startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(this, "Saat uygulaması bulunamadı", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openCalendar() {
        try {
            val i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(this, "Takvim uygulaması bulunamadı", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openBattery() {
        try {
            startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(this, "Pil ekranı açılamadı", Toast.LENGTH_SHORT).show()
        }
    }

    private fun pin(app: AppInfo) {
        if (grid.order.any { it.tile.key == app.key }) {
            Toast.makeText(this, "Zaten başlangıçta", Toast.LENGTH_SHORT).show()
            return
        }
        val v = makeTileView(Tile(app.key, 1, 0)) ?: return
        grid.addTile(v)
        saveTiles()
        pager.goTo(0)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun unpin(v: TileView) {
        grid.removeTile(v)
        editKey = null
        refreshEdit()
        saveTiles()
    }

    private fun saveTiles() {
        if (tilesReady) store.saveTiles(grid.order.map { it.tile })
    }

    private fun refreshEdit() {
        grid.order.forEach { it.setEditing(editKey != null, it.tile.key == editKey) }
    }

    private fun exitEdit() {
        if (editKey == null) return
        editKey = null
        refreshEdit()
        saveTiles()
    }

    // ---------------------------------------------------------------- vurgu rengi

    private fun showAccentPicker() {
        val holder = arrayOfNulls<AlertDialog>(1)
        val content = paletteView { c ->
            store.accent = c
            accent = c
            grid.order.forEach { it.bind(accent) }
            appAdapter.notifyDataSetChanged()
            holder[0]?.dismiss()
        }
        val d = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("vurgu rengi")
            .setView(content)
            .create()
        holder[0] = d
        d.show()
    }

    private fun paletteView(pick: (Int) -> Unit): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(8), dp(16), dp(8))
        Metro.palette.toList().chunked(5).forEach { chunk ->
            val row = LinearLayout(this)
            chunk.forEach { c ->
                val cell = View(this)
                cell.setBackgroundColor(c)
                cell.setOnClickListener { pick(c) }
                row.addView(
                    cell,
                    LinearLayout.LayoutParams(dp(48), dp(48)).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
                )
            }
            box.addView(row)
        }
        return box
    }

    // ---------------------------------------------------------------- harf atlama

    private fun showJump() {
        val present = appAdapter.rows.filterIsInstance<Row.Header>().map { it.letter }
        val all = ('A'..'Z').map { it.toString() }.toMutableList()
        present.forEach { if (it !in all) all.add(it) }
        val coll = Collator.getInstance(Locale.getDefault())
        all.sortWith(Comparator<String> { a, b ->
            when {
                a == "#" -> -1
                b == "#" -> 1
                else -> coll.compare(a, b)
            }
        })

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(12), dp(24), dp(12), dp(24))

        for (chunk in all.chunked(4)) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (i in 0 until 4) {
                val letter = chunk.getOrNull(i)
                val cell = TextView(this)
                cell.gravity = Gravity.CENTER
                cell.textSize = 26f
                cell.typeface = Metro.LIGHT
                if (letter != null) {
                    cell.text = letter
                    if (letter in present) {
                        cell.setTextColor(Color.WHITE)
                        cell.setBackgroundColor(accent)
                        cell.setOnClickListener {
                            val idx = appAdapter.rows.indexOfFirst { it is Row.Header && it.letter == letter }
                            if (idx >= 0) appList.setSelectionFromTop(idx, 0)
                            hideJump()
                        }
                    } else {
                        cell.setTextColor(0xFF666666.toInt())
                        cell.setBackgroundColor(0xFF2B2B2B.toInt())
                    }
                }
                row.addView(
                    cell,
                    LinearLayout.LayoutParams(0, MATCH, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
                )
            }
            box.addView(row, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }

        jump.removeAllViews()
        jump.addView(box, FrameLayout.LayoutParams(MATCH, MATCH))
        jump.alpha = 0f
        jump.visibility = View.VISIBLE
        jump.animate().alpha(1f).setDuration(150).start()
    }

    private fun hideJump() {
        if (jump.visibility != View.VISIBLE) return
        jump.animate().alpha(0f).setDuration(120).withEndAction { jump.visibility = View.GONE }.start()
    }

    // ---------------------------------------------------------------- liste adaptörü

    private inner class AppAdapter : BaseAdapter() {
        var rows: List<Row> = emptyList()

        override fun getCount() = rows.size
        override fun getItem(position: Int): Any = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(position: Int) = if (rows[position] is Row.Header) 0 else 1

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            return when (val r = rows[position]) {
                is Row.Header -> {
                    val v = (convertView as? LetterRow) ?: LetterRow(this@MainActivity)
                    v.bind(r.letter, accent)
                    v.alpha = 1f
                    v.translationX = 0f
                    v
                }
                is Row.App -> {
                    val v = (convertView as? AppRow) ?: AppRow(this@MainActivity)
                    v.bind(r.app, accent)
                    v.alpha = 1f
                    v.translationX = 0f
                    v
                }
            }
        }
    }
}
