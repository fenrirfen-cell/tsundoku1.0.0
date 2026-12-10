package eu.kanade.presentation.more

import android.content.Context
import android.util.Base64
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Optional web search for Story Detective / Expedition with YOUR OWN key (Tavily or Exa). Off unless you add a key.
 * - Keys are encrypted with an AES key kept in the Android Keystore and stored on this device only: the prefs file holds
 *   only ciphertext, useless anywhere else (the Keystore key never leaves the phone). Per profile (another profile on
 *   the phone can't use your key), never synced, never logged.
 * - Only the words you typed are sent, plus "manga OR manhwa OR novel"; nothing about your Library.
 * - Never billed by MugiVerse: requests go straight from your phone to the provider under your key.
 */
object MugiSearchKeys {

    enum class Provider(val label: String) { TAVILY("Tavily"), EXA("Exa") }

    private const val ALIAS = "mugi_search_keys"
    private const val PREFS = "mugi_search_keys"
    private val json = Json { ignoreUnknownKeys = true }

    private fun secretKey(): javax.crypto.SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? javax.crypto.SecretKey)?.let { return it }
        val gen = javax.crypto.KeyGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            android.security.keystore.KeyGenParameterSpec.Builder(
                ALIAS, android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
            ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE).build(),
        )
        return gen.generateKey()
    }

    fun set(context: Context, p: Provider, key: String?) {
        val prefs = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileStore.scopedPrefsName(context, PREFS), Context.MODE_PRIVATE)
        if (key.isNullOrBlank()) { prefs.edit().remove(p.name).apply(); return }
        runCatching {
            val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply { init(javax.crypto.Cipher.ENCRYPT_MODE, secretKey()) }
            val enc = c.doFinal(key.trim().toByteArray())
            prefs.edit().putString(p.name, Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(enc, Base64.NO_WRAP)).apply()
        }
    }

    private fun get(context: Context, p: Provider): String? = runCatching {
        val v = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileStore.scopedPrefsName(context, PREFS), Context.MODE_PRIVATE).getString(p.name, null) ?: return null
        val (iv, enc) = v.split(':', limit = 2).let { Base64.decode(it[0], Base64.NO_WRAP) to Base64.decode(it[1], Base64.NO_WRAP) }
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(javax.crypto.Cipher.DECRYPT_MODE, secretKey(), javax.crypto.spec.GCMParameterSpec(128, iv))
        }
        String(c.doFinal(enc))
    }.getOrNull()

    fun has(context: Context, p: Provider): Boolean = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileStore.scopedPrefsName(context, PREFS), Context.MODE_PRIVATE).contains(p.name)

    /** Titles of the top results from whichever provider has a key (Tavily first): (provider, title). */
    suspend fun search(context: Context, query: String): List<Pair<String, String>> {
        if (MugiTrackerLists.incognito()) return emptyList()
        val client = Injekt.get<NetworkHelper>().client
        get(context, Provider.TAVILY)?.let { key ->
            val body = buildJsonObject { put("api_key", key); put("query", query); put("max_results", 5) }.toString().toRequestBody("application/json".toMediaType())
            val text = runCatching { client.newCall(POST("https://api.tavily.com/search", body = body)).awaitSuccess().use { it.body.string() } }.getOrNull()
            val titles = text?.let { titlesOf(it, "results") }.orEmpty()
            if (titles.isNotEmpty()) return titles.map { "Tavily" to it }
        }
        get(context, Provider.EXA)?.let { key ->
            val body = buildJsonObject { put("query", query); put("numResults", 5) }.toString().toRequestBody("application/json".toMediaType())
            val headers = okhttp3.Headers.headersOf("x-api-key", key)
            val text = runCatching { client.newCall(POST("https://api.exa.ai/search", headers = headers, body = body)).awaitSuccess().use { it.body.string() } }.getOrNull()
            return text?.let { titlesOf(it, "results") }.orEmpty().map { "Exa" to it }
        }
        return emptyList()
    }

    /** Pure (tested): result titles from a provider's JSON. */
    fun titlesOf(text: String, field: String): List<String> = runCatching {
        ((json.parseToJsonElement(text) as? JsonObject)?.get(field) as? JsonArray).orEmpty()
            .mapNotNull { ((it as? JsonObject)?.get("title") as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim() }
            .filter { it.isNotEmpty() }
    }.getOrDefault(emptyList())
}
