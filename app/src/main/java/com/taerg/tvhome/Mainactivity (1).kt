package com.taerg.tvhome

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.tv.TvContract
import android.media.tv.TvInputManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private data class TvApp(val name: String, val pkg: String)
    private data class SaudiScene(val title: String, val region: String, val url: String)
    private data class PrayerSlot(val key: String, val label: String, val hour: Int, val minute: Int)

    private val prefs by lazy { getSharedPreferences("taerg_tv_hub_native", Context.MODE_PRIVATE) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private lateinit var rootFrame: FrameLayout
    private lateinit var backdropImage: ImageView
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var nextPrayerPill: TextView
    private lateinit var matchCountdownText: TextView
    private lateinit var prayerRow: LinearLayout
    private lateinit var appsDock: LinearLayout
    private lateinit var sceneCaption: TextView

    // Screensaver views
    private lateinit var screensaverOverlay: FrameLayout
    private lateinit var ssImage: ImageView
    private lateinit var ssClock: TextView
    private lateinit var ssTitle: TextView
    private lateinit var ssRegion: TextView
    private lateinit var ssPrayer: TextView

    private var installedApps: List<TvApp> = emptyList()
    private var sceneIndex = 0
    private var ssActive = false
    private var lastLoadedBitmapUrl = ""
    private var lastInteractionMs = System.currentTimeMillis()

    // Fallback Taif prayer timings (Umm Al-Qura, Dec 2026)
    private var prayerTimings: List<PrayerSlot> = listOf(
        PrayerSlot("Fajr", "الفجر", 5, 30),
        PrayerSlot("Dhuhr", "الظهر", 12, 16),
        PrayerSlot("Asr", "العصر", 15, 21),
        PrayerSlot("Maghrib", "المغرب", 17, 42),
        PrayerSlot("Isha", "العشاء", 19, 12)
    )

    private val saudiScenes: List<SaudiScene> = listOf(
        SaudiScene("المسجد الحرام — مكة المكرمة", "أطهر بقاع الأرض", "https://commons.wikimedia.org/wiki/Special:FilePath/Kaaba_Masjid_Haraam_Makkah.jpg?width=1920"),
        SaudiScene("المسجد النبوي — المدينة المنورة", "رحاب الحرم النبوي الشريف", "https://commons.wikimedia.org/wiki/Special:FilePath/Al_Masjid_An_Nabawi.jpg?width=1920"),
        SaudiScene("غروب الشفا — الطائف", "قمم الشفا وقت الغروب", "https://commons.wikimedia.org/wiki/Special:FilePath/Sunset_in_taif_saudi_arabia_taken_in_al_shafa.jpg?width=1920"),
        SaudiScene("جبال الهدا — الطائف", "مرتفعات الهدا البانورامية", "https://commons.wikimedia.org/wiki/Special:FilePath/Al-Hada,_near_al-Taif,_Saudi_Arabia_(1).jpg?width=1920"),
        SaudiScene("مغارة العلا وقت الغروب", "شمال غربي المملكة", "https://commons.wikimedia.org/wiki/Special:FilePath/A_Cave_in_AlUla,_Northwest_Saudi_Arabia,_at_Sunset_(2025).jpg?width=1920"),
        SaudiScene("جبل الفيل — العلا", "أشهر معالم العلا الطبيعية", "https://commons.wikimedia.org/wiki/Special:FilePath/Elephant_Rock_2020.jpg?width=1920"),
        SaudiScene("قصر الفريد — مدائن صالح", "الحِجر التاريخية", "https://commons.wikimedia.org/wiki/Special:FilePath/Qasr_al-Farid,_Hegra_(Madain_Salih),_1st_cent._CE,_Saudi_Arabia_(10).jpg?width=1920"),
        SaudiScene("البلدة القديمة — العلا", "بيوت الطين بين الجبال والواحات", "https://commons.wikimedia.org/wiki/Special:FilePath/Al_Ula_old_town,_Saudi_Arabia_2011.jpg?width=1920"),
        SaudiScene("صحراء العلا الذهبية", "وادي العلا الساحر", "https://commons.wikimedia.org/wiki/Special:FilePath/Landscape_at_al-Ula,_Saudi_Arabia_(6).jpg?width=1920"),
        SaudiScene("وديان وجبال العلا", "صخور حمراء وسماء صافية", "https://commons.wikimedia.org/wiki/Special:FilePath/Landscape_at_al-Ula,_Saudi_Arabia_(3).jpg?width=1920"),
        SaudiScene("برج المملكة — الرياض", "أفق العاصمة السعودية", "https://commons.wikimedia.org/wiki/Special:FilePath/Riyadh_Skyline_(Kingdom_Center).jpg?width=1920"),
        SaudiScene("الفيصلية والمملكة — الرياض", "أبرز معلمين في سماء الرياض", "https://commons.wikimedia.org/wiki/Special:FilePath/Al_Faysaliyah_%26_The_Kingdom_Tower,_Riyadh_(1392133420).jpg?width=1920"),
        SaudiScene("حي العليا — الرياض", "وسط العاصمة الحديثة", "https://commons.wikimedia.org/wiki/Special:FilePath/Riyadh_Skyline.jpg?width=1920"),
        SaudiScene("الدرعية التاريخية", "إرث الدولة السعودية الأصيل", "https://commons.wikimedia.org/wiki/Special:FilePath/Diriyah.jpg?width=1920"),
        SaudiScene("حافة العالم — نجد", "إطلالة شاهقة على الصحراء الكبرى", "https://commons.wikimedia.org/wiki/Special:FilePath/Edge_of_the_World.jpg?width=1920"),
        SaudiScene("قرية رجال ألمع — عسير", "قصور حجرية في جبال السروات", "https://commons.wikimedia.org/wiki/Special:FilePath/Rijal_Almaa_village_2021.jpg?width=1920"),
        SaudiScene("مرتفعات رجال ألمع — عسير", "إطلالة جنوب المملكة", "https://commons.wikimedia.org/wiki/Special:FilePath/Rijal_Almaa,_Aseer,_Saudi_Arabia_(2020).jpg?width=1920"),
        SaudiScene("وادي الديسة — تبوك", "أعمدة جبلية وواحات خضراء", "https://commons.wikimedia.org/wiki/Special:FilePath/Wadi_al-Disah1.jpg?width=1920"),
        SaudiScene("جزر فرسان — جازان", "مياه فيروزية نقية", "https://commons.wikimedia.org/wiki/Special:FilePath/Farasan_Island_3.jpg?width=1920"),
        SaudiScene("ساحل فرسان الهادئ", "شاطئ بكر على البحر الأحمر", "https://commons.wikimedia.org/wiki/Special:FilePath/Empty_Coast_in_Farasan_Island.jpg?width=1920"),
        SaudiScene("منطقة حمى الثقافية — نجران", "موقع تراث عالمي", "https://commons.wikimedia.org/wiki/Special:FilePath/Landscape_at_Hima_Cultural_Area,_near_Najran,_Saudi_Arabia_(1).jpg?width=1920")
    )

    private val preferredPackages = listOf(
        "com.google.android.youtube.tv",
        "com.teamsmart.videomanager.tv",
        "com.netflix.ninja",
        "net.mbc.shahidTV",
        "com.shahid.tv",
        "com.thmanyah.app",
        "com.amazon.amazonvideo.livingroom",
        "com.disney.disneyplus",
        "com.stctv.tv",
        "com.spotify.tv.android",
        "tv.twitch.android.app",
        "com.plexapp.android",
        "org.videolan.vlc"
    )

    private val ticker = object : Runnable {
        override fun run() {
            updateClockAndCountdowns()
            if (!ssActive && (System.currentTimeMillis() - lastInteractionMs) > 150_000L) {
                startScreensaver()
            }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    private val slideRunnable = object : Runnable {
        override fun run() {
            advanceScene()
            mainHandler.postDelayed(this, 18_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        rootFrame = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.parseColor("#05070e"))
        }

        buildHomeUI()
        buildScreensaverUI()
        setContentView(rootFrame)

        installedApps = loadInstalledTvApps()
        renderPrayerStrip()
        renderAppsDock()
        updateClockAndCountdowns()
        fetchLiveTaifPrayers()
        loadSceneImage(saudiScenes[sceneIndex], backdropImage, false)

        mainHandler.post(ticker)
        mainHandler.postDelayed(slideRunnable, 18_000L)
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        lastInteractionMs = System.currentTimeMillis()
        installedApps = loadInstalledTvApps()
        renderAppsDock()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        lastInteractionMs = System.currentTimeMillis()
        if (event.action == KeyEvent.ACTION_DOWN && ssActive) {
            stopScreensaver()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (ssActive) {
                stopScreensaver()
                return true
            }
            // Keep user cleanly inside the launcher
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun makeCardBg(
        fillColor: Int,
        strokeColor: Int,
        strokeWidthDp: Int = 1,
        radiusDp: Int = 18
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fillColor)
            setStroke(dp(strokeWidthDp), strokeColor)
        }
    }

    private fun applyTvFocus(
        view: View,
        normalBg: GradientDrawable,
        focusedBg: GradientDrawable,
        scale: Float = 1.07f
    ) {
        view.isFocusable = true
        view.isClickable = true
        view.background = normalBg
        view.setOnFocusChangeListener { v, hasFocus ->
            v.background = if (hasFocus) focusedBg else normalBg
            v.elevation = if (hasFocus) dp(12).toFloat() else 0f
            v.animate()
                .scaleX(if (hasFocus) scale else 1.0f)
                .scaleY(if (hasFocus) scale else 1.0f)
                .setDuration(110L)
                .start()
        }
    }

    private fun buildHomeUI() {
        // 1. Ambient Saudi Arabia Backdrop
        backdropImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.42f
        }
        rootFrame.addView(
            backdropImage,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // 2. Deep cinematic scrim (fast GPU gradient, zero blur overhead)
        val scrim = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#B0050812"),
                    Color.parseColor("#C8060A16"),
                    Color.parseColor("#F205070E")
                )
            )
        }
        rootFrame.addView(
            scrim,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // 3. Fixed 16:9 Main Shell
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(28), dp(18), dp(28), dp(18))
        }
        rootFrame.addView(
            shell,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // ---- TOP BAR ----
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val clockBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeCardBg(Color.parseColor("#CC0D1322"), Color.parseColor("#33FFFFFF"), 1, 20)
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        clockText = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            text = "--:--"
        }
        dateText = TextView(this).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            text = "الطائف"
        }
        clockBox.addView(clockText)
        clockBox.addView(dateText)
        topBar.addView(clockBox)

        // Spacer
        topBar.addView(
            View(this),
            LinearLayout.LayoutParams(0, 1, 1f)
        )

        // Next prayer live pill
        nextPrayerPill = TextView(this).apply {
            setTextColor(Color.parseColor("#ECFDF5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = makeCardBg(Color.parseColor("#4410B981"), Color.parseColor("#9910B981"), 1, 24)
            setPadding(dp(16), dp(9), dp(16), dp(9))
            text = "الطائف • ..."
        }
        topBar.addView(
            nextPrayerPill,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }
        )

        // Quick Action Pills (HDMI / Apps / Screensaver / Settings)
        val btnHdmi = makeTopPill("📺 HDMI", "#3338BDF8", "#8838BDF8") { showHdmiDialog() }
        val btnApps = makeTopPill("＋ التطبيقات", "#CC111827", "#44FFFFFF") { showManageAppsDialog() }
        val btnSS = makeTopPill("🖼️ استراحة", "#CC111827", "#44FFFFFF") { startScreensaver() }
        val btnSettings = makeTopPill("⚙️ الإعدادات", "#CC111827", "#44FFFFFF") { openSystemSettings() }

        listOf(btnHdmi, btnApps, btnSS, btnSettings).forEach { btn ->
            topBar.addView(
                btn,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            )
        }

        shell.addView(topBar)

        // ---- MIDDLE HERO ROW (Al-Hilal Match Card + Prayer Times Strip) ----
        val heroRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heroLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        ).apply {
            topMargin = dp(16)
            bottomMargin = dp(16)
        }

        // Hero Al-Hilal Card
        val hilalCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(20))
        }
        val hilalNormal = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#E6003A80"), Color.parseColor("#E6061328"))
        ).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.parseColor("#5538BDF8"))
        }
        val hilalFocused = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#FF004CA6"), Color.parseColor("#F0081B38"))
        ).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(3), Color.parseColor("#FF38BDF8"))
        }
        applyTvFocus(hilalCard, hilalNormal, hilalFocused, 1.02f)

        val badge = TextView(this).apply {
            text = "⚽ المباراة القادمة • دوري روشن للمحترفين"
            setTextColor(Color.parseColor("#BAE6FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            background = makeCardBg(Color.parseColor("#33FFFFFF"), Color.parseColor("#44FFFFFF"), 1, 14)
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        hilalCard.addView(
            badge,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val matchTitle = TextView(this).apply {
            text = "الرياض  ×  الهلال"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.DEFAULT_BOLD
        }
        hilalCard.addView(
            matchTitle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        )

        val matchMeta = TextView(this).apply {
            text = "الإثنين 21 ديسمبر 2026 • 5:45 مساءً • ملعب الأمير تركي بن عبدالعزيز، الرياض"
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        hilalCard.addView(
            matchMeta,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        )

        matchCountdownText = TextView(this).apply {
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            text = "..."
        }
        hilalCard.addView(
            matchCountdownText,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        )

        heroRow.addView(
            hilalCard,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.55f).apply {
                marginEnd = dp(14)
            }
        )

        // Prayer Times Panel (Right/Left side)
        val prayerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeCardBg(Color.parseColor("#D80A111F"), Color.parseColor("#33FFFFFF"), 1, 24)
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        val prayerHeader = TextView(this).apply {
            text = "🕌 مواقيت الصلاة — الطائف"
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }
        prayerCard.addView(prayerHeader)

        prayerRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        prayerCard.addView(
            prayerRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        )

        sceneCaption = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            text = "📍 ${saudiScenes[0].title}"
        }
        prayerCard.addView(
            sceneCaption,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        )

        heroRow.addView(
            prayerCard,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f)
        )

        shell.addView(heroRow, heroLp)

        // ---- BOTTOM TVOS APPS DOCK ----
        val dockLabelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val dockTitle = TextView(this).apply {
            text = "التطبيقات"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val dockHint = TextView(this).apply {
            text = "  •  تنقل بالأسهم و OK للتشغيل"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        dockLabelRow.addView(dockTitle)
        dockLabelRow.addView(dockHint)
        shell.addView(dockLabelRow)

        val dockScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4), dp(10), dp(4), dp(10))
        }
        appsDock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            clipChildren = false
            clipToPadding = false
            gravity = Gravity.CENTER_VERTICAL
        }
        dockScroll.addView(appsDock)
        shell.addView(
            dockScroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(122)
            )
        )
    }

    private fun makeTopPill(
        label: String,
        fillHex: String,
        strokeHex: String,
        onClick: () -> Unit
    ): TextView {
        val normal = makeCardBg(Color.parseColor(fillHex), Color.parseColor(strokeHex), 1, 24)
        val focused = makeCardBg(Color.parseColor("#FF0284C7"), Color.WHITE, 2, 24)
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(15), dp(9), dp(15), dp(9))
            applyTvFocus(this, normal, focused, 1.08f)
            setOnClickListener { onClick() }
        }
    }

    private fun buildScreensaverUI() {
        screensaverOverlay = FrameLayout(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.BLACK)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        ssImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        screensaverOverlay.addView(
            ssImage,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val bottomGrad = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#11000000"),
                    Color.parseColor("#55000000"),
                    Color.parseColor("#D9000000")
                )
            )
        }
        screensaverOverlay.addView(
            bottomGrad,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val infoBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(36), dp(24), dp(36), dp(30))
        }
        ssClock = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
            typeface = Typeface.DEFAULT_BOLD
        }
        ssTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
        }
        ssRegion = TextView(this).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        ssPrayer = TextView(this).apply {
            setTextColor(Color.parseColor("#6EE7B7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }
        infoBox.addView(ssClock)
        infoBox.addView(ssTitle)
        infoBox.addView(ssRegion)
        infoBox.addView(
            ssPrayer,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        )
        screensaverOverlay.addView(
            infoBox,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        rootFrame.addView(
            screensaverOverlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun startScreensaver() {
        ssActive = true
        screensaverOverlay.visibility = View.VISIBLE
        val scene = saudiScenes[sceneIndex]
        ssTitle.text = scene.title
        ssRegion.text = scene.region
        loadSceneImage(scene, ssImage, true)
    }

    private fun stopScreensaver() {
        ssActive = false
        screensaverOverlay.visibility = View.GONE
        lastInteractionMs = System.currentTimeMillis()
    }

    private fun advanceScene() {
        sceneIndex = (sceneIndex + 1) % saudiScenes.size
        val scene = saudiScenes[sceneIndex]
        sceneCaption.text = "📍 ${scene.title}"
        if (ssActive) {
            ssTitle.text = scene.title
            ssRegion.text = scene.region
            loadSceneImage(scene, ssImage, true)
        } else {
            loadSceneImage(scene, backdropImage, false)
        }
    }

    private fun loadSceneImage(scene: SaudiScene, target: ImageView, fullAlpha: Boolean) {
        if (lastLoadedBitmapUrl == scene.url && target.drawable != null) return
        ioExecutor.execute {
            try {
                val conn = URL(scene.url).openConnection() as HttpURLConnection
                conn.connectTimeout = 7000
                conn.readTimeout = 9000
                conn.setRequestProperty("User-Agent", "TaergTVHub/1.0 (Android TV)")
                conn.connect()
                if (conn.responseCode == 200) {
                    val bmp: Bitmap? = BitmapFactory.decodeStream(conn.inputStream)
                    conn.disconnect()
                    if (bmp != null) {
                        mainHandler.post {
                            lastLoadedBitmapUrl = scene.url
                            target.setImageBitmap(bmp)
                            target.alpha = if (fullAlpha) 1.0f else 0.42f
                        }
                    }
                } else {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                // Keep previous background smoothly on network issue
            }
        }
    }

    private fun fetchLiveTaifPrayers() {
        ioExecutor.execute {
            try {
                val url = "https://api.aladhan.com/v1/timingsByCity?city=Taif&country=Saudi%20Arabia&method=4"
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val timings = JSONObject(body).getJSONObject("data").getJSONObject("timings")
                val keys = listOf("Fajr" to "الفجر", "Dhuhr" to "الظهر", "Asr" to "العصر", "Maghrib" to "المغرب", "Isha" to "العشاء")
                val updated = mutableListOf<PrayerSlot>()
                for ((k, ar) in keys) {
                    val hm = timings.getString(k).take(5).split(":")
                    if (hm.size == 2) {
                        updated.add(PrayerSlot(k, ar, hm[0].toInt(), hm[1].toInt()))
                    }
                }
                if (updated.size == 5) {
                    mainHandler.post {
                        prayerTimings = updated
                        renderPrayerStrip()
                        updateClockAndCountdowns()
                    }
                }
            } catch (_: Exception) {
                // Keep Taif fallback timings
            }
        }
    }

    private fun getNextPrayer(): Pair<PrayerSlot, Long> {
        val now = Calendar.getInstance()
        val nowMs = now.timeInMillis
        for (p in prayerTimings) {
            val c = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, p.hour)
                set(Calendar.MINUTE, p.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (c.timeInMillis > nowMs) {
                return p to (c.timeInMillis - nowMs)
            }
        }
        val fajr = prayerTimings.first()
        val tomorrow = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, fajr.hour)
            set(Calendar.MINUTE, fajr.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return fajr to (tomorrow.timeInMillis - nowMs)
    }

    private fun renderPrayerStrip() {
        prayerRow.removeAllViews()
        val (nextP, _) = getNextPrayer()
        for (p in prayerTimings) {
            val isNext = p.key == nextP.key
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = makeCardBg(
                    if (isNext) Color.parseColor("#4410B981") else Color.parseColor("#18FFFFFF"),
                    if (isNext) Color.parseColor("#AA10B981") else Color.parseColor("#18FFFFFF"),
                    1,
                    12
                )
            }
            val nameTv = TextView(this).apply {
                text = p.label
                setTextColor(if (isNext) Color.parseColor("#A7F3D0") else Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
            }
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, p.hour)
                set(Calendar.MINUTE, p.minute)
            }
            val timeStr = SimpleDateFormat("h:mm a", Locale("ar")).format(cal.time)
            val timeTv = TextView(this).apply {
                text = timeStr
                setTextColor(if (isNext) Color.WHITE else Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
            }
            row.addView(nameTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(timeTv)
            prayerRow.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
            )
        }
    }

    private fun updateClockAndCountdowns() {
        val now = Date()
        val timeFmt = SimpleDateFormat("h:mm a", Locale("ar")).format(now)
        val dateFmt = SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(now)
        clockText.text = timeFmt
        dateText.text = "$dateFmt • الطائف"
        if (ssActive) ssClock.text = timeFmt

        val (nextP, diffMs) = getNextPrayer()
        val totalSec = (diffMs / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        val pillStr = String.format(Locale.US, "%s بعد %02d:%02d:%02d", nextP.label, h, m, s)
        nextPrayerPill.text = pillStr
        if (ssActive) ssPrayer.text = pillStr

        // Al-Hilal match countdown (21 Dec 2026, 17:45 +03:00)
        val matchCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 21, 17, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val mDiff = matchCal.timeInMillis - now.time
        if (mDiff > 0) {
            val ms = mDiff / 1000L
            val days = ms / 86400
            val hrs = (ms % 86400) / 3600
            val mins = (ms % 3600) / 60
            val secs = ms % 60
            matchCountdownText.text = if (days > 0) {
                "باقي: ${days}ي  ${hrs}س  ${mins}د  ${secs}ث"
            } else {
                String.format(Locale.US, "تبدأ خلال: %02d:%02d:%02d", hrs, mins, secs)
            }
        } else {
            matchCountdownText.text = "⚽ المباراة جارية أو انتهت اليوم"
        }
    }

    private fun loadInstalledTvApps(): List<TvApp> {
        val seen = HashSet<String>()
        val result = mutableListOf<TvApp>()
        val intents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        )
        for (intent in intents) {
            val list = packageManager.queryIntentActivities(intent, 0)
            for (ri in list) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == packageName || !seen.add(pkg)) continue
                val label = try {
                    ri.loadLabel(packageManager).toString().trim()
                } catch (_: Exception) {
                    pkg
                }
                if (label.isNotEmpty()) {
                    result.add(TvApp(label, pkg))
                }
            }
        }
        return result.sortedBy { it.name.lowercase(Locale.getDefault()) }
    }

    private fun getPinnedPackages(): MutableList<String> {
        val saved = prefs.getString("pinned_pkgs", null)
        if (!saved.isNullOrBlank()) {
            return saved.split(",").filter { it.isNotBlank() }.toMutableList()
        }
        // Smart initial defaults: pick preferred installed streaming apps, then top remaining apps
        val installedSet = installedApps.map { it.pkg }.toSet()
        val defaults = mutableListOf<String>()
        for (p in preferredPackages) {
            if (p in installedSet) defaults.add(p)
        }
        for (app in installedApps) {
            if (defaults.size >= 8) break
            if (app.pkg !in defaults) defaults.add(app.pkg)
        }
        return defaults
    }

    private fun savePinnedPackages(pkgs: List<String>) {
        prefs.edit().putString("pinned_pkgs", pkgs.joinToString(",")).apply()
    }

    private fun renderAppsDock() {
        appsDock.removeAllViews()
        val byPkg = installedApps.associateBy { it.pkg }
        val pinned = getPinnedPackages().mapNotNull { byPkg[it] }

        for (app in pinned) {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(12), dp(12), dp(10))
            }
            val normalBg = makeCardBg(Color.parseColor("#D60F172A"), Color.parseColor("#33FFFFFF"), 1, 20)
            val focusBg = makeCardBg(Color.parseColor("#FF1E293B"), Color.parseColor("#FF38BDF8"), 3, 20)
            applyTvFocus(tile, normalBg, focusBg, 1.09f)

            val icon = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                try {
                    setImageDrawable(packageManager.getApplicationIcon(app.pkg))
                } catch (_: Exception) {
                }
            }
            val label = TextView(this).apply {
                text = app.name
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
            }
            tile.addView(icon, LinearLayout.LayoutParams(dp(50), dp(50)))
            tile.addView(
                label,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            )
            tile.setOnClickListener { launchApp(app.pkg) }

            appsDock.addView(
                tile,
                LinearLayout.LayoutParams(dp(116), dp(102)).apply {
                    marginEnd = dp(12)
                }
            )
        }

        // Trailing "+ إضافة" tile right inside the dock
        val addTile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val addNormal = makeCardBg(Color.parseColor("#3338BDF8"), Color.parseColor("#8838BDF8"), 1, 20)
        val addFocus = makeCardBg(Color.parseColor("#FF0284C7"), Color.WHITE, 3, 20)
        applyTvFocus(addTile, addNormal, addFocus, 1.09f)
        addTile.addView(TextView(this).apply {
            text = "＋"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        addTile.addView(TextView(this).apply {
            text = "تعديل التطبيقات"
            setTextColor(Color.parseColor("#E0F2FE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        addTile.setOnClickListener { showManageAppsDialog() }
        appsDock.addView(addTile, LinearLayout.LayoutParams(dp(116), dp(102)))

        if (appsDock.childCount > 0 && currentFocus == null) {
            appsDock.getChildAt(0).requestFocus()
        }
    }

    private fun launchApp(pkg: String) {
        val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
            ?: packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } else {
            Toast.makeText(this, "تعذر فتح التطبيق", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showManageAppsDialog() {
        val apps = loadInstalledTvApps()
        val pinned = getPinnedPackages().toMutableSet()
        val names = apps.map { it.name }.toTypedArray()
        val checked = apps.map { it.pkg in pinned }.toBooleanArray()

        AlertDialog.Builder(this)
            .setTitle("تطبيقات الشاشة (اختر اللي يظهر في الرئيسية)")
            .setMultiChoiceItems(names, checked) { _, idx, isChecked ->
                val pkg = apps[idx].pkg
                if (isChecked) pinned.add(pkg) else pinned.remove(pkg)
            }
            .setPositiveButton("حفظ") { _, _ ->
                savePinnedPackages(pinned.toList())
                renderAppsDock()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showHdmiDialog() {
        val entries = mutableListOf<Pair<String, String>>()
        try {
            val tvInputManager = getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
            val inputs = tvInputManager?.tvInputList ?: emptyList()
            for (input in inputs) {
                if (!input.isPassthroughInput) continue
                val label = input.loadCustomLabel(this)?.toString()?.trim()
                    ?: input.loadLabel(this)?.toString()?.trim()
                    ?: input.id
                entries.add(label to input.id)
            }
        } catch (_: Exception) {
        }
        entries.add("فتح قائمة مداخل الشاشة" to "__SWITCHER__")

        val labels = entries.map { it.first }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("🔌 اختيار مدخل HDMI")
            .setItems(labels) { _, which ->
                val id = entries[which].second
                if (id == "__SWITCHER__") {
                    openNativeInputSwitcher()
                } else {
                    try {
                        val uri = TvContract.buildChannelUriForPassthroughInput(id)
                        startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (_: Exception) {
                        openNativeInputSwitcher()
                    }
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun openNativeInputSwitcher() {
        val candidates = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("content://android.media.tv/passthrough")),
            Intent("android.settings.TV_INPUT_SETTINGS"),
            Intent("com.mitv.tvhome.action.INPUT_SOURCE"),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(packageManager) != null) {
                    startActivity(intent)
                    return
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun openSystemSettings() {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر فتح الإعدادات", Toast.LENGTH_SHORT).show()
        }
    }
}