package org.ssmap

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class Exchange(val question: String, val answer: String)

internal data class AssistantSession(val connection: AssistantConnection, val history: List<Exchange> = emptyList())

internal class AssistantStore(private val preferences: SharedPreferences) {
    private val alias = "assistant"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun load(): AssistantSession? {
        val bytes = Base64.getDecoder().decode(preferences.getString(alias, null) ?: return null)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        val data = JSONObject(String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8))
        val history = data.getJSONArray("history")
        return AssistantSession(AssistantConnection(data.getBoolean("local"), data.getString("url"),
            data.getString("model"), data.getString("key")), List(history.length()) {
            val pair = history.getJSONArray(it)
            Exchange(pair.getString(0), pair.getString(1))
        })
    }

    fun save(session: AssistantSession?) {
        if (session == null) {
            check(preferences.edit().remove(alias).commit())
            return
        }
        val data = with(session.connection) {
            JSONObject().put("local", local).put("url", url).put("model", model).put("key", token)
                .put("history", JSONArray().apply {
                    session.history.forEach { put(JSONArray().put(it.question).put(it.answer)) }
                })
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(data.toString().toByteArray())
        check(preferences.edit().putString(alias, Base64.getEncoder().encodeToString(bytes)).commit())
    }
}
