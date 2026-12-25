package com.xirfadnet.app.testing

import com.xirfadnet.app.data.db.CachedJson
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.db.UserCacheDao
import com.xirfadnet.app.data.supabase.SupabaseModule

/** The saved copies in memory instead of in the database. */
class FakeUserCacheDao : UserCacheDao {
    val rows = linkedMapOf<String, CachedJson>()

    override suspend fun get(key: String): CachedJson? = rows[key]

    override suspend fun put(value: CachedJson) {
        rows[value.key] = value
    }

    override suspend fun deletePrefix(prefix: String) {
        rows.keys.removeAll { it.startsWith(prefix) }
    }
}

fun userCache(dao: UserCacheDao = FakeUserCacheDao()) = UserCache(dao, SupabaseModule.json())
