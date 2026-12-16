package com.zenvyra.app.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small process-shared diagnostic log. Treat every message and exception as
 * untrusted: server links, subscription URLs and credentials must never be
 * persisted or displayed verbatim.
 */
object DiagLog {
    private const val MAX_BYTES = 200_000L
    private val lock = Any()

    private val shareLink = Regex(
        """(?i)\b(vless|vmess|trojan|ssr?|hysteria2?|hy2|tuic|wireguard)://[^\s\"'<>]+"""
    )
    private val webUrl = Regex("""(?i)\bhttps?://[^\s\"'<>]+""")
    private val sensitivePair = Regex(
        """(?i)(\b(?:password|passwd|pass|auth|uuid|token|access[_-]?token|secret|pbk|psk|private[_-]?key|subscription[_-]?url|authorization)\b\s*[:=]\s*)([^\s,\"'};&]+)"""
    )
    private val querySecret = Regex(
        """(?i)([?&](?:token|key|auth|password|pass|secret|user|uuid|access_token)=)[^&#\s]+"""
    )
    private val basicAuth = Regex("""(?i)(://[^:/\s]+:)[^@/\s]+@""")
    private val uuid = Regex("""\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\b""")

    private fun file(context: Context) = File(context.applicationContext.filesDir, "diag.log")

    /** Redaction is also applied when reading old logs written by earlier versions. */
    fun redactForDisplay(input: String): String {
        var out = input
        out = shareLink.replace(out) { "${it.groupValues[1]}://[redacted]" }
        out = webUrl.replace(out) { match ->
            val raw = match.value
            val authority = raw.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            val scheme = raw.substringBefore("://")
            "$scheme://$authority/[redacted]"
        }
        out = sensitivePair.replace(out) { "${it.groupValues[1]}[redacted]" }
        out = querySecret.replace(out) { "${it.groupValues[1]}[redacted]" }
        out = basicAuth.replace(out) { "${it.groupValues[1]}[redacted]@" }
        out = uuid.replace(out, "[redacted-uuid]")
        return out
    }

    fun log(context: Context, message: String) {
        runCatching {
            synchronized(lock) {
                val f = file(context)
                if (f.length() > MAX_BYTES) f.writeText("")
                val proc = if (ProcessUtils.isVpnProcess(context)) "vpn" else "ui"
                val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
                f.appendText("$ts [$proc] ${redactForDisplay(message)}\n")
            }
        }
    }

    fun read(context: Context): String =
        runCatching {
            file(context).takeIf { it.exists() }?.readText()?.let(::redactForDisplay).orEmpty()
        }.getOrDefault("")

    fun clear(context: Context) {
        runCatching { file(context).writeText("") }
    }

    fun installCrashHandler(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Full stack traces can contain URLs, config fragments or credentials.
            // Keep crash triage useful without persisting arbitrary exception text.
            log(context, "CRASH in thread ${thread.name}: ${error.javaClass.name}")
            previous?.uncaughtException(thread, error)
        }
    }
}
