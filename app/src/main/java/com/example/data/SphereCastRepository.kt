package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class SphereCastRepository(
    private val context: Context,
    private val dao: SphereCastDao,
) {
    val cameras: Flow<List<CameraProfileEntity>> = dao.observeCameras()
    val stickers: Flow<List<StickerEntity>> = dao.observeStickers()
    val pinnedStickers: Flow<List<PinnedStickerEntity>> = dao.observePinnedStickers()
    val callRecords: Flow<List<CallRecordEntity>> = dao.observeCallRecords()
    val supportLinks: Flow<List<SupportLinkEntity>> = dao.observeSupportLinks()

    suspend fun seedDefaultsIfEmpty() {
        withContext(Dispatchers.IO) {
            if (dao.cameraCount() == 0) {
                dao.insertCamera(
                    CameraProfileEntity(
                        name = "Ricoh Theta (WLAN Client)",
                        brand = CameraBrand.RICOH_THETA.name,
                        host = "192.168.1.1",
                        port = 80,
                        streamPath = "/osc/commands/execute",
                        connectionMode = ConnectionMode.WLAN_CLIENT.name,
                        isDefault = true,
                    ),
                )
                dao.insertCamera(
                    CameraProfileEntity(
                        name = "Insta360 X4 LAN Stream",
                        brand = CameraBrand.INSTA360.name,
                        host = "192.168.42.1",
                        port = 8080,
                        streamPath = "/live/preview",
                        connectionMode = ConnectionMode.WLAN_CLIENT.name,
                    ),
                )
            }

            if (dao.stickerCount() == 0) {
                val builtIns = listOf(
                    StickerEntity(name = "Mind Blown", emoji = "🤯", shape = "CIRCLE", accentHex = "#22D3EE", isBuiltIn = true),
                    StickerEntity(name = "Fire View", emoji = "🔥", shape = "SQUIRCLE", accentHex = "#FF4D5E", isBuiltIn = true),
                    StickerEntity(name = "Coffee Cheers", emoji = "☕", shape = "CIRCLE", accentHex = "#FFB547", isBuiltIn = true),
                    StickerEntity(name = "Look Here", emoji = "👀", shape = "BADGE", accentHex = "#22C58B", isBuiltIn = true),
                    StickerEntity(name = "Wave Hi", emoji = "👋", shape = "SQUIRCLE", accentHex = "#38BDF8", isBuiltIn = true),
                    StickerEntity(name = "Heart React", emoji = "💜", shape = "CIRCLE", accentHex = "#C084FC", isBuiltIn = true),
                )
                builtIns.forEach { dao.insertSticker(it) }
            }

            if (dao.pinnedStickerCount() == 0) {
                dao.insertPinnedSticker(
                    PinnedStickerEntity(
                        stickerId = 0,
                        label = "City Skyline",
                        emoji = "🔥",
                        accentHex = "#22D3EE",
                        shape = "SQUIRCLE",
                        yawDeg = 8f,
                        pitchDeg = 4f,
                        reactionCount = 4,
                        pinnedBy = "Host",
                    ),
                )
                dao.insertPinnedSticker(
                    PinnedStickerEntity(
                        stickerId = 0,
                        label = "Shout a Coffee",
                        emoji = "☕",
                        accentHex = "#FFB547",
                        shape = "CIRCLE",
                        yawDeg = -62f,
                        pitchDeg = -8f,
                        reactionCount = 7,
                        pinnedBy = "Host",
                    ),
                )
            }

            if (dao.supportLinkCount() == 0) {
                dao.insertSupportLink(
                    SupportLinkEntity(
                        label = "Buy Me a Coffee",
                        handle = "buymeacoffee.com/yourhandle",
                        url = "https://www.buymeacoffee.com/",
                        platform = "BUY_ME_A_COFFEE",
                        sortOrder = 0,
                    ),
                )
                dao.insertSupportLink(
                    SupportLinkEntity(
                        label = "Ko-fi Tip Jar",
                        handle = "ko-fi.com/yourhandle",
                        url = "https://ko-fi.com/",
                        platform = "KOFI",
                        sortOrder = 1,
                    ),
                )
                dao.insertSupportLink(
                    SupportLinkEntity(
                        label = "PayPal Support",
                        handle = "paypal.me/yourhandle",
                        url = "https://www.paypal.com/",
                        platform = "PAYPAL",
                        sortOrder = 2,
                    ),
                )
            }
        }
    }

    suspend fun saveCamera(camera: CameraProfileEntity): Long = dao.insertCamera(camera)

    suspend fun setDefaultCamera(id: Long) {
        dao.clearDefaultCamera()
        dao.markCameraDefault(id, System.currentTimeMillis())
    }

    suspend fun updateCameraTelemetry(camera: CameraProfileEntity, firmware: String, battery: Int?) {
        dao.updateCamera(
            camera.copy(
                lastFirmware = firmware,
                batteryPercent = battery,
                lastConnectedMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteCamera(id: Long) = dao.deleteCamera(id)

    suspend fun importCustomPhotoSticker(
        sourceUri: Uri,
        name: String,
        emoji: String,
        shape: String,
        accentHex: String,
    ): StickerEntity = withContext(Dispatchers.IO) {
        val stickerDir = File(context.filesDir, "stickers").apply { mkdirs() }
        val targetFile = File(stickerDir, "sticker_${UUID.randomUUID()}.jpg")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            targetFile.outputStream().use { output -> input.copyTo(output) }
        }
        val entity = StickerEntity(
            name = name.trim().ifBlank { "Custom Sticker" },
            emoji = emoji.ifBlank { "✨" },
            imagePath = targetFile.absolutePath,
            shape = shape,
            accentHex = accentHex,
            isBuiltIn = false,
        )
        val id = dao.insertSticker(entity)
        entity.copy(id = id)
    }

    suspend fun createEmojiSticker(
        name: String,
        emoji: String,
        shape: String,
        accentHex: String,
    ): Long = dao.insertSticker(
        StickerEntity(
            name = name.trim().ifBlank { "Sticker" },
            emoji = emoji.ifBlank { "✨" },
            imagePath = null,
            shape = shape,
            accentHex = accentHex,
            isBuiltIn = false,
        ),
    )

    suspend fun deleteSticker(sticker: StickerEntity) = withContext(Dispatchers.IO) {
        sticker.imagePath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteSticker(sticker.id)
    }

    suspend fun pinSticker(sticker: StickerEntity, yawDeg: Float, pitchDeg: Float, pinnedBy: String = "Host"): Long =
        dao.insertPinnedSticker(
            PinnedStickerEntity(
                stickerId = sticker.id,
                label = sticker.name,
                emoji = sticker.emoji,
                imagePath = sticker.imagePath,
                accentHex = sticker.accentHex,
                shape = sticker.shape,
                yawDeg = yawDeg,
                pitchDeg = pitchDeg,
                reactionCount = 1,
                pinnedBy = pinnedBy,
            ),
        )

    suspend fun reactToPinnedSticker(id: Long) = dao.incrementStickerReaction(id)

    suspend fun removePinnedSticker(id: Long) = dao.deletePinnedSticker(id)

    suspend fun clearPinnedStickers() = dao.clearPinnedStickers()

    suspend fun logCallRecord(record: CallRecordEntity): Long = dao.insertCallRecord(record)

    suspend fun deleteCallRecord(id: Long) = dao.deleteCallRecord(id)

    suspend fun saveSupportLink(link: SupportLinkEntity): Long = dao.insertSupportLink(link)

    suspend fun updateSupportLink(link: SupportLinkEntity) = dao.updateSupportLink(link)

    suspend fun deleteSupportLink(id: Long) = dao.deleteSupportLink(id)
}
