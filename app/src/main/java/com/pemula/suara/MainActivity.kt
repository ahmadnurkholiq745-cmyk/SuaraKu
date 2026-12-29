package com.pemula.suara

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private data class VoicePreset(
        val name: String,
        val rate: Float,
        val pitch: Float,
        val pauseMs: Int,
        val sampleId: String,
        val sampleEn: String
    )

    private data class TranscriptSegment(
        val text: String,
        val startMs: Long,
        val endMs: Long
    )

    private data class ProjectItem(
        val id: String,
        val type: String,
        val title: String,
        val text: String,
        val langTag: String,
        val presetIndex: Int,
        val rate: Float,
        val pitch: Float,
        val volume: Float,
        val pauseMs: Int,
        val timeLabel: String
    )

    private data class LangOption(val tag: String, val label: String)

    private val languages = listOf(
        LangOption("id-ID", "Indonesia"),
        LangOption("en-US", "English (US)"),
        LangOption("en-GB", "English (UK)")
    )

    private val presets = listOf(
        VoicePreset(
            "Normal",
            1.0f, 1.0f, 0,
            "Halo, ini adalah SuaraLab Studio. Ketik teks apa saja lalu tekan Hasilkan Suara.",
            "Hello, welcome to SuaraLab Studio. Type any text and tap Generate Voice."
        ),
        VoicePreset(
            "Cerita / Animasi",
            0.9f, 1.1f, 300,
            "Suatu pagi di desa yang tenang, seekor kucing kecil mulai bertualang menembus hutan berkabut!",
            "One quiet morning in the village, a tiny cat began an adventure through the misty forest!"
        ),
        VoicePreset(
            "Narasi Kalem",
            0.8f, 0.9f, 400,
            "Setiap perjalanan panjang selalu dimulai dari satu langkah kecil yang diambil dengan penuh keyakinan.",
            "Every long journey begins with a single calm step taken with quiet determination."
        ),
        VoicePreset(
            "Iklan Semangat",
            1.2f, 1.1f, 200,
            "Promo spesial hari ini! Dapatkan penawaran terbaik sekarang juga sebelum kehabisan!",
            "Special offer today only! Grab the best deal right now before it is gone!"
        ),
        VoicePreset(
            "Berita Formal",
            1.0f, 0.9f, 300,
            "Selamat sore pemirsa. Berikut ringkasan informasi teknologi terbaru hari ini.",
            "Good afternoon. Here is your summary of the latest technology news today."
        ),
        VoicePreset(
            "Podcast Santai",
            0.9f, 1.0f, 300,
            "Nah, menarik banget nih topiknya. Menurut kamu gimana kalau kita bahas pelan-pelan dari awal?",
            "Well, this topic is really interesting. What do you think if we unpack it slowly?"
        )
    )

    private lateinit var prefs: SharedPreferences
    private lateinit var tts: TextToSpeech
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isTtsReady = false
    private var isSpeaking = false
    private var isExportingWav = false
    private var selectedLangTag = "id-ID"
    private var selectedVoiceName: String? = null
    private var availableVoices: List<Voice> = emptyList()
    private var selectedPresetIndex = 1
    private var speechRate = 0.9f
    private var speechPitch = 1.1f
    private var speechVolume = 1.0f
    private var pauseMs = 300
    private var activeTab = 0

    private var playbackStartMs = 0L
    private var playbackEstDurationMs = 1L
    private var lastPlaybackUtteranceId: String? = null
    private var pendingWavUtteranceId: String? = null
    private var pendingWavFile: File? = null
    private var pendingWavName: String = "SuaraLab.wav"
    private var lastPlaybackText = ""

    private val transcriptSegments = mutableListOf<TranscriptSegment>()
    private val projects = mutableListOf<ProjectItem>()

    private lateinit var tabContainers: List<LinearLayout>
    private lateinit var tabButtons: List<LinearLayout>
    private lateinit var tabLabels: List<TextView>

    private lateinit var tvLangValue: TextView
    private lateinit var tvVoiceValue: TextView
    private lateinit var tvPresetValue: TextView
    private lateinit var tvCharCount: TextView
    private lateinit var etInput: EditText
    private lateinit var tvHeaderCount: TextView

    private lateinit var waveformView: WaveformView
    private lateinit var centerPlayBtn: FrameLayout
    private lateinit var centerPlayGlyph: GlyphView
    private lateinit var progressLine: ProgressLineView
    private lateinit var tvPreviewTimer: TextView
    private lateinit var tvSpeedBadge: TextView

    private lateinit var sbSpeed: SeekBar
    private lateinit var sbPitch: SeekBar
    private lateinit var sbVolume: SeekBar
    private lateinit var sbPause: SeekBar
    private lateinit var tvSpeedVal: TextView
    private lateinit var tvPitchVal: TextView
    private lateinit var tvVolumeVal: TextView
    private lateinit var tvPauseVal: TextView

    private lateinit var etTranscript: EditText
    private lateinit var tvSegmentInfo: TextView
    private lateinit var tvTranscriptLangBadge: TextView

    private lateinit var projectListContainer: LinearLayout
    private lateinit var tvProjectHeaderInfo: TextView

    private lateinit var statusDot: View
    private lateinit var tvBottomStatus: TextView
    private lateinit var tvBottomMeta: TextView
    private lateinit var tvBottomTimer: TextView
    private lateinit var bottomPlayBtn: FrameLayout
    private lateinit var bottomPlayGlyph: GlyphView

    private val animTick = object : Runnable {
        override fun run() {
            if (!isSpeaking) return
            waveformView.advance()
            val elapsed = (System.currentTimeMillis() - playbackStartMs).coerceAtLeast(0L)
            val total = playbackEstDurationMs.coerceAtLeast(1000L)
            val shownElapsed = elapsed.coerceAtMost(total)
            val ratio = (shownElapsed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            progressLine.setProgress(ratio)
            val timerStr = "${formatShortTime(shownElapsed)} / ${formatShortTime(total)}"
            tvPreviewTimer.text = timerStr
            tvBottomTimer.text = timerStr
            mainHandler.postDelayed(this, 75L)
        }
    }

    companion object {
        private const val REQUEST_CODE_STT = 1001
        private const val MAX_TEXT_LEN = 3500
        private const val MAX_PROJECTS = 30
        private const val PREFS_NAME = "suaralab_prefs"
        private const val KEY_PROJECTS = "projects_json"

        private val C_BG = Color.parseColor("#080716")
        private val C_BAR = Color.parseColor("#0B081B")
        private val C_CARD = Color.parseColor("#131026")
        private val C_FIELD = Color.parseColor("#0E0B1F")
        private val C_BORDER = Color.parseColor("#2A234E")
        private val C_BORDER_STRONG = Color.parseColor("#3B2F6B")
        private val C_SURFACE_ALT = Color.parseColor("#1B1638")
        private val C_PURPLE = Color.parseColor("#6D28D9")
        private val C_VIOLET = Color.parseColor("#8B5CF6")
        private val C_MAGENTA = Color.parseColor("#D946EF")
        private val C_PINK = Color.parseColor("#EC4899")
        private val C_ACCENT_SOFT = Color.parseColor("#C084FC")
        private val C_TEXT = Color.parseColor("#F8FAFC")
        private val C_TEXT_DIM = Color.parseColor("#94A3B8")
        private val C_TEXT_MUTED = Color.parseColor("#64748B")
        private val C_GREEN = Color.parseColor("#10B981")
        private val C_BLUE = Color.parseColor("#0EA5E9")
        private val C_ORANGE = Color.parseColor("#F97316")
        private val C_RED = Color.parseColor("#EF4444")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        loadProjects()

        setupSystemBars()
        setContentView(buildRootUi())
        syncSlidersToState()
        updateCharCounter()
        updateBottomMeta()
        renderProjects()
        switchTab(0)

        tts = TextToSpeech(this, this)
    }

    private fun setupSystemBars() {
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BAR
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpF(v: Float): Float = v * resources.displayMetrics.density

    private fun solidBox(
        fillColor: Int,
        radiusDp: Float,
        strokeColor: Int = 0,
        strokeDp: Float = 1f,
        dashWidthDp: Float = 0f,
        dashGapDp: Float = 0f
    ): GradientDrawable = GradientDrawable().apply {
        setColor(fillColor)
        cornerRadius = dpF(radiusDp)
        if (strokeColor != 0) {
            setStroke(
                dpF(strokeDp).toInt().coerceAtLeast(1),
                strokeColor,
                dpF(dashWidthDp),
                dpF(dashGapDp)
            )
        }
    }

    private fun gradBox(
        colors: IntArray,
        radiusDp: Float,
        orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.LEFT_RIGHT,
        strokeColor: Int = 0,
        strokeDp: Float = 1f
    ): GradientDrawable = GradientDrawable(orientation, colors).apply {
        cornerRadius = dpF(radiusDp)
        if (strokeColor != 0) {
            setStroke(dpF(strokeDp).toInt().coerceAtLeast(1), strokeColor)
        }
    }

    private fun ripple(base: GradientDrawable, radiusDp: Float): RippleDrawable {
        val mask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dpF(radiusDp)
        }
        return RippleDrawable(ColorStateList.valueOf(Color.parseColor("#38FFFFFF")), base, mask)
    }

    private fun makeBadgeIcon(glyph: String, bgColors: IntArray, sizeDp: Int = 30): FrameLayout {
        return FrameLayout(this).apply {
            background = gradBox(bgColors, 9f, GradientDrawable.Orientation.TL_BR)
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
            val icon = GlyphView(this@MainActivity, glyph, Color.WHITE)
            addView(
                icon,
                FrameLayout.LayoutParams(dp(sizeDp - 13), dp(sizeDp - 13), Gravity.CENTER)
            )
        }
    }

    private fun makeChipButton(
        textLabel: String,
        bgColor: Int = C_SURFACE_ALT,
        borderColor: Int = C_BORDER_STRONG,
        textColor: Int = C_TEXT,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = textLabel
            textSize = 12f
            setTextColor(textColor)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(7), dp(13), dp(7))
            background = ripple(solidBox(bgColor, 18f, borderColor, 1f), 18f)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun makeIconTextPill(
        label: String,
        glyph: String,
        iconBg: Int,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = ripple(solidBox(C_FIELD, 12f, C_BORDER_STRONG, 1f), 12f)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            val iconBox = FrameLayout(this@MainActivity).apply {
                background = solidBox(iconBg, 7f)
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply {
                    rightMargin = dp(8)
                }
                addView(
                    GlyphView(this@MainActivity, glyph, Color.WHITE),
                    FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER)
                )
            }
            val tv = TextView(this@MainActivity).apply {
                text = label
                textSize = 12.5f
                setTextColor(C_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(iconBox)
            addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun buildRootUi(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C_BG)
            fitsSystemWindows = true
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(18))
        }

        content.addView(buildHeader())
        content.addView(buildHeroBanner())
        content.addView(buildTabBar())

        val ttsPanel = buildTtsTab()
        val transkripPanel = buildTranscriptTab()
        val projectPanel = buildProjectTab()
        tabContainers = listOf(ttsPanel, transkripPanel, projectPanel)

        content.addView(ttsPanel)
        content.addView(transkripPanel)
        content.addView(projectPanel)

        scroll.addView(content)
        root.addView(scroll)
        root.addView(buildBottomBar())
        return root
    }

    private fun buildHeader(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }

            addView(
                LogoMarkView(this@MainActivity),
                LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(10) }
            )

            val titleCol = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@MainActivity).apply {
                    text = "SuaraLab Studio"
                    textSize = 17f
                    setTextColor(C_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Native TTS & STT • Offline"
                    textSize = 11f
                    setTextColor(C_ACCENT_SOFT)
                })
            }
            addView(titleCol)

            tvHeaderCount = TextView(this@MainActivity).apply {
                text = "0 Project"
                textSize = 11.5f
                setTextColor(C_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(11), dp(6), dp(11), dp(6))
                background = ripple(solidBox(C_SURFACE_ALT, 16f, C_BORDER_STRONG, 1f), 16f)
                isClickable = true
                isFocusable = true
                setOnClickListener { switchTab(2) }
            }
            addView(tvHeaderCount)
        }
    }

    private fun buildHeroBanner(): FrameLayout {
        return FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(96)
            ).apply {
                bottomMargin = dp(14)
            }
            background = gradBox(
                intArrayOf(Color.parseColor("#3B0764"), Color.parseColor("#4C1D95"), Color.parseColor("#1E1B4B")),
                18f,
                GradientDrawable.Orientation.TL_BR,
                C_PURPLE,
                1f
            )
            clipToOutline = true

            addView(
                HeroBackdropView(this@MainActivity),
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )

            val textBox = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(112), dp(12))
                addView(TextView(this@MainActivity).apply {
                    text = "Studio Suara Kamu"
                    textSize = 19f
                    setTextColor(C_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Buat suara, ubah ucapan ke teks, dan ekspor file langsung dari HP."
                    textSize = 12f
                    setTextColor(Color.parseColor("#DDD6FE"))
                    setPadding(0, dp(3), 0, 0)
                    maxLines = 2
                })
            }
            addView(
                textBox,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    private fun buildTabBar(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
        }

        val btnTts = makeTabButton("TTS", "wave", null) { switchTab(0) }
        val btnStt = makeTabButton("Transkrip", "doc", "New") { switchTab(1) }
        val btnProj = makeTabButton("Project", "folder", null) { switchTab(2) }

        tabButtons = listOf(btnTts.first, btnStt.first, btnProj.first)
        tabLabels = listOf(btnTts.second, btnStt.second, btnProj.second)

        row.addView(btnTts.first, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(6) })
        row.addView(btnStt.first, LinearLayout.LayoutParams(0, dp(42), 1.35f).apply { rightMargin = dp(6) })
        row.addView(btnProj.first, LinearLayout.LayoutParams(0, dp(42), 1.05f))
        return row
    }

    private fun makeTabButton(
        label: String,
        glyph: String,
        badgeText: String?,
        onClick: () -> Unit
    ): Pair<LinearLayout, TextView> {
        val tv = TextView(this).apply {
            text = label
            textSize = 12.5f
            setTextColor(C_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { onClick() }

            addView(
                GlyphView(this@MainActivity, glyph, Color.WHITE),
                LinearLayout.LayoutParams(dp(14), dp(14)).apply { rightMargin = dp(5) }
            )
            addView(tv)

            if (badgeText != null) {
                addView(TextView(this@MainActivity).apply {
                    text = badgeText
                    textSize = 9.5f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(6), dp(2), dp(6), dp(2))
                    background = gradBox(intArrayOf(C_VIOLET, C_PINK), 8f)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { leftMargin = dp(5) }
                })
            }
        }
        return box to tv
    }

    private fun switchTab(index: Int) {
        activeTab = index
        tabContainers.forEachIndexed { i, panel ->
            panel.visibility = if (i == index) View.VISIBLE else View.GONE
        }
        tabButtons.forEachIndexed { i, btn ->
            if (i == index) {
                btn.background = ripple(gradBox(intArrayOf(C_PURPLE, C_MAGENTA), 21f), 21f)
                tabLabels[i].setTextColor(Color.WHITE)
            } else {
                btn.background = ripple(solidBox(C_CARD, 21f, C_BORDER, 1f), 21f)
                tabLabels[i].setTextColor(C_TEXT_DIM)
            }
        }
        if (index == 2) renderProjects()
    }

    private fun makeCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = solidBox(C_CARD, 18f, C_BORDER, 1f)
        setPadding(dp(14), dp(14), dp(14), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(14)
        }
    }

    private fun sectionLabel(text: String, topMarginDp: Int = 12): TextView = TextView(this).apply {
        this.text = text
        textSize = 12.5f
        setTextColor(C_TEXT)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(topMarginDp), 0, dp(6))
    }

    private fun makeSelectorField(glyph: String, iconColor: Int, initialValue: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val valueTv = TextView(this).apply {
            text = initialValue
            textSize = 13f
            setTextColor(C_TEXT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = ripple(solidBox(C_FIELD, 12f, C_BORDER_STRONG, 1f), 12f)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            addView(
                GlyphView(this@MainActivity, glyph, iconColor),
                LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(8) }
            )
            addView(valueTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = "▾"
                textSize = 13f
                setTextColor(C_TEXT_DIM)
                setPadding(dp(4), 0, 0, 0)
            })
        }
        return box to valueTv
    }

    private fun buildTtsTab(): LinearLayout {
        val tab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Card 1: Workspace
        val wsCard = makeCard()
        wsCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(makeBadgeIcon("wave", intArrayOf(C_PURPLE, C_VIOLET), 34))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@MainActivity).apply {
                    text = "Teks ke Suara"
                    textSize = 15.5f
                    setTextColor(C_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Ubah teks jadi suara & simpan ke .WAV"
                    textSize = 11.5f
                    setTextColor(C_TEXT_DIM)
                })
            })
            addView(makeChipButton("Simpan", C_SURFACE_ALT, C_BORDER_STRONG, C_ACCENT_SOFT) {
                val txt = etInput.text.toString().trim()
                if (txt.isEmpty()) toast("Ketik teks dulu sebelum disimpan.")
                else {
                    saveProject("TTS", txt)
                    toast("Project tersimpan!")
                }
            })
        })

        // 1. Bahasa & Suara
        wsCard.addView(sectionLabel("1. Pilih Bahasa & Suara", 14))
        val langVoiceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val langSel = makeSelectorField("swap", C_ACCENT_SOFT, "Indonesia") { showLanguageDialog() }
        val voiceSel = makeSelectorField("wave", C_MAGENTA, "Default HP") { showVoiceDialog() }
        tvLangValue = langSel.second
        tvVoiceValue = voiceSel.second
        langVoiceRow.addView(langSel.first, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })
        langVoiceRow.addView(voiceSel.first, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f))
        wsCard.addView(langVoiceRow)

        // 2. Gaya & Preset
        wsCard.addView(sectionLabel("2. Pilih Gaya & Nada"))
        val presetSel = makeSelectorField("sparkle", Color.parseColor("#FBBF24"), presets[selectedPresetIndex].name) { showPresetDialog() }
        tvPresetValue = presetSel.second
        wsCard.addView(presetSel.first)

        // 3. Masukkan Teks
        val inputLabelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(6))
            addView(TextView(this@MainActivity).apply {
                text = "3. Masukkan Teks"
                textSize = 12.5f
                setTextColor(C_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            tvCharCount = TextView(this@MainActivity).apply {
                text = "0 / $MAX_TEXT_LEN"
                textSize = 11.5f
                setTextColor(C_TEXT_DIM)
            }
            addView(tvCharCount)
        }
        wsCard.addView(inputLabelRow)

        val editorBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = solidBox(C_FIELD, 14f, C_BORDER_STRONG, 1f)
            setPadding(dp(10), dp(10), dp(10), dp(8))
        }
        etInput = EditText(this).apply {
            hint = "Masukkan teks yang ingin diubah menjadi suara di sini..."
            setHintTextColor(C_TEXT_MUTED)
            setTextColor(C_TEXT)
            textSize = 14.5f
            minLines = 5
            maxLines = 9
            gravity = Gravity.TOP or Gravity.START
            background = null
            setPadding(dp(4), dp(2), dp(4), dp(8))
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            filters = arrayOf(InputFilter.LengthFilter(MAX_TEXT_LEN))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    updateCharCounter()
                }
            })
        }
        editorBox.addView(etInput)

        val toolRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(makeChipButton("Salin", C_SURFACE_ALT, C_BORDER, C_TEXT) { copyText(etInput.text.toString()) }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) }
            })
            addView(makeChipButton("Tempel", C_SURFACE_ALT, C_BORDER, C_TEXT) { pasteToInput() }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(6) }
            })
            addView(makeChipButton("Mic STT", Color.parseColor("#1E1B4B"), C_VIOLET, C_ACCENT_SOFT) {
                switchTab(1)
                startSpeechToText()
            })
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
            addView(makeChipButton("Hapus", Color.parseColor("#2A121D"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5")) {
                etInput.setText("")
                setBottomStatus("Teks dibersihkan", C_GREEN)
            })
        }
        editorBox.addView(toolRow)
        wsCard.addView(editorBox)

        // Example chips
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(14)
            }
        }
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "Contoh:"
                textSize = 11.5f
                setTextColor(C_TEXT_DIM)
                setPadding(0, 0, dp(8), 0)
            })
            val shortNames = listOf("Animasi" to 1, "Narasi" to 2, "Iklan" to 3, "Berita" to 4, "Podcast" to 5)
            shortNames.forEach { (label, idx) ->
                addView(makeChipButton(label, C_FIELD, C_BORDER_STRONG, C_TEXT) {
                    applyPreset(idx, fillSample = true)
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { rightMargin = dp(6) }
                })
            }
        }
        chipScroll.addView(chipRow)
        wsCard.addView(chipScroll)

        // Main CTA Button
        val ctaBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = ripple(
                gradBox(intArrayOf(C_PURPLE, Color.parseColor("#9333EA"), C_MAGENTA), 14f),
                14f
            )
            setPadding(dp(16), dp(14), dp(16), dp(14))
            isClickable = true
            isFocusable = true
            setOnClickListener { speakText(etInput.text.toString().trim()) }

            addView(
                GlyphView(this@MainActivity, "play", Color.WHITE),
                LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(8) }
            )
            addView(TextView(this@MainActivity).apply {
                text = "Hasilkan Suara"
                textSize = 15.5f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(
                GlyphView(this@MainActivity, "wave", Color.WHITE),
                LinearLayout.LayoutParams(dp(18), dp(18)).apply { leftMargin = dp(8) }
            )
        }
        wsCard.addView(ctaBtn)
        tab.addView(wsCard)

        // Card 2: Preview & Export
        val prevCard = makeCard()
        prevCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }

            addView(makeBadgeIcon("volume", intArrayOf(C_PURPLE, C_MAGENTA), 28))
            addView(TextView(this@MainActivity).apply {
                text = "Preview Suara"
                textSize = 14.5f
                setTextColor(C_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(9), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            tvSpeedBadge = TextView(this@MainActivity).apply {
                text = String.format(Locale.US, "%.1fx", speechRate)
                textSize = 11.5f
                setTextColor(C_ACCENT_SOFT)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(9), dp(4), dp(9), dp(4))
                background = solidBox(C_FIELD, 10f, C_BORDER_STRONG, 1f)
            }
            addView(tvSpeedBadge)
        })

        val waveWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(96)
            )
            waveformView = WaveformView(this@MainActivity)
            addView(
                waveformView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )

            centerPlayBtn = FrameLayout(this@MainActivity).apply {
                background = ripple(
                    gradBox(intArrayOf(C_VIOLET, C_MAGENTA), 36f, GradientDrawable.Orientation.TL_BR, Color.parseColor("#E9D5FF"), 2f),
                    36f
                )
                isClickable = true
                isFocusable = true
                setOnClickListener { togglePlayStop() }

                centerPlayGlyph = GlyphView(this@MainActivity, "play", Color.WHITE)
                addView(centerPlayGlyph, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            }
            addView(centerPlayBtn, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER))
        }
        prevCard.addView(waveWrap)

        val progRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4); bottomMargin = dp(10) }

            progressLine = ProgressLineView(this@MainActivity)
            addView(progressLine, LinearLayout.LayoutParams(0, dp(18), 1f).apply { rightMargin = dp(10) })
            tvPreviewTimer = TextView(this@MainActivity).apply {
                text = "00:00 / 00:00"
                textSize = 11.5f
                setTextColor(C_TEXT_DIM)
            }
            addView(tvPreviewTimer)
        }
        prevCard.addView(progRow)

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }

            addView(makeChipButton("Ulang Suara", C_FIELD, C_BORDER_STRONG, C_TEXT) {
                val src = if (lastPlaybackText.isNotBlank()) lastPlaybackText else etInput.text.toString().trim()
                speakText(src)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { rightMargin = dp(6) }
            })
            addView(makeChipButton("Berhenti", Color.parseColor("#2A121D"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5")) {
                stopSpeaking(manual = true)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f)
            })
        }
        prevCard.addView(quickRow)

        prevCard.addView(TextView(this).apply {
            text = "Ekspor Audio & Teks (Offline)"
            textSize = 12.5f
            setTextColor(C_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })

        val expRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            addView(makeIconTextPill("Export .WAV", "download", C_GREEN) { exportWav() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })
            addView(makeIconTextPill("Export .TXT", "doc", C_ORANGE) { exportTtsText("txt") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        val expRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(makeIconTextPill("Export .SRT", "wave", C_BLUE) { exportTtsText("srt") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })
            addView(makeIconTextPill("Bagikan Teks", "share", C_VIOLET) { sharePlainText(etInput.text.toString()) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        prevCard.addView(expRow1)
        prevCard.addView(expRow2)

        prevCard.addView(TextView(this).apply {
            text = "File disimpan ke folder Downloads/SuaraLab (Android 10+)."
            textSize = 10.5f
            setTextColor(C_TEXT_MUTED)
            setPadding(0, dp(8), 0, 0)
        })
        tab.addView(prevCard)

        // Card 3: Kontrol Suara
        val ctrlCard = makeCard()
        ctrlCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }

            addView(makeBadgeIcon("sliders", intArrayOf(C_PURPLE, C_VIOLET), 28))
            addView(TextView(this@MainActivity).apply {
                text = "Kontrol Suara & Penyesuaian"
                textSize = 14f
                setTextColor(C_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(9), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(makeChipButton("Reset", C_FIELD, C_BORDER_STRONG, C_TEXT_DIM) {
                speechRate = 1.0f
                speechPitch = 1.0f
                speechVolume = 1.0f
                pauseMs = 0
                selectedPresetIndex = 0
                tvPresetValue.text = presets[0].name
                syncSlidersToState()
                toast("Pengaturan dikembalikan ke standar.")
            })
        })

        val speedRow = buildSliderControl("Kecepatan Bicara", 15, { p ->
            speechRate = roundTenth(0.5f + p * 0.1f)
            val txt = String.format(Locale.US, "%.1fx", speechRate)
            tvSpeedVal.text = txt
            tvSpeedBadge.text = txt
        })
        sbSpeed = speedRow.first; tvSpeedVal = speedRow.second
        ctrlCard.addView(speedRow.third)

        val pitchRow = buildSliderControl("Nada / Pitch", 15, { p ->
            speechPitch = roundTenth(0.5f + p * 0.1f)
            tvPitchVal.text = String.format(Locale.US, "%.1fx", speechPitch)
        })
        sbPitch = pitchRow.first; tvPitchVal = pitchRow.second
        ctrlCard.addView(pitchRow.third)

        val volRow = buildSliderControl("Volume", 9, { p ->
            val pct = 10 + p * 10
            speechVolume = pct / 100f
            tvVolumeVal.text = "$pct%"
        })
        sbVolume = volRow.first; tvVolumeVal = volRow.second
        ctrlCard.addView(volRow.third)

        val pauseRow = buildSliderControl("Jeda Antar Kalimat", 8, { p ->
            pauseMs = p * 100
            tvPauseVal.text = String.format(Locale.US, "%.1fs", pauseMs / 1000f)
        })
        sbPause = pauseRow.first; tvPauseVal = pauseRow.second
        ctrlCard.addView(pauseRow.third)

        tab.addView(ctrlCard)
        return tab
    }

    private fun buildSliderControl(
        label: String,
        maxProgress: Int,
        onValue: (Int) -> Unit
    ): Triple<SeekBar, TextView, LinearLayout> {
        val valTv = TextView(this).apply {
            text = ""
            textSize = 12f
            setTextColor(C_ACCENT_SOFT)
            typeface = Typeface.DEFAULT_BOLD
        }
        val sb = SeekBar(this).apply {
            max = maxProgress
            progressTintList = ColorStateList.valueOf(C_VIOLET)
            progressBackgroundTintList = ColorStateList.valueOf(C_BORDER)
            thumbTintList = ColorStateList.valueOf(C_ACCENT_SOFT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    onValue(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = solidBox(C_FIELD, 12f, C_BORDER, 1f)
            setPadding(dp(11), dp(9), dp(11), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }

            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 12f
                    setTextColor(C_TEXT)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(valTv)
            })

            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, 0)

                addView(makeRoundStepBtn("minus") {
                    if (sb.progress > 0) sb.progress -= 1
                })
                addView(sb, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = dp(4); rightMargin = dp(4)
                })
                addView(makeRoundStepBtn("plus") {
                    if (sb.progress < sb.max) sb.progress += 1
                })
            })
        }
        return Triple(sb, valTv, container)
    }

    private fun makeRoundStepBtn(glyph: String, onClick: () -> Unit): FrameLayout {
        return FrameLayout(this).apply {
            background = ripple(solidBox(C_SURFACE_ALT, 13f, C_BORDER_STRONG, 1f), 13f)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            addView(
                GlyphView(this@MainActivity, glyph, C_TEXT),
                FrameLayout.LayoutParams(dp(12), dp(12), Gravity.CENTER)
            )
        }
    }

    private fun buildTranscriptTab(): LinearLayout {
        val tab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val sttCard = makeCard()
        sttCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }

            addView(makeBadgeIcon("mic", intArrayOf(Color.parseColor("#2563EB"), C_VIOLET), 34))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(TextView(this@MainActivity).apply {
                        text = "Transkrip Suara ke Teks"
                        textSize = 15f
                        setTextColor(C_TEXT)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = "Beta"
                        textSize = 9.5f
                        setTextColor(Color.WHITE)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(6), dp(2), dp(6), dp(2))
                        background = solidBox(C_BLUE, 8f)
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { leftMargin = dp(6) }
                    })
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Rekam ucapan menjadi teks & subtitle otomatis"
                    textSize = 11.5f
                    setTextColor(C_TEXT_DIM)
                })
            })
        })

        // Dashed recording panel matching mockup aesthetic
        val dropBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = solidBox(C_FIELD, 14f, C_BORDER_STRONG, 1.5f, 6f, 5f)
            setPadding(dp(16), dp(18), dp(16), dp(18))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }

            addView(FrameLayout(this@MainActivity).apply {
                background = gradBox(intArrayOf(C_PURPLE, C_BLUE), 26f, GradientDrawable.Orientation.TL_BR)
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply { bottomMargin = dp(10) }
                addView(
                    GlyphView(this@MainActivity, "mic", Color.WHITE),
                    FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
                )
            })
            addView(TextView(this@MainActivity).apply {
                text = "Rekam Langsung via Mikrofon"
                textSize = 14f
                setTextColor(C_TEXT)
                typeface = Typeface.DEFAULT_BOLD
            })
            tvTranscriptLangBadge = TextView(this@MainActivity).apply {
                text = "Bahasa aktif: ${getLangLabel(selectedLangTag)}"
                textSize = 11.5f
                setTextColor(C_ACCENT_SOFT)
                setPadding(0, dp(3), 0, dp(12))
            }
            addView(tvTranscriptLangBadge)

            val recBtn = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                background = ripple(gradBox(intArrayOf(C_PURPLE, C_MAGENTA), 22f), 22f)
                setPadding(dp(22), dp(11), dp(22), dp(11))
                isClickable = true
                isFocusable = true
                setOnClickListener { startSpeechToText() }

                addView(
                    GlyphView(this@MainActivity, "mic", Color.WHITE),
                    LinearLayout.LayoutParams(dp(15), dp(15)).apply { rightMargin = dp(7) }
                )
                addView(TextView(this@MainActivity).apply {
                    text = "Mulai Bicara"
                    textSize = 13.5f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                })
            }
            addView(recBtn)

            addView(TextView(this@MainActivity).apply {
                text = "Catatan: upload file MP3/MP4 untuk transkrip otomatis belum didukung secara offline."
                textSize = 10.5f
                setTextColor(C_TEXT_MUTED)
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, 0)
            })
        }
        sttCard.addView(dropBox)

        sttCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(6))
            addView(TextView(this@MainActivity).apply {
                text = "Hasil Transkrip"
                textSize = 12.5f
                setTextColor(C_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            tvSegmentInfo = TextView(this@MainActivity).apply {
                text = "0 segmen"
                textSize = 11.5f
                setTextColor(C_TEXT_DIM)
            }
            addView(tvSegmentInfo)
        })

        etTranscript = EditText(this).apply {
            hint = "Hasil ucapan akan muncul di sini (bisa disambung berkali-kali atau diedit)..."
            setHintTextColor(C_TEXT_MUTED)
            setTextColor(C_TEXT)
            textSize = 14f
            minLines = 5
            maxLines = 9
            gravity = Gravity.TOP or Gravity.START
            background = solidBox(C_FIELD, 12f, C_BORDER_STRONG, 1f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        sttCard.addView(etTranscript)

        val actRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
            addView(makeChipButton("Kirim ke TTS", C_SURFACE_ALT, C_VIOLET, C_ACCENT_SOFT) {
                val txt = etTranscript.text.toString().trim()
                if (txt.isEmpty()) toast("Belum ada hasil transkrip.")
                else {
                    etInput.setText(txt)
                    switchTab(0)
                    toast("Transkrip dipindahkan ke TTS!")
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f).apply { rightMargin = dp(6) }
            })
            addView(makeChipButton("Salin", C_SURFACE_ALT, C_BORDER, C_TEXT) {
                copyText(etTranscript.text.toString())
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f).apply { rightMargin = dp(6) }
            })
            addView(makeChipButton("Hapus", Color.parseColor("#2A121D"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5")) {
                etTranscript.setText("")
                transcriptSegments.clear()
                updateSegmentInfo()
                toast("Transkrip dibersihkan.")
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f)
            })
        }
        sttCard.addView(actRow)
        tab.addView(sttCard)

        // Export card matching mockup
        val expCard = makeCard()
        expCard.addView(TextView(this).apply {
            text = "Ekspor Hasil Transkrip"
            textSize = 14f
            setTextColor(C_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(10))
        })
        expCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            addView(makeIconTextPill("Export .JSON", "doc", Color.parseColor("#22C55E")) { exportTranscript("json") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })
            addView(makeIconTextPill("Export .SRT", "wave", C_BLUE) { exportTranscript("srt") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        })
        expCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(makeIconTextPill("Export .VTT", "play", C_VIOLET) { exportTranscript("vtt") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })
            addView(makeIconTextPill("Export .TXT", "doc", C_ORANGE) { exportTranscript("txt") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        })
        expCard.addView(TextView(this).apply {
            text = "Penanda waktu subtitle (.SRT/.VTT/.JSON) dihitung otomatis dari panjang kalimat."
            textSize = 10.5f
            setTextColor(C_TEXT_MUTED)
            setPadding(0, dp(8), 0, 0)
        })
        tab.addView(expCard)
        return tab
    }

    private fun buildProjectTab(): LinearLayout {
        val tab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val card = makeCard()
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }

            addView(makeBadgeIcon("folder", intArrayOf(C_PURPLE, C_MAGENTA), 34))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@MainActivity).apply {
                    text = "Riwayat Project"
                    textSize = 15.5f
                    setTextColor(C_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                })
                tvProjectHeaderInfo = TextView(this@MainActivity).apply {
                    text = "0 project tersimpan di HP"
                    textSize = 11.5f
                    setTextColor(C_TEXT_DIM)
                }
                addView(tvProjectHeaderInfo)
            })
            addView(makeChipButton("Hapus Semua", Color.parseColor("#2A121D"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5")) {
                if (projects.isEmpty()) return@makeChipButton
                AlertDialog.Builder(this@MainActivity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Hapus semua project?")
                    .setMessage("Semua riwayat teks yang tersimpan akan dihapus.")
                    .setPositiveButton("Hapus") { _, _ ->
                        projects.clear()
                        persistProjects()
                        renderProjects()
                        updateBottomMeta()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            })
        })

        projectListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        card.addView(projectListContainer)
        tab.addView(card)
        return tab
    }

    private fun buildBottomBar(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(C_BAR)
            setPadding(dp(14), dp(10), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )

            // Top hairline divider baked via drawable layer
            background = GradientDrawable().apply {
                setColor(C_BAR)
                setStroke(dp(1), C_BORDER)
            }

            statusDot = View(this@MainActivity).apply {
                background = solidBox(C_GREEN, 6f)
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(9) }
            }
            addView(statusDot)

            val statusCol = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                tvBottomStatus = TextView(this@MainActivity).apply {
                    text = "Menyiapkan mesin suara..."
                    textSize = 12.5f
                    setTextColor(C_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                tvBottomMeta = TextView(this@MainActivity).apply {
                    text = "Mode Offline • 0 project tersimpan"
                    textSize = 10.5f
                    setTextColor(C_TEXT_DIM)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                addView(tvBottomStatus)
                addView(tvBottomMeta)
            }
            addView(statusCol)

            tvBottomTimer = TextView(this@MainActivity).apply {
                text = "00:00 / 00:00"
                textSize = 11f
                setTextColor(C_TEXT_DIM)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = solidBox(C_CARD, 14f, C_BORDER, 1f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(8); leftMargin = dp(6) }
            }
            addView(tvBottomTimer)

            bottomPlayBtn = FrameLayout(this@MainActivity).apply {
                background = ripple(solidBox(C_CARD, 18f, C_VIOLET, 1.5f), 18f)
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                isClickable = true
                isFocusable = true
                setOnClickListener { togglePlayStop() }

                bottomPlayGlyph = GlyphView(this@MainActivity, "play", Color.WHITE)
                addView(bottomPlayGlyph, FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER))
            }
            addView(bottomPlayBtn)
        }
    }

    // ---------- TTS Logic ----------

    override fun onInit(status: Int) {
        runOnUiThread {
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                attachTtsListener()
                applyTtsLanguage()
            } else {
                isTtsReady = false
                setBottomStatus("Gagal memuat mesin suara HP", C_RED)
            }
        }
    }

    private fun attachTtsListener() {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null && utteranceId == pendingWavUtteranceId) {
                    finalizeWavExport()
                } else if (utteranceId != null && utteranceId == lastPlaybackUtteranceId) {
                    runOnUiThread { onPlaybackFinished() }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handleTtsError(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleTtsError(utteranceId)
            }
        })
    }

    private fun handleTtsError(utteranceId: String?) {
        runOnUiThread {
            if (utteranceId != null && utteranceId == pendingWavUtteranceId) {
                pendingWavUtteranceId = null
                pendingWavFile?.delete()
                pendingWavFile = null
                isExportingWav = false
                setBottomStatus("Gagal mengekspor .WAV", C_RED)
                toast("Mesin suara gagal membuat file .WAV.")
            } else if (utteranceId != null && utteranceId == lastPlaybackUtteranceId) {
                onPlaybackFinished("Gagal memutar suara", C_RED)
            }
        }
    }

    private fun applyTtsLanguage() {
        if (!::tts.isInitialized) return
        val locale = Locale.forLanguageTag(selectedLangTag)
        val result = tts.setLanguage(locale)
        tvLangValue.text = getLangLabel(selectedLangTag)
        if (::tvTranscriptLangBadge.isInitialized) {
            tvTranscriptLangBadge.text = "Bahasa aktif: ${getLangLabel(selectedLangTag)}"
        }

        availableVoices = try {
            val all = tts.voices ?: emptySet()
            all.filter { it.locale.language.equals(locale.language, ignoreCase = true) }
                .sortedWith(compareBy({ it.isNetworkConnectionRequired }, { it.name }))
        } catch (_: Exception) {
            emptyList()
        }

        val currentMatch = availableVoices.firstOrNull { it.name == selectedVoiceName }
        if (currentMatch != null) {
            try { tts.voice = currentMatch } catch (_: Exception) {}
            tvVoiceValue.text = formatVoiceLabel(currentMatch, availableVoices.indexOf(currentMatch))
        } else {
            selectedVoiceName = availableVoices.firstOrNull()?.name
            val first = availableVoices.firstOrNull()
            if (first != null) {
                try { tts.voice = first } catch (_: Exception) {}
                tvVoiceValue.text = formatVoiceLabel(first, 0)
            } else {
                tvVoiceValue.text = "Default HP"
            }
        }

        when (result) {
            TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED ->
                setBottomStatus("Data suara ${getLangLabel(selectedLangTag)} belum terpasang", C_ORANGE)
            TextToSpeech.ERROR ->
                setBottomStatus("Gagal mengatur bahasa", C_RED)
            else ->
                setBottomStatus("Siap digunakan!", C_GREEN)
        }
    }

    private fun formatVoiceLabel(voice: Voice, index: Int): String {
        val mode = if (voice.isNetworkConnectionRequired) "Online" else "Lokal"
        val shortId = voice.name.substringAfter("-x-", voice.name).substringBefore("-").uppercase(Locale.US)
        return "Suara ${index + 1} ($mode • $shortId)"
    }

    private fun getLangLabel(tag: String): String =
        languages.firstOrNull { it.tag == tag }?.label ?: tag

    private fun showLanguageDialog() {
        val labels = languages.map { it.label }.toTypedArray()
        val currentIdx = languages.indexOfFirst { it.tag == selectedLangTag }.coerceAtLeast(0)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Pilih Bahasa")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                selectedLangTag = languages[which].tag
                selectedVoiceName = null
                if (isTtsReady) applyTtsLanguage()
                dialog.dismiss()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showVoiceDialog() {
        if (!isTtsReady || availableVoices.isEmpty()) {
            toast("Belum ada daftar suara tambahan untuk bahasa ini di HP.")
            return
        }
        val labels = availableVoices.mapIndexed { idx, v -> formatVoiceLabel(v, idx) }.toTypedArray()
        val currentIdx = availableVoices.indexOfFirst { it.name == selectedVoiceName }.coerceAtLeast(0)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Pilih Suara (${getLangLabel(selectedLangTag)})")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                val picked = availableVoices[which]
                selectedVoiceName = picked.name
                try { tts.voice = picked } catch (_: Exception) {}
                tvVoiceValue.text = formatVoiceLabel(picked, which)
                dialog.dismiss()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showPresetDialog() {
        val labels = presets.map { "${it.name} (${it.rate}x / pitch ${it.pitch}x)" }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Pilih Gaya & Nada")
            .setSingleChoiceItems(labels, selectedPresetIndex) { dialog, which ->
                applyPreset(which, fillSample = false)
                dialog.dismiss()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun applyPreset(index: Int, fillSample: Boolean) {
        selectedPresetIndex = index.coerceIn(0, presets.lastIndex)
        val p = presets[selectedPresetIndex]
        speechRate = p.rate
        speechPitch = p.pitch
        pauseMs = p.pauseMs
        tvPresetValue.text = p.name
        syncSlidersToState()
        if (fillSample) {
            val sample = if (selectedLangTag.startsWith("id")) p.sampleId else p.sampleEn
            etInput.setText(sample)
            etInput.setSelection(sample.length)
            toast("Contoh \"${p.name}\" diterapkan.")
        }
    }

    private fun syncSlidersToState() {
        sbSpeed.progress = ((speechRate - 0.5f) * 10f).toInt().coerceIn(0, sbSpeed.max)
        sbPitch.progress = ((speechPitch - 0.5f) * 10f).toInt().coerceIn(0, sbPitch.max)
        sbVolume.progress = ((speechVolume * 100f - 10f) / 10f).toInt().coerceIn(0, sbVolume.max)
        sbPause.progress = (pauseMs / 100).coerceIn(0, sbPause.max)
        val spdText = String.format(Locale.US, "%.1fx", speechRate)
        tvSpeedVal.text = spdText
        tvSpeedBadge.text = spdText
        tvPitchVal.text = String.format(Locale.US, "%.1fx", speechPitch)
        tvVolumeVal.text = "${(speechVolume * 100f).toInt()}%"
        tvPauseVal.text = String.format(Locale.US, "%.1fs", pauseMs / 1000f)
    }

    private fun togglePlayStop() {
        if (isSpeaking) stopSpeaking(manual = true)
        else speakText(etInput.text.toString().trim())
    }

    private fun speakText(rawText: String) {
        if (!isTtsReady) {
            toast("Mesin suara belum siap, tunggu sebentar.")
            return
        }
        val text = rawText.trim()
        if (text.isEmpty()) {
            toast("Masukkan teks terlebih dahulu.")
            return
        }
        if (isExportingWav) {
            toast("Tunggu proses ekspor .WAV selesai.")
            return
        }

        lastPlaybackText = text
        saveProject("TTS", text)
        tts.stop()
        tts.setSpeechRate(speechRate)
        tts.setPitch(speechPitch)
        applyActiveVoiceOnly()

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, speechVolume)
        }
        val parts = if (pauseMs > 0) splitSentences(text) else chunkForTts(text)
        val token = System.currentTimeMillis()
        lastPlaybackUtteranceId = "play_${token}_${parts.lastIndex}"

        parts.forEachIndexed { idx, chunk ->
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts.speak(chunk, mode, params, "play_${token}_$idx")
            if (pauseMs > 0 && idx < parts.lastIndex) {
                tts.playSilentUtterance(pauseMs.toLong(), TextToSpeech.QUEUE_ADD, "sil_${token}_$idx")
            }
        }

        isSpeaking = true
        playbackStartMs = System.currentTimeMillis()
        playbackEstDurationMs = estimateDurationMs(text, speechRate, parts.size, pauseMs)
        centerPlayGlyph.setGlyph("stop")
        bottomPlayGlyph.setGlyph("stop")
        waveformView.setAnimating(true)
        setBottomStatus("Sedang membacakan teks...", C_MAGENTA)
        mainHandler.removeCallbacks(animTick)
        mainHandler.post(animTick)
    }

    private fun stopSpeaking(manual: Boolean) {
        if (!::tts.isInitialized) return
        lastPlaybackUtteranceId = null
        tts.stop()
        onPlaybackFinished(if (manual) "Pembacaan dihentikan" else "Siap digunakan!", C_GREEN)
    }

    private fun onPlaybackFinished(statusText: String = "Selesai membacakan • Siap!", dotColor: Int = C_GREEN) {
        isSpeaking = false
        mainHandler.removeCallbacks(animTick)
        waveformView.setAnimating(false)
        centerPlayGlyph.setGlyph("play")
        bottomPlayGlyph.setGlyph("play")
        progressLine.setProgress(if (statusText.startsWith("Selesai")) 1f else 0f)
        val est = formatShortTime(playbackEstDurationMs.coerceAtLeast(1000L))
        if (statusText.startsWith("Selesai")) {
            tvPreviewTimer.text = "$est / $est"
            tvBottomTimer.text = "$est / $est"
        }
        setBottomStatus(statusText, dotColor)
    }

    private fun applyActiveVoiceOnly() {
        val v = availableVoices.firstOrNull { it.name == selectedVoiceName }
        if (v != null) {
            try { tts.voice = v } catch (_: Exception) {}
        }
    }

    // ---------- Export Audio & Files ----------

    private fun exportWav() {
        if (!isTtsReady) {
            toast("Mesin suara belum siap.")
            return
        }
        val text = etInput.text.toString().trim()
        if (text.isEmpty()) {
            toast("Masukkan teks dulu sebelum ekspor .WAV.")
            return
        }
        if (isExportingWav) {
            toast("Sedang membuat file .WAV...")
            return
        }
        val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(1000)
        if (text.length > maxLen) {
            toast("Teks terlalu panjang untuk 1 file WAV (maks $maxLen karakter).")
            return
        }

        stopSpeaking(manual = false)
        saveProject("TTS", text)

        tts.setSpeechRate(speechRate)
        tts.setPitch(speechPitch)
        applyActiveVoiceOnly()

        val name = "SuaraLab_${timestampSlug()}.wav"
        val tempFile = File(cacheDir, name)
        val uid = "wav_${System.currentTimeMillis()}"
        pendingWavFile = tempFile
        pendingWavName = name
        pendingWavUtteranceId = uid
        isExportingWav = true

        setBottomStatus("Merender file .WAV...", C_BLUE)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, speechVolume)
        }
        val res = tts.synthesizeToFile(text, params, tempFile, uid)
        if (res != TextToSpeech.SUCCESS) {
            isExportingWav = false
            pendingWavUtteranceId = null
            tempFile.delete()
            setBottomStatus("Gagal merender .WAV", C_RED)
            toast("Gagal memulai ekspor .WAV.")
        }
    }

    private fun finalizeWavExport() {
        val src = pendingWavFile
        val name = pendingWavName
        pendingWavUtteranceId = null
        pendingWavFile = null

        Thread {
            val savedPath = if (src != null && src.exists() && src.length() > 44L) {
                val res = saveFileToDownloads(src, name, "audio/wav")
                src.delete()
                res
            } else {
                src?.delete()
                null
            }
            runOnUiThread {
                isExportingWav = false
                if (savedPath != null) {
                    setBottomStatus("Tersimpan: $name", C_GREEN)
                    toast("WAV tersimpan di:\n$savedPath")
                } else {
                    setBottomStatus("Gagal menyimpan .WAV", C_RED)
                    toast("File audio kosong atau gagal disimpan.")
                }
            }
        }.start()
    }

    private fun exportTtsText(format: String) {
        val text = etInput.text.toString().trim()
        if (text.isEmpty()) {
            toast("Masukkan teks terlebih dahulu.")
            return
        }
        val segs = buildSegmentsFromText(text)
        val content = when (format) {
            "srt" -> buildSrt(segs)
            else -> text
        }
        val mime = if (format == "srt") "application/x-subrip" else "text/plain"
        val name = "SuaraLab_TTS_${timestampSlug()}.$format"
        saveTextToDownloads(content, name, mime)
    }

    private fun exportTranscript(format: String) {
        val text = etTranscript.text.toString().trim()
        if (text.isEmpty()) {
            toast("Belum ada teks transkrip untuk diekspor.")
            return
        }
        val joined = transcriptSegments.joinToString(" ") { it.text }.trim()
        val segs = if (transcriptSegments.isNotEmpty() && joined == text) {
            transcriptSegments.toList()
        } else {
            buildSegmentsFromText(text)
        }
        val (content, mime) = when (format) {
            "json" -> buildJson(segs) to "application/json"
            "srt" -> buildSrt(segs) to "application/x-subrip"
            "vtt" -> buildVtt(segs) to "text/vtt"
            else -> text to "text/plain"
        }
        val name = "SuaraLab_Transkrip_${timestampSlug()}.$format"
        saveTextToDownloads(content, name, mime)
    }

    private fun saveTextToDownloads(content: String, displayName: String, mimeType: String) {
        val temp = File(cacheDir, displayName)
        try {
            FileOutputStream(temp).use { it.write(content.toByteArray(Charsets.UTF_8)) }
            val savedPath = saveFileToDownloads(temp, displayName, mimeType)
            temp.delete()
            if (savedPath != null) {
                setBottomStatus("Tersimpan: $displayName", C_GREEN)
                toast("File tersimpan di:\n$savedPath")
            } else {
                toast("Gagal menyimpan file $displayName.")
            }
        } catch (_: Exception) {
            temp.delete()
            toast("Terjadi kesalahan saat menyimpan file.")
        }
    }

    private fun saveFileToDownloads(source: File, displayName: String, mimeType: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SuaraLab")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                val out = contentResolver.openOutputStream(uri)
                if (out == null) {
                    contentResolver.delete(uri, null, null)
                    return null
                }
                out.use { output ->
                    FileInputStream(source).use { input ->
                        input.copyTo(output, 8192)
                    }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                "Downloads/SuaraLab/$displayName"
            } else {
                val dir = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "SuaraLab")
                if (!dir.exists()) dir.mkdirs()
                val dest = File(dir, displayName)
                FileInputStream(source).use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output, 8192)
                    }
                }
                dest.absolutePath
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---------- Speech to Text ----------

    private fun startSpeechToText() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLangTag)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (selectedLangTag.startsWith("id")) "Silakan bicara sekarang..." else "Speak now..."
            )
        }
        try {
            startActivityForResult(intent, REQUEST_CODE_STT)
        } catch (_: ActivityNotFoundException) {
            toast("Aktifkan Layanan Suara Google di Pengaturan HP.")
            setBottomStatus("Layanan STT tidak ditemukan", C_ORANGE)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_STT && resultCode == RESULT_OK && data != null) {
            val resultText = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
            if (!resultText.isNullOrEmpty()) {
                val startMs = transcriptSegments.lastOrNull()?.endMs ?: 0L
                val durMs = estimateDurationMs(resultText, 1.0f, 1, 0)
                transcriptSegments.add(TranscriptSegment(resultText, startMs, startMs + durMs))

                val current = etTranscript.text.toString().trim()
                val updated = if (current.isEmpty()) resultText else "$current $resultText"
                etTranscript.setText(updated)
                etTranscript.setSelection(updated.length)
                updateSegmentInfo()
                saveProject("STT", updated)
                setBottomStatus("Transkrip ditambahkan!", C_GREEN)
            }
        }
    }

    private fun updateSegmentInfo() {
        val count = transcriptSegments.size
        tvSegmentInfo.text = "$count segmen"
    }

    // ---------- Subtitle & Formatting ----------

    private fun splitSentences(text: String): List<String> {
        val raw = text.split(Regex("(?<=[.!?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        for (item in raw) {
            if (item.length <= 2500) {
                result.add(item)
            } else {
                var i = 0
                while (i < item.length) {
                    val end = (i + 2500).coerceAtMost(item.length)
                    result.add(item.substring(i, end))
                    i = end
                }
            }
        }
        return if (result.isEmpty() && text.isNotBlank()) listOf(text.trim()) else result
    }

    private fun chunkForTts(text: String): List<String> {
        if (text.length <= 2800) return listOf(text)
        return splitSentences(text)
    }

    private fun buildSegmentsFromText(text: String): List<TranscriptSegment> {
        val parts = splitSentences(text)
        val out = mutableListOf<TranscriptSegment>()
        var cursor = 0L
        for (p in parts) {
            val dur = estimateDurationMs(p, speechRate, 1, 0)
            out.add(TranscriptSegment(p, cursor, cursor + dur))
            cursor += dur + pauseMs.toLong()
        }
        return out
    }

    private fun buildSrt(segs: List<TranscriptSegment>): String {
        val sb = StringBuilder()
        segs.forEachIndexed { idx, s ->
            sb.append(idx + 1).append('\n')
            sb.append(formatSubtitleTime(s.startMs, ',')).append(" --> ").append(formatSubtitleTime(s.endMs, ',')).append('\n')
            sb.append(s.text).append("\n\n")
        }
        return sb.toString()
    }

    private fun buildVtt(segs: List<TranscriptSegment>): String {
        val sb = StringBuilder("WEBVTT\n\n")
        segs.forEach { s ->
            sb.append(formatSubtitleTime(s.startMs, '.')).append(" --> ").append(formatSubtitleTime(s.endMs, '.')).append('\n')
            sb.append(s.text).append("\n\n")
        }
        return sb.toString()
    }

    private fun buildJson(segs: List<TranscriptSegment>): String {
        val arr = JSONArray()
        segs.forEachIndexed { idx, s ->
            arr.put(JSONObject().apply {
                put("index", idx + 1)
                put("start", formatSubtitleTime(s.startMs, '.'))
                put("end", formatSubtitleTime(s.endMs, '.'))
                put("text", s.text)
            })
        }
        return JSONObject().apply {
            put("app", "SuaraLab Studio")
            put("language", selectedLangTag)
            put("created_at", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            put("segments", arr)
        }.toString(2)
    }

    private fun estimateDurationMs(text: String, rate: Float, partCount: Int, gapMs: Int): Long {
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(1)
        val speakMs = ((words / (2.35f * rate.coerceAtLeast(0.5f))) * 1000f).toLong()
        val gapTotal = ((partCount - 1).coerceAtLeast(0) * gapMs).toLong()
        return (speakMs + gapTotal).coerceAtLeast(1200L)
    }

    private fun formatShortTime(ms: Long): String {
        val sec = (ms / 1000L).coerceAtLeast(0L)
        return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
    }

    private fun formatSubtitleTime(ms: Long, sep: Char): String {
        val safe = ms.coerceAtLeast(0L)
        val h = safe / 3600000L
        val m = (safe % 3600000L) / 60000L
        val s = (safe % 60000L) / 1000L
        val rem = safe % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", h, m, s, sep, rem)
    }

    private fun timestampSlug(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun roundTenth(v: Float): Float =
        kotlin.math.round(v * 10f) / 10f

    // ---------- Projects Storage ----------

    private fun saveProject(type: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val existingIdx = projects.indexOfFirst { it.type == type && it.text == clean }
        if (existingIdx >= 0) projects.removeAt(existingIdx)

        val title = if (clean.length > 34) clean.take(34) + "…" else clean
        val item = ProjectItem(
            id = "p_${System.currentTimeMillis()}",
            type = type,
            title = title,
            text = clean,
            langTag = selectedLangTag,
            presetIndex = selectedPresetIndex,
            rate = speechRate,
            pitch = speechPitch,
            volume = speechVolume,
            pauseMs = pauseMs,
            timeLabel = SimpleDateFormat("dd MMM • HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        )
        projects.add(0, item)
        while (projects.size > MAX_PROJECTS) projects.removeAt(projects.lastIndex)
        persistProjects()
        updateBottomMeta()
        if (activeTab == 2) renderProjects()
    }

    private fun persistProjects() {
        val arr = JSONArray()
        projects.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("type", p.type)
                put("title", p.title)
                put("text", p.text)
                put("langTag", p.langTag)
                put("presetIndex", p.presetIndex)
                put("rate", p.rate.toDouble())
                put("pitch", p.pitch.toDouble())
                put("volume", p.volume.toDouble())
                put("pauseMs", p.pauseMs)
                put("timeLabel", p.timeLabel)
            })
        }
        prefs.edit().putString(KEY_PROJECTS, arr.toString()).apply()
    }

    private fun loadProjects() {
        projects.clear()
        val raw = prefs.getString(KEY_PROJECTS, null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                projects.add(
                    ProjectItem(
                        id = o.optString("id", "p_$i"),
                        type = o.optString("type", "TTS"),
                        title = o.optString("title", "Project"),
                        text = o.optString("text", ""),
                        langTag = o.optString("langTag", "id-ID"),
                        presetIndex = o.optInt("presetIndex", 0),
                        rate = o.optDouble("rate", 1.0).toFloat(),
                        pitch = o.optDouble("pitch", 1.0).toFloat(),
                        volume = o.optDouble("volume", 1.0).toFloat(),
                        pauseMs = o.optInt("pauseMs", 0),
                        timeLabel = o.optString("timeLabel", "-")
                    )
                )
            }
        } catch (_: Exception) {
            projects.clear()
        }
    }

    private fun renderProjects() {
        if (!::projectListContainer.isInitialized) return
        projectListContainer.removeAllViews()
        tvProjectHeaderInfo.text = "${projects.size} project tersimpan di HP"

        if (projects.isEmpty()) {
            projectListContainer.addView(TextView(this).apply {
                text = "Belum ada project tersimpan.\nTekan \"Hasilkan Suara\" atau rekam Transkrip untuk menyimpan riwayat otomatis."
                textSize = 12.5f
                setTextColor(C_TEXT_DIM)
                gravity = Gravity.CENTER
                background = solidBox(C_FIELD, 14f, C_BORDER, 1f, 5f, 5f)
                setPadding(dp(16), dp(24), dp(16), dp(24))
            })
            return
        }

        projects.forEach { item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = solidBox(C_FIELD, 14f, C_BORDER_STRONG, 1f)
                setPadding(dp(12), dp(11), dp(12), dp(11))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }

                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(TextView(this@MainActivity).apply {
                        text = item.type
                        textSize = 9.5f
                        setTextColor(Color.WHITE)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(7), dp(2), dp(7), dp(2))
                        background = solidBox(if (item.type == "TTS") C_PURPLE else C_BLUE, 7f)
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { rightMargin = dp(7) }
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = "${getLangLabel(item.langTag)} • ${item.timeLabel}"
                        textSize = 11f
                        setTextColor(C_TEXT_DIM)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                })

                addView(TextView(this@MainActivity).apply {
                    text = item.title
                    textSize = 13.5f
                    setTextColor(C_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, dp(6), 0, dp(8))
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })

                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(makeChipButton("Buka", C_SURFACE_ALT, C_VIOLET, C_ACCENT_SOFT) {
                        openProject(item)
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) }
                    })
                    addView(makeChipButton("Hapus", Color.parseColor("#2A121D"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5")) {
                        projects.removeAll { it.id == item.id }
                        persistProjects()
                        renderProjects()
                        updateBottomMeta()
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f)
                    })
                })
            }
            projectListContainer.addView(card)
        }
    }

    private fun openProject(item: ProjectItem) {
        selectedLangTag = item.langTag
        if (item.type == "STT") {
            etTranscript.setText(item.text)
            transcriptSegments.clear()
            transcriptSegments.addAll(buildSegmentsFromText(item.text))
            updateSegmentInfo()
            if (isTtsReady) applyTtsLanguage()
            switchTab(1)
            toast("Transkrip dibuka!")
        } else {
            selectedPresetIndex = item.presetIndex.coerceIn(0, presets.lastIndex)
            speechRate = item.rate
            speechPitch = item.pitch
            speechVolume = item.volume
            pauseMs = item.pauseMs
            tvPresetValue.text = presets[selectedPresetIndex].name
            etInput.setText(item.text)
            etInput.setSelection(item.text.length)
            syncSlidersToState()
            if (isTtsReady) applyTtsLanguage()
            switchTab(0)
            toast("Project TTS dibuka!")
        }
    }

    // ---------- Helpers ----------

    private fun updateCharCounter() {
        val len = etInput.text?.length ?: 0
        tvCharCount.text = "$len / $MAX_TEXT_LEN"
    }

    private fun updateBottomMeta() {
        val label = "${projects.size} Project"
        if (::tvHeaderCount.isInitialized) tvHeaderCount.text = label
        if (::tvBottomMeta.isInitialized) {
            tvBottomMeta.text = "Mode Offline • ${projects.size} project tersimpan"
        }
    }

    private fun setBottomStatus(message: String, dotColor: Int) {
        tvBottomStatus.text = message
        statusDot.background = solidBox(dotColor, 6f)
    }

    private fun copyText(text: String) {
        if (text.isBlank()) {
            toast("Tidak ada teks untuk disalin.")
            return
        }
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("SuaraLab", text))
        toast("Teks disalin!")
    }

    private fun pasteToInput() {
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val pasted = cb.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        if (pasted.isNullOrBlank()) {
            toast("Clipboard kosong.")
            return
        }
        val current = etInput.text.toString()
        val combined = (if (current.isBlank()) pasted else "$current $pasted").take(MAX_TEXT_LEN)
        etInput.setText(combined)
        etInput.setSelection(combined.length)
        toast("Teks ditempel!")
    }

    private fun sharePlainText(text: String) {
        if (text.isBlank()) {
            toast("Tidak ada teks untuk dibagikan.")
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, "Bagikan Teks"))
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onPause() {
        mainHandler.removeCallbacks(animTick)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (isSpeaking) mainHandler.post(animTick)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        super.onDestroy()
    }

    // ---------- Custom Drawn Studio Views ----------

    private class LogoMarkView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var bgShader: LinearGradient? = null

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            bgShader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(Color.parseColor("#6D28D9"), Color.parseColor("#D946EF")),
                null, Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            paint.shader = bgShader
            rect.set(0f, 0f, w, h)
            canvas.drawRoundRect(rect, w * 0.28f, h * 0.28f, paint)

            paint.shader = null
            paint.color = Color.WHITE
            val heights = floatArrayOf(0.28f, 0.50f, 0.66f, 0.44f, 0.25f)
            val barW = w * 0.085f
            val gap = w * 0.065f
            val totalW = heights.size * barW + (heights.size - 1) * gap
            var x = (w - totalW) / 2f
            for (ratio in heights) {
                val bh = h * ratio
                val top = (h - bh) / 2f
                rect.set(x, top, x + barW, top + bh)
                canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
                x += barW + gap
            }
        }
    }

    private class HeroBackdropView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()

            // Soft glowing ambient orbs
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#2A D946EF".replace(" ", ""))
            canvas.drawCircle(w * 0.80f, h * 0.50f, h * 0.65f, paint)
            paint.color = Color.parseColor("#226D28D9")
            canvas.drawCircle(w * 0.22f, h * 0.15f, h * 0.70f, paint)

            // Studio equalizer bars on right side
            val barXStart = w * 0.67f
            val barCount = 12
            val barW = w * 0.011f
            val step = w * 0.025f
            val profile = floatArrayOf(0.22f, 0.36f, 0.54f, 0.32f, 0.18f, 0.0f, 0.0f, 0.22f, 0.48f, 0.62f, 0.35f, 0.20f)
            for (i in 0 until barCount) {
                val r = profile[i]
                if (r <= 0f) continue
                val bh = h * r
                val x = barXStart + i * step
                val top = (h - bh) / 2f
                paint.color = if (i % 2 == 0) Color.parseColor("#88C084FC") else Color.parseColor("#70EC4899")
                rect.set(x, top, x + barW, top + bh)
                canvas.drawRoundRect(rect, barW, barW, paint)
            }

            // Stylized studio microphone silhouette
            val cx = w * 0.82f
            val cy = h * 0.44f
            val mw = h * 0.24f
            val mh = h * 0.40f
            paint.color = Color.parseColor("#55E9D5FF")
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = h * 0.032f
            rect.set(cx - mw * 0.85f, cy - mh * 0.05f, cx + mw * 0.85f, cy + mh * 0.72f)
            canvas.drawArc(rect, 0f, 180f, false, paint)
            canvas.drawLine(cx, cy + mh * 0.72f, cx, cy + mh * 0.96f, paint)
            canvas.drawLine(cx - mw * 0.52f, cy + mh * 0.96f, cx + mw * 0.52f, cy + mh * 0.96f, paint)

            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#66DDD6FE")
            rect.set(cx - mw * 0.50f, cy - mh * 0.50f, cx + mw * 0.50f, cy + mh * 0.52f)
            canvas.drawRoundRect(rect, mw * 0.50f, mw * 0.50f, paint)

            paint.color = Color.parseColor("#333B0764")
            for (line in -2..2) {
                val ly = cy + line * (mh * 0.11f)
                canvas.drawRect(cx - mw * 0.34f, ly, cx + mw * 0.34f, ly + h * 0.018f, paint)
            }
        }
    }

    private class WaveformView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var phase = 0f
        private var animating = false

        fun setAnimating(active: Boolean) {
            animating = active
            if (!active) phase = 0f
            invalidate()
        }

        fun advance() {
            phase += 0.42f
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val density = resources.displayMetrics.density
            val centerGap = 44f * density

            // Halo glow rings behind play button
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * density
            paint.color = Color.parseColor(if (animating) "#66C084FC" else "#338B5CF6")
            canvas.drawCircle(cx, h / 2f, 40f * density, paint)

            val barsPerSide = 13
            val barW = 3.2f * density
            val step = ((w / 2f) - centerGap - 6f * density) / barsPerSide.coerceAtLeast(1)
            paint.style = Paint.Style.FILL

            for (i in 0 until barsPerSide) {
                val distRatio = 1f - (i.toFloat() / barsPerSide.toFloat())
                val baseAmp = 0.16f + 0.38f * distRatio
                val wave = if (animating) {
                    val s = abs(sin(phase + i * 0.58f))
                    (0.18f + s * 0.68f) * (0.55f + 0.45f * distRatio)
                } else {
                    baseAmp * (0.55f + 0.45f * abs(sin(i * 0.9f)))
                }
                val bh = (h * wave).coerceAtLeast(6f * density)
                val top = (h - bh) / 2f

                paint.color = if (i % 3 == 0) {
                    Color.parseColor(if (animating) "#D946EF" else "#6D28D9")
                } else {
                    Color.parseColor(if (animating) "#A78BFA" else "#4C1D95")
                }

                val leftX = cx - centerGap - i * step - barW
                rect.set(leftX, top, leftX + barW, top + bh)
                canvas.drawRoundRect(rect, barW, barW, paint)

                val rightX = cx + centerGap + i * step
                rect.set(rightX, top, rightX + barW, top + bh)
                canvas.drawRoundRect(rect, barW, barW, paint)
            }
        }
    }

    private class ProgressLineView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var progress = 0f

        fun setProgress(value: Float) {
            progress = value.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val cy = h / 2f
            val density = resources.displayMetrics.density
            val trackH = 4f * density
            val thumbR = 6f * density

            paint.color = Color.parseColor("#2A234E")
            rect.set(thumbR, cy - trackH / 2f, w - thumbR, cy + trackH / 2f)
            canvas.drawRoundRect(rect, trackH, trackH, paint)

            val fillEnd = thumbR + (w - thumbR * 2f) * progress
            paint.color = Color.parseColor("#A855F7")
            rect.set(thumbR, cy - trackH / 2f, fillEnd, cy + trackH / 2f)
            canvas.drawRoundRect(rect, trackH, trackH, paint)

            paint.color = Color.parseColor("#E879F9")
            canvas.drawCircle(fillEnd, cy, thumbR, paint)
        }
    }

    private class GlyphView(
        context: Context,
        private var glyph: String,
        private val tint: Int
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val rect = RectF()

        fun setGlyph(newGlyph: String) {
            if (glyph != newGlyph) {
                glyph = newGlyph
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val stroke = (minOf(w, h) * 0.12f).coerceAtLeast(1.8f)
            paint.color = tint
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeWidth = stroke
            path.reset()

            when (glyph) {
                "play" -> {
                    paint.style = Paint.Style.FILL
                    path.moveTo(w * 0.24f, h * 0.15f)
                    path.lineTo(w * 0.86f, h * 0.50f)
                    path.lineTo(w * 0.24f, h * 0.85f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                "stop" -> {
                    paint.style = Paint.Style.FILL
                    rect.set(w * 0.20f, h * 0.20f, w * 0.80f, h * 0.80f)
                    canvas.drawRoundRect(rect, w * 0.14f, h * 0.14f, paint)
                }
                "wave" -> {
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(w * 0.16f, h * 0.42f, w * 0.16f, h * 0.58f, paint)
                    canvas.drawLine(w * 0.38f, h * 0.24f, w * 0.38f, h * 0.76f, paint)
                    canvas.drawLine(w * 0.62f, h * 0.16f, w * 0.62f, h * 0.84f, paint)
                    canvas.drawLine(w * 0.84f, h * 0.34f, w * 0.84f, h * 0.66f, paint)
                }
                "mic" -> {
                    paint.style = Paint.Style.FILL
                    rect.set(w * 0.33f, h * 0.10f, w * 0.67f, h * 0.58f)
                    canvas.drawRoundRect(rect, w * 0.17f, w * 0.17f, paint)
                    paint.style = Paint.Style.STROKE
                    rect.set(w * 0.20f, h * 0.32f, w * 0.80f, h * 0.74f)
                    canvas.drawArc(rect, 0f, 180f, false, paint)
                    canvas.drawLine(w * 0.50f, h * 0.74f, w * 0.50f, h * 0.90f, paint)
                    canvas.drawLine(w * 0.32f, h * 0.90f, w * 0.68f, h * 0.90f, paint)
                }
                "download" -> {
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(w * 0.50f, h * 0.16f, w * 0.50f, h * 0.66f, paint)
                    path.moveTo(w * 0.28f, h * 0.48f)
                    path.lineTo(w * 0.50f, h * 0.70f)
                    path.lineTo(w * 0.72f, h * 0.48f)
                    canvas.drawPath(path, paint)
                    canvas.drawLine(w * 0.20f, h * 0.84f, w * 0.80f, h * 0.84f, paint)
                }
                "doc" -> {
                    paint.style = Paint.Style.STROKE
                    rect.set(w * 0.20f, h * 0.12f, w * 0.80f, h * 0.88f)
                    canvas.drawRoundRect(rect, w * 0.10f, h * 0.10f, paint)
                    canvas.drawLine(w * 0.34f, h * 0.36f, w * 0.66f, h * 0.36f, paint)
                    canvas.drawLine(w * 0.34f, h * 0.54f, w * 0.66f, h * 0.54f, paint)
                    canvas.drawLine(w * 0.34f, h * 0.70f, w * 0.54f, h * 0.70f, paint)
                }
                "folder" -> {
                    paint.style = Paint.Style.STROKE
                    path.moveTo(w * 0.14f, h * 0.26f)
                    path.lineTo(w * 0.42f, h * 0.26f)
                    path.lineTo(w * 0.52f, h * 0.38f)
                    path.lineTo(w * 0.86f, h * 0.38f)
                    path.lineTo(w * 0.86f, h * 0.80f)
                    path.lineTo(w * 0.14f, h * 0.80f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                "sliders" -> {
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(w * 0.16f, h * 0.28f, w * 0.84f, h * 0.28f, paint)
                    canvas.drawLine(w * 0.16f, h * 0.52f, w * 0.84f, h * 0.52f, paint)
                    canvas.drawLine(w * 0.16f, h * 0.76f, w * 0.84f, h * 0.76f, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(w * 0.36f, h * 0.28f, w * 0.10f, paint)
                    canvas.drawCircle(w * 0.66f, h * 0.52f, w * 0.10f, paint)
                    canvas.drawCircle(w * 0.44f, h * 0.76f, w * 0.10f, paint)
                }
                "volume" -> {
                    paint.style = Paint.Style.FILL
                    path.moveTo(w * 0.14f, h * 0.38f)
                    path.lineTo(w * 0.34f, h * 0.38f)
                    path.lineTo(w * 0.56f, h * 0.18f)
                    path.lineTo(w * 0.56f, h * 0.82f)
                    path.lineTo(w * 0.34f, h * 0.62f)
                    path.lineTo(w * 0.14f, h * 0.62f)
                    path.close()
                    canvas.drawPath(path, paint)
                    paint.style = Paint.Style.STROKE
                    rect.set(w * 0.48f, h * 0.28f, w * 0.78f, h * 0.72f)
                    canvas.drawArc(rect, -55f, 110f, false, paint)
                    rect.set(w * 0.42f, h * 0.16f, w * 0.90f, h * 0.84f)
                    canvas.drawArc(rect, -55f, 110f, false, paint)
                }
                "share" -> {
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(w * 0.28f, h * 0.50f, w * 0.72f, h * 0.24f, paint)
                    canvas.drawLine(w * 0.28f, h * 0.50f, w * 0.72f, h * 0.76f, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(w * 0.26f, h * 0.50f, w * 0.11f, paint)
                    canvas.drawCircle(w * 0.74f, h * 0.24f, w * 0.11f, paint)
                    canvas.drawCircle(w * 0.74f, h * 0.76f, w * 0.11f, paint)
                }
                "sparkle" -> {
                    paint.style = Paint.Style.FILL
                    path.moveTo(w * 0.50f, h * 0.08f)
                    path.lineTo(w * 0.60f, h * 0.40f)
                    path.lineTo(w * 0.92f, h * 0.50f)
                    path.lineTo(w * 0.60f, h * 0.60f)
                    path.lineTo(w * 0.50f, h * 0.92f)
                    path.lineTo(w * 0.40f, h * 0.60f)
                    path.lineTo(w * 0.08f, h * 0.50f)
                    path.lineTo(w * 0.40f, h * 0.40f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                "swap" -> {
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(w * 0.18f, h * 0.36f, w * 0.80f, h * 0.36f, paint)
                    path.moveTo(w * 0.62f, h * 0.20f)
                    path.lineTo(w * 0.80f, h * 0.36f)
                    path.lineTo(w * 0.62f, h * 0.52f)
                    canvas.drawPath(path, paint)
                    path.reset()
                    canvas.drawLine(w * 0.82f, h * 0.64f, w * 0.20f, h * 0.64f, paint)
                    path.moveTo(w * 0.38f, h * 0.48f)
                    path.lineTo(w * 0.20f, h * 0.64f)
                    path.lineTo(w * 0.38f, h * 0.80f)
                    canvas.drawPath(path, paint)
                }
                "plus" -> {
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(w * 0.20f, h * 0.50f, w * 0.80f, h * 0.50f, paint)
                    canvas.drawLine(w * 0.50f, h * 0.20f, w * 0.50f, h * 0.80f, paint)
                }
                "minus" -> {
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(w * 0.20f, h * 0.50f, w * 0.80f, h * 0.50f, paint)
                }
            }
        }
    }
}
