package com.xirfadnet.app.ui.admin

import androidx.annotation.StringRes
import com.xirfadnet.app.R
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.ReportReason
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.TenderStatus

/** The website's t(`roles.${x}`), t(`jobStatus.${x}`)… as resource ids. */
object AdminLabels {
    /** NamedManager.tsx REGIONS, in the website's order. */
    val REGIONS = listOf("djibouti_ville", "balbala", "arta", "ali_sabieh", "dikhil", "tadjourah", "obock")

    @StringRes
    fun role(r: Role): Int = when (r) {
        Role.Worker -> R.string.roles_worker
        Role.Employer -> R.string.roles_employer
        Role.Admin -> R.string.roles_admin
    }

    @StringRes
    fun jobStatus(s: JobStatus): Int = when (s) {
        JobStatus.Open -> R.string.jobStatus_open
        JobStatus.Filled -> R.string.jobStatus_filled
        JobStatus.Closed -> R.string.jobStatus_closed
        JobStatus.Completed -> R.string.jobStatus_completed
    }

    @StringRes
    fun tenderStatus(s: TenderStatus): Int = when (s) {
        TenderStatus.Open -> R.string.tenderStatus_open
        TenderStatus.Awarded -> R.string.tenderStatus_awarded
        TenderStatus.Closed -> R.string.tenderStatus_closed
    }

    @StringRes
    fun docKind(k: DocKind): Int = when (k) {
        DocKind.Id -> R.string.docKind_id
        DocKind.Certificate -> R.string.docKind_certificate
        DocKind.CompanyRegistration -> R.string.docKind_company_registration
    }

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
