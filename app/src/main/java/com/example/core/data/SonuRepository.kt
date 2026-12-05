package com.example.core.data

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.AssistantSettings
import com.example.core.model.ChatMessage
import com.example.core.model.ChatSession
import com.example.core.model.LanguageMode
import com.example.core.model.MemoryCategory
import com.example.core.model.MemoryItem
import com.example.core.model.MemorySource
import com.example.core.model.PersonalityPreset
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

interface SonuDataRepository {
    fun observeSettings(userId: String): Flow<AssistantSettings>
    fun observeSessions(userId: String): Flow<List<ChatSession>>
    fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>>
    fun observeMemories(userId: String): Flow<List<MemoryItem>>

    suspend fun saveSettings(userId: String, settings: AssistantSettings): Result<Unit>
    suspend fun createSession(userId: String, title: String, languageMode: LanguageMode): Result<String>
    suspend fun appendMessage(
        userId: String,
        sessionId: String,
        role: String,
        content: String,
        languageCode: String,
        voiceInputUsed: Boolean,
        updatedTitle: String? = null
    ): Result<String>
    suspend fun deleteSession(userId: String, sessionId: String): Result<Unit>
    suspend fun addMemory(
        userId: String,
        fact: String,
        category: MemoryCategory,
        source: MemorySource
    ): Result<String>
    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit>
}

class FirestoreSonuRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : SonuDataRepository {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireSignedInOwner(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId && uid.isNotBlank()) {
            "Signed-in user mismatch; refusing cross-user Firestore operation."
        }
        return uid
    }

    private fun settingsDocRef(userId: String) =
        db.collection("users").document(userId).collection("settings").document("preferences")

    private fun sessionsCollection(userId: String) =
        db.collection("users").document(userId).collection("sessions")

    private fun messagesCollection(userId: String, sessionId: String) =
        sessionsCollection(userId).document(sessionId).collection("messages")

    private fun memoriesCollection(userId: String) =
        db.collection("users").document(userId).collection("memories")

    override fun observeSettings(userId: String): Flow<AssistantSettings> = flow {
        val uid = requireSignedInOwner(userId)
        val path = "users/$uid/settings/preferences"
        emitAll(
            settingsDocRef(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            AssistantSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: AssistantSettings()
                    } else {
                        AssistantSettings()
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    override fun observeSessions(userId: String): Flow<List<ChatSession>> = flow {
        val uid = requireSignedInOwner(userId)
        val path = "users/$uid/sessions"
        emitAll(
            sessionsCollection(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireSignedInOwner(userId)
        require(sessionId.isNotBlank()) { "Session ID must not be blank." }
        val path = "users/$uid/sessions/$sessionId/messages"
        emitAll(
            messagesCollection(uid, sessionId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        val uid = requireSignedInOwner(userId)
        val path = "users/$uid/memories"
        emitAll(
            memoriesCollection(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MemoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override suspend fun saveSettings(userId: String, settings: AssistantSettings): Result<Unit> {
        val path = "users/$userId/settings/preferences"
        return try {
            val uid = requireSignedInOwner(userId)
            val docRef = settingsDocRef(uid)

            val sanitizedLanguage = LanguageMode.fromRaw(settings.languageMode).name
            val sanitizedPersona = PersonalityPreset.fromRaw(settings.personalityPreset).name
            val sanitizedVoiceProfile = settings.voiceProfileId.trim().ifEmpty { "sonu_aurora" }.take(64)
            val sanitizedEnVoice = settings.englishTtsVoiceName.trim().take(160)
            val sanitizedMlVoice = settings.malayalamTtsVoiceName.trim().take(160)
            val sanitizedRate = settings.speechRate.coerceIn(0.5, 2.0)
            val sanitizedPitch = settings.speechPitch.coerceIn(0.5, 2.0)
            val sanitizedInstructions = settings.customInstructions.trim().take(1000)

            val mutableFields = mapOf(
                "languageMode" to sanitizedLanguage,
                "voiceProfileId" to sanitizedVoiceProfile,
                "englishTtsVoiceName" to sanitizedEnVoice,
                "malayalamTtsVoiceName" to sanitizedMlVoice,
                "speechRate" to sanitizedRate,
                "speechPitch" to sanitizedPitch,
                "personalityPreset" to sanitizedPersona,
                "customInstructions" to sanitizedInstructions,
                "autoSpeakEnabled" to settings.autoSpeakEnabled,
                "autoMemoryEnabled" to settings.autoMemoryEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (snapshot.exists()) {
                    transaction.update(docRef, mutableFields)
                } else {
                    transaction.set(docRef, mutableFields + ("createdAt" to FieldValue.serverTimestamp()))
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun createSession(
        userId: String,
        title: String,
        languageMode: LanguageMode
    ): Result<String> {
        val basePath = "users/$userId/sessions"
        return try {
            val uid = requireSignedInOwner(userId)
            val docRef = sessionsCollection(uid).document()
            val cleanTitle = title.trim().ifEmpty { "New Conversation" }.take(160)
            val payload = mapOf(
                "title" to cleanTitle,
                "lastMessagePreview" to "",
                "languageTag" to languageMode.name,
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    override suspend fun appendMessage(
        userId: String,
        sessionId: String,
        role: String,
        content: String,
        languageCode: String,
        voiceInputUsed: Boolean,
        updatedTitle: String?
    ): Result<String> {
        val path = "users/$userId/sessions/$sessionId/messages"
        return try {
            val uid = requireSignedInOwner(userId)
            require(sessionId.isNotBlank()) { "Session ID must not be blank." }
            val safeRole = if (role == "assistant") "assistant" else "user"
            val cleanContent = content.trim().take(16000)
            require(cleanContent.isNotEmpty()) { "Message content cannot be blank." }
            val safeLangCode = languageCode.trim().ifEmpty { "en" }.take(20)

            val sessionRef = sessionsCollection(uid).document(sessionId)
            val msgRef = messagesCollection(uid, sessionId).document()

            val msgPayload = mapOf(
                "role" to safeRole,
                "content" to cleanContent,
                "languageCode" to safeLangCode,
                "voiceInputUsed" to voiceInputUsed,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val sessionUpdates = mutableMapOf<String, Any>(
                "lastMessagePreview" to cleanContent.replace('\n', ' ').take(400),
                "messageCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!updatedTitle.isNullOrBlank()) {
                sessionUpdates["title"] = updatedTitle.trim().take(160)
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(sessionRef, sessionUpdates)
            batch.commit().await()

            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireSignedInOwner(userId)
            require(sessionId.isNotBlank()) { "Session ID must not be blank." }
            // Delete subcollection messages in batches first, then the session doc
            val msgsSnapshot = messagesCollection(uid, sessionId).get().await()
            val docs = msgsSnapshot.documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            sessionsCollection(uid).document(sessionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun addMemory(
        userId: String,
        fact: String,
        category: MemoryCategory,
        source: MemorySource
    ): Result<String> {
        val path = "users/$userId/memories"
        return try {
            val uid = requireSignedInOwner(userId)
            val cleanFact = fact.trim().take(400)
            require(cleanFact.isNotEmpty()) { "Memory fact cannot be empty." }
            val docRef = memoriesCollection(uid).document()
            val payload = mapOf(
                "fact" to cleanFact,
                "category" to category.name,
                "source" to source.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireSignedInOwner(userId)
            require(memoryId.isNotBlank()) { "Memory ID must not be blank." }
            memoriesCollection(uid).document(memoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        uid: String,
        error: Throwable,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
