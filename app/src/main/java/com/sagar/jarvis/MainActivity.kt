package com.sagar.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import java.util.concurrent.Executors

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private val memory by lazy { getSharedPreferences("jarvis_memory", MODE_PRIVATE) }
    private val jarvisBackendUrl = "https://jarvis.sagartatipally1609.workers.dev"
    private val networkExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent { JarvisScreen() }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) tts?.language = Locale.getDefault()
    }

    private fun speak(message: String) {
        if (ttsReady) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
    }


    private fun askJarvis(message: String, onResult: (String) -> Unit) {
        if (jarvisBackendUrl.contains("YOUR-WORKER")) {
            onResult("Jarvis AI backend is not deployed yet. Please complete the one-time Cloudflare setup.")
            return
        }
        statusMessage("Connecting to DeepSeek…")
        networkExecutor.execute {
            val result = try {
                val connection = (URL("${jarvisBackendUrl.trimEnd('/')}/chat").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                connection.outputStream.use { it.write(JSONObject().put("message", message).toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                connection.disconnect()
                if (code !in 200..299) "Jarvis AI service error ($code). Please check the backend setup."
                else {
                    val response = JSONObject(body)
                    val output = response.optJSONArray("output") ?: org.json.JSONArray()
                    val texts = mutableListOf<String>()
                    for (i in 0 until output.length()) {
                        val item = output.optJSONObject(i) ?: continue
                        val content = item.optJSONArray("content") ?: continue
                        for (j in 0 until content.length()) {
                            val part = content.optJSONObject(j) ?: continue
                            if (part.optString("type") == "output_text") texts.add(part.optString("text"))
                        }
                    }
                    texts.joinToString(" ").ifBlank { "DeepSeek responded, but did not return a spoken message." }
                }
            } catch (e: Exception) {
                "I couldn't reach DeepSeek. Check your internet connection and backend URL."
            }
            runOnUiThread { onResult(result) }
        }
    }

    private fun statusMessage(value: String) {
        runOnUiThread { /* UI status is updated by the calling screen. */ }
    }

    private fun handleCommand(raw: String): String {
        val command = raw.trim()
        val lower = command.lowercase(Locale.getDefault())
        val appRequest = listOf("open ", "launch ", "start ").firstOrNull { lower.startsWith(it) }
        if (appRequest != null) {
            val requestedApp = command.substring(appRequest.length).trim()
                .removeSuffix(" please").trim()
            if (requestedApp.isBlank()) return "Which app should I open?"
            return openInstalledApp(requestedApp)
        }
        return when {
            lower.startsWith("remember ") -> {
                val note = command.substringAfter("remember ").trim()
                if (note.isBlank()) "Tell me what you want me to remember."
                else {
                    val previous = memory.getString("notes", "").orEmpty()
                    memory.edit().putString("notes", (previous + "\n" + note).trim()).apply()
                    "I saved that on this device."
                }
            }
            lower.contains("show my memory") || lower.contains("what did you remember") ->
                memory.getString("notes", "").orEmpty().ifBlank { "I have no saved notes yet." }
            lower.contains("what time") || lower == "time" ->
                "The time is " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
            lower.contains("what date") || lower == "date" ->
                "Today is " + DateFormat.getDateInstance(DateFormat.FULL).format(Date())
            lower.startsWith("hello") || lower.startsWith("hi") ->
                "Hello. I am Jarvis. How can I help?"
            else -> "I heard: $command. The local language model is not connected yet."
        }
    }


    private fun openInstalledApp(requestedName: String): String {
        val wanted = requestedName.lowercase(Locale.getDefault())
        val aliases = mapOf(
            "whatsapp" to listOf("whatsapp", "wa business"),
            "youtube" to listOf("youtube"),
            "chrome" to listOf("chrome"),
            "settings" to listOf("settings"),
            "phone" to listOf("phone", "dialer"),
            "camera" to listOf("camera"),
            "messages" to listOf("messages", "messaging"),
            "maps" to listOf("maps", "google maps"),
            "gmail" to listOf("gmail"),
            "photos" to listOf("photos", "gallery")
        )
        val terms = aliases[wanted] ?: listOf(wanted)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = packageManager.queryIntentActivities(launcher, 0)
        val match = matches.firstOrNull { info ->
            val label = info.loadLabel(packageManager).toString().lowercase(Locale.getDefault())
            terms.any { term -> label == term || label.contains(term) }
        }
        val launchIntent = match?.activityInfo?.let { info ->
            packageManager.getLaunchIntentForPackage(info.packageName)
        }
        if (launchIntent == null) return "I couldn't find an app named $requestedName."
        return try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
            "Opening ${match.loadLabel(packageManager)}."
        } catch (_: Exception) {
            "I couldn't open $requestedName."
        }
    }

    @Composable
    private fun JarvisScreen() {
        var transcript by remember { mutableStateOf("") }
        var response by remember { mutableStateOf("Hello. Tap Listen and speak.") }
        var status by remember { mutableStateOf("Ready") }
        var listening by remember { mutableStateOf(false) }

        val permission = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                listening = true
                startListening(
                    onText = { text ->
                        transcript = text
                        askJarvis(text) { result -> response = result; speak(result); status = "Done" }
                        status = "Done"
                        listening = false
                    },
                    onStatus = { value ->
                        status = value
                        if (value != "Listening…") listening = false
                    }
                )
            } else status = "Microphone permission denied"
        }

        MaterialTheme {
            Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("JARVIS", style = MaterialTheme.typography.headlineLarge)
                    Text("Your on-device assistant foundation")
                    Text("Status: $status")
                    Button(
                        onClick = {
                            if (listening) {
                                recognizer?.cancel()
                                listening = false
                                status = "Stopped"
                            } else if (ContextCompat.checkSelfPermission(
                                    this@MainActivity, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                listening = true
                                startListening(
                                    onText = { text ->
                                        transcript = text
                                        askJarvis(text) { result -> response = result; speak(result); status = "Done" }
                                        status = "Done"
                                        listening = false
                                    },
                                    onStatus = { value ->
                                        status = value
                                        if (value != "Listening…") listening = false
                                    }
                                )
                            } else permission.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (listening) "Stop listening" else "Listen") }
                    Text("You said", style = MaterialTheme.typography.titleMedium)
                    Text(transcript.ifBlank { "Nothing yet" })
                    Text("Jarvis", style = MaterialTheme.typography.titleMedium)
                    Text(response)
                    Text("Try: What time is it? Remember buy groceries. Show my memory.")
                    Text("Saved notes stay in this app's private storage. Speech recognition uses an on-device service when available.")
                }
            }
        }
    }

    private fun startListening(onText: (String) -> Unit, onStatus: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            onStatus("No speech recognition service installed")
            return
        }
        if (Build.VERSION.SDK_INT >= 31 && !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            onStatus("On-device speech recognition unavailable on this device")
            return
        }
        recognizer?.destroy()
        recognizer = if (Build.VERSION.SDK_INT >= 31) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } else {
            SpeechRecognizer.createSpeechRecognizer(this)
        }
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onStatus("Listening…") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { onStatus("Processing…") }
            override fun onError(error: Int) { onStatus("Speech error ($error). Try again.") }
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (spoken.isNullOrBlank()) onStatus("No speech detected") else onText(spoken)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        recognizer?.startListening(intent)
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
