package com.xirfadnet.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.xirfadnet.app.R

/** wa.me link with digits only and an optional pre-filled message (utils.ts whatsappLink). */
fun whatsappLink(number: String, text: String = ""): String {
    val digits = number.filter { it.isDigit() }
    return "https://wa.me/$digits" + if (text.isNotEmpty()) "?text=" + Uri.encode(text) else ""
}

/** tel: URI without spaces, as the website's call links. */
fun telUri(phone: String): Uri = "tel:${phone.replace(Regex("\\s"), "")}".toUri()

/** Opens an app that gives something back, such as the phone's files. That ends the typing here, see [StopTyping]. */
@Composable
internal fun <I, O> rememberChooser(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): (I) -> Unit {
    val launcher = rememberLauncherForActivityResult(contract, onResult)
    val context = LocalContext.current
    val stopTyping = rememberStopTyping()
    return { input ->
        stopTyping()
        Intents.start(context) { launcher.launch(input) }
    }
}

object Intents {
    /** Everything that leaves the app starts through this. A phone without an app for it says so, the app goes on. */
    fun start(context: Context, launch: () -> Unit) {
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.app_noApp, Toast.LENGTH_LONG).show()
        }
    }

    fun open(context: Context, uri: Uri) = start(context) { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }

    fun dial(context: Context, phone: String) = start(context) { context.startActivity(Intent(Intent.ACTION_DIAL, telUri(phone))) }

    fun email(context: Context, address: String) = open(context, "mailto:$address".toUri())

    /** System share sheet with the public web link of a job / worker / tender. */
    fun share(context: Context, title: String, url: String, chooserTitle: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, if (title.isBlank()) url else "$title\n$url")
        }
        start(context) { context.startActivity(Intent.createChooser(send, chooserTitle)) }
    }
}
