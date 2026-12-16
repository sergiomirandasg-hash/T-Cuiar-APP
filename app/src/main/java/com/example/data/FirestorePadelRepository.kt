package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestorePadelRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Signed-in user changed; refusing cross-user operation." }
        }
        return uid
    }

    // --- Athlete Registration Profile ---

    fun observeProfile(userId: String): Flow<AthleteProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            AthleteProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProfile(
        userId: String,
        fullName: String,
        whatsappPhone: String,
        category: String,
        position: String,
        level: String,
        email: String?,
        isExisting: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId"
        var resolvedExisting = isExisting
        return try {
            val uid = requireUserId(userId)
            val trimmedName = fullName.trim().replace(Regex("\\s+"), " ")
            val trimmedPhone = whatsappPhone.trim()
            require(trimmedName.length in 2..100) { "O nome deve ter entre 2 e 100 caracteres." }
            require(trimmedPhone.length in 6..30) { "Introduz um número de WhatsApp válido." }
            require(category in listOf("Masculino", "Feminino")) { "Categoria inválida." }
            require(position in listOf("Direita", "Esquerda", "Ambos")) { "Posição inválida." }
            require(level in listOf("Iniciante", "Intermédio", "Avançado")) { "Nível inválido." }

            val docRef = db.collection("users").document(uid)
            resolvedExisting = docRef.get().await().exists()
            if (resolvedExisting) {
                val updates = mutableMapOf<String, Any?>(
                    "fullName" to trimmedName,
                    "whatsappPhone" to trimmedPhone,
                    "category" to category,
                    "position" to position,
                    "level" to level,
                    "email" to email?.takeIf { it.isNotBlank() }?.take(150),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to trimmedName,
                    "whatsappPhone" to trimmedPhone,
                    "category" to category,
                    "position" to position,
                    "level" to level,
                    "email" to email?.takeIf { it.isNotBlank() }?.take(150),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (resolvedExisting) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- Saturday Inscriptions ---

    fun observeInscriptions(userId: String): Flow<List<Player>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/inscriptions"
        emitAll(
            db.collection("users").document(uid).collection("inscriptions")
                .orderBy("inscribedAtMs", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Player::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    suspend fun addInscription(
        userId: String,
        name: String,
        category: String,
        whatsappPhone: String?
    ): Result<String> {
        var docPath = "users/$userId/inscriptions"
        return try {
            val uid = requireUserId(userId)
            val trimmedName = name.trim().replace(Regex("\\s+"), " ").take(100)
            require(trimmedName.isNotEmpty()) { "Por favor, introduz um nome válido." }
            require(category in listOf("Masculino", "Feminino")) { "Categoria inválida." }
            val cleanPhone = whatsappPhone?.trim()?.takeIf { it.isNotBlank() }?.take(30)

            val docRef = db.collection("users").document(uid).collection("inscriptions").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to trimmedName,
                "category" to category,
                "whatsappPhone" to cleanPhone,
                "inscribedAtMs" to System.currentTimeMillis(),
                "confirmedNotified" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addInscriptionsBatch(
        userId: String,
        entries: List<Triple<String, String, String?>>,
        baseTimestampMs: Long = System.currentTimeMillis()
    ): Result<Int> {
        val colPath = "users/$userId/inscriptions"
        return try {
            val uid = requireUserId(userId)
            val validEntries = entries.mapIndexedNotNull { idx, (rawName, rawCategory, rawPhone) ->
                val trimmedName = rawName.trim().replace(Regex("\\s+"), " ").take(100)
                if (trimmedName.isEmpty()) null else Triple(idx, Triple(trimmedName, rawCategory, rawPhone), null)
            }
            if (validEntries.isEmpty()) return Result.success(0)

            var count = 0
            validEntries.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (idx, entry, _) ->
                    val (trimmedName, rawCategory, rawPhone) = entry
                    val category = if (rawCategory == "Feminino") "Feminino" else "Masculino"
                    val cleanPhone = rawPhone?.trim()?.takeIf { it.isNotBlank() }?.take(30)
                    val docRef = db.collection("users").document(uid).collection("inscriptions").document()
                    val payload = mapOf(
                        "userId" to uid,
                        "name" to trimmedName,
                        "category" to category,
                        "whatsappPhone" to cleanPhone,
                        "inscribedAtMs" to (baseTimestampMs + idx),
                        "confirmedNotified" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    batch.set(docRef, payload)
                    count++
                }
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun linkFixedPartner(
        userId: String,
        p1: Player,
        p2: Player,
        allPlayers: List<Player>
    ): Result<Unit> {
        val colPath = "users/$userId/inscriptions"
        return try {
            val uid = requireUserId(userId)
            require(p1.docId.isNotBlank() && p2.docId.isNotBlank() && p1.docId != p2.docId) {
                "Jogadores inválidos para criar dupla."
            }
            val colRef = db.collection("users").document(uid).collection("inscriptions")
            val batch = db.batch()

            // Clear old partner links if either player was previously linked
            listOfNotNull(p1.fixedPartnerId, p2.fixedPartnerId)
                .filter { it != p1.docId && it != p2.docId }
                .distinct()
                .forEach { oldPartnerId ->
                    if (allPlayers.any { it.docId == oldPartnerId }) {
                        batch.update(
                            colRef.document(oldPartnerId),
                            mapOf(
                                "fixedPartnerId" to null,
                                "fixedPartnerName" to null,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

            batch.update(
                colRef.document(p1.docId),
                mapOf(
                    "fixedPartnerId" to p2.docId,
                    "fixedPartnerName" to p2.name.take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                colRef.document(p2.docId),
                mapOf(
                    "fixedPartnerId" to p1.docId,
                    "fixedPartnerName" to p1.name.take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun unlinkFixedPartner(
        userId: String,
        player: Player,
        allPlayers: List<Player>
    ): Result<Unit> {
        val docPath = "users/$userId/inscriptions/${player.docId}"
        return try {
            val uid = requireUserId(userId)
            require(player.docId.isNotBlank())
            val colRef = db.collection("users").document(uid).collection("inscriptions")
            val batch = db.batch()

            batch.update(
                colRef.document(player.docId),
                mapOf(
                    "fixedPartnerId" to null,
                    "fixedPartnerName" to null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val partnerId = player.fixedPartnerId
            if (!partnerId.isNullOrBlank() && allPlayers.any { it.docId == partnerId }) {
                batch.update(
                    colRef.document(partnerId),
                    mapOf(
                        "fixedPartnerId" to null,
                        "fixedPartnerName" to null,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markNotified(userId: String, docIds: List<String>): Result<Unit> {
        val colPath = "users/$userId/inscriptions"
        return try {
            val uid = requireUserId(userId)
            if (docIds.isEmpty()) return Result.success(Unit)
            val colRef = db.collection("users").document(uid).collection("inscriptions")
            val batch = db.batch()
            docIds.distinct().filter { it.isNotBlank() }.forEach { id ->
                batch.update(
                    colRef.document(id),
                    mapOf(
                        "confirmedNotified" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun removeInscription(userId: String, player: Player, allPlayers: List<Player>): Result<Unit> {
        val docPath = "users/$userId/inscriptions/${player.docId}"
        return try {
            val uid = requireUserId(userId)
            require(player.docId.isNotBlank())
            val colRef = db.collection("users").document(uid).collection("inscriptions")
            val batch = db.batch()

            val partnerId = player.fixedPartnerId
            if (!partnerId.isNullOrBlank() && allPlayers.any { it.docId == partnerId }) {
                batch.update(
                    colRef.document(partnerId),
                    mapOf(
                        "fixedPartnerId" to null,
                        "fixedPartnerName" to null,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.delete(colRef.document(player.docId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllInscriptions(userId: String, currentPlayers: List<Player>): Result<Unit> {
        val colPath = "users/$userId/inscriptions"
        return try {
            val uid = requireUserId(userId)
            val ids = currentPlayers.mapNotNull { it.docId.takeIf { id -> id.isNotBlank() } }
            if (ids.isEmpty()) return Result.success(Unit)
            val colRef = db.collection("users").document(uid).collection("inscriptions")
            ids.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id -> batch.delete(colRef.document(id)) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }

    // --- Hall of Fame Winners ---

    fun observeWinners(userId: String): Flow<List<Winner>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/winners"
        emitAll(
            db.collection("users").document(uid).collection("winners")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Winner::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    suspend fun addWinner(
        userId: String,
        title: String,
        date: String,
        player1: String,
        player2: String,
        score: String,
        imageUri: String?
    ): Result<Unit> {
        var docPath = "users/$userId/winners"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("winners").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().take(120),
                "date" to date.trim().take(80),
                "player1" to player1.trim().take(100),
                "player2" to player2.trim().take(100),
                "score" to score.trim().take(40),
                "imageUri" to imageUri?.takeIf { it.isNotBlank() }?.take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeWinner(userId: String, winnerDocId: String): Result<Unit> {
        val docPath = "users/$userId/winners/$winnerDocId"
        return try {
            val uid = requireUserId(userId)
            require(winnerDocId.isNotBlank())
            db.collection("users").document(uid).collection("winners").document(winnerDocId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearWinners(userId: String, currentWinners: List<Winner>): Result<Unit> {
        val colPath = "users/$userId/winners"
        return try {
            val uid = requireUserId(userId)
            if (currentWinners.isEmpty()) return Result.success(Unit)
            val colRef = db.collection("users").document(uid).collection("winners")
            val batch = db.batch()
            currentWinners.forEach { w ->
                if (w.docId.isNotBlank()) batch.delete(colRef.document(w.docId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }

    // --- WhatsApp Chatbot Messages ---

    fun observeBotMessages(userId: String): Flow<List<BotChatMessage>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/bot_messages"
        emitAll(
            db.collection("users").document(uid).collection("bot_messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BotChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    suspend fun addBotMessage(
        userId: String,
        sender: String,
        text: String,
        actionSummary: String? = null,
        whatsappBroadcastText: String? = null
    ): Result<Unit> {
        var docPath = "users/$userId/bot_messages"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("bot_messages").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "sender" to if (sender == "user") "user" else "bot",
                "text" to text.trim().take(8000),
                "actionSummary" to actionSummary?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                "whatsappBroadcastText" to whatsappBroadcastText?.trim()?.takeIf { it.isNotBlank() }?.take(8000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearBotMessages(userId: String, currentMessages: List<BotChatMessage>): Result<Unit> {
        val colPath = "users/$userId/bot_messages"
        return try {
            val uid = requireUserId(userId)
            if (currentMessages.isEmpty()) return Result.success(Unit)
            val colRef = db.collection("users").document(uid).collection("bot_messages")
            val batch = db.batch()
            currentMessages.forEach { msg ->
                if (msg.docId.isNotBlank()) batch.delete(colRef.document(msg.docId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }
}
