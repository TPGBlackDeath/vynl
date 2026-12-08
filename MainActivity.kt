package com.jakob.cover

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.content.ClipboardManager
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TreeSet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val cBg = Color.parseColor("#0B0B0C")
    private val cPanel = Color.parseColor("#141416")
    private val cPanel2 = Color.parseColor("#1B1B1E")
    private val cLine = Color.parseColor("#27272B")
    private val cTxt = Color.parseColor("#F2F2F3")
    private val cMut = Color.parseColor("#9A9AA2")
    private val cAcc = Color.parseColor("#8B5CF6")
    private val cErr = Color.parseColor("#FF6B6B")

    private val io: ExecutorService = Executors.newCachedThreadPool()
    private val renderEx: ExecutorService = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    // state
    private var mode = "sleeve"
    private var bgKind = "duo"
    private var rot = 0f
    private var eq: List<Float> = Render.randomEq()
    private lateinit var wmSw: android.widget.Switch
    private var full: Bitmap? = null
    private var prev: Bitmap? = null
    private var coverBytes: ByteArray? = null
    private var title = ""
    @Volatile private var token = 0
    private var artistTouched = false
    private var settingText = false
    @Volatile private var artistFuture: Future<*>? = null
    private var lyr: List<String> = emptyList()
    private val sel = TreeSet<Int>()
    private var lyrNeedArtist = false
    private var loadedUrl = ""
    private var ready = false
    private var rdPending = false
    private var rdDirty = false

    // views
    private lateinit var urlEt: EditText
    private lateinit var pasteBtn: Button
    private lateinit var tabFrame: FrameLayout
    private val pages = ArrayList<View>()
    private val tabTv = ArrayList<TextView>()
    private val tiles = LinkedHashMap<String, StyleIcon>()
    private val tileLbl = LinkedHashMap<String, TextView>()
    private var lastClip = ""
    private var lastBm: Bitmap? = null
    private val linkRe = Regex("https?://open\\.spotify\\.com/(intl-[a-z-]+/)?(track|album)/[A-Za-z0-9]{22}")
    private lateinit var statusTv: TextView
    private lateinit var emptyTv: TextView
    private lateinit var previewBox: FrameLayout
    private lateinit var preview: ImageView
    private lateinit var chip: TextView
    private lateinit var blocker: View
    private lateinit var bgRow: LinearLayout
    private val swatches = LinkedHashMap<String, View>()
    private lateinit var tTitle: EditText
    private lateinit var tArtist: EditText
    private lateinit var cTitle: Switch
    private lateinit var cArtist: Switch
    private lateinit var artistHint: TextView
    private lateinit var lyrHead: LinearLayout
    private lateinit var cLyr: Switch
    private lateinit var lyrMsg: TextView
    private lateinit var lyrRetry: Button
    private lateinit var lyrBox: LinearLayout
    private lateinit var lyrList: LinearLayout
    private lateinit var lyrCnt: TextView
    private lateinit var rotSeek: SeekBar
    private lateinit var rotTv: TextView
    private lateinit var eqBtn: Button
    private lateinit var pngBtn: Button
    private lateinit var coverBtn: Button
    private lateinit var shareBtn: Button

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun weight(w: Int): Typeface = Typeface.create(Typeface.SANS_SERIF, w, false)

    private fun shape(color: Int, radius: Int, stroke: Int = 0, strokeColor: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radius).toFloat()
        if (stroke > 0) g.setStroke(dp(stroke), strokeColor)
        return g
    }

    private fun shade(c: Int, f: Float): Int {
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        return if (f >= 0) Color.rgb((r + (255 - r) * f).toInt(), (g + (255 - g) * f).toInt(), (b + (255 - b) * f).toInt())
        else Color.rgb((r * (1 + f)).toInt(), (g * (1 + f)).toInt(), (b * (1 + f)).toInt())
    }

    private fun pressable(color: Int, radius: Int, stroke: Int = 0, strokeColor: Int = 0, primary: Boolean = false): android.graphics.drawable.StateListDrawable {
        val sl = android.graphics.drawable.StateListDrawable()
        val base = if (color == Color.TRANSPARENT) Color.argb(60, 255, 255, 255) else if (primary) shade(color, -0.25f) else shade(color, 0.22f)
        sl.addState(intArrayOf(android.R.attr.state_pressed), shape(base, radius, stroke, strokeColor))
        sl.addState(intArrayOf(), shape(color, radius, stroke, strokeColor))
        return sl
    }

    private fun lp(w: Int, h: Int, top: Int = 0, weight: Float = 0f): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        p.topMargin = dp(top)
        return p
    }

    private fun button(text: String, primary: Boolean = false, small: Boolean = false): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.stateListAnimator = null
        b.setTextColor(if (primary) Color.WHITE else cTxt)
        b.textSize = if (small) 12f else 14f
        b.typeface = weight(600)
        b.background = pressable(if (primary) cAcc else cPanel2, if (small) 9 else 12, primary = primary)
        val h = dp(if (small) 38 else 50)
        b.minHeight = h
        b.minimumHeight = h
        b.minWidth = 0
        b.minimumWidth = 0
        b.setPadding(dp(if (small) 10 else 12), dp(if (small) 8 else 12), dp(if (small) 10 else 12), dp(if (small) 8 else 12))
        b.setSingleLine(true)
        b.setAutoSizeTextTypeUniformWithConfiguration(10, if (small) 12 else 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        return b
    }

    private fun h2(text: String): TextView {
        val t = TextView(this)
        t.text = text.uppercase()
        t.textSize = 12f
        t.letterSpacing = 0.08f
        t.typeface = weight(600)
        t.setTextColor(cMut)
        return t
    }

    private fun field(hint: String): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setHintTextColor(cMut)
        e.setTextColor(cTxt)
        e.textSize = 14f
        e.isSingleLine = true
        e.background = shape(cBg, 10, 1, cLine)
        e.setPadding(dp(12), dp(10), dp(12), dp(10))
        return e
    }

    private fun sw(): Switch {
        val s = Switch(this)
        s.isChecked = true
        s.thumbTintList = ColorStateList.valueOf(Color.WHITE)
        s.trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(cAcc, cLine)
        )
        return s
    }

    private fun panel(): LinearLayout {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.background = shape(cPanel, 18, 1, cLine)
        l.setPadding(dp(18), dp(18), dp(18), dp(18))
        return l
    }

    private fun EditText.onChange(f: () -> Unit) {
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { f() }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val prefs = getSharedPreferences("vynl", Context.MODE_PRIVATE)
        mode = prefs.getString("mode", "sleeve") ?: "sleeve"
        bgKind = prefs.getString("bg", "duo") ?: "duo"

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(cBg)
        root.fitsSystemWindows = true
        root.setPadding(dp(12), dp(6), dp(12), dp(8))

        // header: title + link field + paste
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        val h1 = TextView(this)
        h1.text = "Vynl"
        h1.textSize = 22f
        h1.typeface = weight(800)
        h1.setTextColor(cTxt)
        bar.addView(h1, LinearLayout.LayoutParams(-2, -2))
        urlEt = EditText(this)
        urlEt.hint = "Paste Spotify link"
        urlEt.setHintTextColor(cMut)
        urlEt.setTextColor(cTxt)
        urlEt.textSize = 13f
        urlEt.isSingleLine = true
        urlEt.background = shape(cPanel, 12, 1, cLine)
        urlEt.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        urlEt.imeOptions = EditorInfo.IME_ACTION_GO
        urlEt.setPadding(dp(12), dp(8), dp(12), dp(8))
        val ulp = LinearLayout.LayoutParams(0, dp(40), 1f)
        ulp.leftMargin = dp(12)
        bar.addView(urlEt, ulp)
        pasteBtn = button("Paste", false, true)
        val plp = LinearLayout.LayoutParams(-2, dp(40))
        plp.leftMargin = dp(8)
        bar.addView(pasteBtn, plp)
        root.addView(bar, lp(-1, -2))

        statusTv = TextView(this)
        statusTv.textSize = 12f
        statusTv.setTextColor(cMut)
        statusTv.minHeight = dp(18)
        statusTv.maxLines = 2
        statusTv.setPadding(dp(4), 0, dp(4), 0)
        root.addView(statusTv, lp(-1, -2, 4))

        // preview (always visible)
        val stage = FrameLayout(this)
        stage.background = shape(cPanel, 18, 1, cLine)
        emptyTv = TextView(this)
        emptyTv.text = "Copy a Spotify link,\nthen open Vynl — the cover\nis made automatically."
        emptyTv.setTextColor(cMut)
        emptyTv.textSize = 14f
        emptyTv.gravity = Gravity.CENTER
        emptyTv.setLineSpacing(0f, 1.3f)
        stage.addView(emptyTv, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        previewBox = FrameLayout(this)
        previewBox.visibility = View.GONE
        preview = ImageView(this)
        preview.scaleType = ImageView.ScaleType.FIT_CENTER
        preview.setPadding(dp(10), dp(10), dp(10), dp(10))
        previewBox.addView(preview, FrameLayout.LayoutParams(-1, -1))
        preview.setOnClickListener { showFull() }
        chip = TextView(this)
        chip.textSize = 11f
        chip.setTextColor(cMut)
        chip.background = shape(Color.parseColor("#8C000000"), 99)
        chip.setPadding(dp(8), dp(3), dp(8), dp(3))
        val chipLp = FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM)
        chipLp.setMargins(0, 0, dp(8), dp(8))
        previewBox.addView(chip, chipLp)
        stage.addView(previewBox, FrameLayout.LayoutParams(-1, -1))
        val ph = (resources.displayMetrics.heightPixels * 0.34f).roundToInt()
        root.addView(stage, lp(-1, ph, 6))

        // tab bar
        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabs.background = shape(cPanel, 14, 1, cLine)
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4))
        val names = listOf("Style", "Text", "Lyrics", "More")
        names.forEachIndexed { i, n ->
            val t = TextView(this)
            t.text = n
            t.textSize = 13f
            t.typeface = weight(600)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(10), 0, dp(10))
            t.setOnClickListener { selectTab(i) }
            tabTv.add(t)
            tabs.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(tabs, lp(-1, -2, 10))

        // pages
        tabFrame = FrameLayout(this)
        val pageStyle = ScrollView(this)
        val pageText = ScrollView(this)
        val pageLyr = LinearLayout(this)
        val pageMore = ScrollView(this)
        pageLyr.orientation = LinearLayout.VERTICAL
        pageLyr.setPadding(dp(4), dp(10), dp(4), 0)
        pages.add(pageStyle); pages.add(pageText); pages.add(pageLyr); pages.add(pageMore)
        for (p in pages) tabFrame.addView(p, FrameLayout.LayoutParams(-1, -1))

        // --- style page
        val sInner = LinearLayout(this)
        sInner.orientation = LinearLayout.VERTICAL
        sInner.setPadding(dp(4), dp(12), dp(4), dp(8))
        val modeList = listOf(
            "sleeve" to "Vinyl + sleeve", "disc" to "Vinyl only", "card" to "Card",
            "storycover" to "Story cover", "story" to "Full story", "storydisc" to "Story vinyl"
        )
        var trow: LinearLayout? = null
        modeList.forEachIndexed { i, (key, label) ->
            if (i % 3 == 0) {
                trow = LinearLayout(this)
                trow!!.orientation = LinearLayout.HORIZONTAL
                sInner.addView(trow, lp(-1, -2, if (i == 0) 0 else 10))
            }
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            val ic = StyleIcon(this, key)
            val lb = TextView(this)
            lb.text = label
            lb.textSize = 12f
            lb.typeface = weight(600)
            lb.gravity = Gravity.CENTER
            cell.addView(ic, LinearLayout.LayoutParams(-1, dp(88)))
            cell.addView(lb, lp(-1, -2, 6))
            cell.setOnClickListener { setMode(key) }
            tiles[key] = ic; tileLbl[key] = lb
            val clp = LinearLayout.LayoutParams(0, -2, 1f)
            if (i % 3 != 0) clp.leftMargin = dp(10)
            trow!!.addView(cell, clp)
        }
        bgRow = LinearLayout(this)
        bgRow.orientation = LinearLayout.HORIZONTAL
        bgRow.gravity = Gravity.CENTER_VERTICAL
        val bgLabel = TextView(this)
        bgLabel.text = "Background"
        bgLabel.textSize = 14f
        bgLabel.setTextColor(cMut)
        bgRow.addView(bgLabel, LinearLayout.LayoutParams(0, -2, 1f))
        for (k in listOf("duo", "solid", "white", "black")) {
            val v = View(this)
            v.setOnClickListener { bgKind = k; prefs.edit().putString("bg", k).apply(); updateSwatches(); redraw() }
            swatches[k] = v
            val slp = LinearLayout.LayoutParams(dp(38), dp(38))
            slp.leftMargin = dp(10)
            bgRow.addView(v, slp)
        }
        sInner.addView(bgRow, lp(-1, -2, 18))
        pageStyle.addView(sInner, ViewGroup.LayoutParams(-1, -2))

        // --- text page
        val tInner = LinearLayout(this)
        tInner.orientation = LinearLayout.VERTICAL
        tInner.setPadding(dp(4), dp(12), dp(4), dp(8))
        tTitle = field("Song title")
        cTitle = sw()
        tInner.addView(rowOf(tTitle, cTitle), lp(-1, -2))
        tArtist = field("Artist")
        cArtist = sw()
        tInner.addView(rowOf(tArtist, cArtist), lp(-1, -2, 8))
        artistHint = TextView(this)
        artistHint.textSize = 12f
        artistHint.setTextColor(cErr)
        artistHint.visibility = View.GONE
        tInner.addView(artistHint, lp(-1, -2, 6))
        pageText.addView(tInner, ViewGroup.LayoutParams(-1, -2))

        // --- lyrics page (list fills all free space)
        lyrHead = LinearLayout(this)
        lyrHead.orientation = LinearLayout.HORIZONTAL
        lyrHead.gravity = Gravity.CENTER_VERTICAL
        val lh = TextView(this)
        lh.text = "Show lyrics"
        lh.textSize = 15f
        lh.typeface = weight(600)
        lh.setTextColor(cTxt)
        cLyr = sw()
        cLyr.isChecked = false
        lyrHead.addView(lh, LinearLayout.LayoutParams(0, -2, 1f))
        lyrHead.addView(cLyr, LinearLayout.LayoutParams(-2, -2))
        pageLyr.addView(lyrHead, lp(-1, -2))
        val msgRow = LinearLayout(this)
        msgRow.orientation = LinearLayout.HORIZONTAL
        msgRow.gravity = Gravity.CENTER_VERTICAL
        lyrMsg = TextView(this)
        lyrMsg.textSize = 12f
        lyrMsg.setTextColor(cMut)
        lyrRetry = button("Try again", false, true)
        lyrRetry.visibility = View.GONE
        msgRow.addView(lyrMsg, LinearLayout.LayoutParams(0, -2, 1f))
        msgRow.addView(lyrRetry, LinearLayout.LayoutParams(-2, -2))
        pageLyr.addView(msgRow, lp(-1, -2, 8))
        lyrBox = LinearLayout(this)
        lyrBox.orientation = LinearLayout.VERTICAL
        lyrBox.visibility = View.GONE
        val lsv = object : ScrollView(this) {
            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) parent.requestDisallowInterceptTouchEvent(true)
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) parent.requestDisallowInterceptTouchEvent(false)
                return super.dispatchTouchEvent(ev)
            }
        }
        lsv.background = shape(cPanel, 14, 1, cLine)
        lsv.setPadding(dp(6), dp(6), dp(6), dp(6))
        lyrList = LinearLayout(this)
        lyrList.orientation = LinearLayout.VERTICAL
        lsv.addView(lyrList, ViewGroup.LayoutParams(-1, -2))
        lyrBox.addView(lsv, LinearLayout.LayoutParams(-1, 0, 1f))
        val lbar = LinearLayout(this)
        lbar.orientation = LinearLayout.HORIZONTAL
        lbar.gravity = Gravity.CENTER_VERTICAL
        lyrCnt = TextView(this)
        lyrCnt.textSize = 12f
        lyrCnt.setTextColor(cMut)
        val clr = button("Clear", false, true)
        lbar.addView(lyrCnt, LinearLayout.LayoutParams(0, -2, 1f))
        lbar.addView(clr, LinearLayout.LayoutParams(-2, -2))
        lyrBox.addView(lbar, lp(-1, -2, 6))
        pageLyr.addView(lyrBox, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = dp(10) })

        // --- more page
        val mInner = LinearLayout(this)
        mInner.orientation = LinearLayout.VERTICAL
        mInner.setPadding(dp(4), dp(12), dp(4), dp(8))
        mInner.addView(h2("Record rotation"), lp(-1, -2).also { it.bottomMargin = dp(8) })
        val rr = LinearLayout(this)
        rr.orientation = LinearLayout.HORIZONTAL
        rr.gravity = Gravity.CENTER_VERTICAL
        rotSeek = SeekBar(this)
        rotSeek.max = 360
        rotSeek.progressTintList = ColorStateList.valueOf(cAcc)
        rotSeek.progressBackgroundTintList = ColorStateList.valueOf(cLine)
        rotSeek.thumbTintList = ColorStateList.valueOf(Color.WHITE)
        rotTv = TextView(this)
        rotTv.text = "0°"
        rotTv.textSize = 13f
        rotTv.setTextColor(cMut)
        rotTv.gravity = Gravity.END
        rr.addView(rotSeek, LinearLayout.LayoutParams(0, -2, 1f))
        rr.addView(rotTv, LinearLayout.LayoutParams(dp(44), -2))
        mInner.addView(rr, lp(-1, -2))
        val rb = LinearLayout(this)
        rb.orientation = LinearLayout.HORIZONTAL
        for ((i, d) in listOf(0, 90, 180, 270).withIndex()) {
            val b = button("$d°", false, true)
            b.setOnClickListener { rotSeek.progress = d }
            val blp = LinearLayout.LayoutParams(0, -2, 1f)
            if (i > 0) blp.leftMargin = dp(6)
            rb.addView(b, blp)
        }
        mInner.addView(rb, lp(-1, -2, 10))
        eqBtn = button("🎚 New equalizer")
        mInner.addView(eqBtn, lp(-1, -2, 16))
        wmSw = android.widget.Switch(this)
        wmSw.text = "Vynl watermark (card and stories, top right)"
        wmSw.setTextColor(cMut)
        wmSw.textSize = 14f
        wmSw.isChecked = true
        wmSw.setOnCheckedChangeListener { _, _ -> redraw() }
        mInner.addView(wmSw, lp(-1, -2, 14))
        coverBtn = button("Download cover")
        mInner.addView(coverBtn, lp(-1, -2, 10))
        pageMore.addView(mInner, ViewGroup.LayoutParams(-1, -2))

        val tabWrap = FrameLayout(this)
        tabWrap.addView(tabFrame, FrameLayout.LayoutParams(-1, -1))
        blocker = View(this)
        blocker.isClickable = true
        tabWrap.addView(blocker, FrameLayout.LayoutParams(-1, -1))
        tabFrame.alpha = 0.5f
        sideAlphaTarget = tabFrame
        root.addView(tabWrap, lp(-1, 0, 0, 1f))

        // bottom bar
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        pngBtn = button("Download PNG", true)
        shareBtn = button("⇪  Share")
        pngBtn.isEnabled = false; shareBtn.isEnabled = false
        pngBtn.alpha = 0.5f; shareBtn.alpha = 0.5f
        bottom.addView(pngBtn, LinearLayout.LayoutParams(0, -2, 1f))
        val sblp = LinearLayout.LayoutParams(dp(124), -2)
        sblp.leftMargin = dp(8)
        bottom.addView(shareBtn, sblp)
        root.addView(bottom, lp(-1, -2, 8))

        setContentView(root)
        wire(prefs, clr)
        selectTab(0)
        setMode(mode)
        updateSwatches()
        updateLyrUi()
        lyrSet("idle", "")
    }

    private fun showFull() {
        val bm = lastBm ?: return
        val dlg = android.app.Dialog(this)
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val outer = FrameLayout(this)
        outer.fitsSystemWindows = true
        outer.setPadding(dp(10), dp(10), dp(10), dp(10))
        val box = FrameLayout(this)
        box.background = shape(cPanel, 28, 1, cLine)
        val iv = ImageView(this)
        iv.setImageBitmap(bm)
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.setPadding(dp(14), dp(14), dp(14), dp(14))
        box.addView(iv, FrameLayout.LayoutParams(-1, -1))
        val x = TextView(this)
        x.text = "✕"
        x.textSize = 16f
        x.setTextColor(cTxt)
        x.gravity = Gravity.CENTER
        x.background = shape(Color.parseColor("#99000000"), 99)
        val xl = FrameLayout.LayoutParams(dp(38), dp(38), Gravity.END or Gravity.TOP)
        xl.setMargins(0, dp(12), dp(12), 0)
        box.addView(x, xl)
        box.setOnClickListener { dlg.dismiss() }
        iv.setOnClickListener { dlg.dismiss() }
        outer.addView(box, FrameLayout.LayoutParams(-1, -1))
        outer.setOnClickListener { dlg.dismiss() }
        dlg.setContentView(outer)
        dlg.window?.let { w ->
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(0.85f)
        }
        dlg.show()
    }

    private fun selectTab(i: Int) {
        pages.forEachIndexed { k, p -> p.visibility = if (k == i) View.VISIBLE else View.GONE }
        tabTv.forEachIndexed { k, t ->
            t.background = if (k == i) shape(cPanel2, 10) else null
            t.setTextColor(if (k == i) cTxt else cMut)
        }
        if (i != 1) hideKeyboard()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !::urlEt.isInitialized) return
        val t = clipText()
        val m = linkRe.find(t)?.value ?: return
        if (m == lastClip) return
        lastClip = m
        if (m != loadedUrl) urlEt.setText(m)
    }

    private fun clipText(): String = try {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""
    } catch (e: Throwable) { "" }

    private var sideAlphaTarget: View? = null

    private fun rowOf(e: EditText, s: Switch): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.addView(e, LinearLayout.LayoutParams(0, -2, 1f))
        val slp = LinearLayout.LayoutParams(-2, -2)
        slp.leftMargin = dp(10)
        r.addView(s, slp)
        return r
    }

    private fun wire(prefs: android.content.SharedPreferences, clr: Button) {
        pasteBtn.setOnClickListener {
            val t = clipText()
            val m = linkRe.find(t)?.value
            if (m == null) { status("No Spotify link in the clipboard.", true); return@setOnClickListener }
            lastClip = m
            if (m != loadedUrl) urlEt.setText(m) else status("Already loaded.")
        }
        urlEt.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO) {
                val u = urlEt.text.toString().trim()
                hideKeyboard()
                if (!Regex("spotify\\.com|spotify\\.link").containsMatchIn(u)) status("Paste a valid Spotify link.", true) else load(u)
                true
            } else false
        }
        urlEt.onChange {
            val u = urlEt.text.toString().trim()
            if (linkRe.containsMatchIn(u) && u != loadedUrl) { hideKeyboard(); load(u) }
        }
        tTitle.onChange { if (!settingText) redraw() }
        tArtist.onChange {
            if (settingText) return@onChange
            artistTouched = true
            artistHint.visibility = View.GONE
            ui.removeCallbacks(lyrRetryRun)
            if (lyrNeedArtist || lyrMsg.text.startsWith("Lyrics not")) ui.postDelayed(lyrRetryRun, 1200)
            redraw()
        }
        cTitle.setOnCheckedChangeListener { _, _ -> redraw() }
        cArtist.setOnCheckedChangeListener { _, _ -> redraw() }
        cLyr.setOnCheckedChangeListener { _, _ -> updateLyrUi(); redraw() }
        clr.setOnClickListener { sel.clear(); refreshLyrRows(); updateLyrUi(); redraw() }
        lyrRetry.setOnClickListener { fetchLyrics(token) }
        rotSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                rot = p.toFloat(); rotTv.text = "$p°"; redraw()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        eqBtn.setOnClickListener { eq = Render.randomEq(); redraw() }
        pngBtn.setOnClickListener { exportPng() }
        coverBtn.setOnClickListener { exportCover() }
        shareBtn.setOnClickListener { sharePng() }
    }

    private val lyrRetryRun = Runnable { fetchLyrics(token) }

    private fun hideKeyboard() {
        val m = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        m.hideSoftInputFromWindow(urlEt.windowToken, 0)
    }

    /* ---------- UI state ---------- */
    private fun status(msg: String, err: Boolean = false) {
        statusTv.text = msg
        statusTv.setTextColor(if (err) cErr else cMut)
    }

    private fun note(msg: String, err: Boolean = false) {
        status(msg, err)
        Toast.makeText(this, msg, if (err) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    private fun isDesigned(m: String) = m == "card" || m == "story" || m == "storydisc" || m == "storycover"

    private fun setMode(m: String) {
        mode = m
        getSharedPreferences("vynl", Context.MODE_PRIVATE).edit().putString("mode", m).apply()
        for ((k, ic) in tiles) {
            val on = k == m
            ic.on = on
            tileLbl[k]?.setTextColor(if (on) cTxt else cMut)
        }
        val designed = isDesigned(m)
        eqBtn.visibility = if (designed && m != "storycover") View.VISIBLE else View.GONE
        bgRow.visibility = if (designed) View.VISIBLE else View.GONE
        updateLyrUi()
        redraw()
    }

    private fun setText(e: EditText, s: String) {
        settingText = true
        e.setText(s)
        settingText = false
    }

    private fun updateSwatches() {
        val p = prev
        val pair = if (p != null) Render.coverColors(p) else Pair(intArrayOf(120, 120, 130), intArrayOf(70, 70, 80))
        val c1 = Color.rgb(pair.first[0], pair.first[1], pair.first[2])
        val c2 = Color.rgb(pair.second[0], pair.second[1], pair.second[2])
        val cols = mapOf(
            "duo" to intArrayOf(c1, c2), "solid" to intArrayOf(c1, c1),
            "white" to intArrayOf(c1, Color.WHITE), "black" to intArrayOf(c1, Color.BLACK)
        )
        for ((k, v) in swatches) {
            val g = GradientDrawable(GradientDrawable.Orientation.TL_BR, cols[k])
            g.shape = GradientDrawable.OVAL
            g.setStroke(dp(2), if (k == bgKind) cAcc else cLine)
            v.background = g
            v.contentDescription = k
        }
    }

    /* ---------- rendering ---------- */
    private fun snapshot(): Opts {
        val t = if (cTitle.isChecked) tTitle.text.toString().trim() else ""
        val a = if (cArtist.isChecked) tArtist.text.toString().trim() else ""
        val ly = if (cLyr.isChecked) lyr.filterIndexed { i, _ -> sel.contains(i) } else emptyList()
        return Opts(mode, bgKind, rot, eq, Txt(t, a, ly), wmSw.isChecked)
    }

    private fun redraw() {
        val pv = prev ?: return
        if (rdPending) { rdDirty = true; return }
        rdPending = true
        val o = snapshot()
        renderEx.execute {
            val bm = try { Render.render(pv, o) } catch (e: Throwable) { null }
            ui.post {
                if (bm != null) { preview.setImageBitmap(bm); lastBm = bm }
                val f = full
                if (f != null) {
                    val (w, h) = Render.sizeFor(mode, f.width)
                    chip.text = "Export $w × $h px"
                }
                rdPending = false
                if (rdDirty) { rdDirty = false; redraw() }
            }
        }
    }

    /* ---------- loading ---------- */
    private fun load(url: String) {
        val my = ++token
        loadedUrl = url
        status("Fetching info …")
        artistHint.visibility = View.GONE
        lyr = emptyList(); sel.clear(); lyrList.removeAllViews()
        lyrSet("load", "Looking for lyrics …")
        io.execute {
            try {
                val info = Net.oembed(url)
                if (my != token) return@execute
                val noAuthor = info.author.isEmpty()
                ui.post {
                    if (my != token) return@post
                    title = info.title
                    setText(tTitle, info.title)
                    setText(tArtist, info.author)
                    artistTouched = false
                    if (noAuthor) tArtist.hint = "Looking up artist …"
                    status("Loading image …")
                }
                artistFuture = if (noAuthor) io.submit(Runnable { findArtist(url, my) }) else null
                val bytes = Net.cover(info.thumb)
                if (my != token) return@execute
                val bm = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw Exception("Could not decode the image.")
                val pv = if (bm.width > 1000) Bitmap.createScaledBitmap(bm, 1000, (1000f * bm.height / bm.width).roundToInt(), true) else bm
                ui.post {
                    if (my != token) return@post
                    full = bm; prev = pv; coverBytes = bytes
                    ready = true
                    blocker.visibility = View.GONE
                    sideAlphaTarget?.alpha = 1f
                    emptyTv.visibility = View.GONE
                    previewBox.visibility = View.VISIBLE
                    status("Ready · ${bm.width} × ${bm.height} px")
                    pngBtn.isEnabled = true; shareBtn.isEnabled = true
                    pngBtn.alpha = 1f; shareBtn.alpha = 1f
                    updateSwatches()
                    redraw()
                    startLyrics(my)
                }
            } catch (e: Throwable) {
                ui.post {
                    if (my == token) {
                        status(e.message ?: "Loading failed.", true)
                        lyrSet("idle", "")
                    }
                }
            }
        }
    }

    private fun findArtist(url: String, my: Int) {
        val diag = ArrayList<String>()
        val a = try { Net.artists(url, diag) } catch (e: Throwable) { diag.add(e.javaClass.simpleName); "" }
        ui.post {
            if (my != token) return@post
            tArtist.hint = "Artist"
            if (a.isNotEmpty()) {
                if (!artistTouched && tArtist.text.isNullOrEmpty()) { setText(tArtist, a); redraw() }
            } else if (tArtist.text.isNullOrEmpty()) {
                artistHint.text = "Couldn't read the artist automatically, type it in." +
                    (if (diag.isEmpty()) "" else " (" + diag.take(3).joinToString("; ") + ")")
                artistHint.visibility = View.VISIBLE
            }
        }
    }

    /* ---------- lyrics ---------- */
    private fun lyrSet(kind: String, msg: String) {   // idle | load | none | ok
        val ok = kind == "ok"
        lyrHead.alpha = if (ok) 1f else 0.4f
        cLyr.isEnabled = ok
        if (!ok) { cLyr.isChecked = false; lyrBox.visibility = View.GONE }
        lyrMsg.text = msg
        lyrMsg.visibility = if (msg.isEmpty()) View.GONE else View.VISIBLE
        lyrRetry.visibility = if (kind == "none") View.VISIBLE else View.GONE
        if (kind == "idle" && ready.not()) lyrHead.alpha = 0.4f
    }

    private fun startLyrics(my: Int) {
        lyrSet("load", "Looking for lyrics …")
        io.execute {
            try { artistFuture?.get(12, TimeUnit.SECONDS) } catch (e: Exception) { }
            ui.post { if (my == token) fetchLyrics(my) }
        }
    }

    private fun fetchLyrics(my: Int) {
        val artist = tArtist.text.toString().trim()
        val t = tTitle.text.toString().trim()
        lyr = emptyList(); sel.clear(); lyrList.removeAllViews()
        if (artist.isEmpty()) {
            lyrNeedArtist = true
            lyrSet("none", "Type the artist, then lyrics are searched again.")
            redraw()
            return
        }
        lyrNeedArtist = false
        lyrSet("load", "Looking for lyrics …")
        redraw()
        io.execute {
            val text = try { Net.lyrics(t, artist) } catch (e: Throwable) { "" }
            ui.post {
                if (my != token) return@post
                val lines = text.split(Regex("\r?\n")).map { it.trim() }.filter { it.isNotEmpty() }
                if (lines.isEmpty()) {
                    lyrSet("none", "Lyrics not found")
                } else {
                    lyr = lines
                    buildLyrRows()
                    lyrSet("ok", "")
                    updateLyrUi()
                }
            }
        }
    }

    private fun buildLyrRows() {
        lyrList.removeAllViews()
        lyr.forEachIndexed { i, line ->
            val tv = TextView(this)
            tv.text = line
            tv.textSize = 14f
            tv.setLineSpacing(0f, 1.1f)
            tv.setPadding(dp(10), dp(8), dp(10), dp(8))
            tv.setOnClickListener {
                if (sel.contains(i)) sel.remove(i)
                else if (sel.size >= 10) { Toast.makeText(this, "Up to 10 lines", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                else sel.add(i)
                refreshLyrRows(); updateLyrUi(); redraw()
            }
            lyrList.addView(tv, lp(-1, -2))
        }
        refreshLyrRows()
    }

    private fun refreshLyrRows() {
        for (i in 0 until lyrList.childCount) {
            val tv = lyrList.getChildAt(i) as TextView
            val on = sel.contains(i)
            tv.background = if (on) shape(cAcc, 8) else null
            tv.setTextColor(if (on) Color.WHITE else cMut)
            tv.typeface = weight(if (on) 600 else 400)
        }
    }

    private fun updateLyrUi() {
        val on = cLyr.isChecked
        lyrBox.visibility = if (on && lyr.isNotEmpty()) View.VISIBLE else View.GONE
        val designed = isDesigned(mode)
        lyrCnt.text = if (sel.isEmpty()) "Tap lines to add them to the picture"
        else "${sel.size} selected" + (if (designed) "" else " · shown on Card and Story styles")
    }

    /* ---------- export ---------- */
    private fun safe(s: String): String = s.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().ifEmpty { "cover" }

    private fun pngName(): String {
        val slug = when (mode) {
            "sleeve" -> "vinyl-sleeve"; "disc" -> "vinyl"; "card" -> "card"
            "story" -> "full-story"; "storycover" -> "story-cover"; else -> "story-vinyl"
        }
        return safe(title) + "-" + slug + ".png"
    }

    private fun busy(b: Button, on: Boolean, old: String) {
        b.isEnabled = !on
        b.alpha = if (on) 0.5f else 1f
        b.text = if (on) "Preparing …" else old
    }

    private fun exportPng() {
        val f = full ?: return
        val old = "Download PNG"
        busy(pngBtn, true, old)
        val name = pngName()
        io.execute {
            try {
                try { artistFuture?.get(12, TimeUnit.SECONDS) } catch (e: Exception) { }
                val latch = CountDownLatch(1)
                var o: Opts? = null
                ui.post { o = snapshot(); latch.countDown() }
                latch.await()
                val bm = Render.render(f, o!!)
                val bos = ByteArrayOutputStream()
                bm.compress(Bitmap.CompressFormat.PNG, 100, bos)
                bm.recycle()
                val msg = Store.saveToGallery(this, bos.toByteArray(), name, "image/png")
                ui.post { note(msg); busy(pngBtn, false, old) }
            } catch (e: Throwable) {
                ui.post { note("Save failed: " + e.javaClass.simpleName + ": " + e.message, true); busy(pngBtn, false, old) }
            }
        }
    }

    private fun exportCover() {
        val b = coverBytes ?: return
        val name = safe(title) + ".jpg"
        io.execute {
            try {
                val msg = Store.saveToGallery(this, b, name, "image/jpeg")
                ui.post { note(msg) }
            } catch (e: Throwable) {
                ui.post { note("Save failed: " + e.javaClass.simpleName + ": " + e.message, true) }
            }
        }
    }

    private fun sharePng() {
        val f = full ?: return
        val old = "Share"
        busy(shareBtn, true, old)
        val name = pngName()
        io.execute {
            try {
                try { artistFuture?.get(12, TimeUnit.SECONDS) } catch (e: Exception) { }
                val latch = CountDownLatch(1)
                var o: Opts? = null
                ui.post { o = snapshot(); latch.countDown() }
                latch.await()
                val bm = Render.render(f, o!!)
                val bos = ByteArrayOutputStream()
                bm.compress(Bitmap.CompressFormat.PNG, 100, bos)
                bm.recycle()
                val bytes = bos.toByteArray()
                ui.post {
                    busy(shareBtn, false, old)
                    try { Store.share(this, bytes, name, "image/png") }
                    catch (e: Throwable) { note("Share failed: " + e.javaClass.simpleName + ": " + e.message, true) }
                }
            } catch (e: Throwable) {
                ui.post { note("Share failed: " + e.javaClass.simpleName + ": " + e.message, true); busy(shareBtn, false, old) }
            }
        }
    }
}


class StyleIcon(ctx: Context, private val kind: String) : View(ctx) {
    var on = false
        set(v) { field = v; invalidate() }
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val st = Paint(Paint.ANTI_ALIAS_FLAG).also { it.style = Paint.Style.STROKE }
    private val fl = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
        val r = 16 * d
        bg.color = 0xFF1B1B1E.toInt()
        c.drawRoundRect(RectF(0f, 0f, w, h), r, r, bg)
        st.strokeWidth = 2 * d
        st.color = if (on) 0xFF8B5CF6.toInt() else 0xFF27272B.toInt()
        c.drawRoundRect(RectF(d, d, w - d, h - d), r, r, st)

        val f = 0xFFCFCFD8.toInt(); val g = 0xFF6B6B78.toInt(); val dk = 0xFF111111.toInt(); val cd = 0xFF2A2A33.toInt()
        // real export proportions (width x height in "cover widths")
        val aw: Float; val ah: Float
        when (kind) {
            "sleeve" -> { aw = 1.48f; ah = 1f }
            "disc" -> { aw = 1f; ah = 1f }
            "card" -> { aw = 2.1f; ah = 1f }
            else -> { aw = 1f; ah = 1.778f }
        }
        val k = minOf(w * 0.72f / aw, h * 0.76f / ah)
        c.save()
        c.translate((w - aw * k) / 2f, (h - ah * k) / 2f)
        c.scale(k, k)
        st.strokeWidth = 1.6f * d / k
        fun circ(x: Float, y: Float, rad: Float, fill: Int) {
            fl.color = fill; c.drawCircle(x, y, rad, fl); st.color = f; c.drawCircle(x, y, rad, st)
        }
        fun ring(x: Float, y: Float, rad: Float) { st.color = g; c.drawCircle(x, y, rad, st) }
        fun hole(x: Float, y: Float, rad: Float) { fl.color = f; c.drawCircle(x, y, rad, fl) }
        fun box(l: Float, t: Float, rt: Float, b: Float, fill: Int, rad: Float) {
            fl.color = fill; c.drawRoundRect(RectF(l, t, rt, b), rad, rad, fl)
            st.color = f; c.drawRoundRect(RectF(l, t, rt, b), rad, rad, st)
        }
        fun bar(l: Float, t: Float, rt: Float, b: Float, fill: Int) {
            fl.color = fill; c.drawRoundRect(RectF(l, t, rt, b), 0.01f, 0.01f, fl)
        }
        fun eq(cx: Float, y: Float, wTot: Float) {
            val n = 9; val step = wTot / n
            for (i in 0 until n) {
                val hh = 0.02f + 0.045f * (((i * 5) % 7) / 6f)
                bar(cx - wTot / 2 + i * step, y - hh, cx - wTot / 2 + i * step + step * 0.6f, y, g)
            }
        }
        fun texts(bottom: Float) {
            bar(0.3f, bottom + 0.06f, 0.7f, bottom + 0.11f, f)
            bar(0.38f, bottom + 0.14f, 0.62f, bottom + 0.175f, g)
            eq(0.5f, 1.70f, 0.3f)
        }
        when (kind) {
            "sleeve" -> {
                circ(0.48f, 0.5f, 0.48f, dk); ring(0.48f, 0.5f, 0.2f * 0.48f); hole(0.48f, 0.5f, 0.035f * 0.48f)
                box(0.48f, 0f, 1.48f, 1f, g, 0.01f)
            }
            "disc" -> {
                circ(0.5f, 0.5f, 0.5f, dk); ring(0.5f, 0.5f, 0.2f * 0.5f + 0.0f); ring(0.5f, 0.5f, 0.32f)
                hole(0.5f, 0.5f, 0.035f * 0.5f + 0.01f)
            }
            "card" -> {
                box(0f, 0f, 2.1f, 1f, cd, 0.06f)
                bar(0.065f, 0.13f, 0.5f, 0.22f, f)
                bar(0.065f, 0.46f, 0.3f, 0.52f, g)
                for (i in 0 until 9) {
                    val hh = 0.02f + 0.06f * (((i * 5) % 7) / 6f)
                    bar(0.065f + i * 0.047f, 0.93f - hh, 0.065f + i * 0.047f + 0.03f, 0.93f, g)
                }
                circ(1.195f, 0.5f, 0.485f, dk); hole(1.195f, 0.5f, 0.02f)
                box(1.1f, 0f, 2.1f, 1f, g, 0.02f)
            }
            "storycover" -> {
                box(0f, 0f, 1f, 1.778f, cd, 0.06f)
                box(0.04f, 0.215f, 0.96f, 1.135f, g, 0.01f)
                texts(1.135f)
            }
            "story" -> {
                box(0f, 0f, 1f, 1.778f, cd, 0.06f)
                circ(0.5f, 0.922f, 0.446f, dk); hole(0.5f, 0.922f, 0.02f)
                box(0.04f, 0.089f, 0.96f, 1.009f, g, 0.01f)
                texts(1.368f)
            }
            else -> {
                box(0f, 0f, 1f, 1.778f, cd, 0.06f)
                circ(0.5f, 0.678f, 0.47f, dk); ring(0.5f, 0.678f, 0.094f); hole(0.5f, 0.678f, 0.02f)
                texts(1.148f)
            }
        }
        c.restore()
    }
}
