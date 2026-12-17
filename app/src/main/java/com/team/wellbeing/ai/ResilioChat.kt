package com.team.wellbeing.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.data.WellbeingAnalyzer
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Configuration for an OpenAI-compatible Chat Completions endpoint. */
data class ResilioChatSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    val hasApiKey: Boolean = false,
    val dataSharingAllowed: Boolean = false
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://openrouter.ai/api/v1"
        const val DEFAULT_MODEL = "openrouter/free"
    }
}

data class ResilioChatMessage(val role: String, val content: String)

/**
 * Stores non-secret endpoint settings in private app preferences and the provider
 * key as AES-GCM ciphertext encrypted by an Android Keystore key. The raw key is
 * never written to preferences, logs, BuildConfig or source files.
 */
object ResilioChatSettingsStore {
    private const val PREFS = "resilio_chat_settings"
    private const val KEY_ALIAS = "resilio_chat_api_key_aes"
    private const val BASE_URL = "base_url"
    private const val MODEL = "model"
    private const val ALLOW_SHARING = "allow_data_sharing"
    private const val KEY_IV = "api_key_iv"
    private const val KEY_CIPHERTEXT = "api_key_ciphertext"

    fun load(context: Context): ResilioChatSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val secretExists = prefs.contains(KEY_IV) && prefs.contains(KEY_CIPHERTEXT)
        return ResilioChatSettings(
            baseUrl = prefs.getString(BASE_URL, ResilioChatSettings.DEFAULT_BASE_URL).orEmpty(),
            model = prefs.getString(MODEL, ResilioChatSettings.DEFAULT_MODEL).orEmpty(),
            hasApiKey = secretExists,
            dataSharingAllowed = prefs.getBoolean(ALLOW_SHARING, false)
        )
    }

    fun loadApiKey(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return runCatching {
            val iv = prefs.getString(KEY_IV, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
                ?: return@runCatching ""
            val encrypted = prefs.getString(KEY_CIPHERTEXT, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
                ?: return@runCatching ""
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun save(
        context: Context,
        baseUrl: String,
        model: String,
        apiKey: String,
        dataSharingAllowed: Boolean
    ) {
        require(baseUrl.startsWith("https://", ignoreCase = true)) { "Use an HTTPS provider URL." }
        require(model.isNotBlank()) { "Enter a model name." }
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putString(BASE_URL, baseUrl.trim().trimEnd('/'))
            .putString(MODEL, model.trim())
            .putBoolean(ALLOW_SHARING, dataSharingAllowed)
        if (apiKey.isNotBlank()) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(apiKey.trim().toByteArray(Charsets.UTF_8))
            editor.putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .putString(KEY_CIPHERTEXT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }
        editor.apply()
    }

    fun setDataSharingAllowed(context: Context, allowed: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(ALLOW_SHARING, allowed).apply()
    }

    fun clearApiKey(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_IV).remove(KEY_CIPHERTEXT).putBoolean(ALLOW_SHARING, false).apply()
        runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generateKey()
        }
    }
}

/**
 * Creates a small, date-bounded summary from the exact rows used by Insights.
 * App names, package names and raw per-app usage are deliberately never included.
 */
object ResilioChatContextBuilder {
    fun build(records: List<DailyWellbeingRecord>, referenceDate: LocalDate): String {
        val start = referenceDate.minusDays(29)
        val recent = records.distinctBy { it.dateKey }
            .filter { record ->
                val date = runCatching { LocalDate.parse(record.dateKey) }.getOrNull()
                date != null && date >= start && date <= referenceDate
            }
            .sortedBy { it.dateKey }
        val insights = WellbeingAnalyzer.analyze(recent, referenceDate)
        val lines = recent.map { row ->
            val screen = when (row.usageObservationStatus) {
                UsageObservationStatus.COMPLETE -> row.screenTimeMillis?.let { "verified ${formatHours(it)}" } ?: "not recorded"
                UsageObservationStatus.PARTIAL -> row.screenTimeMillis?.let { "incomplete lower bound ${formatHours(it)}" } ?: "not recorded"
                UsageObservationStatus.LEGACY_UNVERIFIED, null -> row.screenTimeMillis?.let { "historical, coverage unverified ${formatHours(it)}" } ?: "not recorded"
            }
            val sleep = row.sleepMinutes?.let { "self-reported ${it / 60}h ${it % 60}m" } ?: "not reported"
            val quality = row.sleepQuality?.let { "self-reported ${it}/5" } ?: "not reported"
            val stress = row.stressLevel?.let { "self-reported ${it}/10" } ?: "not reported"
            "${row.dateKey}: screen time $screen; sleep $sleep; sleep quality $quality; stress $stress"
        }
        return buildString {
            appendLine("RESILIO LOCAL DATA SNAPSHOT")
            appendLine("Window: $start through $referenceDate (30 calendar days).")
            appendLine("Sources: complete screen time is read from Android UsageStats; sleep, sleep quality and stress are user-reported.")
            appendLine("Partial screen-time values are lower bounds. Legacy values are from an earlier app version whose collection coverage was not recorded.")
            appendLine("Verified screen-time days: ${insights.screenTimeDays}; check-in days: ${insights.checkInDays}; separate sleep entries: ${insights.sleepDays}; separate stress entries: ${insights.stressDays}; verified screen-time/stress matched days: ${insights.matchedDays}.")
            appendLine("Verified average screen time: ${insights.averageScreenTimeMillis?.let(::formatHours) ?: "unavailable"}.")
            appendLine("Self-reported average sleep: ${insights.averageSleepMinutes?.let { "${it / 60}h ${it % 60}m" } ?: "unavailable"}.")
            appendLine("Self-reported average stress: ${insights.averageStress?.let { "%.1f/10".format(java.util.Locale.getDefault(), it) } ?: "unavailable"}.")
            appendLine("Pattern check: ${insights.patternSummary}")
            appendLine("Daily observations (only available fields are recorded; missing entries are not zero):")
            if (lines.isEmpty()) appendLine("No records available in this window.") else lines.forEach(::appendLine)
            append("PRIVACY: this snapshot contains no app labels, package names, contact data or raw app-by-app history.")
        }
    }

    private fun formatHours(millis: Long): String {
        val minutes = millis.coerceAtLeast(0L) / 60_000L
        return "${minutes / 60}h ${minutes % 60}m"
    }
}

/** Direct HTTPS call to the user's configured OpenAI-compatible provider. */
object ResilioChatClient {
    suspend fun reply(
        settings: ResilioChatSettings,
        apiKey: String,
        contextSummary: String,
        conversation: List<ResilioChatMessage>
    ): String = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Add your provider API key in Ask Resilio settings." }
        require(settings.model.isNotBlank()) { "Add a model name in Ask Resilio settings." }
        val baseUrl = settings.baseUrl.trim().trimEnd('/')
        require(baseUrl.startsWith("https://", ignoreCase = true)) { "The provider endpoint must use HTTPS." }
        val endpoint = if (baseUrl.endsWith("/chat/completions", ignoreCase = true)) baseUrl else "$baseUrl/chat/completions"
        val messages = JSONArray().put(
            JSONObject()
                .put("role", "system")
                .put("content", SYSTEM_PROMPT + "\n\n$contextSummary")
        )
        conversation.takeLast(MAX_CONVERSATION_MESSAGES).forEach { message ->
            if (message.role == "user" || message.role == "assistant") {
                messages.put(JSONObject().put("role", message.role).put("content", message.content.take(MAX_MESSAGE_LENGTH)))
            }
        }
        val body = JSONObject().put("model", settings.model).put("messages", messages)
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 25_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            if (baseUrl.contains("openrouter.ai", ignoreCase = true)) {
                setRequestProperty("HTTP-Referer", "https://github.com/c-yogeetha/Resilio---Smart-digital-well-being-app")
                setRequestProperty("X-Title", "Resilio")
            }
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val responseStream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = responseStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val providerMessage = runCatching {
                    JSONObject(responseText).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() }
                throw IllegalStateException(providerMessage ?: "Provider request failed (HTTP $status). Check the endpoint, model and API key.")
            }
            val content = JSONObject(responseText)
                .optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content")
                ?.takeIf { it.isNotBlank() }
            content ?: throw IllegalStateException("The provider returned an empty or unsupported response.")
        } finally {
            connection.disconnect()
        }
    }

    private const val MAX_CONVERSATION_MESSAGES = 12
    private const val MAX_MESSAGE_LENGTH = 2_000
    private val SYSTEM_PROMPT = """
        You are Ask Resilio, an explanatory assistant inside a digital wellbeing app.
        Answer questions using only the supplied Resilio snapshot and the user's messages.
        Never invent measurements, dates, sleep, stress, usage totals or app identities.
        Clearly distinguish verified Android screen-time totals, partial lower bounds,
        historical unverified totals and self-reported check-ins. State when there are
        too few matched observations. Missing values are not zero. Describe associations,
        never causation or medical conclusions. Do not diagnose or prescribe treatment.
        If the snapshot lacks the information needed, say what is unavailable and how
        the user could record it. Keep answers practical and concise.
    """.trimIndent()
}
