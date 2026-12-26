package com.xirfadnet.app.data.supabase

import com.xirfadnet.app.data.model.Page
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.PostgrestQueryBuilder
import io.github.jan.supabase.postgrest.query.request.SelectRequestBuilder

/** The server's code for a part that would begin behind the last row. */
@PublishedApi
internal const val BEHIND_THE_END = "PGRST103"

/**
 * The rows of a list from [offset] on, and how many there are in all. When the list has become shorter since the rows
 * before were loaded, the server may refuse the next part; for the user the list just ends.
 */
suspend inline fun <reified T : Any> PostgrestQueryBuilder.part(
    offset: Int,
    limit: Int,
    columns: Columns = Columns.ALL,
    request: SelectRequestBuilder.() -> Unit,
): Page<T> = try {
    val result = select(columns) {
        count(Count.EXACT)
        range(offset.toLong(), (offset + limit - 1).toLong())
        request()
    }
    Page(result.decodeList<T>(), result.countOrNull() ?: 0)
} catch (e: PostgrestRestException) {
    if (e.code == BEHIND_THE_END) Page(emptyList(), offset.toLong()) else throw e
}
