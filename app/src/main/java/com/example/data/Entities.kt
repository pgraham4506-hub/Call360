package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class CameraBrand(
    val displayName: String,
    val protocolLabel: String,
    val defaultPort: Int,
    val defaultPath: String,
    val defaultIp: String,
    val wlanGuide: String,
) {
    RICOH_THETA(
        displayName = "Ricoh Theta",
        protocolLabel = "OSC v2.1 HTTP",
        defaultPort = 80,
        defaultPath = "/osc/commands/execute",
        defaultIp = "192.168.1.1",
        wlanGuide = "Hold Wi-Fi button until Client (CL) icon blinks green. Ensure phone and Theta share the same router subnet.",
    ),
    INSTA360(
        displayName = "Insta360",
        protocolLabel = "HTTP / RTMP / RTSP",
        defaultPort = 8080,
        defaultPath = "/live/preview",
        defaultIp = "192.168.42.1",
        wlanGuide = "Switch camera to Wi-Fi Live or RTSP LAN output and enter the LAN IP shown on the touchscreen.",
    ),
    GOPRO_MAX(
        displayName = "GoPro MAX",
        protocolLabel = "Open GoPro HTTP",
        defaultPort = 8080,
        defaultPath = "/gopro/camera/stream/start",
        defaultIp = "10.5.5.9",
        wlanGuide = "Enable Wireless Connections > Connect Device, then join the same Wi-Fi network or hotspot.",
    ),
    KANDAO(
        displayName = "Kandao QooCam",
        protocolLabel = "RTSP / ONVIF",
        defaultPort = 554,
        defaultPath = "/live/360",
        defaultIp = "192.168.1.100",
        wlanGuide = "Set Ethernet or Wi-Fi Client Mode in QooCam Live settings and enable RTSP 360° equirectangular stream.",
    ),
    GENERIC_OSC(
        displayName = "Universal OSC",
        protocolLabel = "Open Spherical Camera",
        defaultPort = 80,
        defaultPath = "/osc/info",
        defaultIp = "192.168.1.1",
        wlanGuide = "Any Google Open Spherical Camera v2 compatible 360° camera on your Wi-Fi network.",
    ),
    RTSP_ONVIF(
        displayName = "Custom RTSP / HTTP",
        protocolLabel = "RTSP / MJPEG / RTMP",
        defaultPort = 554,
        defaultPath = "/stream1",
        defaultIp = "192.168.1.50",
        wlanGuide = "Works with any custom 360° IP camera, OBS Virtual 360 output, or LAN relay endpoint.",
    ),
}

enum class ConnectionMode(
    val label: String,
    val isRemote: Boolean = false,
) {
    WLAN_CLIENT("WLAN Client"),
    DIRECT_AP("Direct AP"),
    REMOTE_VPN("Mesh VPN", isRemote = true),
    REMOTE_HTTPS("Remote HTTPS", isRemote = true),
}

@Entity(tableName = "camera_profiles")
data class CameraProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String,
    val host: String,
    val port: Int,
    val streamPath: String,
    val connectionMode: String,
    val isDefault: Boolean = false,
    val lastFirmware: String = "",
    val batteryPercent: Int? = null,
    val lastConnectedMs: Long = 0L,
) {
    val cameraBrand: CameraBrand
        get() = runCatching { CameraBrand.valueOf(brand) }.getOrDefault(CameraBrand.GENERIC_OSC)

    val mode: ConnectionMode
        get() = runCatching { ConnectionMode.valueOf(connectionMode) }.getOrDefault(ConnectionMode.WLAN_CLIENT)
}

@Entity(tableName = "stickers")
data class StickerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    val imagePath: String? = null,
    val shape: String = "SQUIRCLE",
    val accentHex: String = "#22D3EE",
    val isBuiltIn: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "pinned_stickers")
data class PinnedStickerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stickerId: Long,
    val label: String,
    val emoji: String,
    val imagePath: String? = null,
    val accentHex: String = "#22D3EE",
    val shape: String = "SQUIRCLE",
    val yawDeg: Float,
    val pitchDeg: Float,
    val scale: Float = 1.0f,
    val reactionCount: Int = 1,
    val pinnedBy: String = "Host",
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "call_records")
data class CallRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactName: String,
    val phoneNumber: String,
    val callType: String, // INCOMING_360, OUTGOING_360, RECORDED, MISSED
    val durationSec: Int,
    val timestampMs: Long = System.currentTimeMillis(),
    val cameraLabel: String = "360° Preview Sphere",
    val resolutionLabel: String = "4K • 60fps • OFQ/1.0",
    val isEncrypted: Boolean = true,
    val note: String = "",
    val recordingFilePath: String = "",
    val fileSizeBytes: Long = 0L,
)

@Entity(tableName = "support_links")
data class SupportLinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val handle: String,
    val url: String,
    val platform: String, // BUY_ME_A_COFFEE, KOFI, PAYPAL, CUSTOM
    val isEnabled: Boolean = true,
    val sortOrder: Int = 0,
)
