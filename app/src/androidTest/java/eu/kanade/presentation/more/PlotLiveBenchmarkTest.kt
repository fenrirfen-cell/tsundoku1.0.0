package eu.kanade.presentation.more

import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit opt-in, public benchmark clues only, disposable emulator profile. Skipped by ordinary test runs. */
@RunWith(AndroidJUnit4::class)
class PlotLiveBenchmarkTest {
    /** Opt-in: enable and build the device-local plot index from public AniList pages before the cases run. */
    @Test
    fun buildPlotIndex() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("Index build is opt-in", args.getString("plot_public_only") == "yes" && args.getString("plot_index") != null)
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val on = args.getString("plot_index") == "on"
        MugiPlotIndex.setEnabled(ctx, on)
        val started = SystemClock.elapsedRealtime()
        val pages = if (on) withTimeout(30 * 60_000) { MugiPlotIndex.build(ctx, waitWhileBusy = false) } else 0
        val result = buildJsonObject {
            put("enabled", on)
            put("pages", pages)
            put("docs", if (on) MugiPlotIndex.size(ctx) else 0)
            put("elapsed_ms", SystemClock.elapsedRealtime() - started)
            putJsonObject("requests") { MugiCatalogs.outcomes().forEach { (k, v) -> put(k, v) } }
        }
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply {
            putString("plot_index_result", Base64.encodeToString(result.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        })
    }

    @Test
    fun runPublicCase() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val encoded = args.getString("plot_case")
        assumeTrue("Live benchmark is opt-in", args.getString("plot_public_only") == "yes" && encoded != null)
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        Vault.ensureLoaded()
        check(!Vault.secretView.value && !Vault.readLocked() && !MugiTrackerLists.incognito())
        val row = Json.parseToJsonElement(String(Base64.decode(encoded!!, Base64.DEFAULT), Charsets.UTF_8)).jsonObject
        fun str(k: String) = row[k]?.jsonPrimitive?.contentOrNull
        val id = requireNotNull(str("case_id"))
        val mode = requireNotNull(str("mode"))
        val clue = requireNotNull(str("query")).take(400)
        require(mode == "plot" || mode == "title")
        val format = str("format_hint")?.let { MugiExpedition.Format.valueOf(it) }
        val started = SystemClock.elapsedRealtime()
        val diagnostics = linkedMapOf<String, Int>()
        val candidates = withTimeout(60_000) {
            MugiExpedition.detective2(
                ctx,
                MugiExpedition.Clues(format = format, description = clue.takeIf { mode == "plot" }),
                title = clue.takeIf { mode == "title" },
                diagnostics = diagnostics,
            )
        }
        val result = buildJsonObject {
            put("case_id", id)
            put("elapsed_ms", SystemClock.elapsedRealtime() - started)
            putJsonArray("ranked_ids") { candidates.forEach { add(it.card.ref) } }
            putJsonObject("retrieval_counts") { diagnostics.forEach { (key, value) -> put(key, value) } }
        }
        // Do not log the query, titles, descriptions, credentials or library content.
        val payload = Base64.encodeToString(result.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply {
            putString("plot_result", payload)
        })
    }
}
