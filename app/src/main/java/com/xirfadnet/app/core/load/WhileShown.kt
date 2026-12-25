package com.xirfadnet.app.core.load

import kotlinx.coroutines.flow.SharingStarted

/** For what a page shows: kept up to date while the page is there, and a little longer, so that turning the phone does not start over. */
val WHILE_SHOWN: SharingStarted = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)
