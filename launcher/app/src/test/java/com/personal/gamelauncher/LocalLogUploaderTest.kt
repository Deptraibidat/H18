package com.personal.gamelauncher

import com.personal.gamelauncher.bridge.LocalLogUploader
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLogUploaderTest {
    @Test
    fun acceptsOnlyPrivateLanHosts() {
        assertTrue(LocalLogUploader.isPrivateLanHost("localhost"))
        assertTrue(LocalLogUploader.isPrivateLanHost("127.0.0.1"))
        assertTrue(LocalLogUploader.isPrivateLanHost("192.168.31.139"))
        assertTrue(LocalLogUploader.isPrivateLanHost("10.0.0.5"))
        assertTrue(LocalLogUploader.isPrivateLanHost("172.16.0.1"))
        assertTrue(LocalLogUploader.isPrivateLanHost("172.31.255.254"))

        assertFalse(LocalLogUploader.isPrivateLanHost("172.32.0.1"))
        assertFalse(LocalLogUploader.isPrivateLanHost("8.8.8.8"))
        assertFalse(LocalLogUploader.isPrivateLanHost("example.com"))
        assertFalse(LocalLogUploader.isPrivateLanHost("github.com"))
        assertFalse(LocalLogUploader.isPrivateLanHost(""))
    }
}
