package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.http.HttpParser
import com.elvisgastelum.einklauncher.lan.http.HttpRequest
import com.elvisgastelum.einklauncher.lan.http.ParseResult
import java.io.ByteArrayInputStream
import java.security.SecureRandom

/** A [SecureRandom] whose `nextInt(bound)` returns the given values in order, so PINs are predictable. */
internal class SequenceRandom(vararg values: Int) : SecureRandom() {
    private val queue = ArrayDeque(values.toList())

    override fun nextInt(bound: Int): Int {
        val next = queue.removeFirstOrNull() ?: error("SequenceRandom ran out of values")
        require(next in 0 until bound) { "$next is outside 0 until $bound" }
        return next
    }
}

/** Builds a raw HTTP/1.1 request and parses it, the same way the server reads one from a socket. */
internal fun rawRequest(
    method: String,
    target: String,
    host: String? = "192.168.1.5:8080",
    headers: List<Pair<String, String>> = emptyList(),
    body: String = "",
): HttpRequest {
    val head = StringBuilder("$method $target HTTP/1.1\r\n")
    if (host != null) head.append("Host: ").append(host).append("\r\n")
    headers.forEach { (name, value) -> head.append(name).append(": ").append(value).append("\r\n") }
    val bodyBytes = body.toByteArray(Charsets.UTF_8)
    if (bodyBytes.isNotEmpty()) head.append("Content-Length: ").append(bodyBytes.size).append("\r\n")
    head.append("\r\n")
    val bytes = head.toString().toByteArray(Charsets.UTF_8) + bodyBytes
    val parsed = HttpParser.parse(ByteArrayInputStream(bytes))
    check(parsed is ParseResult.Parsed) { "Request did not parse: $parsed" }
    return parsed.request
}
