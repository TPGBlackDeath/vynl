package com.jakob.cover

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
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
    private lateinit var goBtn: Button
    private lateinit var statusTv: TextView
    private lateinit var emptyTv: TextView
    private lateinit var previewBox: FrameLayout
    private lateinit var preview: ImageView
    private lateinit var chip: TextView
    private lateinit var blocker: View
    private lateinit var thumb: ImageView
    private lateinit var tname: TextView
    private lateinit var meta: TextView
    private val modeBtns = LinkedHashMap<String, Button>()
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
    private lateinit var result: TextView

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
        val prefs = getSharedPreferences("vynl", Context.MODE_PRIVATE)
        mode = prefs.getString("mode", "sleeve") ?: "sleeve"
        bgKind = prefs.getString("bg", "duo") ?: "duo"

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(cBg)
        scroll.isFillViewport = true
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(20), dp(28), dp(20), dp(48))
        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // header
        val h1 = TextView(this)
        h1.text = "Vynl"
        h1.textSize = 30f
        h1.typeface = weight(800)
        h1.letterSpacing = 0.02f
        h1.gravity = Gravity.CENTER
        h1.setTextColor(cTxt)
        root.addView(h1, lp(-1, -2))

        // url bar
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = shape(cPanel, 16, 1, cLine)
        bar.setPadding(dp(8), dp(8), dp(8), dp(8))
        urlEt = EditText(this)
        urlEt.hint = "Paste a Spotify track or album link …"
        urlEt.setHintTextColor(cMut)
        urlEt.setTextColor(cTxt)
        urlEt.textSize = 16f
        urlEt.isSingleLine = true
        urlEt.background = null
        urlEt.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        urlEt.imeOptions = EditorInfo.IME_ACTION_GO
        urlEt.setPadding(dp(12), dp(10), dp(12), dp(10))
        goBtn = button("Get cover", true)
        bar.addView(urlEt, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(goBtn, LinearLayout.LayoutParams(-2, -2))
        root.addView(bar, lp(-1, -2, 22))

        statusTv = TextView(this)
        statusTv.textSize = 13f
        statusTv.setTextColor(cMut)
        statusTv.minHeight = dp(22)
        statusTv.setPadding(dp(4), 0, dp(4), 0)
        root.addView(statusTv, lp(-1, -2, 10))

        // stage
        val stage = panel()
        stage.minimumHeight = dp(380)
        stage.gravity = Gravity.CENTER
        emptyTv = TextView(this)
        emptyTv.text = "Paste a link\nFull-quality cover, vinyl or card\nis generated as soon as you paste."
        emptyTv.setTextColor(cMut)
        emptyTv.textSize = 15f
        emptyTv.gravity = Gravity.CENTER
        emptyTv.setLineSpacing(0f, 1.3f)
        stage.addView(emptyTv, lp(-2, -2))
        previewBox = FrameLayout(this)
        previewBox.background = shape(Color.parseColor("#151517"), 12)
        previewBox.setPadding(dp(14), dp(14), dp(14), dp(14))
        previewBox.visibility = View.GONE
        preview = ImageView(this)
        preview.adjustViewBounds = true
        preview.scaleType = ImageView.ScaleType.FIT_CENTER
        previewBox.addView(preview, FrameLayout.LayoutParams(-1, -2))
        chip = TextView(this)
        chip.textSize = 12f
        chip.setTextColor(cMut)
        chip.background = shape(Color.parseColor("#8C000000"), 99)
        chip.setPadding(dp(9), dp(4), dp(9), dp(4))
        val chipLp = FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM)
        chipLp.setMargins(0, 0, dp(2), dp(2))
        previewBox.addView(chip, chipLp)
        stage.addView(previewBox, lp(-1, -2))
        root.addView(stage, lp(-1, -2, 18))

        // side panel (blocked until a cover is loaded)
        val sideWrap = FrameLayout(this)
        val side = panel()
        side.alpha = 0.5f
        blocker = View(this)
        blocker.isClickable = true
        sideWrap.addView(side, FrameLayout.LayoutParams(-1, -2))
        sideWrap.addView(blocker, FrameLayout.LayoutParams(-1, -1))
        root.addView(sideWrap, lp(-1, -2, 18))
        sideAlphaTarget = side

        // thumb row
        val tr = LinearLayout(this)
        tr.orientation = LinearLayout.HORIZONTAL
        tr.gravity = Gravity.CENTER_VERTICAL
        thumb = ImageView(this)
        thumb.scaleType = ImageView.ScaleType.CENTER_CROP
        thumb.setBackgroundColor(cBg)
        thumb.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(8).toFloat()) }
        }
        thumb.clipToOutline = true
        tr.addView(thumb, LinearLayout.LayoutParams(dp(56), dp(56)))
        val tcol = LinearLayout(this)
        tcol.orientation = LinearLayout.VERTICAL
        tname = TextView(this)
        tname.text = "–"
        tname.textSize = 14f
        tname.typeface = weight(700)
        tname.setTextColor(cTxt)
        tname.isSingleLine = true
        tname.ellipsize = TextUtils.TruncateAt.END
        meta = TextView(this)
        meta.textSize = 13f
        meta.setTextColor(cMut)
        tcol.addView(tname, lp(-1, -2))
        tcol.addView(meta, lp(-1, -2))
        val tcolLp = LinearLayout.LayoutParams(0, -2, 1f)
        tcolLp.leftMargin = dp(12)
        tr.addView(tcol, tcolLp)
        side.addView(tr, lp(-1, -2))

        // style
        side.addView(h2("Style"), lp(-1, -2, 16).also { it.bottomMargin = dp(10) })
        val seg = LinearLayout(this)
        seg.orientation = LinearLayout.VERTICAL
        seg.background = shape(cBg, 14, 1, cLine)
        seg.setPadding(dp(4), dp(4), dp(4), dp(4))
        val modes = listOf(
            "sleeve" to "Vinyl +\nsleeve", "disc" to "Vinyl\nonly", "card" to "Card",
            "story" to "Story 9:16\n+ cover", "storydisc" to "Story 9:16\nvinyl only"
        )
        var row: LinearLayout? = null
        modes.forEachIndexed { i, (key, label) ->
            if (i == 0 || i == 3) {
                row = LinearLayout(this)
                row!!.orientation = LinearLayout.HORIZONTAL
                seg.addView(row, lp(-1, -2, if (i == 0) 0 else 4))
            }
            val b = Button(this)
            b.text = label
            b.isAllCaps = false
            b.stateListAnimator = null
            b.textSize = 12f
            b.typeface = weight(600)
            b.minHeight = dp(56)
            b.minimumHeight = dp(56)
            b.minWidth = 0
            b.minimumWidth = 0
            b.setPadding(dp(4), dp(10), dp(4), dp(10))
            b.setOnClickListener { setMode(key) }
            modeBtns[key] = b
            val blp = LinearLayout.LayoutParams(0, -2, 1f)
            if (i != 0 && i != 3) blp.leftMargin = dp(4)
            row!!.addView(b, blp)
        }
        side.addView(seg, lp(-1, -2))

        // background swatches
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
            val slp = LinearLayout.LayoutParams(dp(36), dp(36))
            slp.leftMargin = dp(10)
            bgRow.addView(v, slp)
        }
        side.addView(bgRow, lp(-1, -2, 12))

        // text
        side.addView(h2("Text"), lp(-1, -2, 16).also { it.bottomMargin = dp(10) })
        tTitle = field("Song title")
        cTitle = sw()
        side.addView(rowOf(tTitle, cTitle), lp(-1, -2))
        tArtist = field("Artist")
        cArtist = sw()
        side.addView(rowOf(tArtist, cArtist), lp(-1, -2, 8))
        artistHint = TextView(this)
        artistHint.textSize = 12f
        artistHint.setTextColor(cErr)
        artistHint.visibility = View.GONE
        side.addView(artistHint, lp(-1, -2, 6))

        // lyrics
        lyrHead = LinearLayout(this)
        lyrHead.orientation = LinearLayout.HORIZONTAL
        lyrHead.gravity = Gravity.CENTER_VERTICAL
        val lh = h2("Lyrics")
        cLyr = sw()
        cLyr.isChecked = false
        lyrHead.addView(lh, LinearLayout.LayoutParams(0, -2, 1f))
        lyrHead.addView(cLyr, LinearLayout.LayoutParams(-2, -2))
        side.addView(lyrHead, lp(-1, -2, 16))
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
        side.addView(msgRow, lp(-1, -2, 8))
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
        lsv.background = shape(cBg, 12, 1, cLine)
        lsv.setPadding(dp(6), dp(6), dp(6), dp(6))
        lyrList = LinearLayout(this)
        lyrList.orientation = LinearLayout.VERTICAL
        lsv.addView(lyrList, ViewGroup.LayoutParams(-1, -2))
        lyrBox.addView(lsv, lp(-1, dp(230)))
        val lbar = LinearLayout(this)
        lbar.orientation = LinearLayout.HORIZONTAL
        lbar.gravity = Gravity.CENTER_VERTICAL
        lyrCnt = TextView(this)
        lyrCnt.textSize = 12f
        lyrCnt.setTextColor(cMut)
        val clr = button("Clear", false, true)
        lbar.addView(lyrCnt, LinearLayout.LayoutParams(0, -2, 1f))
        lbar.addView(clr, LinearLayout.LayoutParams(-2, -2))
        lyrBox.addView(lbar, lp(-1, -2, 8))
        side.addView(lyrBox, lp(-1, -2, 10))

        // rotation
        side.addView(h2("Record rotation"), lp(-1, -2, 16).also { it.bottomMargin = dp(10) })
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
        side.addView(rr, lp(-1, -2))
        val rb = LinearLayout(this)
        rb.orientation = LinearLayout.HORIZONTAL
        for ((i, d) in listOf(0, 90, 180, 270).withIndex()) {
            val b = button("$d°", false, true)
            b.setOnClickListener { rotSeek.progress = d }
            val blp = LinearLayout.LayoutParams(0, -2, 1f)
            if (i > 0) blp.leftMargin = dp(6)
            rb.addView(b, blp)
        }
        side.addView(rb, lp(-1, -2, 10))

        // actions
        eqBtn = button("🎚 New equalizer")
        side.addView(eqBtn, lp(-1, -2, 16))
        pngBtn = button("Download PNG", true)
        side.addView(pngBtn, lp(-1, -2, 8))
        val two = LinearLayout(this)
        two.orientation = LinearLayout.HORIZONTAL
        coverBtn = button("Download cover")
        shareBtn = button("Share")
        two.addView(coverBtn, LinearLayout.LayoutParams(0, -2, 1f))
        val shLp = LinearLayout.LayoutParams(0, -2, 1f)
        shLp.leftMargin = dp(8)
        two.addView(shareBtn, shLp)
        side.addView(two, lp(-1, -2, 8))
        result = TextView(this)
        result.textSize = 12f
        result.setTextColor(cMut)
        result.setTextIsSelectable(true)
        result.visibility = View.GONE
        side.addView(result, lp(-1, -2, 8))

        setContentView(scroll)
        wire(prefs, clr)
        setMode(mode)
        updateSwatches()
        updateLyrUi()
        lyrSet("idle", "")
    }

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
        val linkRe = Regex("https?://open\\.spotify\\.com/(intl-[a-z-]+/)?(track|album)/[A-Za-z0-9]{22}")
        goBtn.setOnClickListener {
            val u = urlEt.text.toString().trim()
            hideKeyboard()
            if (!Regex("spotify\\.com|spotify\\.link").containsMatchIn(u)) { status("Paste a valid Spotify link.", true); return@setOnClickListener }
            load(u)
        }
        urlEt.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO) { goBtn.performClick(); true } else false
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
        val t = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        result.text = "$t · $msg"
        result.setTextColor(if (err) Color.parseColor("#FFB4B6") else cMut)
        result.visibility = View.VISIBLE
        Toast.makeText(this, msg, if (err) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    private fun setMode(m: String) {
        mode = m
        getSharedPreferences("vynl", Context.MODE_PRIVATE).edit().putString("mode", m).apply()
        for ((k, b) in modeBtns) {
            val on = k == m
            b.background = if (on) pressable(cPanel2, 10, 1, cLine) else pressable(Color.TRANSPARENT, 10)
            b.setTextColor(if (on) cTxt else cMut)
        }
        val designed = m == "card" || m == "story" || m == "storydisc"
        eqBtn.visibility = if (designed) View.VISIBLE else View.GONE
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
        return Opts(mode, bgKind, rot, eq, Txt(t, a, ly))
    }

    private fun redraw() {
        val pv = prev ?: return
        if (rdPending) { rdDirty = true; return }
        rdPending = true
        val o = snapshot()
        renderEx.execute {
            val bm = try { Render.render(pv, o) } catch (e: Throwable) { null }
            ui.post {
                if (bm != null) preview.setImageBitmap(bm)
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
        goBtn.isEnabled = false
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
                    thumb.setImageBitmap(pv)
                    tname.text = info.title
                    meta.text = "${bm.width} × ${bm.height} px"
                    ready = true
                    blocker.visibility = View.GONE
                    sideAlphaTarget?.alpha = 1f
                    emptyTv.visibility = View.GONE
                    previewBox.visibility = View.VISIBLE
                    status("Ready · ${bm.width} × ${bm.height} px")
                    goBtn.isEnabled = true
                    updateSwatches()
                    redraw()
                    startLyrics(my)
                }
            } catch (e: Throwable) {
                ui.post {
                    if (my == token) {
                        status(e.message ?: "Loading failed.", true)
                        goBtn.isEnabled = true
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
                    lyrSet("none", "Lyrics not available for this song.")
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
        val designed = mode == "card" || mode == "story" || mode == "storydisc"
        lyrCnt.text = if (sel.isEmpty()) "Tap lines to add them to the picture"
        else "${sel.size} selected" + (if (designed) "" else " · shown on Card and Story styles")
    }

    /* ---------- export ---------- */
    private fun safe(s: String): String = s.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().ifEmpty { "cover" }

    private fun pngName(): String {
        val slug = when (mode) {
            "sleeve" -> "vinyl-sleeve"; "disc" -> "vinyl"; "card" -> "card"
            "story" -> "story"; else -> "story-vinyl"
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
