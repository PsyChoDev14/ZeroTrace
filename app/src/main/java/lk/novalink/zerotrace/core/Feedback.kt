package lk.novalink.zerotrace.core

import java.net.URLEncoder

/** Builds the WhatsApp messages for ratings and feature requests. There is no backend for either. */
object Feedback {
    const val MAX_TEXT = 800

    fun ratingMessage(stars: Int, text: String, device: String) =
        message("ZeroTrace rating: ${"★".repeat(stars)}${"☆".repeat(5 - stars)} ($stars/5)", text, device)

    fun featureMessage(text: String, device: String) = message("ZeroTrace feature request", text, device)

    fun whatsappUrl(base: String, message: String) =
        "$base?text=${URLEncoder.encode(message, "UTF-8").replace("+", "%20")}"

    private fun message(title: String, text: String, device: String) =
        listOf(title, text.trim().take(MAX_TEXT), device).filter { it.isNotEmpty() }.joinToString("\n\n")
}
