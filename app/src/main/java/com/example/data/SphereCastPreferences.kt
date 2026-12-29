package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.sphereCastDataStore: DataStore<Preferences> by preferencesDataStore(name = "spherecast_prefs")

data class StudioSettings(
    val creatorName: String = "Call 360 Creator",
    val creatorBio: String = "Building independent 360° live video calling & low-latency wireless camera tools.",
    val showSplashOnLaunch: Boolean = true,
    val preferredResolution: String = "4K",
    val preferredFps: Int = 60,
    val preferredCodec: String = "AV1",
    val viewportTilingEnabled: Boolean = true,
    val e2eeEpoch: Int = 1,
    val e2eeFingerprint: String = "",
    val fallbackCodecEnabled: Boolean = true,
    val carrierInterceptEnabled: Boolean = true,
    val relayServerUrl: String = "",
    val relayRoomCode: String = "",
)

class SphereCastPreferences(private val context: Context) {

    private object Keys {
        val CREATOR_NAME = stringPreferencesKey("creator_name")
        val CREATOR_BIO = stringPreferencesKey("creator_bio")
        val SHOW_SPLASH = booleanPreferencesKey("show_splash_on_launch")
        val PREFERRED_RES = stringPreferencesKey("preferred_res")
        val PREFERRED_FPS = intPreferencesKey("preferred_fps")
        val PREFERRED_CODEC = stringPreferencesKey("preferred_codec")
        val TILING_ENABLED = booleanPreferencesKey("viewport_tiling_enabled")
        val E2EE_EPOCH = intPreferencesKey("e2ee_epoch")
        val E2EE_FINGERPRINT = stringPreferencesKey("e2ee_fingerprint")
        val FALLBACK_CODEC = booleanPreferencesKey("fallback_codec_enabled")
        val CARRIER_INTERCEPT = booleanPreferencesKey("carrier_intercept_enabled")
        val RELAY_URL = stringPreferencesKey("relay_server_url")
        val RELAY_ROOM = stringPreferencesKey("relay_room_code")
    }

    val settings: Flow<StudioSettings> = context.sphereCastDataStore.data.map { prefs ->
        StudioSettings(
            creatorName = prefs[Keys.CREATOR_NAME] ?: "Call 360 Creator",
            creatorBio = prefs[Keys.CREATOR_BIO]
                ?: "Building independent 360° live video calling & low-latency wireless camera tools.",
            showSplashOnLaunch = prefs[Keys.SHOW_SPLASH] ?: true,
            preferredResolution = prefs[Keys.PREFERRED_RES] ?: "4K",
            preferredFps = prefs[Keys.PREFERRED_FPS] ?: 60,
            preferredCodec = prefs[Keys.PREFERRED_CODEC] ?: "AV1",
            viewportTilingEnabled = prefs[Keys.TILING_ENABLED] ?: true,
            e2eeEpoch = prefs[Keys.E2EE_EPOCH] ?: 1,
            e2eeFingerprint = prefs[Keys.E2EE_FINGERPRINT] ?: generateFingerprint(),
            fallbackCodecEnabled = prefs[Keys.FALLBACK_CODEC] ?: true,
            carrierInterceptEnabled = prefs[Keys.CARRIER_INTERCEPT] ?: true,
            relayServerUrl = prefs[Keys.RELAY_URL] ?: "",
            relayRoomCode = prefs[Keys.RELAY_ROOM] ?: "",
        )
    }

    suspend fun ensureFingerprintInitialized() {
        context.sphereCastDataStore.edit { prefs ->
            if (prefs[Keys.E2EE_FINGERPRINT].isNullOrBlank()) {
                prefs[Keys.E2EE_FINGERPRINT] = generateFingerprint()
            }
        }
    }

    suspend fun rotateE2eeKey() {
        context.sphereCastDataStore.edit { prefs ->
            val nextEpoch = (prefs[Keys.E2EE_EPOCH] ?: 1) + 1
            prefs[Keys.E2EE_EPOCH] = nextEpoch
            prefs[Keys.E2EE_FINGERPRINT] = generateFingerprint()
        }
    }

    suspend fun updateCreatorProfile(name: String, bio: String, showSplash: Boolean) {
        context.sphereCastDataStore.edit { prefs ->
            prefs[Keys.CREATOR_NAME] = name.trim().ifBlank { "Call 360 Creator" }
            prefs[Keys.CREATOR_BIO] = bio.trim()
            prefs[Keys.SHOW_SPLASH] = showSplash
        }
    }

    suspend fun updateStreamPreset(
        resolution: String,
        fps: Int,
        codec: String,
        tilingEnabled: Boolean,
        fallbackEnabled: Boolean,
    ) {
        context.sphereCastDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_RES] = resolution
            prefs[Keys.PREFERRED_FPS] = fps
            prefs[Keys.PREFERRED_CODEC] = codec
            prefs[Keys.TILING_ENABLED] = tilingEnabled
            prefs[Keys.FALLBACK_CODEC] = fallbackEnabled
        }
    }

    suspend fun setCarrierInterceptEnabled(enabled: Boolean) {
        context.sphereCastDataStore.edit { prefs ->
            prefs[Keys.CARRIER_INTERCEPT] = enabled
        }
    }

    suspend fun saveRelayConfig(url: String, roomCode: String) {
        context.sphereCastDataStore.edit { prefs ->
            prefs[Keys.RELAY_URL] = url.trim()
            prefs[Keys.RELAY_ROOM] = roomCode.trim().uppercase()
        }
    }

    private fun generateFingerprint(): String {
        val randomBytes = ByteArray(32)
        SecureRandom().nextBytes(randomBytes)
        val digest = MessageDigest.getInstance("SHA-256").digest(randomBytes)
        return digest.take(12).joinToString("") { "%02X".format(it) }
            .chunked(4)
            .joinToString("-")
    }
}
