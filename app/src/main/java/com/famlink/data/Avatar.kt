package com.famlink.data

/**
 * A kid-friendly avatar: one of four accent colours plus either the person's initials
 * or a simple stroke icon. Stored as a tiny string like "1:star" or "0:" (initials).
 */
data class Avatar(val color: Int, val icon: String) {
    fun encode(): String = "$color:$icon"

    companion object {
        val ICONS = listOf("", "star", "heart", "sun", "moon", "music", "zap", "smile", "cloud")
        const val COLOR_COUNT = 4
        val DEFAULT = Avatar(0, "")

        fun decode(s: String?): Avatar {
            if (s == null) return DEFAULT
            val parts = s.split(':', limit = 2)
            val color = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0 until COLOR_COUNT } ?: 0
            val icon = parts.getOrNull(1)?.takeIf { it in ICONS } ?: ""
            return Avatar(color, icon)
        }

        fun initials(name: String): String {
            val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                words.isEmpty() -> "?"
                words.size == 1 -> words[0].take(1).uppercase()
                else -> (words[0].take(1) + words[1].take(1)).uppercase()
            }
        }
    }
}
