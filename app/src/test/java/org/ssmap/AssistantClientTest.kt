package org.ssmap

import org.junit.Assert.*
import org.junit.Test

class AssistantClientTest {
    private val cloud = AssistantConnection(model = "test", token = "fake")
    private val local = AssistantConnection(true, OLLAMA, "test")

    @Test fun acceptsCompatibleBaseAndFullUrls() {
        for (url in providers.values + OLLAMA) {
            val connection = if (url == OLLAMA) local else cloud.copy(url = url)
            val expected = "$url/chat/completions"
            assertEquals(expected, connection.endpoint().toString())
            assertEquals(expected, connection.copy(url = "$expected/").endpoint().toString())
        }
        assertEquals(local.endpoint(), local.copy(url = "http://localhost:11434").endpoint())
        assertNotNull(local.copy(url = "https://server.local/v1").endpoint())
    }

    @Test fun rejectsUnsafeAddressesAndInvalidCredentials() {
        assertNull(cloud.copy(url = OLLAMA).endpoint())
        assertNull(cloud.copy(token = "").endpoint())
        assertNull(local.copy(model = " ").endpoint())
        assertNull(local.copy(token = "key\ninvalid").endpoint())
        for (url in listOf("http://localhost.example", "http://192.168.1.2", "https://key@server",
            "https://host?key=abc", "ftp://localhost", "")) {
            assertNull(local.copy(url = url).endpoint())
        }
    }
}
