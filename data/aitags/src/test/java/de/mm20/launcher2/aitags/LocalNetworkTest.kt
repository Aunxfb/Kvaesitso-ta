package de.mm20.launcher2.aitags

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkTest {

    @Test
    fun `private ipv4 ranges are local`() {
        assertTrue(isLocalNetworkHost("https://10.69.69.9:46061/v1"))
        assertTrue(isLocalNetworkHost("http://192.168.1.20:8080/v1"))
        assertTrue(isLocalNetworkHost("http://172.16.0.1/v1"))
        assertTrue(isLocalNetworkHost("http://172.31.255.254/v1"))
        assertTrue(isLocalNetworkHost("http://127.0.0.1:11434/v1"))
        assertTrue(isLocalNetworkHost("http://169.254.10.10/v1"))
    }

    @Test
    fun `public ipv4 addresses are not local`() {
        assertFalse(isLocalNetworkHost("https://8.8.8.8/v1"))
        assertFalse(isLocalNetworkHost("https://172.32.0.1/v1"))
        assertFalse(isLocalNetworkHost("https://192.169.0.1/v1"))
    }

    @Test
    fun `loopback and local names are local`() {
        assertTrue(isLocalNetworkHost("http://localhost:11434/v1"))
        assertTrue(isLocalNetworkHost("http://nas.local:1234/v1"))
        assertTrue(isLocalNetworkHost("http://[::1]:11434/v1"))
        assertTrue(isLocalNetworkHost("http://[fe80::1]:11434/v1"))
        assertTrue(isLocalNetworkHost("http://[fd00::1]:11434/v1"))
    }

    @Test
    fun `public hostnames are not local`() {
        assertFalse(isLocalNetworkHost("https://api.openai.com/v1"))
        assertFalse(isLocalNetworkHost("https://openrouter.ai/api/v1"))
        assertFalse(isLocalNetworkHost("https://fcdn.example.com/v1"))
        assertFalse(isLocalNetworkHost("http://[2001:4860:4860::8888]/v1"))
    }

    @Test
    fun `invalid urls are not local`() {
        assertFalse(isLocalNetworkHost(""))
        assertFalse(isLocalNetworkHost("not a url"))
    }
}
