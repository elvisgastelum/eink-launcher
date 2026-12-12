package com.elvisgastelum.einklauncher.data.settings

import android.content.Context
import android.provider.Settings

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
    /** The name when no valid one is stored and the phone's own name leaves nothing usable. */
    const val FALLBACK = "eink-launcher"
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

    /**
     * The default name made from the phone's own name in Android settings ([deviceName], null when it has none):
     * [normalize]d, spaces become hyphens, every other character outside a to z, 0 to 9 and hyphen is dropped, hyphens
     * are trimmed from both ends, the result is cut to [MAX_LENGTH] characters and a hyphen left at the end by the cut
     * is trimmed. [FALLBACK] when nothing usable is left.
     */
    fun fromDeviceName(deviceName: String?): String {
        val label = normalize(deviceName.orEmpty())
            .replace(' ', '-')
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '-' }
            .trim('-')
            .take(MAX_LENGTH)
            .trimEnd('-')
        return validOrNull(label) ?: FALLBACK
    }

    fun isValid(input: String): Boolean = problem(input) == null

    /** The [normalize]d [input] when it is valid, otherwise null. */
    fun validOrNull(input: String): String? = normalize(input).takeIf { problem(it) == null }
}

/** The phone's own name, the one Android settings show and let the owner change, or null when it has none. */
fun interface DeviceNameSource {
    fun deviceName(): String?

    companion object {
        /** Reads [Settings.Global.DEVICE_NAME], which needs no permission; a failed read counts as no name. */
        fun android(context: Context): DeviceNameSource {
            val resolver = context.applicationContext.contentResolver
            return DeviceNameSource {
                try {
                    Settings.Global.getString(resolver, Settings.Global.DEVICE_NAME)
                } catch (e: RuntimeException) {
                    null
                }
            }
        }
    }
}
