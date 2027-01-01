package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.DownloadRecord
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchStatus
import com.example.data.model.WatchlistEntry
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100).ifBlank { "item" }

    // -------- PROFILE --------

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileInitialized(
        displayName: String,
        email: String,
        photoUrl: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Anime Fan" }.take(80)
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email.take(160).takeIf { it.isNotBlank() },
                    "photoUrl" to photoUrl.take(500).takeIf { it.isNotBlank() },
                    "bio" to "Streaming anime in liquid glass.",
                    "favoriteGenres" to listOf("Action", "Fantasy", "Sci-Fi"),
                    "preferredQuality" to "1080p HD",
                    "autoEpisodeCheck" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        favoriteGenres: List<String>,
        preferredQuality: String,
        autoEpisodeCheck: Boolean
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val safeQuality = if (preferredQuality in listOf("4K HDR", "1080p HD", "720p Data Saver")) {
                preferredQuality
            } else "1080p HD"
            val payload = mapOf(
                "displayName" to displayName.trim().ifBlank { "Anime Fan" }.take(80),
                "bio" to bio.trim().take(240),
                "favoriteGenres" to favoriteGenres.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10),
                "preferredQuality" to safeQuality,
                "autoEpisodeCheck" to autoEpisodeCheck,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------- WATCHLIST --------

    fun observeWatchlist(uid: String): Flow<List<WatchlistEntry>> = flow {
        val path = "users/$uid/watchlist"
        emitAll(
            db.collection("users").document(uid).collection("watchlist")
                .snapshots()
                .map { snap ->
                    snap.toObjects(WatchlistEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertWatchlist(entry: WatchlistEntry): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watchlist/${entry.malId}"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId(entry.malId.toString())
            val docRef = db.collection("users").document(uid).collection("watchlist").document(docId)
            path = docRef.path
            val safeStatus = WatchStatus.fromKey(entry.status).key
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "title" to entry.title.trim().take(200).ifBlank { "Untitled" },
                        "imageUrl" to entry.imageUrl.take(500),
                        "mediaType" to entry.mediaType.take(40),
                        "status" to safeStatus,
                        "score" to entry.score.coerceIn(0.0, 10.0),
                        "episodesTotal" to entry.episodesTotal.coerceIn(0, 5000),
                        "episodesWatched" to entry.episodesWatched.coerceIn(0, 5000),
                        "genres" to entry.genres.take(12),
                        "airingStatus" to entry.airingStatus.take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "malId" to entry.malId.coerceAtLeast(1),
                        "title" to entry.title.trim().take(200).ifBlank { "Untitled" },
                        "imageUrl" to entry.imageUrl.take(500),
                        "mediaType" to entry.mediaType.take(40),
                        "status" to safeStatus,
                        "score" to entry.score.coerceIn(0.0, 10.0),
                        "episodesTotal" to entry.episodesTotal.coerceIn(0, 5000),
                        "episodesWatched" to entry.episodesWatched.coerceIn(0, 5000),
                        "genres" to entry.genres.take(12),
                        "airingStatus" to entry.airingStatus.take(60),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchlist(malId: Int): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watchlist/$malId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("watchlist").document(sanitizeId(malId.toString()))
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------- HISTORY --------

    fun observeHistory(uid: String): Flow<List<WatchHistoryEntry>> = flow {
        val path = "users/$uid/history"
        emitAll(
            db.collection("users").document(uid).collection("history")
                .snapshots()
                .map { snap ->
                    snap.toObjects(WatchHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordHistory(entry: WatchHistoryEntry): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/history/${entry.malId}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("history").document(sanitizeId(entry.malId.toString()))
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "title" to entry.title.trim().take(200).ifBlank { "Untitled" },
                        "imageUrl" to entry.imageUrl.take(500),
                        "episodeNumber" to entry.episodeNumber.coerceIn(1, 5000),
                        "episodeTitle" to entry.episodeTitle.take(200),
                        "positionSeconds" to entry.positionSeconds.coerceIn(0, 86400),
                        "durationSeconds" to entry.durationSeconds.coerceIn(0, 86400),
                        "genres" to entry.genres.take(12),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "malId" to entry.malId.coerceAtLeast(1),
                        "title" to entry.title.trim().take(200).ifBlank { "Untitled" },
                        "imageUrl" to entry.imageUrl.take(500),
                        "episodeNumber" to entry.episodeNumber.coerceIn(1, 5000),
                        "episodeTitle" to entry.episodeTitle.take(200),
                        "positionSeconds" to entry.positionSeconds.coerceIn(0, 86400),
                        "durationSeconds" to entry.durationSeconds.coerceIn(0, 86400),
                        "genres" to entry.genres.take(12),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // -------- DOWNLOADS --------

    fun observeDownloads(uid: String): Flow<List<DownloadRecord>> = flow {
        val path = "users/$uid/downloads"
        emitAll(
            db.collection("users").document(uid).collection("downloads")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DownloadRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertDownload(record: DownloadRecord): Result<Unit> {
        val docId = sanitizeId("${record.malId}_ep${record.episodeNumber}")
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/downloads/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("downloads").document(docId)
            path = docRef.path
            val safeQuality = if (record.quality in listOf("1080p HD", "720p", "480p")) record.quality else "1080p HD"
            val safeState = if (record.downloadState in listOf("DOWNLOADING", "COMPLETED", "FAILED")) record.downloadState else "DOWNLOADING"
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "title" to record.title.trim().take(200).ifBlank { "Untitled" },
                        "imageUrl" to record.imageUrl.take(500),
                        "quality" to safeQuality,
                        "localFilePath" to record.localFilePath.take(500).ifBlank { "pending" },
                        "fileSizeBytes" to record.fileSizeBytes.coerceIn(0L, 10737418240L),
                        "downloadState" to safeState,
                        "progressPercent" to record.progressPercent.coerceIn(0, 100),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "malId" to record.malId.coerceAtLeast(1),
                        "title" to record.title.trim().take(200).ifBlank { "Untitled" },
                        "episodeNumber" to record.episodeNumber.coerceIn(1, 5000),
                        "imageUrl" to record.imageUrl.take(500),
                        "quality" to safeQuality,
                        "localFilePath" to record.localFilePath.take(500).ifBlank { "pending" },
                        "fileSizeBytes" to record.fileSizeBytes.coerceIn(0L, 10737418240L),
                        "downloadState" to safeState,
                        "progressPercent" to record.progressPercent.coerceIn(0, 100),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDownload(malId: Int, episodeNumber: Int): Result<Unit> {
        val docId = sanitizeId("${malId}_ep$episodeNumber")
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/downloads/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("downloads").document(docId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
