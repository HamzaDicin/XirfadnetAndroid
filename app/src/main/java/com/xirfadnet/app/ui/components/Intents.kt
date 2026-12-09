package com.xirfadnet.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri

/** wa.me link with digits only and an optional pre-filled message (utils.ts whatsappLink). */
fun whatsappLink(number: String, text: String = ""): String {
    val digits = number.filter { it.isDigit() }
    return "https://wa.me/$digits" + if (text.isNotEmpty()) "?text=" + Uri.encode(text) else ""
}

/** tel: URI without spaces, as the website's call links. */
fun telUri(phone: String): Uri = "tel:${phone.replace(Regex("\\s"), "")}".toUri()

object Intents {
    fun open(context: Context, uri: Uri) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            // nothing can open it (no browser, no WhatsApp): the button simply does nothing
        }
    }

    fun dial(context: Context, phone: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_DIAL, telUri(phone)))
        } catch (_: ActivityNotFoundException) {
            // no phone app (tablet)
        }
    }

    fun email(context: Context, address: String) = open(context, "mailto:$address".toUri())

    /** System share sheet with the public web link of a job / worker / tender. */
    fun share(context: Context, title: String, url: String, chooserTitle: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, if (title.isBlank()) url else "$title\n$url")
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }
}
