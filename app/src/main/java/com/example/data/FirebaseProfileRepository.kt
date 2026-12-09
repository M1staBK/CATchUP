package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CatProfile
import com.example.model.RoomStatus
import com.example.model.StageId
import com.example.model.UserProfile
import com.example.model.WifiRoom
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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

class FirebaseProfileRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile read." }
        val docPath = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                    }
                    throw error
                }
        )
    }

    fun observeCatProfiles(userId: String): Flow<List<CatProfile>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user cat read." }
        val path = "users/$userId/cats"
        emitAll(
            db.collection("users").document(userId).collection("cats")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CatProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(userId: String, rawDisplayName: String?): Result<Unit> {
        val userPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val userRef = db.collection("users").document(userId)
            val snap = userRef.get().await()
            val safeName = rawDisplayName?.trim()?.take(40)?.ifEmpty { "WhiskerAce" } ?: "WhiskerAce"
            if (!snap.exists()) {
                val starterCatRef = userRef.collection("cats").document("starter_cat")
                if (!starterCatRef.get().await().exists()) {
                    starterCatRef.set(CatProfile.PRESET_CATS.first().toCreateMap()).await()
                }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "matchesPlayed" to 0L,
                    "wins" to 0L,
                    "totalCoins" to 0L,
                    "trapKills" to 0L,
                    "activeCatId" to "starter_cat",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                userRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    suspend fun saveCatProfile(userId: String, cat: CatProfile): Result<String> {
        val catsCollection = db.collection("users").document(userId).collection("cats")
        var docPath = "users/$userId/cats"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanId = cat.id.trim()
            val isNew = cleanId.isBlank()
            val docRef = if (isNew) catsCollection.document() else catsCollection.document(cleanId)
            docPath = docRef.path
            if (isNew || !docRef.get().await().exists()) {
                docRef.set(cat.toCreateMap()).await()
            } else {
                docRef.update(cat.toUpdateMap()).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setActiveCat(userId: String, catId: String): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(catId.isNotBlank() && catId.length <= 128) { "Invalid catId" }
            db.collection("users").document(userId).update(
                mapOf(
                    "activeCatId" to catId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCatProfile(userId: String, catId: String): Result<Unit> {
        val docPath = "users/$userId/cats/$catId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(catId.isNotBlank()) { "catId cannot be blank" }
            db.collection("users").document(userId).collection("cats").document(catId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordMatchOutcome(
        userId: String,
        won: Boolean,
        coinsEarned: Int,
        trapKillsEarned: Int,
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val updates = mutableMapOf<String, Any>(
                "matchesPlayed" to FieldValue.increment(1L),
                "totalCoins" to FieldValue.increment(coinsEarned.coerceAtLeast(0).toLong()),
                "trapKills" to FieldValue.increment(trapKillsEarned.coerceAtLeast(0).toLong()),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (won) {
                updates["wins"] = FieldValue.increment(1L)
            }
            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun publishWifiRoom(
        roomCode: String,
        hostName: String,
        hostIp: String,
        tcpPort: Int,
        udpPort: Int,
        stageId: StageId,
        playerCount: Int,
    ): Result<Unit> {
        val normalized = roomCode.uppercase().trim()
        val docPath = "wifiRooms/$normalized"
        return try {
            val uid = requireUserId()
            require(normalized.matches(Regex("^[A-Z0-9]{6}$"))) { "Room code must be 6 alphanumeric chars." }
            val payload = mapOf(
                "hostUserId" to uid,
                "hostName" to hostName.trim().take(40).ifEmpty { "CatHost" },
                "roomCode" to normalized,
                "hostIp" to hostIp.take(45).ifEmpty { "127.0.0.1" },
                "tcpPort" to tcpPort.coerceIn(1024, 65535),
                "udpPort" to udpPort.coerceIn(1024, 65535),
                "stageId" to stageId.name,
                "status" to RoomStatus.WAITING.name,
                "playerCount" to playerCount.coerceIn(1, 4),
                "maxPlayers" to 4,
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("wifiRooms").document(normalized).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWifiRoomStatus(
        roomCode: String,
        stageId: StageId,
        status: RoomStatus,
        playerCount: Int,
    ): Result<Unit> {
        val normalized = roomCode.uppercase().trim()
        val docPath = "wifiRooms/$normalized"
        return try {
            requireUserId()
            db.collection("wifiRooms").document(normalized).update(
                mapOf(
                    "stageId" to stageId.name,
                    "status" to status.name,
                    "playerCount" to playerCount.coerceIn(1, 4),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun lookupWifiRoom(roomCode: String): Result<WifiRoom?> {
        val normalized = roomCode.uppercase().trim()
        val docPath = "wifiRooms/$normalized"
        return try {
            requireUserId()
            if (!normalized.matches(Regex("^[A-Z0-9]{6}$"))) {
                return Result.success(null)
            }
            val snap = db.collection("wifiRooms").document(normalized).get().await()
            val room = snap.toObject(WifiRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(room)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }
}
