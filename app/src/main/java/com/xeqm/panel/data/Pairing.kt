package com.xeqm.panel.data

import androidx.core.net.toUri

/** The pairing link from Server > App access: xeqmpanel://pair?u=https://IP&k=xqa_...&f=PIN&n=NAME */
data class Pairing(val url: String, val token: String, val pin: String, val name: String)

object PairingLink {
    fun parse(text: String): Pairing {
        val uri = text.trim().toUri()
        if (uri.scheme != "xeqmpanel" || uri.host != "pair") {
            throw IllegalArgumentException("That is not a pairing link. It starts with xeqmpanel://pair")
        }
        val url = uri.getQueryParameter("u").orEmpty().trimEnd('/')
        val token = uri.getQueryParameter("k").orEmpty()
        val pin = uri.getQueryParameter("f").orEmpty()
        val name = uri.getQueryParameter("n").orEmpty().ifBlank { url.toUri().host.orEmpty() }
        if (!url.startsWith("https://") || url.toUri().host.isNullOrEmpty()) {
            throw IllegalArgumentException("The pairing link has no https address.")
        }
        if (!token.startsWith("xqa_") || token.length < 20) {
            throw IllegalArgumentException("The pairing link has no app key.")
        }
        return Pairing(url, token, pin, name)
    }
}
