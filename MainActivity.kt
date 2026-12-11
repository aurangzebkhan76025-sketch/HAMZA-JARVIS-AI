package com.hamza.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var input: EditText
    private lateinit var tts: TextToSpeech
    private var recognizer: SpeechRecognizer? = null
    private val client = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()
    private val cyan = Color.rgb(64, 220, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 12, 25)
        window.navigationBarColor = Color.rgb(5, 12, 25)
        tts = TextToSpeech(this, this)
        buildScreen()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 10)
        }
    }

    private fun buildScreen() {
        val bg = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(4, 10, 22), Color.rgb(10, 28, 48)))
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 42, 24, 24)
            background = bg
        }
        val title = TextView(this).apply {
            text = "HAMZA JARVIS"
            textSize = 27f; setTextColor(cyan); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "● SYSTEM READY"; textSize = 12f; setTextColor(Color.GREEN)
            gravity = Gravity.CENTER; setPadding(0, 12, 0, 22)
        }
        val orb = TextView(this).apply {
            text = "◉"; textSize = 92f; setTextColor(cyan); gravity = Gravity.CENTER
            setPadding(0, 8, 0, 8)
        }
        transcript = TextView(this).apply {
            text = "Namaste! Main Hamza Jarvis hoon. Mujhse Hindi mein baat kijiye."
            textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(10, 18, 10, 18)
        }
        input = EditText(this).apply {
            hint = "Yahan apna message likhein..."
            setHintTextColor(Color.LTGRAY); setTextColor(Color.WHITE)
            setSingleLine(false); minLines = 2
            setPadding(14, 12, 14, 12)
            setBackgroundColor(Color.rgb(24, 43, 63))
        }
        val send = makeButton("SEND TO JARVIS") { if (input.text.isNotBlank()) askJarvis(input.text.toString()) }
        val mic = makeButton("🎙  HINDI VOICE COMMAND") { startListening() }
        val speak = makeButton("🔊 REPEAT LAST ANSWER") { tts.speak(transcript.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "jarvis-repeat") }
        layout.addView(title)
        layout.addView(status)
        layout.addView(orb)
        layout.addView(transcript, LinearLayout.LayoutParams(-1, 0, 1f))
        layout.addView(input, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 12 })
        layout.addView(send); layout.addView(mic); layout.addView(speak)
        setContentView(layout)
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label; setTextColor(Color.BLACK); textSize = 13f
            setBackgroundColor(cyan); setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 }
        }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Speech recognition unavailable"; return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { status.text = "● LISTENING..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { status.text = "● THINKING..." }
            override fun onError(error: Int) { status.text = "● READY — mic dobara try karein" }
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) { input.setText(spoken); askJarvis(spoken) }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Jarvis ko apna command dein")
        }
        recognizer?.startListening(intent)
    }

    private fun askJarvis(message: String) {
        status.text = "● JARVIS IS THINKING..."
        val json = JSONObject().put("message", message).toString()
        val request = Request.Builder()
            .url(BuildConfig.JARVIS_BACKEND_URL)
            .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = runOnUiThread {
                status.text = "● CONNECTION ERROR"
                transcript.text = "Backend connect nahi hua. Server URL aur internet check karein."
            }
            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string().orEmpty()
                response.close()
                val answer = try { JSONObject(body).optString("reply", "Jawab nahi mila.") }
                    catch (_: Exception) { "Server response samajh nahi aaya." }
                runOnUiThread {
                    transcript.text = answer
                    status.text = "● SYSTEM ONLINE"
                    tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "jarvis-answer")
                }
            }
        })
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale("hi", "IN"))
            tts.setSpeechRate(0.94f)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED)
                status.text = "Hindi TTS voice phone mein install karein"
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        if (::tts.isInitialized) tts.shutdown()
        super.onDestroy()
    }
}
