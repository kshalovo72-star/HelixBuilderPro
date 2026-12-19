package ru.molniya.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import android.webkit.GeolocationPermissions
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private lateinit var web: WebView
    private var uploadCallback: ValueCallback<Array<Uri>>? = null
    private var geoCallback: GeolocationPermissions.Callback? = null
    private var geoOrigin: String? = null
    private var speech: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())
    private var wakeEnabled = false
    private var oneShot = false
    private var ttsReady = false

    private val locationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        geoCallback?.invoke(geoOrigin, granted, false); geoCallback = null; geoOrigin = null
    }
    private val audioPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startPendingSpeech() else notifyGosha("Микрофон не разрешён. Разреши запись звука в настройках приложения.")
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        web = WebView(this); setContentView(web)
        web.settings.javaScriptEnabled = true; web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true; web.settings.allowUniversalAccessFromFileURLs = true
        web.settings.setGeolocationEnabled(true); web.settings.mediaPlaybackRequiresUserGesture = true
        web.addJavascriptInterface(AlpineBridge(), "AndroidBridge")
        web.webViewClient = WebViewClient()
        web.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) callback?.invoke(origin, true, false)
                else { geoOrigin = origin; geoCallback = callback; locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
            }
            override fun onShowFileChooser(view: WebView?, callback: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean {
                uploadCallback?.onReceiveValue(null); uploadCallback = callback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }
                startActivityForResult(Intent.createChooser(intent, "Выберите файл"), 4102); return true
            }
        }
        web.loadUrl("file:///android_asset/index.html")
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) { tts?.language = Locale("ru", "RU"); tts?.setPitch(1.06f); tts?.setSpeechRate(1.08f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { handler.post { if (wakeEnabled) startRecognition(true) } }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { handler.post { if (wakeEnabled) startRecognition(true) } }
            })
        }
    }

    private fun notifyGosha(message: String) {
        if (::web.isInitialized) web.post { web.evaluateJavascript("window.Gosha&&window.Gosha.onNativeMessage(${org.json.JSONObject.quote(message)})", null) }
    }
    private fun startPendingSpeech() { if (wakeEnabled) startRecognition(true) else if (oneShot) startRecognition(false) }
    private fun ensureAudioPermission(): Boolean {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true
        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO); return false
    }
    private fun startRecognition(isWake: Boolean) {
        if (!::web.isInitialized || isFinishing || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            notifyGosha("На устройстве не найден сервис распознавания речи. Включи службу голосового ввода Android.")
            wakeEnabled = false; oneShot = false; return
        }
        try {
            speech?.destroy()
            speech = SpeechRecognizer.createSpeechRecognizer(this)
            speech?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { notifyGosha(if (isWake) "Слушаю имя «Гоша»…" else "Говори, я слушаю…") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    speech?.cancel()
                    if (isWake && wakeEnabled) handler.postDelayed({ startRecognition(true) }, 900)
                    else { oneShot = false; notifyGosha("Не расслышал. Нажми микрофон и попробуй ещё раз.") }
                }
                override fun onResults(results: Bundle?) {
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (heard.isNotBlank()) web.post { web.evaluateJavascript("window.Gosha&&window.Gosha.onSpeech(${org.json.JSONObject.quote(heard)})", null) }
                    if (isWake && wakeEnabled) handler.postDelayed({ startRecognition(true) }, 550)
                    else { oneShot = false; notifyGosha(if (heard.isBlank()) "Не расслышал. Попробуй ещё раз." else "Готово.") }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    if (isWake && wakeEnabled) {
                        val heard = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        if (heard.contains("гоша", ignoreCase = true)) web.post { web.evaluateJavascript("window.Gosha&&window.Gosha.onSpeech(${org.json.JSONObject.quote(heard)})", null) }
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU"); putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, isWake); putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                if (isWake) putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            }
            speech?.startListening(intent)
        } catch (_: Exception) { notifyGosha("Не удалось запустить распознавание речи."); if (!isWake) oneShot = false }
    }
    private fun stopRecognition() { handler.removeCallbacksAndMessages(null); try { speech?.cancel(); speech?.destroy() } catch (_: Exception) {}; speech = null }

    inner class AlpineBridge {
        @JavascriptInterface fun openAlpineQuest(lat: Double, lon: Double, label: String) { runOnUiThread {
            val query = Uri.encode("$lat,$lon ($label)"); val geo = Uri.parse("geo:$lat,$lon?q=$query")
            try { startActivity(Intent(Intent.ACTION_VIEW, geo)) } catch (_: Exception) {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=psyberia.alpinequest.full"))) }
                catch (_: Exception) { Toast.makeText(this@MainActivity, "Не удалось открыть карту", Toast.LENGTH_LONG).show() }
            }
        } }
        @JavascriptInterface fun startGoshaWake() { runOnUiThread { wakeEnabled = true; oneShot = false; if (ensureAudioPermission()) startRecognition(true) } }
        @JavascriptInterface fun stopGoshaWake() { runOnUiThread { wakeEnabled = false; oneShot = false; stopRecognition() } }
        @JavascriptInterface fun listenGoshaOnce() { runOnUiThread { wakeEnabled = false; oneShot = true; stopRecognition(); if (ensureAudioPermission()) startRecognition(false) } }
        @JavascriptInterface fun speakGosha(message: String) { runOnUiThread {
            if (ttsReady && message.isNotBlank()) { if (wakeEnabled) stopRecognition(); tts?.speak(message.take(700), TextToSpeech.QUEUE_FLUSH, null, "gosha-${System.currentTimeMillis()}") }
        } }
    }

    override fun onPause() { super.onPause(); if (wakeEnabled) stopRecognition() }
    override fun onResume() { super.onResume(); if (wakeEnabled && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) handler.postDelayed({ startRecognition(true) }, 500) }
    override fun onDestroy() { wakeEnabled = false; oneShot = false; stopRecognition(); tts?.stop(); tts?.shutdown(); tts = null; if (::web.isInitialized) web.destroy(); super.onDestroy() }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 4102) { val result = if (resultCode == Activity.RESULT_OK && data?.data != null) arrayOf(data.data!!) else null; uploadCallback?.onReceiveValue(result); uploadCallback = null }
    }
    @Deprecated("Deprecated in Android")
    override fun onBackPressed() { if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed() }
}
