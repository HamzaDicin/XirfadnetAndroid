package com.xirfadnet.app.data.profile

import android.net.Uri
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class DocumentRow(
    @SerialName("user_id") val userId: String,
    val kind: DocKind,
    @SerialName("file_path") val filePath: String,
    val note: String,
)

/** The documents with which users show who they are (Verification.tsx). */
@Singleton
class VerificationRepository @Inject constructor(private val supabase: SupabaseClient, private val uploads: UploadRepository) {
    private fun mapError(e: Throwable): AppError = e.toAppError()

    suspend fun mine(userId: String): AppResult<List<VerificationDocument>> = runCatchingApp(::mapError) {
        supabase.from("verification_documents").select {
            filter { eq("user_id", userId) }
            order("created_at", Order.DESCENDING)
        }.decodeList<VerificationDocument>()
    }

    /** Sends a [file]; gives the document as the server keeps it. */
    suspend fun submit(userId: String, kind: DocKind, file: Uri, note: String = ""): AppResult<VerificationDocument> {
        val path = when (val sent = uploads.upload(Bucket.Documents, userId, file)) {
            is AppResult.Failure -> return sent
            is AppResult.Success -> sent.value
        }
        return runCatchingApp(::mapError) {
            coroutineScope {
                if (kind == DocKind.CompanyRegistration) launch { nameInProfile(userId, path) }
                supabase.from("verification_documents").insert(DocumentRow(userId, kind, path, note.trim())) { select() }.decodeSingle()
            }
        }
    }

    /** The profile of a company names its registration as well. The document counts without that. */
    private suspend fun nameInProfile(userId: String, path: String) = runCatchingApp(::mapError) {
        supabase.from("employer_profiles").update(buildJsonObject { put("registration_doc_path", path) }) { filter { eq("id", userId) } }
    }

    /**
     * Takes back a document with its file. The database allows that until somebody has decided on it, and says nothing
     * when it does not: then no row is deleted, and the file must stay.
     */
    suspend fun delete(document: VerificationDocument): AppResult<Unit> {
        val deleted = runCatchingApp(::mapError) {
            supabase.from("verification_documents").delete {
                select(Columns.list("id"))
                filter { eq("id", document.id) }
            }.decodeList<JsonObject>().isNotEmpty()
        }
        return when (deleted) {
            is AppResult.Failure -> deleted
            is AppResult.Success -> if (deleted.value) {
                uploads.removeLater(Bucket.Documents, document.filePath)
                AppResult.Success(Unit)
            } else {
                AppResult.Failure(ErrorKind.Forbidden.toError())
            }
        }
    }
}
