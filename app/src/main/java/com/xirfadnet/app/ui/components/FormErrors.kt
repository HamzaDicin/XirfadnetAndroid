package com.xirfadnet.app.ui.components

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/**
 * Brings the first invalid field of a long form into view when it is sent: without it the button
 * at the bottom seems to do nothing, because the red field is far above. Fields register
 * themselves with [errorTarget]; the screen calls [showFirst] after a refused submit.
 */
class FormErrors {
    private class Target(val requester: BringIntoViewRequester) {
        var y = 0f
    }

    private val targets = mutableSetOf<Target>()
    private var asked by mutableIntStateOf(0)

    fun showFirst() {
        asked++
    }

    @Composable
    internal fun Effect() {
        LaunchedEffect(asked) {
            if (asked > 0) {
                // The fields turn red in the next frame and are laid out by the one after
                repeat(2) { withFrameNanos { } }
                targets.minByOrNull { it.y }?.requester?.bringIntoView()
            }
        }
    }

    @Composable
    internal fun Modifier.target(): Modifier {
        val target = remember { Target(BringIntoViewRequester()) }
        DisposableEffect(target) {
            targets += target
            onDispose { targets -= target }
        }
        return bringIntoViewRequester(target.requester).onGloballyPositioned { target.y = it.positionInRoot().y }
    }
}

private val LocalFormErrors = staticCompositionLocalOf<FormErrors?> { null }

/** Runs [content] with [errors] looking after the fields inside it. */
@Composable
fun WithFormErrors(errors: FormErrors, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFormErrors provides errors) {
        errors.Effect()
        content()
    }
}

/** Marks a control of a form as the place to scroll to while it is [invalid]. */
@Composable
internal fun Modifier.errorTarget(invalid: Boolean): Modifier {
    val errors = LocalFormErrors.current
    return if (invalid && errors != null) with(errors) { target() } else this
}
