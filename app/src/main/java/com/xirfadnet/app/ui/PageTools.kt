package com.xirfadnet.app.ui

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Loaders
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.reference.ReferenceRepository
import javax.inject.Inject

/** What the pages are made with: who is logged in, the trades and places, and how things are loaded, kept and told. */
class PageTools @Inject constructor(
    val auth: AuthRepository,
    val reference: ReferenceRepository,
    val loaders: Loaders,
    val cache: UserCache,
    val changes: Changes,
    val notices: Notices,
)
