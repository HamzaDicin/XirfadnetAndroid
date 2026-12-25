package com.xirfadnet.app.ui.admin

import androidx.annotation.StringRes
import com.xirfadnet.app.R
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.ReportReason
import com.xirfadnet.app.data.model.ReportStatus

/** The website's t(`docStatus.${x}`), t(`regions.${x}`)… as resource ids. */
object AdminLabels {
    /** NamedManager.tsx REGIONS, in the website's order. */
    val REGIONS = listOf("djibouti_ville", "balbala", "arta", "ali_sabieh", "dikhil", "tadjourah", "obock")

    @StringRes
    fun docStatus(s: DocStatus): Int = when (s) {
        DocStatus.Pending -> R.string.docStatus_pending
        DocStatus.Approved -> R.string.docStatus_approved
        DocStatus.Rejected -> R.string.docStatus_rejected
    }

    @StringRes
    fun reportReason(r: ReportReason): Int = when (r) {
        ReportReason.Spam -> R.string.report_reasons_spam
        ReportReason.Fraud -> R.string.report_reasons_fraud
        ReportReason.Inappropriate -> R.string.report_reasons_inappropriate
        ReportReason.FakeProfile -> R.string.report_reasons_fake_profile
        ReportReason.Other -> R.string.report_reasons_other
    }

    @StringRes
    fun reportStatus(s: ReportStatus): Int = when (s) {
        ReportStatus.Open -> R.string.reportStatus_open
        ReportStatus.Resolved -> R.string.reportStatus_resolved
        ReportStatus.Dismissed -> R.string.reportStatus_dismissed
    }

    @StringRes
    fun region(key: String): Int = when (key) {
        "balbala" -> R.string.regions_balbala
        "arta" -> R.string.regions_arta
        "ali_sabieh" -> R.string.regions_ali_sabieh
        "dikhil" -> R.string.regions_dikhil
        "tadjourah" -> R.string.regions_tadjourah
        "obock" -> R.string.regions_obock
        else -> R.string.regions_djibouti_ville
    }
}
