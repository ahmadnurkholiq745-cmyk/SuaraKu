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
import android.text.InputType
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

    private lateinit var tts: TextToSpeech
    private var isTtsReady = false
    private var selectedLangTag = "id-ID"
    private var speechRate = 1.0f
    private var speechPitch = 1.0f

    private lateinit var etInput: EditText
    private lateinit var tvStatus: TextView
    private lateinit var btnLangId: Button
    private lateinit var btnLangEn: Button
    private lateinit var tvSpeedLabel: TextView
    private lateinit var tvPitchLabel: TextView

    companion object {
        private const val REQUEST_CODE_STT = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.parseColor("#2563EB")
        setContentView(buildUi())
        tts = TextToSpeech(this, this)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun roundedBg(
        colorHex: String,
        radiusDp: Int,
        strokeHex: String? = null
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeHex != null) {
                setStroke(dp(1), Color.parseColor(strokeHex))
            }
        }
    }

    private fun buildUi(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
            isFillViewport = true
            fitsSystemWindows = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(24))
        }

        val tvTitle = TextView(this).apply {
            text = "SuaraKu"
            textSize = 26f
            setTextColor(Color.parseColor("#0F172A"))
            typeface = Typeface.DEFAULT_BOLD
        }
        val tvSubtitle = TextView(this).apply {
            text = "Text to Speech & Speech to Text"
            textSize = 14f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, dp(2), 0, dp(16))
        }
        root.addView(tvTitle)
        root.addView(tvSubtitle)

        val langRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
        }

        btnLangId = Button(this).apply {
            text = "Indonesia"
            isAllCaps = false
            textSize = 14f
            minHeight = dp(42)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { setLanguage("id-ID") }
        }
        btnLangEn = Button(this).apply {
            text = "English"
            isAllCaps = false
            textSize = 14f
            minHeight = dp(42)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                leftMargin = dp(6)
            }
            setOnClickListener { setLanguage("en-US") }
        }
        langRow.addView(btnLangId)
        langRow.addView(btnLangEn)
        updateLangButtons()
        root.addView(langRow)

        val inputCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#FFFFFF", 16, "#E2E8F0")
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
        }

        etInput = EditText(this).apply {
            hint = "Ketik teks di sini, atau tekan tombol Bicara ke Teks..."
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 16f
            minLines = 5
            maxLines = 10
            gravity = Gravity.TOP or Gravity.START
            background = roundedBg("#F8FAFC", 10, "#CBD5E1")
            setPadding(dp(12), dp(12), dp(12), dp(12))
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        inputCard.addView(etInput)

        val helperRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }

        val btnCopy = Button(this).apply {
            text = "Salin Teks"
            isAllCaps = false
            textSize = 13f
            minHeight = dp(38)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setTextColor(Color.parseColor("#1E293B"))
            background = roundedBg("#E2E8F0", 8)
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { copyText() }
        }
        val btnClear = Button(this).apply {
            text = "Hapus"
            isAllCaps = false
            textSize = 13f
            minHeight = dp(38)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setTextColor(Color.parseColor("#B91C1C"))
            background = roundedBg("#FEE2E2", 8)
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                leftMargin = dp(6)
            }
            setOnClickListener {
                etInput.setText("")
                tvStatus.text = "Status: Teks dihapus."
            }
        }
        helperRow.addView(btnCopy)
        helperRow.addView(btnClear)
        inputCard.addView(helperRow)
        root.addView(inputCard)

        val btnStt = Button(this).apply {
            text = "Bicara ke Teks (Speech to Text)"
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            minHeight = dp(50)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setTextColor(Color.WHITE)
            background = roundedBg("#2563EB", 12)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
            setOnClickListener { startSpeechToText() }
        }
        root.addView(btnStt)

        val ttsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#FFFFFF", 16, "#E2E8F0")
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
        }

        tvSpeedLabel = TextView(this).apply {
            text = "Kecepatan: 1.0x"
            textSize = 14f
            setTextColor(Color.parseColor("#334155"))
        }
        val sbSpeed = SeekBar(this).apply {
            max = 15
            progress = 5
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    speechRate = 0.5f + (progress * 0.1f)
                    tvSpeedLabel.text = String.format(Locale.US, "Kecepatan: %.1fx", speechRate)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        tvPitchLabel = TextView(this).apply {
            text = "Nada: 1.0x"
            textSize = 14f
            setTextColor(Color.parseColor("#334155"))
            setPadding(0, dp(10), 0, 0)
        }
        val sbPitch = SeekBar(this).apply {
            max = 15
            progress = 5
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    speechPitch = 0.5f + (progress * 0.1f)
                    tvPitchLabel.text = String.format(Locale.US, "Nada: %.1fx", speechPitch)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        ttsCard.addView(tvSpeedLabel)
        ttsCard.addView(sbSpeed)
        ttsCard.addView(tvPitchLabel)
        ttsCard.addView(sbPitch)

        val ttsBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
            }
        }

        val btnSpeak = Button(this).apply {
            text = "Bacakan (TTS)"
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            minHeight = dp(48)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setTextColor(Color.WHITE)
            background = roundedBg("#059669", 10)
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1.4f
            ).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { speakText() }
        }
        val btnStop = Button(this).apply {
            text = "Berhenti"
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            minHeight = dp(48)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setTextColor(Color.WHITE)
            background = roundedBg("#DC2626", 10)
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                leftMargin = dp(6)
            }
            setOnClickListener { stopSpeaking() }
        }

        ttsBtnRow.addView(btnSpeak)
        ttsBtnRow.addView(btnStop)
        ttsCard.addView(ttsBtnRow)
        root.addView(ttsCard)

        tvStatus = TextView(this).apply {
            text = "Status: Menyiapkan mesin suara..."
            textSize = 13f
            setTextColor(Color.parseColor("#475569"))
            gravity = Gravity.CENTER
            background = roundedBg("#E2E8F0", 10)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        root.addView(tvStatus)

        scroll.addView(root)
        return scroll
    }

    override fun onInit(status: Int) {
        runOnUiThread {
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                applyTtsLanguage()
            } else {
                isTtsReady = false
                tvStatus.text = "Status: Gagal menyiapkan Text to Speech."
            }
        }
    }

    private fun setLanguage(langTag: String) {
        selectedLangTag = langTag
        updateLangButtons()
        if (isTtsReady) {
            applyTtsLanguage()
        }
    }

    private fun updateLangButtons() {
        val idActive = selectedLangTag == "id-ID"
        btnLangId.background = roundedBg(
            if (idActive) "#1D4ED8" else "#FFFFFF",
            10,
            if (idActive) null else "#CBD5E1"
        )
        btnLangId.setTextColor(if (idActive) Color.WHITE else Color.parseColor("#334155"))
        btnLangId.typeface = if (idActive) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

        btnLangEn.background = roundedBg(
            if (!idActive) "#1D4ED8" else "#FFFFFF",
            10,
            if (!idActive) null else "#CBD5E1"
        )
        btnLangEn.setTextColor(if (!idActive) Color.WHITE else Color.parseColor("#334155"))
        btnLangEn.typeface = if (!idActive) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun applyTtsLanguage() {
        if (!::tts.isInitialized) return
        val locale = Locale.forLanguageTag(selectedLangTag)
        val result = tts.setLanguage(locale)
        val namaBahasa = if (selectedLangTag == "id-ID") "Indonesia" else "English"
        tvStatus.text = when (result) {
            TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED ->
                "Status: Data suara $namaBahasa belum terpasang di HP."
            TextToSpeech.ERROR ->
                "Status: Gagal mengatur bahasa $namaBahasa."
            else ->
                "Status: Siap ($namaBahasa)."
        }
    }

    private fun speakText() {
        if (!isTtsReady) {
            toast("Mesin suara belum siap, tunggu sebentar.")
            return
        }
        val text = etInput.text.toString().trim()
        if (text.isEmpty()) {
            toast("Masukkan atau rekam teks terlebih dahulu.")
            return
        }
        tts.setSpeechRate(speechRate)
        tts.setPitch(speechPitch)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "suara_id_${System.currentTimeMillis()}")
        tvStatus.text = "Status: Sedang membacakan teks..."
    }

    private fun stopSpeaking() {
        if (isTtsReady) {
            tts.stop()
            tvStatus.text = "Status: Pembacaan dihentikan."
        }
    }

    private fun startSpeechToText() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLangTag)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (selectedLangTag == "id-ID") "Silakan bicara sekarang..." else "Speak now..."
            )
        }
        try {
            startActivityForResult(intent, REQUEST_CODE_STT)
        } catch (e: ActivityNotFoundException) {
            tvStatus.text = "Status: Layanan Speech to Text tidak ditemukan di HP ini."
            toast("Aktifkan Layanan Suara Google di Pengaturan HP.")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_STT && resultCode == RESULT_OK && data != null) {
            val matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val resultText = matches?.firstOrNull()
            if (!resultText.isNullOrBlank()) {
                val current = etInput.text.toString().trim()
                val updated = if (current.isEmpty()) resultText else "$current $resultText"
                etInput.setText(updated)
                etInput.setSelection(updated.length)
                tvStatus.text = "Status: Suara berhasil diubah ke teks."
            }
        }
    }

    private fun copyText() {
        val text = etInput.text.toString()
        if (text.isEmpty()) {
            toast("Tidak ada teks untuk disalin.")
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("SuaraKu", text))
        toast("Teks disalin!")
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        super.onDestroy()
    }
}
