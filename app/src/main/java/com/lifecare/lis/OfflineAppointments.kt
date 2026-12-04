package com.lifecare.lis

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import java.time.Instant
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Each offline copy is encrypted with a password-derived key and never backed up. */
class OfflineAppointments(private val context: Context) {
    private var sessionFile: java.io.File? = null
    private var sessionKey: ByteArray? = null
    private var sessionSalt: ByteArray? = null
    private val ownerFile get() = context.noBackupFilesDir.resolve("appointment_cache_owner")
    private fun locator(email: String): String {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "lifecare_offline_locator"
        val key = (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY).setDigests(KeyProperties.DIGEST_SHA256).build())
        }.generateKey()
        return Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(email.trim().lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
    private fun derive(password: String, salt: ByteArray): ByteArray {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, 600_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { chars.fill('\u0000'); spec.clearPassword() }
    }
    private fun decode(value: String) = Base64.decode(value, Base64.NO_WRAP)
    private fun encode(value: ByteArray) = Base64.encodeToString(value, Base64.NO_WRAP)
    private fun file(email: String) = context.noBackupFilesDir.resolve("offline_v2_" + locator(email))
    private fun decrypt(data: JSONObject, key: ByteArray): JSONObject {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, decode(data.getString("iv")))) }
        return JSONObject(String(cipher.doFinal(decode(data.getString("ciphertext"))), Charsets.UTF_8))
    }
    suspend fun unlock(email: String, password: String): JSONObject? = withContext(Dispatchers.IO) {
        var derived: ByteArray? = null
        try {
            val file = file(email)
            if (!file.exists()) return@withContext null
            val data = JSONObject(file.readText())
            derived = derive(password, decode(data.getString("salt")))
            decrypt(data, derived)
        } catch (_: Exception) { null } finally { derived?.fill(0) }
    }
    suspend fun prepare(email: String, password: String, id: String, clearReminders: () -> Unit) = withContext(Dispatchers.IO) {
        endSession()
        val owner = java.security.MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
        val previous = try { ownerFile.takeIf { it.exists() }?.readText() } catch (_: Exception) { null }
        if (id.isBlank() || previous != owner) clearReminders()
        if (id.isNotBlank()) ownerFile.writeText(owner)
        // Remove the previous device-unlock-only cache when the user signs in online.
        context.noBackupFilesDir.resolve("appointment_cache_v1").delete()
        val target = file(email)
        var salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        var key: ByteArray? = null
        if (target.exists()) {
            try {
                val data = JSONObject(target.readText())
                val oldSalt = decode(data.getString("salt"))
                val oldKey = derive(password, oldSalt)
                try { decrypt(data, oldKey); salt = oldSalt; key = oldKey } catch (_: Exception) { oldKey.fill(0); target.delete() }
            } catch (_: Exception) { target.delete() }
        }
        sessionFile = target; sessionSalt = salt; sessionKey = key ?: derive(password, salt)
    }
    fun save(items: List<JSONObject>) {
        val target = sessionFile ?: return
        val key = sessionKey ?: return
        val salt = sessionSalt ?: return
        val filtered = JSONArray()
        items.forEach { item ->
            val tests = JSONArray(); val source = item.optJSONArray("tests") ?: JSONArray()
            for (i in 0 until source.length()) source.optJSONObject(i)?.optString("name")?.let { tests.put(it) }
            filtered.put(JSONObject().put("date", item.optString("appointment_date")).put("status", item.optString("status")).put("reason", item.optString("reason", "")).put("tests", tests))
        }
        val bytes = JSONObject().put("updated", Instant.now().toString()).put("appointments", filtered).toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES")) }
        val wrapper = JSONObject().put("salt", encode(salt)).put("iv", encode(cipher.iv)).put("ciphertext", encode(cipher.doFinal(bytes)))
        val temp = java.io.File(target.parentFile, target.name + ".tmp")
        temp.writeText(wrapper.toString())
        if (!temp.renameTo(target)) { target.writeText(wrapper.toString()); temp.delete() }
    }
    fun endSession() { sessionKey?.fill(0); sessionKey = null; sessionSalt = null; sessionFile = null }
    fun invalidateCurrent() { sessionFile?.delete(); endSession() }
}
