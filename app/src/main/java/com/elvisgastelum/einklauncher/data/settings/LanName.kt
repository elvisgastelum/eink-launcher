package com.elvisgastelum.einklauncher.data.settings

/** Why a typed name cannot be the LAN page's name (screen 25). */
enum class LanNameProblem {
    /** Nothing but spaces was typed. */
    Empty,

    /** Something other than the letters a to z, the digits 0 to 9 and the hyphen. */
    BadCharacter,

    /** Longer than [LanName.MAX_LENGTH] characters. */
    TooLong,

    /** Starts or ends with a hyphen. */
    HyphenAtEdge,
}

/**
 * The name a computer opens as `http://<name>.local` while LAN sharing runs: one DNS label of 1 to 63 characters,
 * the letters a to z, the digits 0 to 9 and hyphens, never starting or ending with a hyphen. `.local` names ignore
 * case, so names are kept in lowercase.
 */
object LanName {
    const val DEFAULT = "hibreak"
    const val MAX_LENGTH = 63
    const val SUFFIX = ".local"

    /**
     * [input] without the spaces around it and with the letters A to Z in lowercase. Other characters are kept as
     * they are, so [problem] still refuses them; lowercasing only ASCII keeps every locale's rules out of it.
     */
    fun normalize(input: String): String =
        input.trim().map { if (it in 'A'..'Z') it + ('a' - 'A') else it }.joinToString("")

    /** The first rule the [normalize]d [input] breaks, or null when it is a valid name. */
    fun problem(input: String): LanNameProblem? {
        val name = normalize(input)
        return when {
            name.isEmpty() -> LanNameProblem.Empty
            name.any { it !in 'a'..'z' && it !in '0'..'9' && it != '-' } -> LanNameProblem.BadCharacter
            name.length > MAX_LENGTH -> LanNameProblem.TooLong
            name.first() == '-' || name.last() == '-' -> LanNameProblem.HyphenAtEdge
            else -> null
        }
    }

    fun isValid(input: String): Boolean = problem(input) == null

    /** The [normalize]d [input] when it is valid, otherwise null. */
    fun validOrNull(input: String): String? = normalize(input).takeIf { problem(it) == null }
}
