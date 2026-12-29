package com.example.firebase

import androidx.annotation.Keep
import com.example.data.CallRecordEntity
import com.example.data.CameraBrand
import com.example.data.CameraProfileEntity
import com.example.data.ConnectionMode
import com.example.data.StudioSettings
import com.example.data.SupportLinkEntity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Call 360 User",
    val email: String? = null,
    val creatorName: String = "Call 360 Creator",
    val creatorBio: String = "Building independent 360° live video calling & low-latency wireless camera tools.",
    val showSplashOnLaunch: Boolean = true,
    val preferredResolution: String = "4K",
    val preferredFps: Int = 60,
    val preferredCodec: String = "AV1",
    val viewportTilingEnabled: Boolean = true,
    val fallbackCodecEnabled: Boolean = true,
    val relayServerUrl: String = "",
    val relayRoomCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "displayName" to displayName.trim().ifBlank { "Call 360 User" }.take(100),
            "email" to email?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
            "creatorName" to creatorName.trim().ifBlank { "Call 360 Creator" }.take(100),
            "creatorBio" to creatorBio.trim().take(500),
            "showSplashOnLaunch" to showSplashOnLaunch,
            "preferredResolution" to normalizeResolution(preferredResolution),
            "preferredFps" to if (preferredFps == 30) 30 else 60,
            "preferredCodec" to normalizeCodec(preferredCodec),
            "viewportTilingEnabled" to viewportTilingEnabled,
            "fallbackCodecEnabled" to fallbackCodecEnabled,
            "relayServerUrl" to relayServerUrl.trim().take(300),
            "relayRoomCode" to relayRoomCode.trim().uppercase().take(32),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toStudioSettings(currentFingerprint: String, currentEpoch: Int): StudioSettings = StudioSettings(
        creatorName = creatorName,
        creatorBio = creatorBio,
        showSplashOnLaunch = showSplashOnLaunch,
        preferredResolution = preferredResolution,
        preferredFps = preferredFps,
        preferredCodec = preferredCodec,
        viewportTilingEnabled = viewportTilingEnabled,
        e2eeEpoch = currentEpoch,
        e2eeFingerprint = currentFingerprint,
        fallbackCodecEnabled = fallbackCodecEnabled,
        relayServerUrl = relayServerUrl,
        relayRoomCode = relayRoomCode,
    )
}

@Keep
@IgnoreExtraProperties
data class CloudCameraProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val brand: String = CameraBrand.GENERIC_OSC.name,
    val host: String = "192.168.1.1",
    val port: Int = 80,
    val streamPath: String = "/osc/info",
    val connectionMode: String = ConnectionMode.WLAN_CLIENT.name,
    val defaultCamera: Boolean = false,
    val lastFirmware: String = "",
    val batteryPercent: Int? = null,
    val lastConnectedMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "name" to name.trim().ifBlank { "360 Camera" }.take(100),
            "brand" to normalizeBrand(brand),
            "host" to host.trim().ifBlank { "192.168.1.1" }.take(255),
            "port" to port.coerceIn(1, 65535),
            "streamPath" to streamPath.trim().ifBlank { "/" }.take(300),
            "connectionMode" to normalizeMode(connectionMode),
            "defaultCamera" to defaultCamera,
            "lastFirmware" to lastFirmware.trim().take(100),
            "batteryPercent" to batteryPercent?.coerceIn(0, 100),
            "lastConnectedMs" to lastConnectedMs.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toLocalEntity(localId: Long = 0L): CameraProfileEntity = CameraProfileEntity(
        id = localId,
        name = name,
        brand = brand,
        host = host,
        port = port,
        streamPath = streamPath,
        connectionMode = connectionMode,
        isDefault = defaultCamera,
        lastFirmware = lastFirmware,
        batteryPercent = batteryPercent,
        lastConnectedMs = lastConnectedMs,
    )

    companion object {
        fun fromLocal(entity: CameraProfileEntity, ownerUid: String): CloudCameraProfile =
            CloudCameraProfile(
                userId = ownerUid,
                name = entity.name,
                brand = normalizeBrand(entity.brand),
                host = entity.host,
                port = entity.port,
                streamPath = entity.streamPath,
                connectionMode = normalizeMode(entity.connectionMode),
                defaultCamera = entity.isDefault,
                lastFirmware = entity.lastFirmware,
                batteryPercent = entity.batteryPercent,
                lastConnectedMs = entity.lastConnectedMs,
            )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudCallRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactName: String = "",
    val phoneNumber: String = "",
    val callType: String = "OUTGOING_360",
    val durationSec: Int = 0,
    val timestampMs: Long = 0L,
    val cameraLabel: String = "",
    val resolutionLabel: String = "",
    val encrypted: Boolean = true,
    val note: String = "",
    val fileSizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "contactName" to contactName.trim().ifBlank { "360° Call" }.take(100),
        "phoneNumber" to phoneNumber.trim().take(50),
        "callType" to normalizeCallType(callType),
        "durationSec" to durationSec.coerceIn(0, 86400),
        "timestampMs" to timestampMs.coerceAtLeast(0L),
        "cameraLabel" to cameraLabel.trim().take(100),
        "resolutionLabel" to resolutionLabel.trim().take(100),
        "encrypted" to encrypted,
        "note" to note.trim().take(500),
        "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    companion object {
        fun fromLocal(entity: CallRecordEntity, ownerUid: String): CloudCallRecord =
            CloudCallRecord(
                userId = ownerUid,
                contactName = entity.contactName,
                phoneNumber = entity.phoneNumber,
                callType = normalizeCallType(entity.callType),
                durationSec = entity.durationSec,
                timestampMs = entity.timestampMs,
                cameraLabel = entity.cameraLabel,
                resolutionLabel = entity.resolutionLabel,
                encrypted = entity.isEncrypted,
                note = entity.note,
                fileSizeBytes = entity.fileSizeBytes,
            )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudSupportLink(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val handle: String = "",
    val url: String = "",
    val platform: String = "CUSTOM",
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "label" to label.trim().ifBlank { "Support Link" }.take(80),
        "handle" to handle.trim().take(100),
        "url" to url.trim().ifBlank { "https://example.com" }.take(500),
        "platform" to normalizePlatform(platform),
        "enabled" to enabled,
        "sortOrder" to sortOrder.coerceIn(0, 1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    companion object {
        fun fromLocal(entity: SupportLinkEntity, ownerUid: String): CloudSupportLink =
            CloudSupportLink(
                userId = ownerUid,
                label = entity.label,
                handle = entity.handle,
                url = entity.url,
                platform = normalizePlatform(entity.platform),
                enabled = entity.isEnabled,
                sortOrder = entity.sortOrder,
            )
    }
}

private fun normalizeResolution(value: String): String =
    if (value in setOf("4K", "5.7K", "8K")) value else "4K"

private fun normalizeCodec(value: String): String =
    if (value in setOf("AV1", "HEVC", "H.264")) value else "AV1"

private fun normalizeBrand(value: String): String =
    if (value in CameraBrand.entries.map { it.name }) value else CameraBrand.GENERIC_OSC.name

private fun normalizeMode(value: String): String =
    if (value in ConnectionMode.entries.map { it.name }) value else ConnectionMode.WLAN_CLIENT.name

private fun normalizeCallType(value: String): String =
    if (value in setOf("INCOMING_360", "OUTGOING_360", "RECORDED", "MISSED")) value else "OUTGOING_360"

private fun normalizePlatform(value: String): String =
    if (value in setOf("BUY_ME_A_COFFEE", "KOFI", "PAYPAL", "CUSTOM")) value else "CUSTOM"
