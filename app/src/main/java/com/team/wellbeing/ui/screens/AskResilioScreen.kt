package com.team.wellbeing.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import com.team.wellbeing.ai.ResilioChatClient
import com.team.wellbeing.ai.ResilioChatContextBuilder
import com.team.wellbeing.ai.ResilioChatMessage
import com.team.wellbeing.ai.ResilioChatSettings
import com.team.wellbeing.ai.ResilioChatSettingsStore
import com.team.wellbeing.data.DailyWellbeingRecord
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AskResilioDialog(
    records: List<DailyWellbeingRecord>,
    openSettings: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(ResilioChatSettingsStore.load(context)) }
    var baseUrl by remember { mutableStateOf(settings.baseUrl) }
    var model by remember { mutableStateOf(settings.model) }
    // Do not keep the saved credential in Compose state; decrypt it only for a request.
    var apiKey by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(openSettings || !settings.hasApiKey) }
    var showConsent by remember { mutableStateOf(false) }
    var pendingPrompt by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val messages = remember {
        mutableStateListOf(
            ResilioChatMessage(
                "assistant",
                "Hi, I’m Pip from Resilio. Ask about the screen-time, sleep and stress entries you have recorded. I’ll tell you when the history is incomplete."
            )
        )
    }
    val listState = rememberLazyListState()

    fun sendAfterConsent(prompt: String) {
        if (isSending) return
        val currentSettings = ResilioChatSettingsStore.load(context)
        val currentKey = ResilioChatSettingsStore.loadApiKey(context)
        if (!currentSettings.hasApiKey || currentKey.isBlank()) {
            showSettings = true
            errorMessage = if (currentSettings.hasApiKey) {
                "The saved key could not be decrypted. Remove it and enter the provider key again."
            } else {
                "Add your provider API key before sending a message."
            }
            return
        }
        if (!currentSettings.dataSharingAllowed) {
            pendingPrompt = prompt
            showConsent = true
            return
        }
        val conversation = messages.toList() + ResilioChatMessage("user", prompt)
        messages += ResilioChatMessage("user", prompt)
        draft = ""
        errorMessage = null
        isSending = true
        coroutineScope.launch {
            try {
                val snapshot = withContext(Dispatchers.IO) {
                    ResilioChatContextBuilder.build(records, LocalDate.now())
                }
                val response = ResilioChatClient.reply(
                    settings = currentSettings,
                    apiKey = currentKey,
                    contextSummary = snapshot,
                    conversation = conversation
                )
                messages += ResilioChatMessage("assistant", response)
            } catch (exception: Exception) {
                errorMessage = exception.message?.take(240) ?: "Ask Resilio could not reach the provider. Check your connection and settings."
            } finally {
                isSending = false
            }
        }
    }

    LaunchedEffect(messages.size, isSending) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.94f).padding(horizontal = 8.dp, vertical = 8.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ResilioMascot(Modifier.size(46.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Ask Resilio", color = MaterialTheme.colorScheme.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Your recorded wellbeing history", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                    IconButton(onClick = { showSettings = !showSettings; errorMessage = null }) {
                        Icon(
                            if (showSettings) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.Settings,
                            contentDescription = if (showSettings) "Back to chat" else "Provider settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close Ask Resilio", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (showSettings) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Connect your AI provider", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "Use a free OpenAI-compatible provider such as OpenRouter or Groq. The endpoint and model are editable; your API key is encrypted with Android Keystore on this device.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp
                        )
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Provider base URL") },
                            placeholder = { Text("https://openrouter.ai/api/v1") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                        )
                        OutlinedTextField(
                            value = model,
                            onValueChange = { model = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Model") },
                            placeholder = { Text("openrouter/free") },
                            singleLine = true
                        )
                        Text("FREE PROVIDER PRESETS", color = MaterialTheme.colorScheme.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            AssistChip(
                                onClick = {
                                    baseUrl = "https://openrouter.ai/api/v1"
                                    model = "openrouter/free"
                                },
                                label = { Text("OpenRouter · Free", fontSize = 10.sp) }
                            )
                            AssistChip(
                                onClick = {
                                    baseUrl = "https://api.groq.com/openai/v1"
                                    model = "openai/gpt-oss-20b"
                                },
                                label = { Text("Groq · Free", fontSize = 10.sp) }
                            )
                        }
                        Text(
                            "OpenRouter routes to an available free model. Groq's free plan has published per-model request/token limits. Free access is rate-limited and provider quotas can change; an API key is still required.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(if (settings.hasApiKey) "API key (leave blank to keep saved key)" else "API key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                        Text(
                            "Requests go directly from this phone to your configured provider over HTTPS. Free plans have rate limits and availability restrictions; provider quotas can change. Resilio does not operate a chatbot server and cannot recover a lost API key. Do not use an endpoint you do not trust.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 15.sp
                        )
                        if (settings.dataSharingAllowed) {
                            TextButton(onClick = {
                                ResilioChatSettingsStore.setDataSharingAllowed(context, false)
                                settings = ResilioChatSettingsStore.load(context)
                            }) { Text("Turn off data sharing consent") }
                        }
                        if (settings.hasApiKey) {
                            OutlinedButton(
                                onClick = {
                                    ResilioChatSettingsStore.clearApiKey(context)
                                    apiKey = ""
                                    settings = ResilioChatSettingsStore.load(context)
                                    showSettings = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Remove saved API key") }
                        }
                        Button(
                            onClick = {
                                try {
                                    ResilioChatSettingsStore.save(context, baseUrl, model, apiKey, settings.dataSharingAllowed)
                                    apiKey = ""
                                    settings = ResilioChatSettingsStore.load(context)
                                    errorMessage = if (settings.hasApiKey) null else "Enter an API key to enable Ask Resilio."
                                    if (settings.hasApiKey) showSettings = false
                                } catch (exception: Exception) {
                                    errorMessage = exception.message ?: "Could not save provider settings."
                                }
                            },
                            enabled = baseUrl.startsWith("https://", ignoreCase = true) && model.isNotBlank() && (apiKey.isNotBlank() || settings.hasApiKey),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) { Text("Save provider settings") }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(messages) { _, message ->
                            val isUser = message.role == "user"
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth(0.88f)
                                ) {
                                    Text(
                                        message.content,
                                        Modifier.padding(12.dp),
                                        color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                        if (isSending) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text("Checking your recorded data…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                    if (messages.size == 1 && !isSending) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("What patterns appear in my last 30 days?", "Compare my recorded sleep and screen time.", "What does my latest stress check-in show?").forEach { suggestion ->
                                AssistChip(onClick = { sendAfterConsent(suggestion) }, label = { Text(suggestion, fontSize = 10.sp) })
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Ask about your recorded data…", fontSize = 11.sp) },
                            maxLines = 3
                        )
                        IconButton(
                            enabled = draft.isNotBlank() && !isSending,
                            onClick = { sendAfterConsent(draft.trim()) }
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send message", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Text("Only aggregated screen-time and self-reported sleep/stress data are shared after consent. App names are not sent.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, lineHeight = 13.sp)
                }
                errorMessage?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(message, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                }
            }
        }
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false; pendingPrompt = null },
            title = { Text("Share a Resilio data summary?") },
            text = {
                Text(
                    "To answer, Ask Resilio sends your question and a 30-day summary of screen-time totals plus self-reported sleep and stress to the provider you configured. App names and package labels are excluded. This leaves the device and is subject to the provider's privacy policy. Free models have quotas; choosing a paid model may incur charges. You can turn consent off in settings.",
                    fontSize = 13.sp, lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ResilioChatSettingsStore.setDataSharingAllowed(context, true)
                    settings = ResilioChatSettingsStore.load(context)
                    val prompt = pendingPrompt
                    pendingPrompt = null
                    showConsent = false
                    if (prompt != null) sendAfterConsent(prompt)
                }) { Text("Allow and continue") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingPrompt = null
                    showConsent = false
                }) { Text("Not now") }
            }
        )
    }
}

@Composable
internal fun ResilioMascot(modifier: Modifier = Modifier) {
    val face = MaterialTheme.colorScheme.primaryContainer
    val eye = MaterialTheme.colorScheme.onPrimaryContainer
    val pupil = MaterialTheme.colorScheme.primary
    val beakColor = MaterialTheme.colorScheme.tertiary
    Canvas(modifier.background(face, CircleShape)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension * 0.5f
        drawCircle(face, radius, Offset(cx, cy))
        val eyeY = cy - radius * 0.08f
        val eyeOffset = radius * 0.36f
        drawCircle(eye, radius * 0.23f, Offset(cx - eyeOffset, eyeY))
        drawCircle(eye, radius * 0.23f, Offset(cx + eyeOffset, eyeY))
        drawCircle(pupil, radius * 0.10f, Offset(cx - eyeOffset, eyeY))
        drawCircle(pupil, radius * 0.10f, Offset(cx + eyeOffset, eyeY))
        val beak = Path().apply {
            moveTo(cx, cy + radius * 0.02f)
            lineTo(cx - radius * 0.15f, cy + radius * 0.25f)
            lineTo(cx + radius * 0.15f, cy + radius * 0.25f)
            close()
        }
        drawPath(beak, beakColor)
        drawArc(
            color = eye,
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(cx - radius * 0.25f, cy + radius * 0.12f),
            size = androidx.compose.ui.geometry.Size(radius * 0.5f, radius * 0.32f),
            style = Stroke(width = radius * 0.045f)
        )
    }
}
