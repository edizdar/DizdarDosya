package com.eroldizdar.dizdardosya

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun isNewerVersion_comparesSemanticVersionsCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("1.0.1", "1.0.0"))
        assertTrue(UpdateChecker.isNewerVersion("v1.1.0", "1.0.9"))
        assertTrue(UpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun formatBytes_formatsUnitsReadable() {
        assertEquals("512 B", LocalWifiFileServer.formatBytes(512L))
        assertTrue(LocalWifiFileServer.formatBytes(2048L).endsWith("KB"))
        assertTrue(LocalWifiFileServer.formatBytes(5L * 1024L * 1024L).endsWith("MB"))
        assertTrue(LocalWifiFileServer.formatBytes(2L * 1024L * 1024L * 1024L).endsWith("GB"))
    }
}
