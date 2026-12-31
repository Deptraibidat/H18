package com.personal.gamelauncher

import com.personal.gamelauncher.bridge.GitHubLogUploader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubLogUploaderTest {
    @Test
    fun redactsGameTitleAndTruncatesSafely() {
        val raw = "HEADER: MySecretGame\n" + "line\n".repeat(2000) + "TAIL_MARKER_END"
        val body = GitHubLogUploader.prepareIssueBody(
            rawBundle = raw,
            gameTitle = "MySecretGame",
            redactGameTitle = true,
            maxChars = 1500
        )
        assertFalse(body.contains("MySecretGame"))
        assertTrue(body.contains("[REDACTED_GAME]"))
        assertTrue(body.contains("TAIL_MARKER_END"))
        assertTrue(body.startsWith("```text\n"))
        assertTrue(body.endsWith("\n```"))
    }

    @Test
    fun buildsExpectedUrlsAndEscapesJson() {
        assertEquals(
            "https://api.github.com/repos/Deptraibidat/H18/issues",
            GitHubLogUploader.buildApiIssuesUrl("https://github.com/Deptraibidat/H18/")
        )
        val browserUrl = GitHubLogUploader.buildBrowserIssueUrl("Deptraibidat/H18", "Crash -2", "Paste log")
        assertTrue(browserUrl.startsWith("https://github.com/Deptraibidat/H18/issues/new?"))
        assertEquals("a\\\"b\\nc\\\\d", GitHubLogUploader.escapeJsonString("a\"b\nc\\d"))
    }
}
