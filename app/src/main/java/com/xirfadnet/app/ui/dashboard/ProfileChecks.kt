package com.xirfadnet.app.ui.dashboard

import androidx.annotation.StringRes
import com.xirfadnet.app.R
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.WorkerProfile
import kotlin.math.roundToInt

/** One thing employers look for in a worker's profile. */
data class ProfileCheck(@param:StringRes val label: Int, val done: Boolean)

private const val BIO_MIN = 20
private const val PERCENT = 100

/** The checklist of the worker dashboard (Dashboard.tsx). */
fun profileChecks(profile: Profile?, worker: WorkerProfile?): List<ProfileCheck> = listOf(
    ProfileCheck(R.string.dashboard_check_photo, !profile?.avatarUrl.isNullOrBlank()),
    ProfileCheck(R.string.dashboard_check_trade, worker?.mainTradeId != null),
    ProfileCheck(R.string.dashboard_check_location, profile?.locationId != null),
    ProfileCheck(R.string.dashboard_check_bio, (worker?.bio?.length ?: 0) > BIO_MIN),
    ProfileCheck(R.string.dashboard_check_portfolio, !worker?.portfolioPhotos.isNullOrEmpty()),
    ProfileCheck(R.string.dashboard_check_verified, worker?.isVerified == true),
)

/** How much of it is done, in percent. */
fun profileStrength(checks: List<ProfileCheck>): Int =
    if (checks.isEmpty()) 0 else (checks.count { it.done } * PERCENT.toDouble() / checks.size).roundToInt()
