package com.swordfish.lemuroid.lib.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsClipTextTest {
    @Test
    fun `text within the limit is passed through untouched`() {
        val text = "line one\nline two\nline three"

        val result = DiagnosticsClipText.forClipboard(text, limit = 1000)

        assertEquals(text, result.text)
        assertFalse(result.trimmed)
    }

    @Test
    fun `text exactly at the limit is not trimmed`() {
        val text = "0123456789"

        val result = DiagnosticsClipText.forClipboard(text, limit = 10)

        assertEquals(text, result.text)
        assertFalse(result.trimmed)
    }

    @Test
    fun `oversized text keeps the newest lines`() {
        val text = (1..100).joinToString("\n") { "line $it" }

        val result = DiagnosticsClipText.forClipboard(text, limit = 30)

        assertTrue(result.trimmed)
        assertTrue(result.text.endsWith("line 100"))
        assertFalse(result.text.contains("line 1\n"))
    }

    @Test
    fun `trimming starts on a line boundary`() {
        val text = (1..100).joinToString("\n") { "line $it" }

        val result = DiagnosticsClipText.forClipboard(text, limit = 30)

        // A fixed-offset cut lands mid-line; the leading fragment must be dropped so the clip
        // opens on a whole line rather than something that reads as corruption.
        result.text.lines().forEach { assertTrue(it.isEmpty() || it.startsWith("line ")) }
    }

    @Test
    fun `a single oversized line still yields text`() {
        val text = "x".repeat(500)

        val result = DiagnosticsClipText.forClipboard(text, limit = 100)

        assertTrue(result.trimmed)
        assertEquals(100, result.text.length)
    }
}
