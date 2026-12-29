package com.example.firebase

import android.content.Context
import com.example.R
import com.example.data.CallRecordEntity
import com.example.data.CameraProfileEntity
import com.example.data.StudioSettings
import com.example.data.SupportLinkEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

class CloudSyncRepository(private val appContext: Context) {

    private val auth = Firebase.auth
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id),
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User not signed in")

    private fun userDocRef(uid: String) = db.collection("users").document(uid)
    private fun camerasCol(uid: String) = userDocRef(uid).collection("cameras")
    private fun callRecordsCol(uid: String) = userDocRef(uid).collection("callRecords")
    private fun supportLinksCol(uid: String) = userDocRef(uid).collection("supportLinks")

    fun observeUserProfile(uid: String): Flow<CloudUserProfile?> =
        userDocRef(uid).snapshots()
            .map { snapshot ->
                snapshot.toObject(
                    CloudUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }
            .catch { e ->
                handleFirestoreError(e, OperationType.GET, "users/$uid")
                emit(null)
            }

    fun observeCameras(uid: String): Flow<List<CloudCameraProfile>> =
        camerasCol(uid)
            .orderBy("lastConnectedMs", Query.Direction.DESCENDING)
            .snapshots()
            .map { query ->
                query.documents.mapNotNull { doc ->
                    doc.toObject(
                        CloudCameraProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
            }
            .catch { e ->
                handleFirestoreError(e, OperationType.LIST, "users/$uid/cameras")
                emit(emptyList())
            }

    fun observeCallRecords(uid: String): Flow<List<CloudCallRecord>> =
        callRecordsCol(uid)
            .orderBy("timestampMs", Query.Direction.DESCENDING)
            .snapshots()
            .map { query ->
                query.documents.mapNotNull { doc ->
                    doc.toObject(
                        CloudCallRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
            }
            .catch { e ->
                handleFirestoreError(e, OperationType.LIST, "users/$uid/callRecords")
                emit(emptyList())
            }

    fun observeSupportLinks(uid: String): Flow<List<CloudSupportLink>> =
        supportLinksCol(uid)
            .orderBy("sortOrder", Query.Direction.ASCENDING)
            .snapshots()
            .map { query ->
                query.documents.mapNotNull { doc ->
                    doc.toObject(
                        CloudSupportLink::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
            }
            .catch { e ->
                handleFirestoreError(e, OperationType.LIST, "users/$uid/supportLinks")
                emit(emptyList())
            }

    suspend fun ensureUserProfile(
        displayName: String?,
        email: String?,
        localSettings: StudioSettings,
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val ref = userDocRef(uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            val profile = CloudUserProfile(
                userId = uid,
                displayName = displayName?.takeIf { it.isNotBlank() } ?: localSettings.creatorName,
                email = email,
                creatorName = localSettings.creatorName,
                creatorBio = localSettings.creatorBio,
                showSplashOnLaunch = localSettings.showSplashOnLaunch,
                preferredResolution = localSettings.preferredResolution,
                preferredFps = localSettings.preferredFps,
                preferredCodec = localSettings.preferredCodec,
                viewportTilingEnabled = localSettings.viewportTilingEnabled,
                fallbackCodecEnabled = localSettings.fallbackCodecEnabled,
                relayServerUrl = localSettings.relayServerUrl,
                relayRoomCode = localSettings.relayRoomCode,
            )
            ref.set(profile.toCreateMap(uid)).await()
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid ?: "unknown"}")
    }

    suspend fun updateSettings(fields: Map<String, Any>): Result<Unit> = runCatching {
        val uid = requireUserId()
        val ref = userDocRef(uid)
        val patch = fields.toMutableMap().apply {
            put("updatedAt", FieldValue.serverTimestamp())
        }
        ref.update(patch).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid ?: "unknown"}")
    }

    suspend fun upsertCamera(entity: CameraProfileEntity): Result<String> = runCatching {
        val uid = requireUserId()
        val docId = stableDocId("cam", "${entity.brand}_${entity.host}_${entity.port}_${entity.streamPath}")
        val ref = camerasCol(uid).document(docId)
        val existing = ref.get().await()
        val model = CloudCameraProfile.fromLocal(entity, uid)
        if (!existing.exists()) {
            ref.set(model.toCreateMap(uid)).await()
        } else {
            val updateMap = model.toCreateMap(uid).toMutableMap().apply {
                remove("createdAt")
                remove("userId")
            }
            ref.set(updateMap, SetOptions.merge()).await()
        }
        docId
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid ?: "unknown"}/cameras")
    }

    suspend fun deleteCamera(entity: CameraProfileEntity): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docId = stableDocId("cam", "${entity.brand}_${entity.host}_${entity.port}_${entity.streamPath}")
        camerasCol(uid).document(docId).delete().await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid ?: "unknown"}/cameras")
    }

    suspend fun upsertCallRecord(entity: CallRecordEntity): Result<String> = runCatching {
        val uid = requireUserId()
        val docId = stableDocId("rec", "${entity.timestampMs}_${entity.contactName}_${entity.callType}")
        val ref = callRecordsCol(uid).document(docId)
        val existing = ref.get().await()
        val model = CloudCallRecord.fromLocal(entity, uid)
        if (!existing.exists()) {
            ref.set(model.toCreateMap(uid)).await()
        } else {
            val updateMap = model.toCreateMap(uid).toMutableMap().apply {
                remove("createdAt")
                remove("userId")
            }
            ref.set(updateMap, SetOptions.merge()).await()
        }
        docId
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid ?: "unknown"}/callRecords")
    }

    suspend fun deleteCallRecord(entity: CallRecordEntity): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docId = stableDocId("rec", "${entity.timestampMs}_${entity.contactName}_${entity.callType}")
        callRecordsCol(uid).document(docId).delete().await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid ?: "unknown"}/callRecords")
    }

    suspend fun upsertSupportLink(entity: SupportLinkEntity): Result<String> = runCatching {
        val uid = requireUserId()
        val docId = stableDocId("lnk", "${entity.platform}_${entity.url}")
        val ref = supportLinksCol(uid).document(docId)
        val existing = ref.get().await()
        val model = CloudSupportLink.fromLocal(entity, uid)
        if (!existing.exists()) {
            ref.set(model.toCreateMap(uid)).await()
        } else {
            val updateMap = model.toCreateMap(uid).toMutableMap().apply {
                remove("createdAt")
                remove("userId")
            }
            ref.set(updateMap, SetOptions.merge()).await()
        }
        docId
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid ?: "unknown"}/supportLinks")
    }

    suspend fun deleteSupportLink(entity: SupportLinkEntity): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docId = stableDocId("lnk", "${entity.platform}_${entity.url}")
        supportLinksCol(uid).document(docId).delete().await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid ?: "unknown"}/supportLinks")
    }

    suspend fun backupAllLocalData(
        settings: StudioSettings,
        cameras: List<CameraProfileEntity>,
        callRecords: List<CallRecordEntity>,
        supportLinks: List<SupportLinkEntity>,
    ): Result<Int> = runCatching {
        val user = auth.currentUser ?: throw IllegalStateException("User not signed in")
        ensureUserProfile(user.displayName, user.email, settings).getOrThrow()
        updateSettings(
            mapOf(
                "creatorName" to settings.creatorName.trim().ifBlank { "Call 360 Creator" }.take(100),
                "creatorBio" to settings.creatorBio.trim().take(500),
                "showSplashOnLaunch" to settings.showSplashOnLaunch,
                "preferredResolution" to settings.preferredResolution,
                "preferredFps" to if (settings.preferredFps == 30) 30 else 60,
                "preferredCodec" to settings.preferredCodec,
                "viewportTilingEnabled" to settings.viewportTilingEnabled,
                "fallbackCodecEnabled" to settings.fallbackCodecEnabled,
                "relayServerUrl" to settings.relayServerUrl.trim().take(300),
                "relayRoomCode" to settings.relayRoomCode.trim().uppercase().take(32),
            ),
        ).getOrThrow()
        var synced = 0
        cameras.forEach {
            if (upsertCamera(it).isSuccess) synced++
        }
        callRecords.take(50).forEach {
            if (upsertCallRecord(it).isSuccess) synced++
        }
        supportLinks.forEach {
            if (upsertSupportLink(it).isSuccess) synced++
        }
        synced
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid ?: "unknown"}")
    }

    private fun stableDocId(prefix: String, key: String): String {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .take(10)
            .joinToString("") { "%02x".format(it) }
        return "${prefix}_$hash"
    }
}
