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

class LegacyActivity : ComponentActivity(), TextToSpeech.OnInitListener {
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
    private var goshaVoiceName = ""
    private var goshaEngineName = ""
    private var goshaStyle = "companion"
    private var appResumed = false
    private var wakeRetryCount = 0
    private var goshaRate = 0.98f
    private var goshaPitch = 1.02f
    private var goshaVolume = 1.0f
    private var goshaSoundEnabled = true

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
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (intent.getBooleanExtra("create_backup", false)) {
                    intent.removeExtra("create_backup")
                    handler.postDelayed({ startLegacyDataExport() }, 900)
                }
            }
        }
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
        if (!ttsReady) { notifyGosha("Не удалось запустить синтез речи Android. Проверь установленный движок озвучки."); return }
        tts?.language = Locale("ru", "RU")
        val voices = tts?.voices.orEmpty().filter { it.locale.language == "ru" }
        val preferred = voices.firstOrNull { it.name == goshaVoiceName } ?: voices.firstOrNull()
        if (preferred != null) { tts?.voice = preferred; goshaVoiceName = preferred.name }
        else { goshaVoiceName = "" }
        applyGoshaSpeechDefaults()
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { handler.post { if (wakeEnabled && appResumed) startRecognition(true) } }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { handler.post { if (wakeEnabled && appResumed) startRecognition(true) } }
        })
        web.post { web.evaluateJavascript("window.Gosha&&window.Gosha.onTtsReady&&window.Gosha.onTtsReady()", null) }
    }

    private fun goshaStyleFactors(): Pair<Float, Float> = when (goshaStyle) {
        "energetic" -> 1.16f to 1.10f
        "bass" -> 0.72f to 0.91f
        "cartoon" -> 1.36f to 1.15f
        "robot" -> 0.90f to 0.88f
        "calm" -> 0.91f to 0.86f
        else -> 1.0f to 1.0f
    }

    private fun applyGoshaSpeechDefaults() {
        val (pitchFactor, rateFactor) = goshaStyleFactors()
        tts?.setPitch((goshaPitch * pitchFactor).coerceIn(0.60f, 1.60f))
        tts?.setSpeechRate((goshaRate * rateFactor).coerceIn(0.65f, 1.35f))
    }

    private fun notifyGosha(message: String) {
        if (::web.isInitialized) web.post { web.evaluateJavascript("window.Gosha&&window.Gosha.onNativeMessage(${org.json.JSONObject.quote(message)})", null) }
    }
    private fun startPendingSpeech() { if (appResumed && wakeEnabled) startRecognition(true) else if (appResumed && oneShot) startRecognition(false) }
    private fun ensureAudioPermission(): Boolean {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true
        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO); return false
    }
    private fun startRecognition(isWake: Boolean) {
        if (!::web.isInitialized || isFinishing || !appResumed || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            notifyGosha("На устройстве не найден сервис распознавания речи. Включи службу голосового ввода Android.")
            wakeEnabled = false; oneShot = false; return
        }
        try {
            speech?.destroy()
            speech = SpeechRecognizer.createSpeechRecognizer(this)
            speech?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { wakeRetryCount = 0; notifyGosha(if (isWake) "Слушаю имя «Гоша»…" else "Говори, я слушаю…") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    speech?.cancel()
                    if (isWake && wakeEnabled && appResumed) { wakeRetryCount = (wakeRetryCount + 1).coerceAtMost(8); val delay = (700L + wakeRetryCount * 450L).coerceAtMost(4300L); handler.postDelayed({ startRecognition(true) }, delay) }
                    else { oneShot = false; notifyGosha("Не расслышал. Скажи команду чуть медленнее и ближе к микрофону или нажми микрофон ещё раз.") }
                }
                override fun onResults(results: Bundle?) {
                    val alternatives = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val confidence = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                    val bestIndex = alternatives.indices.maxByOrNull { i -> confidence?.getOrNull(i) ?: (1f - i * 0.08f) } ?: 0
                    val heard = alternatives.getOrNull(bestIndex).orEmpty()
                    if (heard.isNotBlank()) web.post { web.evaluateJavascript("window.Gosha&&window.Gosha.onSpeech(${org.json.JSONObject.quote(heard)})", null) }
                    if (isWake && wakeEnabled && appResumed) handler.postDelayed({ startRecognition(true) }, 550)
                    else { oneShot = false; notifyGosha(if (heard.isBlank()) "Не расслышал. Попробуй ещё раз." else "Готово.") }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU"); putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, isWake); putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5); putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false); putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 700L)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
                if (isWake) putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                putExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, arrayListOf("Гоша","Молния","погода","задачи","вылеты","статистика","оборудование","ремонт","обслуживание","RF LAB","Альпайнквест"))
            }
            speech?.startListening(intent)
        } catch (_: Exception) { notifyGosha("Не удалось запустить распознавание речи."); if (!isWake) oneShot = false }
    }
    private fun stopRecognition() { handler.removeCallbacksAndMessages(null); try { speech?.cancel(); speech?.destroy() } catch (_: Exception) {}; speech = null }

    private var pendingBackupJson: String? = null
    private val backupLock = Any()
    private var backupBuilder = StringBuilder()
    private var expectedBackupChunks = 0
    private var receivedBackupChunks = 0
    private var backupTransferFailed = false

    private fun startLegacyDataExport() {
        val script = """
            (async () => {
              const plain = async (v) => {
                if (v == null || typeof v !== 'object') return v;
                if (v instanceof Blob) {
                  const data = await new Promise((resolve,reject) => {
                    const r = new FileReader(); r.onload = () => resolve(String(r.result).split(',')[1] || '');
                    r.onerror = reject; r.readAsDataURL(v);
                  });
                  return {__molniyaType:'Blob',mime:v.type,name:v.name || '',data};
                }
                if (v instanceof Date) return {__molniyaType:'Date',value:v.toISOString()};
                if (ArrayBuffer.isView(v)) return {__molniyaType:'TypedArray',name:v.constructor.name,data:Array.from(new Uint8Array(v.buffer,v.byteOffset,v.byteLength))};
                if (v instanceof ArrayBuffer) return {__molniyaType:'ArrayBuffer',data:Array.from(new Uint8Array(v))};
                if (Array.isArray(v)) return Promise.all(v.map(plain));
                const out = {}; for (const [k,val] of Object.entries(v)) out[k] = await plain(val); return out;
              };
              const snapshot = {format:'molniya-backup',version:1,createdAt:new Date().toISOString(),localStorage:{},indexedDB:[]};
              for (let i=0;i<localStorage.length;i++) { const k=localStorage.key(i); snapshot.localStorage[k]=localStorage.getItem(k); }
              if (indexedDB.databases) for (const info of await indexedDB.databases()) {
                if (!info.name) continue;
                const db = await new Promise((resolve,reject) => { const q=indexedDB.open(info.name); q.onsuccess=()=>resolve(q.result); q.onerror=()=>reject(q.error); });
                const entry={name:db.name,version:db.version,stores:[]};
                for (const name of Array.from(db.objectStoreNames)) {
                  const pair=await new Promise((resolve,reject) => { const tx=db.transaction(name,'readonly'); const store=tx.objectStore(name); const q=store.getAll(); const k=store.getAllKeys(); let values,keys; q.onsuccess=()=>{values=q.result;if(keys!==undefined)resolve([keys,values])}; k.onsuccess=()=>{keys=k.result;if(values!==undefined)resolve([keys,values])}; q.onerror=()=>reject(q.error); k.onerror=()=>reject(k.error); });
                  const entries=[]; for(let i=0;i<pair[1].length;i++) entries.push({key:await plain(pair[0][i]),value:await plain(pair[1][i])});
                  entry.stores.push({name,entries});
                }
                db.close(); snapshot.indexedDB.push(entry);
              }
              const json = JSON.stringify(snapshot);
              const chunkSize = 48 * 1024;
              const total = Math.ceil(json.length / chunkSize);
              AndroidBridge.beginBackup(total);
              for (let i=0; i<total; i++) AndroidBridge.saveBackupChunk(i, json.slice(i*chunkSize, (i+1)*chunkSize));
              AndroidBridge.finishBackup();
            })().catch(e => AndroidBridge.backupFailed(String(e && e.message || e)));
        """.trimIndent()
        web.evaluateJavascript(script, null)
    }

    inner class AlpineBridge {
        @JavascriptInterface fun beginBackup(totalChunks: Int) {
            synchronized(backupLock) {
                backupBuilder = StringBuilder()
                expectedBackupChunks = totalChunks.coerceIn(1, 100000)
                receivedBackupChunks = 0
                backupTransferFailed = totalChunks !in 1..100000
            }
        }
        @JavascriptInterface fun saveBackupChunk(index: Int, chunk: String) {
            synchronized(backupLock) {
                if (backupTransferFailed || index != receivedBackupChunks || chunk.length > 48 * 1024) {
                    backupTransferFailed = true
                    return
                }
                backupBuilder.append(chunk)
                receivedBackupChunks++
            }
        }
        @JavascriptInterface fun finishBackup() {
            val payload = synchronized(backupLock) {
                if (backupTransferFailed || expectedBackupChunks == 0 || receivedBackupChunks != expectedBackupChunks) null
                else backupBuilder.toString()
            }
            if (payload.isNullOrEmpty()) {
                runOnUiThread { Toast.makeText(this@LegacyActivity, "Передача резервной копии прервалась. Повтори экспорт.", Toast.LENGTH_LONG).show() }
                return
            }
            runOnUiThread {
                pendingBackupJson = payload
                val picker = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "application/json"
                    putExtra(Intent.EXTRA_TITLE, "Molniya-full-backup-${System.currentTimeMillis()}.json")
                }
                startActivityForResult(picker, 4103)
            }
        }
        @JavascriptInterface fun backupFailed(message: String) {
            runOnUiThread { Toast.makeText(this@LegacyActivity, "Не удалось подготовить копию: $message", Toast.LENGTH_LONG).show() }
        }
        @JavascriptInterface fun openAlpineQuest(lat: Double, lon: Double, label: String) { runOnUiThread {
            val query = Uri.encode("$lat,$lon ($label)"); val geo = Uri.parse("geo:$lat,$lon?q=$query")
            try { startActivity(Intent(Intent.ACTION_VIEW, geo)) } catch (_: Exception) {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=psyberia.alpinequest.full"))) }
                catch (_: Exception) { Toast.makeText(this@LegacyActivity, "Не удалось открыть карту", Toast.LENGTH_LONG).show() }
            }
        } }
        @JavascriptInterface fun startGoshaWake() { runOnUiThread { wakeEnabled = true; oneShot = false; if (ensureAudioPermission()) startRecognition(true) } }
        @JavascriptInterface fun stopGoshaWake() { runOnUiThread { wakeEnabled = false; oneShot = false; stopRecognition() } }
        @JavascriptInterface fun listenGoshaOnce() { runOnUiThread { wakeEnabled = false; oneShot = true; stopRecognition(); if (ensureAudioPermission()) startRecognition(false) } }
        @JavascriptInterface fun getGoshaEngines(): String {
            val result = org.json.JSONArray()
            tts?.engines.orEmpty().sortedBy { if (it.name == tts?.defaultEngine) 0 else 1 }.forEach { engine ->
                val item = org.json.JSONObject()
                item.put("name", engine.name)
                item.put("label", engine.label ?: engine.name)
                item.put("default", engine.name == tts?.defaultEngine)
                result.put(item)
            }
            return result.toString()
        }
        @JavascriptInterface fun getGoshaVoices(): String {
            if (!ttsReady) return "[]"
            val result = org.json.JSONArray()
            tts?.voices.orEmpty().filter { it.locale.language == "ru" }.sortedWith(compareByDescending<android.speech.tts.Voice> { it.quality }.thenBy { it.name }).forEach { voice ->
                val item = org.json.JSONObject()
                item.put("name", voice.name)
                item.put("label", "${voice.name} · ${voice.locale.displayName}" + if (voice.isNetworkConnectionRequired) " · интернет" else "")
                item.put("quality", voice.quality)
                item.put("network", voice.isNetworkConnectionRequired)
                result.put(item)
            }
            return result.toString()
        }
        @JavascriptInterface fun setGoshaEngine(name: String) { runOnUiThread {
            if (name == goshaEngineName) return@runOnUiThread
            val installed = tts?.engines.orEmpty().any { it.name == name }
            if (name.isNotBlank() && !installed) { notifyGosha("Выбранный движок озвучки не установлен."); return@runOnUiThread }
            ttsReady = false
            tts?.stop()
            tts?.shutdown()
            goshaVoiceName = ""
            goshaEngineName = name
            tts = if (name.isBlank()) TextToSpeech(this@LegacyActivity, this@LegacyActivity)
                  else TextToSpeech(this@LegacyActivity, this@LegacyActivity, name)
        } }
        @JavascriptInterface fun setGoshaVoice(name: String) { runOnUiThread {
            if (name.isBlank()) { goshaVoiceName = ""; tts?.language = Locale("ru", "RU") }
            else {
                goshaVoiceName = name
                val voice = tts?.voices?.firstOrNull { it.name == name && it.locale.language == "ru" }
                if (voice != null) { tts?.voice = voice; tts?.language = voice.locale }
            }
        } }
        @JavascriptInterface fun setGoshaVoiceStyle(style: String) { runOnUiThread {
            goshaStyle = style.takeIf { it in setOf("companion", "energetic", "bass", "cartoon", "robot", "calm") } ?: "companion"
            applyGoshaSpeechDefaults()
        } }
        @JavascriptInterface fun setGoshaSpeechSettings(rate: Double, pitch: Double, volume: Double) { runOnUiThread {
            goshaRate = rate.toFloat().coerceIn(0.75f, 1.25f)
            goshaPitch = pitch.toFloat().coerceIn(0.75f, 1.3f)
            goshaVolume = volume.toFloat().coerceIn(0f, 1f)
            applyGoshaSpeechDefaults()
        } }
        @JavascriptInterface fun setGoshaSoundEnabled(enabled: Boolean) { runOnUiThread {
            goshaSoundEnabled = enabled
            if (!enabled) tts?.stop()
        } }
        @JavascriptInterface fun speakGosha(message: String, emotion: String, volume: Double, style: String) { runOnUiThread {
            if (ttsReady && goshaSoundEnabled && message.isNotBlank()) {
                if (wakeEnabled) stopRecognition()
                goshaStyle = style.takeIf { it in setOf("companion", "energetic", "bass", "cartoon", "robot", "calm") } ?: goshaStyle
                val (stylePitch, styleRate) = goshaStyleFactors()
                val mood = emotion.lowercase(Locale.ROOT)
                val pitchMood = when (mood) { "happy" -> 1.05f; "joke" -> 1.12f; "calm" -> 0.96f; else -> 1.0f }
                val rateMood = when (mood) { "happy" -> 1.03f; "joke" -> 1.06f; "calm" -> 0.96f; else -> 1.0f }
                tts?.setPitch((goshaPitch * stylePitch * pitchMood).coerceIn(0.60f, 1.60f))
                tts?.setSpeechRate((goshaRate * styleRate * rateMood).coerceIn(0.65f, 1.35f))
                val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.toFloat().coerceIn(0f, 1f)) }
                tts?.speak(message.take(700), TextToSpeech.QUEUE_FLUSH, params, "gosha-${System.currentTimeMillis()}")
            }
        } }
    }

    override fun onPause() { appResumed = false; super.onPause(); oneShot = false; stopRecognition() }
    override fun onResume() { super.onResume(); appResumed = true; if (wakeEnabled && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) handler.postDelayed({ startRecognition(true) }, 500) }
    override fun onDestroy() { appResumed = false; wakeEnabled = false; oneShot = false; stopRecognition(); tts?.stop(); tts?.shutdown(); tts = null; if (::web.isInitialized) web.destroy(); super.onDestroy() }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 4102) { val result = if (resultCode == Activity.RESULT_OK && data?.data != null) arrayOf(data.data!!) else null; uploadCallback?.onReceiveValue(result); uploadCallback = null }
        if (requestCode == 4103) {
            val uri = if (resultCode == Activity.RESULT_OK) data?.data else null
            val payload = pendingBackupJson; pendingBackupJson = null
            if (uri != null && payload != null) try {
                val output = contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть файл для записи")
                output.use { it.write(payload.toByteArray(Charsets.UTF_8)); it.flush() }
                Toast.makeText(this, "Резервная копия Молнии сохранена", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Ошибка сохранения копии: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (!::web.isInitialized) { super.onBackPressed(); return }
        web.evaluateJavascript("window.MolniyaBack ? window.MolniyaBack() : false") { result ->
            if (result != "true") super.onBackPressed()
        }
    }
}
