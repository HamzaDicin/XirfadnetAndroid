package com.xirfadnet.app.core.ui

import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ToastsTest {
    @Test fun `what was refused is told apart from what was done`() = runTest {
        val told = mutableListOf<Toast>()
        val toasts = Toasts()
        backgroundScope.launch { toasts.toList(told) }
        runCurrent()
        val refusal = ErrorKind.Forbidden.toError()
        toasts.show(AppResult.Success(Unit), R.string.common_saved)
        toasts.show(AppResult.Failure(refusal), R.string.common_saved)
        runCurrent()
        assertEquals(listOf(Toast(UiText.Res(R.string.common_saved), done = true), Toast(refusal.message, done = false)), told)
    }
}
