package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.auraVaultDataStore by preferencesDataStore(name = "auraguard_encrypted_vault")

data class VaultPreferencesState(
    val onboardingCompleted: Boolean = false,
    val darkThemeEnabled: Boolean = true,
    val pinConfigured: Boolean = false,
    val biometricEnabled: Boolean = false,
    val twoFactorEnabled: Boolean = false,
    val recoveryConfigured: Boolean = false,
    val intruderTrapArmed: Boolean = true,
    val failedPinAttempts: Int = 0,
    val deviceId: String = ""
)

class EncryptedVaultManager(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val PIN_HASH_ENC = stringPreferencesKey("pin_hash_enc")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val TWO_FACTOR_ENABLED = booleanPreferencesKey("two_factor_enabled")
        val TWO_FACTOR_CODE_ENC = stringPreferencesKey("two_factor_code_enc")
        val RECOVERY_HASH_ENC = stringPreferencesKey("recovery_hash_enc")
        val INTRUDER_TRAP_ARMED = booleanPreferencesKey("intruder_trap_armed")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val ENCRYPTED_HISTORY_BLOB = stringPreferencesKey("encrypted_history_blob")
        val LAST_AUTH_SESSION_TOKEN = stringPreferencesKey("last_auth_session_token")
    }

    val vaultStateFlow: Flow<VaultPreferencesState> = context.auraVaultDataStore.data.map { prefs ->
        VaultPreferencesState(
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
            pinConfigured = !prefs[Keys.PIN_HASH_ENC].isNullOrBlank(),
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            twoFactorEnabled = prefs[Keys.TWO_FACTOR_ENABLED] ?: false,
            recoveryConfigured = !prefs[Keys.RECOVERY_HASH_ENC].isNullOrBlank(),
            intruderTrapArmed = prefs[Keys.INTRUDER_TRAP_ARMED] ?: true,
            failedPinAttempts = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0,
            deviceId = prefs[Keys.DEVICE_ID] ?: ""
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.auraVaultDataStore.data.first()[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
        context.auraVaultDataStore.edit { it[Keys.DEVICE_ID] = generated }
        return generated
    }

    suspend fun markOnboardingCompleted() {
        context.auraVaultDataStore.edit { it[Keys.ONBOARDING_DONE] = true }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.auraVaultDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.auraVaultDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setIntruderTrapArmed(armed: Boolean) {
        context.auraVaultDataStore.edit { it[Keys.INTRUDER_TRAP_ARMED] = armed }
    }

    suspend fun configurePin(pin: String) {
        val salt = generateRandomHex(16)
        val hash = hashSecret(pin, salt)
        val encryptedHash = encryptString(hash)
        context.auraVaultDataStore.edit {
            it[Keys.PIN_SALT] = salt
            it[Keys.PIN_HASH_ENC] = encryptedHash
            it[Keys.FAILED_PIN_ATTEMPTS] = 0
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val prefs = context.auraVaultDataStore.data.first()
        val salt = prefs[Keys.PIN_SALT] ?: return false
        val encHash = prefs[Keys.PIN_HASH_ENC] ?: return false
        val storedHash = decryptString(encHash) ?: return false
        val incomingHash = hashSecret(pin, salt)
        return MessageDigest.isEqual(storedHash.toByteArray(), incomingHash.toByteArray())
    }

    suspend fun incrementFailedPinAttempts(): Int {
        var nextCount = 0
        context.auraVaultDataStore.edit { prefs ->
            nextCount = (prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0) + 1
            prefs[Keys.FAILED_PIN_ATTEMPTS] = nextCount
        }
        return nextCount
    }

    suspend fun resetFailedPinAttempts() {
        context.auraVaultDataStore.edit { it[Keys.FAILED_PIN_ATTEMPTS] = 0 }
    }

    suspend fun enableTwoFactor(): String {
        val code = (100000 + SecureRandom().nextInt(900000)).toString()
        val encrypted = encryptString(code)
        context.auraVaultDataStore.edit {
            it[Keys.TWO_FACTOR_ENABLED] = true
            it[Keys.TWO_FACTOR_CODE_ENC] = encrypted
        }
        return code
    }

    suspend fun disableTwoFactor() {
        context.auraVaultDataStore.edit {
            it[Keys.TWO_FACTOR_ENABLED] = false
            it.remove(Keys.TWO_FACTOR_CODE_ENC)
        }
    }

    suspend fun verifyTwoFactorCode(code: String): Boolean {
        val enc = context.auraVaultDataStore.data.first()[Keys.TWO_FACTOR_CODE_ENC] ?: return false
        val stored = decryptString(enc) ?: return false
        return MessageDigest.isEqual(stored.toByteArray(), code.trim().toByteArray())
    }

    suspend fun rotateTwoFactorCode(): String {
        val code = (100000 + SecureRandom().nextInt(900000)).toString()
        val encrypted = encryptString(code)
        context.auraVaultDataStore.edit { it[Keys.TWO_FACTOR_CODE_ENC] = encrypted }
        return code
    }

    suspend fun generateRecoveryCode(): String {
        val raw = "AG-${generateRandomAlphaNum(4)}-${generateRandomAlphaNum(4)}-${generateRandomAlphaNum(4)}"
        val hash = hashSecret(raw, "recovery_salt_v1")
        val encrypted = encryptString(hash)
        context.auraVaultDataStore.edit { it[Keys.RECOVERY_HASH_ENC] = encrypted }
        return raw
    }

    suspend fun verifyAndResetWithRecoveryCode(recoveryCode: String, newPin: String): Boolean {
        val enc = context.auraVaultDataStore.data.first()[Keys.RECOVERY_HASH_ENC] ?: return false
        val storedHash = decryptString(enc) ?: return false
        val incomingHash = hashSecret(recoveryCode.trim().uppercase(), "recovery_salt_v1")
        if (!MessageDigest.isEqual(storedHash.toByteArray(), incomingHash.toByteArray())) {
            return false
        }
        configurePin(newPin)
        return true
    }

    suspend fun appendEncryptedAuditEntry(summary: String) {
        val existingEnc = context.auraVaultDataStore.data.first()[Keys.ENCRYPTED_HISTORY_BLOB]
        val existing = existingEnc?.let { decryptString(it) }.orEmpty()
        val lines = existing.lines().filter { it.isNotBlank() }.take(39)
        val updated = (listOf(summary) + lines).joinToString("\n")
        val encrypted = encryptString(updated)
        context.auraVaultDataStore.edit { it[Keys.ENCRYPTED_HISTORY_BLOB] = encrypted }
    }

    suspend fun readDecryptedAuditEntries(): List<String> {
        val existingEnc = context.auraVaultDataStore.data.first()[Keys.ENCRYPTED_HISTORY_BLOB]
            ?: return emptyList()
        return decryptString(existingEnc)?.lines()?.filter { it.isNotBlank() } ?: emptyList()
    }

    suspend fun recordSessionToken(uid: String): Boolean {
        val prefs = context.auraVaultDataStore.data.first()
        val prevToken = prefs[Keys.LAST_AUTH_SESSION_TOKEN]
        val isNewOrChanged = !prevToken.isNullOrBlank() && prevToken != uid
        val newToken = encryptString("${uid}_${System.currentTimeMillis()}")
        context.auraVaultDataStore.edit { it[Keys.LAST_AUTH_SESSION_TOKEN] = newToken }
        return isNewOrChanged
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptString(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val buffer = ByteBuffer.allocate(4 + iv.size + cipherBytes.size)
        buffer.putInt(iv.size)
        buffer.put(iv)
        buffer.put(cipherBytes)
        return Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
    }

    private fun decryptString(encoded: String): String? = runCatching {
        val raw = Base64.decode(encoded, Base64.NO_WRAP)
        val buffer = ByteBuffer.wrap(raw)
        val ivSize = buffer.int
        val iv = ByteArray(ivSize)
        buffer.get(iv)
        val cipherBytes = ByteArray(buffer.remaining())
        buffer.get(cipherBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

    private fun hashSecret(secret: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("$salt:$secret".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun generateRandomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun generateRandomAlphaNum(len: Int): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        return (1..len).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "AuraGuardVaultAesKey"
    }
}
