package com.pemula.suara

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var selectedLangTag = "id-ID"
    private var speechRate = 1.0f
    private var speechPitch = 1.0f

    private lateinit var etInput: EditText
    private lateinit var tvStatus: TextView
    private lateinit var tvLangBadge: TextView
    private lateinit var tvSpeedLabel: TextView
    private lateinit var tvPitchLabel: TextView

    companion object {
        private const val REQUEST_CODE_STT = 1001
        private val C_BG = Color.parseColor("#0B081B")
        private val C_CARD = Color.parseColor("#16122B")
        private val C_FIELD = Color.parseColor("#0F0C20")
        private val C_PURPLE = Color.parseColor("#7C3AED")
        private val C_MAGENTA = Color.parseColor("#D946EF")
        private val C_TEXT = Color.parseColor("#F8FAFC")
        private val C_DIM = Color.parseColor("#94A3B8")
        private val C_GREEN = Color.parseColor("#10B981")
        private val C_RED = Color.parseColor("#EF4444")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            window.statusBarColor = C_BG
            window.navigationBarColor = C_BG
            setContentView(buildUi())

            // Inisialisasi TTS secara aman
            tts = TextToSpeech(this, this)
        } catch (e: Throwable) {
            val tv = TextView(this).apply {
                text = "ERROR:\n${e::class.java.simpleName}: ${e.message}"
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.BLACK)
                setPadding(40, 80, 40, 40)
            }
            setContentView(ScrollView(this).apply { addView(tv) })
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun roundedBg(color: Int, radiusDp: Float, strokeColor: Int = 0): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * resources.displayMetrics.density
            if (strokeColor != 0) setStroke(dp(1), strokeColor)
        }
    }

    private fun buildUi(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(C_BG)
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(24))
        }

        // Header
        root.addView(TextView(this).apply {
            text = "SuaraKu Studio"
            textSize = 24f
            setTextColor(C_TEXT)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Text to Speech & Speech to Text"
            textSize = 13f
            setTextColor(C_DIM)
            setPadding(0, dp(2), 0, dp(16))
        })

        // Status Card
        tvStatus = TextView(this).apply {
            text = "⏳ Menyiapkan mesin suara..."
            textSize = 13f
            setTextColor(C_TEXT)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = roundedBg(C_CARD, 12f, Color.parseColor("#2E2654"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        root.addView(tvStatus)

        // Editor Card
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = roundedBg(C_CARD, 16f, Color.parseColor("#2E2654"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        topRow.addView(TextView(this).apply {
            text = "Masukkan Teks"
            textSize = 14f
            setTextColor(C_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })

        tvLangBadge = TextView(this).apply {
            text = "🇮🇩 Indonesia (ganti)"
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = roundedBg(Color.parseColor("#2A2250"), 12f, C_PURPLE)
            setOnClickListener { toggleLanguage() }
        }
        topRow.addView(tvLangBadge)
        card.addView(topRow)

        etInput = EditText(this).apply {
            hint = "Ketik teks yang ingin diubah menjadi suara..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(C_TEXT)
            textSize = 15f
            minLines = 5
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = roundedBg(C_FIELD, 12f, Color.parseColor("#3B2F6B"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        card.addView(etInput)

        // Utility buttons row
        val utilRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        utilRow.addView(makeSmallBtn("Salin") { copyText() })
        utilRow.addView(makeSmallBtn("Tempel") { pasteText() })
        utilRow.addView(makeSmallBtn("Mic STT") { startStt() })
        utilRow.addView(makeSmallBtn("Hapus") { etInput.setText("") })
        card.addView(utilRow)

        // Play & Stop Buttons
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val btnPlay = Button(this).apply {
            text = "▶ Hasilkan Suara"
            setTextColor(Color.WHITE)
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(C_PURPLE, C_MAGENTA)
            ).apply { cornerRadius = dp(12).toFloat() }
            setOnClickListener { speakText() }
        }
        val btnStop = Button(this).apply {
            text = "■ Stop"
            setTextColor(Color.WHITE)
            isAllCaps = false
            textSize = 14f
            background = roundedBg(Color.parseColor("#3F1D2E"), 12f, C_RED)
            setOnClickListener {
                tts?.stop()
                tvStatus.text = "■ Suara dihentikan"
            }
        }

        actionRow.addView(btnPlay, LinearLayout.LayoutParams(0, dp(48), 1.8f).apply { rightMargin = dp(8) })
        actionRow.addView(btnStop, LinearLayout.LayoutParams(0, dp(48), 1f))
        card.addView(actionRow)

        root.addView(card)

        // Settings Card
        val setCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = roundedBg(C_CARD, 16f, Color.parseColor("#2E2654"))
        }

        setCard.addView(TextView(this).apply {
            text = "Pengaturan Suara"
            textSize = 14f
            setTextColor(C_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(10))
        })

        tvSpeedLabel = TextView(this).apply {
            text = "Kecepatan: 1.0x"
            textSize = 12.5f
            setTextColor(C_DIM)
        }
        setCard.addView(tvSpeedLabel)
        setCard.addView(SeekBar(this).apply {
            max = 15
            progress = 5
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    speechRate = 0.5f + p * 0.1f
                    tvSpeedLabel.text = String.format(Locale.US, "Kecepatan: %.1fx", speechRate)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })

        tvPitchLabel = TextView(this).apply {
            text = "Nada (Pitch): 1.0x"
            textSize = 12.5f
            setTextColor(C_DIM)
            setPadding(0, dp(10), 0, 0)
        }
        setCard.addView(tvPitchLabel)
        setCard.addView(SeekBar(this).apply {
            max = 15
            progress = 5
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    speechPitch = 0.5f + p * 0.1f
                    tvPitchLabel.text = String.format(Locale.US, "Nada (Pitch): %.1fx", speechPitch)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })

        root.addView(setCard)
        scroll.addView(root)
        return scroll
    }

    private fun makeSmallBtn(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            setTextColor(C_TEXT)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundedBg(Color.parseColor("#241E42"), 10f, Color.parseColor("#3B2F6B"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    override fun onInit(status: Int) {
        runOnUiThread {
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                applyLang()
                tvStatus.text = "✅ Siap digunakan!"
                tvStatus.setTextColor(C_GREEN)
            } else {
                isTtsReady = false
                tvStatus.text = "⚠ Mesin suara HP tidak tersedia"
                tvStatus.setTextColor(C_RED)
            }
        }
    }

    private fun applyLang() {
        try {
            val locale = Locale.forLanguageTag(selectedLangTag)
            tts?.language = locale
        } catch (_: Exception) {}
    }

    private fun toggleLanguage() {
        if (selectedLangTag == "id-ID") {
            selectedLangTag = "en-US"
            tvLangBadge.text = "🇺🇸 English (ganti)"
        } else {
            selectedLangTag = "id-ID"
            tvLangBadge.text = "🇮🇩 Indonesia (ganti)"
        }
        if (isTtsReady) applyLang()
    }

    private fun speakText() {
        val text = etInput.text.toString().trim()
        if (text.isEmpty()) {
            toast("Ketik teks dulu.")
            return
        }
        if (!isTtsReady || tts == null) {
            toast("Mesin suara belum siap.")
            return
        }
        try {
            tts?.setSpeechRate(speechRate)
            tts?.setPitch(speechPitch)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "suara_${System.currentTimeMillis()}")
            tvStatus.text = "🔊 Sedang membacakan..."
            tvStatus.setTextColor(C_TEXT)
        } catch (e: Exception) {
            toast("Gagal memutar suara: ${e.message}")
        }
    }

    private fun startStt() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLangTag)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Silakan bicara sekarang...")
        }
        try {
            startActivityForResult(intent, REQUEST_CODE_STT)
        } catch (_: ActivityNotFoundException) {
            toast("Layanan suara Google belum aktif di HP.")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_STT && resultCode == RESULT_OK && data != null) {
            val result = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!result.isNullOrBlank()) {
                val cur = etInput.text.toString().trim()
                etInput.setText(if (cur.isEmpty()) result else "$cur $result")
                etInput.setSelection(etInput.text.length)
                tvStatus.text = "✅ Hasil suara ditambahkan"
            }
        }
    }

    private fun copyText() {
        val text = etInput.text.toString()
        if (text.isBlank()) return
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("SuaraKu", text))
        toast("Teks disalin!")
    }

    private fun pasteText() {
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val pasted = cb.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        if (!pasted.isNullOrBlank()) {
            etInput.setText(pasted)
            etInput.setSelection(pasted.length)
            toast("Teks ditempel!")
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        super.onDestroy()
    }
}
