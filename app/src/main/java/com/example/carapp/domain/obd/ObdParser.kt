package com.example.carapp.domain.obd

/** Parses headerless ELM327 replies (ATH0/CAF1), including its numbered CAN multiline output. */
object ObdParser {
    fun frames(raw: String, responseMode: Int): List<List<Int>> {
        val messages = mutableListOf<List<Int>>()
        var current = mutableListOf<Int>()
        var nextLine = 1
        fun flush() {
            if (current.firstOrNull() == responseMode) messages += current.toList()
            current.clear()
            nextLine = 1
        }
        raw.uppercase().replace("SEARCHING...", "").replace('>', '\n').split('\r', '\n').forEach { line ->
            val trimmed = line.trim()
            val numbered = Regex("^([0-9A-F]+):\\s*(.*)$").matchEntire(trimmed)
            val text = (numbered?.groupValues?.get(2) ?: trimmed).replace(" ", "").replace("\t", "")
            // Ignore echo, adapter text, CAN length prefixes, and malformed/truncated bytes.
            if (text.isEmpty() || text.length % 2 != 0 || !text.all { it in "0123456789ABCDEF" }) return@forEach
            val bytes = text.chunked(2).map { it.toInt(16) }
            if (numbered != null && numbered.groupValues[1].toInt(16) != 0) {
                if (current.isNotEmpty()) {
                    require(numbered.groupValues[1].toInt(16) == nextLine) { "Brakuje fragmentu odpowiedzi CAN." }
                    current.addAll(bytes)
                    nextLine++
                }
            } else {
                flush()
                if (bytes.firstOrNull() == responseMode) current.addAll(bytes)
            }
        }
        flush()
        return messages
    }

    fun supported(raw: String, base: Int): Set<Int> {
        val frames = frames(raw, 0x41).filter { it.size >= 6 && it[1] == base }
        require(frames.isNotEmpty()) { "Brak odpowiedzi sterownika na listę parametrów." }
        return buildSet {
            frames.forEach { frame ->
                for (bit in 0 until 32) {
                    if (frame[2 + bit / 8] and (1 shl (7 - bit % 8)) != 0) add(base + bit + 1)
                }
            }
        }
    }

    fun reading(raw: String, pid: ObdPid, at: Long): ObdReading? {
        val replies = frames(raw, 0x41).filter { it.getOrNull(1) == pid.code }
        // Never pick an arbitrary odometer when multiple control units disagree.
        val frame = if (pid == ObdPid.ODOMETER) {
            replies.distinct().singleOrNull()?.takeIf { it.size == 2 + pid.bytes }
        } else replies.firstOrNull { it.size >= 2 + pid.bytes }
        if (frame == null) return null
        return pid.decode(frame.drop(2))?.let { ObdReading(pid, it, at) }
    }

    fun troubleCodes(raw: String, kind: DtcKind, canProtocol: Boolean): DtcResult {
        val upper = raw.uppercase()
        val responses = frames(raw, kind.mode + 0x40)
        if (responses.isEmpty()) {
            if (upper.contains("NO DATA")) return DtcResult(kind, DtcReadStatus.NO_DATA, emptyList())
            if (upper.trim().trimEnd('>').trim() == "?" || frames(raw, 0x7F).any { it.getOrNull(1) == kind.mode }) {
                return DtcResult(kind, DtcReadStatus.UNSUPPORTED, emptyList())
            }
        }
        require(responses.isNotEmpty()) { "Niepełna odpowiedź na skan kodów błędów." }
        val codes = buildSet {
            responses.forEach { frame ->
                val payload = frame.drop(1)
                val data = if (canProtocol) {
                    require(payload.isNotEmpty()) { "Brak liczby kodów w odpowiedzi CAN." }
                    val count = payload.first()
                    require(payload.size - 1 >= count * 2) { "Ucięta lista kodów CAN." }
                    payload.drop(1).take(count * 2)
                } else payload
                require(data.size % 2 == 0) { "Ucięty kod błędu." }
                data.chunked(2).forEach { pair ->
                    val a = pair[0]; val b = pair[1]
                    if (a != 0 || b != 0) {
                        val category = "PCBU"[a shr 6]
                        add("$category${(a shr 4) and 3}${(a and 15).toString(16).uppercase()}${b.toString(16).padStart(2, '0').uppercase()}")
                    }
                }
            }
        }
        return DtcResult(kind, DtcReadStatus.SUCCESS, codes.sorted())
    }
}
