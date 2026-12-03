package com.eosoclub.ourhome.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Pauses on new requests (web lib/requestModules.ts): what a request is paused
// under, and the settings and module JSON from servers with and without them.
class RequestPausesTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val everyField = Json { encodeDefaults = true; explicitNulls = true }

    @Test
    fun pauseTargetMatchesTheWeb() {
        assertEquals("movie", pauseTarget("media", "movie", issue = false))
        assertEquals("tv", pauseTarget("media", "tv", issue = false))
        // A problem report is never paused.
        assertNull(pauseTarget("media", "tv", issue = true))
        assertNull(pauseTarget("media", "", issue = false))
        assertEquals("maintenance", pauseTarget("maintenance", null, issue = false))
        assertEquals("purchase", pauseTarget("purchase", null, issue = false))
        assertNull(pauseTarget("", "", issue = false))
    }

    @Test
    fun withAndOfTouchOnlyTheirTarget() {
        val full = RequestPause("closed", "Storage is full")
        val p = RequestPauses().with("tv", full)
        assertEquals(full, p.of("tv"))
        assertNull(p.of("movie"))
        assertEquals(p, p.with("gardening", full))
    }

    @Test
    fun olderServerSendsNoPauses() {
        val module = json.decodeFromString<RequestModule>("""{"id":"media","workflow":"approve","label":"Media"}""")
        assertTrue(module.pauses.isEmpty())
        val settings = json.decodeFromString<RequestModuleSettings>("""{"media":{},"maintenance":{}}""")
        assertEquals(RequestPauses(), settings.pauses)
    }

    @Test
    fun readsAndSendsPauses() {
        val module = json.decodeFromString<RequestModule>(
            """{"id":"media","workflow":"approve","label":"Media",
               "pauses":[{"target":"movie","mode":"closed","message":"Storage is full","until":"2026-12-10"}]}""",
        )
        assertEquals(RequestPauseView("movie", "closed", "Storage is full", "2026-12-10"), module.pauses.single())
        // Saving sends every target, open ones as null, which the server reads as open.
        val sent = everyField.encodeToString(RequestModuleSettings(pauses = RequestPauses(movie = RequestPause("warn", "Slow"))))
        assertTrue(sent.contains(""""pauses":{"movie":{"mode":"warn","message":"Slow","until":null},"tv":null"""))
    }
}
