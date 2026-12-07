package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.GenerationRun
import com.example.data.model.GenerationSchema
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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

class DataForgeRepository(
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

  suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
    val docPath = "users/${user.uid}"
    return try {
      val uid = requireUserId()
      check(uid == user.uid) { "Signed-in user changed; refusing profile write." }
      val docRef = db.collection("users").document(uid)
      val existing = docRef.get().await()
      val displayName = (user.displayName ?: user.email?.substringBefore("@") ?: "Developer")
        .trim()
        .ifEmpty { "Developer" }
        .take(100)

      if (!existing.exists()) {
        val createPayload = mutableMapOf<String, Any>(
          "userId" to uid,
          "displayName" to displayName,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        user.email?.takeIf { it.isNotBlank() }?.let { createPayload["email"] = it.take(254) }
        user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.let {
          createPayload["photoUrl"] = it.take(1000)
        }
        docRef.set(createPayload).await()
      } else {
        val updatePayload = mutableMapOf<String, Any>(
          "displayName" to displayName,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        user.email?.takeIf { it.isNotBlank() }?.let { updatePayload["email"] = it.take(254) }
        user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.let {
          updatePayload["photoUrl"] = it.take(1000)
        }
        docRef.update(updatePayload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  fun observeSchemas(userId: String): Flow<List<GenerationSchema>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Signed-in user mismatch for schemas observation." }
    val path = "users/$uid/schemas"
    emitAll(
      db.collection("users").document(uid).collection("schemas")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            GenerationSchema::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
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

  fun observeRuns(userId: String): Flow<List<GenerationRun>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Signed-in user mismatch for runs observation." }
    val path = "users/$uid/runs"
    emitAll(
      db.collection("users").document(uid).collection("runs")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            GenerationRun::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

  suspend fun saveSchema(userId: String, schema: GenerationSchema): Result<String> {
    var docPath = "users/$userId/schemas"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
      require(schema.name.trim().isNotEmpty()) { "Schema name cannot be empty." }
      require(schema.tables.isNotEmpty()) { "Schema must contain at least one table." }
      require(schema.tables.size <= 20) { "Schema supports up to 20 tables." }
      require(schema.edgeCaseRatePct in 0L..50L) { "Edge case rate must be between 0% and 50%." }
      require(schema.defaultRowsPerTable in 1L..10_000_000L) { "Rows per table must be 1 to 10,000,000." }

      val collectionRef = db.collection("users").document(uid).collection("schemas")
      if (schema.id.isBlank()) {
        val docRef = collectionRef.document()
        docPath = docRef.path
        docRef.set(schema.toCreateMap(uid)).await()
        Result.success(docRef.id)
      } else {
        val docRef = collectionRef.document(schema.id)
        docPath = docRef.path
        docRef.update(schema.toUpdateMap()).await()
        Result.success(schema.id)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val op = if (schema.id.isBlank()) OperationType.CREATE else OperationType.UPDATE
      handleFirestoreError(e, op, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteSchema(userId: String, schemaId: String): Result<Unit> {
    var docPath = "users/$userId/schemas/$schemaId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
      require(schemaId.isNotBlank()) { "Schema ID must not be blank." }
      val docRef = db.collection("users").document(uid).collection("schemas").document(schemaId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun recordRun(
    userId: String,
    run: GenerationRun,
    schemaIdToUpdate: String?,
  ): Result<Unit> {
    var docPath = "users/$userId/runs"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing run write." }
      val runRef = db.collection("users").document(uid).collection("runs").document()
      docPath = runRef.path
      runRef.set(run.toCreateMap(uid)).await()

      if (!schemaIdToUpdate.isNullOrBlank()) {
        val schemaRef = db.collection("users").document(uid)
          .collection("schemas").document(schemaIdToUpdate)
        schemaRef.update(
          mapOf(
            "lastGeneratedRows" to run.rowsGenerated.coerceIn(0L, 100_000_000L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteRun(userId: String, runId: String): Result<Unit> {
    var docPath = "users/$userId/runs/$runId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed; refusing run delete." }
      require(runId.isNotBlank()) { "Run ID must not be blank." }
      val docRef = db.collection("users").document(uid).collection("runs").document(runId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }
}
