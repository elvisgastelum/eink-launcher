package com.elvisgastelum.einklauncher.data.settings

import android.content.Context
import android.content.ContentResolver
import android.database.ContentObserver
import android.provider.Settings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow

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
     * [normalize]d, any space becomes a hyphen, every other character outside a to z, 0 to 9 and hyphen is dropped,
     * hyphens are trimmed from both ends, the result is cut to [MAX_LENGTH] characters and a hyphen left at the end by
     * the cut is trimmed. [FALLBACK] when nothing usable is left.
     */
    fun fromDeviceName(deviceName: String?): String {
        val label = normalize(deviceName.orEmpty())
            .map { if (it.isWhitespace()) '-' else it }
            .joinToString("")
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

    /** Emits each time the phone's name may have changed; a name that never changes emits nothing. */
    fun changes(): Flow<Unit> = emptyFlow()

    companion object {
        /** Reads [Settings.Global.DEVICE_NAME], which needs no permission; a failed read counts as no name. */
        fun android(context: Context): DeviceNameSource {
            return AndroidDeviceNameSource(context.applicationContext.contentResolver)
        }
    }
}

private class AndroidDeviceNameSource(private val resolver: ContentResolver) : DeviceNameSource {
    override fun deviceName(): String? = try {
        Settings.Global.getString(resolver, Settings.Global.DEVICE_NAME)
    } catch (e: RuntimeException) {
        null
    }

    override fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        // A refused registration only means the name is not followed live; it is still read on every settings read.
        val registered = try {
            resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.DEVICE_NAME), false, observer)
            true
        } catch (e: RuntimeException) {
            false
        }
        // A rename between the first settings read and the registration above is caught by reading once more.
        if (registered) trySend(Unit)
        awaitClose { if (registered) resolver.unregisterContentObserver(observer) }
    }.conflate()
}
