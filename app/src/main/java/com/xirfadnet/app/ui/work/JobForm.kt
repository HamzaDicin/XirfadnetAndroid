package com.xirfadnet.app.ui.work

import com.xirfadnet.app.R
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.model.DurationUnit
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobInput
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.PayType
import kotlinx.serialization.Serializable

/** Limits of JobForm.tsx (zod) and the SQL checks. */
object JobRules {
    const val TITLE_MIN = 3
    const val TITLE_MAX = 120
    const val DESCRIPTION_MIN = 10
    const val DESCRIPTION_MAX = 4000
    const val WORKERS_MIN = 1L
    const val WORKERS_MAX = 500L
    const val DURATION_MIN = 1L
    const val DURATION_MAX = 1000L
    const val PAY_MAX = 100_000_000L
}

/** The job form as text fields hold it. */
@Serializable
data class JobForm(
    val title: String = "",
    val tradeId: Int? = null,
    val description: String = "",
    val locationId: Int? = null,
    val workersNeeded: String = "1",
    /** ISO date ("2026-12-09") or empty. */
    val startDate: String = "",
    val durationValue: String = "",
    val durationUnit: DurationUnit = DurationUnit.Days,
    val payType: PayType = PayType.Daily,
    val payAmount: String = "",
    val status: JobStatus = JobStatus.Open,
) {
    fun validate(): Map<String, Int> = buildMap {
        Validators.text(title, JobRules.TITLE_MIN, JobRules.TITLE_MAX)?.let { put("title", it) }
        if (tradeId == null) put("trade", R.string.validation_required)
        Validators.text(description, JobRules.DESCRIPTION_MIN, JobRules.DESCRIPTION_MAX)?.let { put("description", it) }
        if (locationId == null) put("location", R.string.validation_required)
        Validators.requiredInt(workersNeeded, JobRules.WORKERS_MIN, JobRules.WORKERS_MAX)?.let { put("workers", it) }
        Validators.optionalInt(durationValue, JobRules.DURATION_MIN, JobRules.DURATION_MAX)?.let { put("duration", it) }
        Validators.requiredInt(payAmount, 0, JobRules.PAY_MAX)?.let { put("pay", it) }
    }

    /** Call only when [validate] is empty. */
    fun toInput() = JobInput(
        title = title.trim(),
        tradeId = requireNotNull(tradeId),
        description = description.trim(),
        locationId = requireNotNull(locationId),
        workersNeeded = workersNeeded.trim().toInt(),
        startDate = startDate.ifBlank { null },
        durationValue = durationValue.trim().toIntOrNull(),
        durationUnit = durationUnit,
        payType = payType,
        payAmount = payAmount.trim().toLong(),
        status = status,
    )

    companion object {
        fun of(j: Job) = JobForm(
            title = j.title,
            tradeId = j.tradeId,
            description = j.description,
            locationId = j.locationId,
            workersNeeded = j.workersNeeded.toString(),
            startDate = j.startDate.orEmpty().take(ISO_DATE_LENGTH),
            durationValue = j.durationValue?.toString().orEmpty(),
            durationUnit = j.durationUnit,
            payType = j.payType,
            payAmount = j.payAmount.toString(),
            status = j.status,
        )

        private const val ISO_DATE_LENGTH = 10
    }
}
