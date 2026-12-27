package com.bandlyrics.app

data class Line(val time: Long, val text: String)

class Lyrics(val mode: String, val lines: List<Line> = emptyList()) {
    fun index(position: Long): Int {
        var low = 0
        var high = lines.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (lines[mid].time <= position) low = mid + 1 else high = mid
        }
        return low - 1
    }

    companion object {
        private val stamp = Regex("""\[(\d{1,4}):([0-5]\d)(?:\.(\d{1,3}))?\]""")
        private val metadata = Regex("""^\[[A-Za-z]+:.*\]$""")
        private val offset = Regex("""(?im)^\s*\[offset:([+-]?\d+)\]\s*$""")

        fun parse(source: String): Lyrics {
            val timed = mutableListOf<Line>()
            val plain = mutableListOf<Line>()
            val shift = offset.find(source)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            for (raw in source.removePrefix("\uFEFF").lineSequence()) {
                val row = raw.trim()
                val tags = stamp.findAll(row).toList()
                val words = stamp.replace(row, "").trim()
                if (words.isEmpty() || metadata.matches(words)) continue
                if (tags.isEmpty()) plain.add(Line(0, words))
                for (tag in tags) {
                    val (_, minutes, seconds, fraction) = tag.groupValues
                    val ms = minutes.toLong() * 60000 + seconds.toLong() * 1000 + fraction.padEnd(3, '0').toLong()
                    timed.add(Line(ms - shift.coerceIn(-3600000, 3600000), words))
                }
            }
            return when {
                timed.isNotEmpty() -> Lyrics("synced", timed.sortedBy { it.time })
                plain.isNotEmpty() -> Lyrics("plain", plain)
                else -> Lyrics("none")
            }
        }
    }
}
