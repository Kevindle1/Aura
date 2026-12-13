package com.aura.tv.sources

import java.io.Reader
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Lecteur XMLTV en flux : les guides font souvent des dizaines de Mo, on ne garde que les
 * programmes des chaînes demandées dans une fenêtre de temps. Lecteur XML minimal écrit pour
 * rester en Kotlin pur (pas de dépendance Android) : balises, attributs, entités, CDATA, commentaires.
 */
object Xmltv {

    data class Guide(
        /** Noms affichés par identifiant de chaîne XMLTV. */
        val channelNames: Map<String, List<String>>,
        val programs: Map<String, List<SProgram>>,
    )

    /**
     * @param wanted chaînes à conserver, d'après leur identifiant XMLTV et leurs noms (null = toutes).
     * @param fromMillis / [toMillis] fenêtre conservée.
     */
    fun parse(
        reader: Reader,
        fromMillis: Long,
        toMillis: Long,
        maxDescription: Int = 600,
        /** Plafond de programmes conservés (mémoire d'un téléviseur) ; les suivants sont ignorés. */
        maxPrograms: Int = Int.MAX_VALUE,
        wanted: ((id: String, names: List<String>) -> Boolean)? = null,
    ): Guide {
        var kept = 0
        val names = HashMap<String, MutableList<String>>()
        val programs = HashMap<String, MutableList<SProgram>>()
        val keep = HashMap<String, Boolean>()

        var channelId: String? = null
        var prog: MutableMap<String, String>? = null
        var progChannel: String? = null
        var progStart = 0L
        var progStop = 0L
        var field: String? = null
        val text = StringBuilder()

        XmlTokenizer(reader).run(object : XmlTokenizer.Handler {
            override fun start(name: String, attrs: Map<String, String>) {
                when (name) {
                    "channel" -> channelId = attrs["id"]
                    "display-name" -> if (channelId != null) { field = name; text.setLength(0) }
                    "programme" -> {
                        val ch = attrs["channel"]
                        val start = attrs["start"]?.let(::parseTime)
                        val stop = attrs["stop"]?.let(::parseTime)
                        if (kept < maxPrograms && ch != null && start != null && stop != null && stop > fromMillis && start < toMillis &&
                            (wanted == null || keep.getOrPut(ch) { wanted(ch, names[ch].orEmpty()) })
                        ) {
                            prog = HashMap(); progChannel = ch; progStart = start; progStop = stop
                        }
                    }
                    "title", "desc", "sub-title" -> if (prog != null && prog!![name] == null) { field = name; text.setLength(0) }
                    "icon" -> if (prog != null) attrs["src"]?.let { prog!!["icon"] = it }
                }
            }

            override fun text(chars: CharSequence) {
                if (field != null) text.append(chars)
            }

            override fun end(name: String) {
                when (name) {
                    "display-name" -> if (field == name) {
                        channelId?.let { id -> names.getOrPut(id) { ArrayList(2) }.add(text.toString().trim()) }
                        field = null
                    }
                    "channel" -> channelId = null
                    "title", "desc", "sub-title" -> if (field == name) { prog?.put(name, text.toString().trim()); field = null }
                    "programme" -> {
                        val p = prog
                        if (p != null) {
                            val desc = listOfNotNull(p["sub-title"]?.takeIf { it.isNotEmpty() }, p["desc"]?.takeIf { it.isNotEmpty() })
                                .joinToString(" — ").take(maxDescription)
                            kept++
                            programs.getOrPut(progChannel!!) { ArrayList() }
                                .add(SProgram(p["title"].orEmpty().ifEmpty { "Programme" }, progStart, progStop, desc, p["icon"]))
                        }
                        prog = null
                    }
                }
            }
        })
        return Guide(names, programs.mapValues { (_, list) -> list.sortedBy { it.startMillis } })
    }

    private val TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

    /** « 20261212203000 +0100 » → millisecondes epoch. Sans fuseau : UTC (norme XMLTV). */
    fun parseTime(raw: String): Long? {
        val s = raw.trim()
        if (s.length < 12) return null
        return try {
            val digits = s.takeWhile { it.isDigit() }.padEnd(14, '0').take(14)
            val local = LocalDateTime.parse(digits, TIME)
            val tz = s.drop(s.takeWhile { it.isDigit() }.length).trim()
            val offset = if (tz.length >= 5 && (tz[0] == '+' || tz[0] == '-')) {
                ZoneOffset.ofHoursMinutes(
                    tz.substring(1, 3).toInt() * (if (tz[0] == '-') -1 else 1),
                    tz.substring(3, 5).toInt() * (if (tz[0] == '-') -1 else 1),
                )
            } else ZoneOffset.UTC
            local.toInstant(offset).toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }
}

/** Tokeniseur XML minimal en flux (suffisant pour XMLTV ; pas de validation, pas d'espaces de noms). */
class XmlTokenizer(private val reader: Reader) {

