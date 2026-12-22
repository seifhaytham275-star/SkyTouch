package com.skytouch.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import com.skytouch.ai.LlmClient
import com.skytouch.data.AgentSettings
import com.skytouch.data.Provider
import com.skytouch.data.SettingsStore
import com.skytouch.execution.SkyAccessibilityService
import com.skytouch.voice.AndroidVoice

class MainActivity : ComponentActivity() {
    private lateinit var store: SettingsStore
    private val microphonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SettingsStore(this)
        setContent { SkyTouchScreen() }
    }

    @Composable
    private fun SkyTouchScreen() {
        val initial = remember { store.load() }
        var provider by remember { mutableStateOf(initial.provider) }
        var baseUrl by remember { mutableStateOf(initial.baseUrl) }
        var apiKey by remember { mutableStateOf(initial.apiKey) }
        var showApiKey by remember { mutableStateOf(false) }
        var model by remember { mutableStateOf(initial.model) }
        var language by remember { mutableStateOf(initial.language) }
        var voiceName by remember { mutableStateOf(initial.voiceName) }
        var gamingMode by remember { mutableStateOf(initial.gamingMode) }
        var memoryEnabled by remember { mutableStateOf(initial.memoryEnabled) }
        var installedVoices by remember { mutableStateOf(emptyList<String>()) }
        var showVoicePicker by remember { mutableStateOf(false) }
        val previewVoice = remember { AndroidVoice(this@MainActivity, initial.language, initial.voiceName) }
        DisposableEffect(previewVoice) { onDispose { previewVoice.shutdown() } }
        var status by remember { mutableStateOf("Ready • جاهز") }
        var availableModels by remember { mutableStateOf(emptyList<String>()) }
        var modelMenuExpanded by remember { mutableStateOf(false) }
        var freeTierOnly by remember { mutableStateOf(true) }
        val freeTierModels = setOf("gemini-helium", "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite")
        val selectableModels = if (freeTierOnly) availableModels.filter { it in freeTierModels } else availableModels
        val scope = rememberCoroutineScope()
        fun currentSettings() = AgentSettings(provider, baseUrl, apiKey, model, language, 20, voiceName, gamingMode, memoryEnabled)

        MaterialTheme(colorScheme = darkColorScheme(
            primary = Color(0xFF55D6BE),
            background = Color(0xFF10151D),
            surface = Color(0xFF1B2633)
        )) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("SkyTouch", style = MaterialTheme.typography.headlineLarge, color = Color(0xFF55D6BE))
                Text("Local-first phone navigation • تحكم محلي بالموبايل", color = Color.LightGray)
                Text("Permissions • الأذونات", style = MaterialTheme.typography.titleLarge)
                Button(onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (SkyAccessibilityService.instance != null) "Accessibility connected" else "Enable Accessibility")
                }
                Button(
                    onClick = { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (Settings.canDrawOverlays(this@MainActivity)) "Overlay permission enabled" else "Allow display over other apps") }
                Button(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            status = "Microphone permission enabled"
                        } else microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Microphone permission") }

                Spacer(Modifier.height(4.dp))
                Text("AI configuration • إعداد الذكاء الاصطناعي", style = MaterialTheme.typography.titleLarge)
                Text("Fetch models from your API key. Free-tier labels follow Google pricing; actual access and limits depend on your account.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = provider == Provider.GEMINI, onClick = { provider = Provider.GEMINI }, label = { Text("Gemini") })
                    FilterChip(selected = provider == Provider.OPENAI_COMPAT, onClick = { provider = Provider.OPENAI_COMPAT }, label = { Text("OpenAI compatible") })
                }
                Text("Agent modes • أوضاع الوكيل", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = gamingMode, onClick = { gamingMode = !gamingMode }, label = { Text(if (gamingMode) "Gaming Mode ON" else "Gaming Mode OFF") })
                    FilterChip(selected = memoryEnabled, onClick = { memoryEnabled = !memoryEnabled }, label = { Text(if (memoryEnabled) "Task Memory ON" else "Task Memory OFF") })
                }
                Text("Gaming gestures require visible screen evidence. Task Memory stores up to eight completed task goals locally.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini API key") },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showApiKey = !showApiKey }) {
                            Text(if (showApiKey) "Hide" else "Show")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (provider == Provider.GEMINI) {
                    TextButton(onClick = {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/api-keys")))
                    }) { Text("Get a Gemini API key • Create key") }
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = model,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Selected model") },
                        trailingIcon = { TextButton(onClick = { modelMenuExpanded = true }, enabled = selectableModels.isNotEmpty()) { Text("Choose") } },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = modelMenuExpanded && selectableModels.isNotEmpty(),
                        onDismissRequest = { modelMenuExpanded = false },
                        modifier = Modifier.fillMaxWidth(0.92f)
                    ) {
                        selectableModels.forEach { candidate ->
                            DropdownMenuItem(
                                text = { Text(candidate + if (candidate in setOf("gemini-helium", "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-2.5-flash-lite")) " • Free tier listed" else "") },
                                onClick = { model = candidate; modelMenuExpanded = false }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = freeTierOnly, onClick = { freeTierOnly = !freeTierOnly }, label = { Text("Free tier only") })
                    OutlinedButton(onClick = {
                        scope.launch {
                            status = "Fetching Gemini models…"
                            runCatching { LlmClient().listGeminiModels(currentSettings()) }
                                .onSuccess {
                                    availableModels = it.sortedWith(compareBy<String> {
                                        when (it) { "gemini-helium" -> 0; "gemini-4-hydrogen" -> 1; else -> 2 }
                                    }.thenBy { it })
                                    status = "Found ${it.size} models supporting generateContent. Free-tier availability is account and quota dependent."
                                    val freeChoices = availableModels.filter { candidate -> candidate in freeTierModels }
                                    modelMenuExpanded = (if (freeTierOnly) freeChoices else availableModels).isNotEmpty()
                                    if (freeTierOnly && model !in freeChoices) model = freeChoices.firstOrNull() ?: model
                                    else if (model !in availableModels) model = availableModels.firstOrNull() ?: model
                                }
                                .onFailure { status = it.message ?: "Model discovery failed" }
                        }
                    }, modifier = Modifier.weight(1f), enabled = provider == Provider.GEMINI) { Text("Fetch / Refresh Models") }
                }
                OutlinedTextField(value = language, onValueChange = { language = it }, label = { Text("Language: auto / ar-EG / en-US") }, modifier = Modifier.fillMaxWidth())
                Text("Voice • الصوت", style = MaterialTheme.typography.titleMedium)
                Text("Select an installed Android voice. Network voices are preferred when available; voice quality depends on the installed TTS engine.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = voiceName, onValueChange = { voiceName = it; previewVoice.selectVoice(it) }, label = { Text("Preferred installed voice name") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { installedVoices = previewVoice.availableVoiceNames(); showVoicePicker = installedVoices.isNotEmpty(); status = if (installedVoices.isEmpty()) "No matching voices are ready yet. Try refresh again after the TTS engine initializes." else "Found ${installedVoices.size} installed voices" }, modifier = Modifier.weight(1f)) { Text("Refresh voices") }
                    OutlinedButton(onClick = { previewVoice.selectVoice(voiceName); previewVoice.speak(if (language.startsWith("ar")) "مرحباً، هذا اختبار صوت سكاي تاتش." else "Hello. This is a SkyTouch voice test.") }) { Text("Preview") }
                }
                Button(
                    onClick = {
                        store.save(currentSettings())
                        status = "Settings encrypted and saved"
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save settings") }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            status = "Testing selected model…"
                            runCatching { LlmClient().testConfiguration(currentSettings()) }
                                .onSuccess { status = it }
                                .onFailure { status = it.message ?: "Configuration test failed" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Check configuration") }

                if (showVoicePicker) AlertDialog(
                    onDismissRequest = { showVoicePicker = false },
                    title = { Text("Installed voices") },
                    text = { Column(Modifier.height(300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        installedVoices.forEach { candidate -> TextButton(onClick = { voiceName = candidate; previewVoice.selectVoice(candidate); showVoicePicker = false }) { Text(candidate) } }
                    } },
                    confirmButton = { TextButton(onClick = { showVoicePicker = false }) { Text("Close") } }
                )
                Text("Floating controls • أدوات عائمة", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = {
                        if (!Settings.canDrawOverlays(this@MainActivity)) status = "Grant overlay permission first"
                        else {
                            FloatingOverlayService.start(this@MainActivity)
                            status = "Floating controls started"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Start overlay") }
                OutlinedButton(
                    onClick = {
                        stopService(Intent(this@MainActivity, FloatingOverlayService::class.java))
                        status = "Overlay stopped"
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Stop overlay") }

                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2633))) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Status: $status", color = Color(0xFF55D6BE))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Commands: open [app], back, home, recents, stop. Screen labels and controls are read after enabling Accessibility. Passwords and editable field contents are excluded. Screen context may be sent to your selected AI provider when planning tasks.",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}