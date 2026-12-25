package com.xirfadnet.app.ui.jobs

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.theme.Lucide
import java.util.Locale

/**
 * Reads a text aloud with the phone's own voice, for people who do not read easily (ListenButton.tsx). It is only there
 * when the phone has a voice for the language of the app, and stops when the page is left.
 */
@Composable
fun ListenButton(text: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val language = currentLanguage()
    val reader = remember(language) { Reader(context.applicationContext, Locale.forLanguageTag(language.code)) }
    DisposableEffect(reader) { onDispose { reader.close() } }
    if (!reader.ready) return
    XnButton(
        stringResource(if (reader.reading) R.string.jobs_stopListening else R.string.jobs_listen),
        onClick = { if (reader.reading) reader.stop() else reader.read(text) },
        modifier = modifier,
        kind = ButtonKind.Outline,
        icon = if (reader.reading) Lucide.SquareFilled else Lucide.Volume,
    )
}

private const val CALM = 0.95f

private class Reader(context: Context, private val language: Locale) {
    var ready by mutableStateOf(false)
        private set
    var reading by mutableStateOf(false)
        private set

    /** The part that is read last. */
    private var last = ""
    private val voice: TextToSpeech = TextToSpeech(context) { status -> if (status == TextToSpeech.SUCCESS) prepare() }

    private fun prepare() {
        if (voice.isLanguageAvailable(language) < TextToSpeech.LANG_AVAILABLE) return
        voice.language = language
        voice.setSpeechRate(CALM)
        voice.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == last) reading = false
                }

                @Deprecated("Called by phones before Android 5 only")
                override fun onError(utteranceId: String?) {
                    reading = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    reading = false
                }
            },
        )
        ready = true
    }

    /** A voice only takes a few thousand characters at a time, so a long text is read in parts. */
    fun read(text: String) {
        voice.stop()
        val parts = text.chunked(TextToSpeech.getMaxSpeechInputLength())
        last = "part ${parts.lastIndex}"
        reading = true
        parts.forEachIndexed { i, part -> voice.speak(part, TextToSpeech.QUEUE_ADD, null, "part $i") }
    }

    fun stop() {
        voice.stop()
        reading = false
    }

    fun close() = voice.shutdown()
}