    interface Handler {
        fun start(name: String, attrs: Map<String, String>)
        fun text(chars: CharSequence)
        fun end(name: String)
    }

    private val buf = CharArray(64 * 1024)
    private var len = 0
    private var pos = 0

    private fun read(): Int {
        if (pos >= len) {
            len = reader.read(buf, 0, buf.size)
            pos = 0
            if (len <= 0) return -1
        }
        return buf[pos++].code
    }

    fun run(handler: Handler) {
        val text = StringBuilder()
        while (true) {
            val c = read()
            if (c == -1) break
            if (c != '<'.code) {
                text.append(c.toChar())
                continue
            }
            if (text.isNotEmpty()) { handler.text(decode(text)); text.setLength(0) }
            readMarkup(handler)
        }
        if (text.isNotEmpty()) handler.text(decode(text))
    }

    private fun readMarkup(handler: Handler) {
        val first = read()
        when (first) {
            -1 -> return
            '?'.code -> skipUntil("?>")
            '!'.code -> {
                val sb = StringBuilder()
                // Commentaire, CDATA ou DOCTYPE.
                while (sb.length < 7) {
                    val c = read(); if (c == -1) return
                    sb.append(c.toChar())
                    if (sb.startsWith("--")) { skipUntil("-->"); return }
                    if (sb.toString() == "[CDATA[") { handler.text(readUntil("]]>")); return }
                    if (!"[CDATA[".startsWith(sb) && !"--".startsWith(sb)) break
                }
                skipDoctype()
            }
            '/'.code -> {
                val name = StringBuilder()
                while (true) {
                    val c = read(); if (c == -1 || c == '>'.code) break
                    if (!c.toChar().isWhitespace()) name.append(c.toChar())
                }
                handler.end(name.toString())
            }
            else -> {
                val name = StringBuilder().append(first.toChar())
                var c: Int
                while (true) {
                    c = read()
                    if (c == -1 || c.toChar().isWhitespace() || c == '>'.code || c == '/'.code) break
                    name.append(c.toChar())
                }
                val attrs = HashMap<String, String>(4)
                var selfClosing = false
                // Attributs.
                while (c != -1 && c != '>'.code) {
                    if (c == '/'.code) { selfClosing = true; c = read(); continue }
                    if (c.toChar().isWhitespace()) { c = read(); continue }
                    val key = StringBuilder()
                    while (c != -1 && c != '='.code && c != '>'.code && !c.toChar().isWhitespace() && c != '/'.code) {
                        key.append(c.toChar()); c = read()
                    }
                    while (c != -1 && c.toChar().isWhitespace()) c = read()
                    if (c == '='.code) {
                        c = read()
                        while (c != -1 && c.toChar().isWhitespace()) c = read()
                        if (c == '"'.code || c == '\''.code) {
                            val q = c
                            val value = StringBuilder()
                            while (true) {
                                c = read(); if (c == -1 || c == q) break
                                value.append(c.toChar())
                            }
                            attrs[key.toString()] = decode(value).toString()
                            c = read()
                        }
                    } else if (key.isNotEmpty()) {
                        attrs[key.toString()] = ""
                    }
                }
                val n = name.toString()
                handler.start(n, attrs)
                if (selfClosing) handler.end(n)
            }
        }
    }

    private fun skipDoctype() {
        var depth = 1
        while (depth > 0) {
            val c = read(); if (c == -1) return
            if (c == '<'.code) depth++ else if (c == '>'.code) depth--
        }
    }

    private fun skipUntil(end: String) { readUntil(end, keep = false) }

    private fun readUntil(end: String, keep: Boolean = true): String {
        val sb = StringBuilder()
        var matched = 0
        while (true) {
            val c = read(); if (c == -1) break
            if (c == end[matched].code) {
                matched++
                if (matched == end.length) break
            } else {
                if (keep && matched > 0) sb.append(end, 0, matched)
                matched = if (c == end[0].code) 1 else 0
                if (keep && matched == 0) sb.append(c.toChar())
            }
        }
        return sb.toString()
    }

    companion object {
        private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

        fun decode(s: CharSequence): CharSequence {
            if (s.indexOf('&') < 0) return s.toString()
            val out = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                val ch = s[i]
                val semi = if (ch == '&') s.indexOf(';', i).takeIf { it in (i + 2)..(i + 10) } else null
                if (semi == null) { out.append(ch); i++; continue }
                val entity = s.substring(i + 1, semi)
                val decoded = when {
                    entity.startsWith("#x") || entity.startsWith("#X") -> entity.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                    entity.startsWith("#") -> entity.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                    else -> NAMED[entity]
                }
                if (decoded == null) { out.append(ch); i++ } else { out.append(decoded); i = semi + 1 }
            }
            return out.toString()
        }

        private fun CharSequence.indexOf(c: Char, from: Int = 0): Int {
            for (i in from until length) if (this[i] == c) return i
            return -1
        }
    }
}
