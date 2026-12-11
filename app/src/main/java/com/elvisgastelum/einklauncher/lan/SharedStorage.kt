package com.elvisgastelum.einklauncher.lan

import java.io.File
import java.io.IOException

/** Where a `?path=` value leads. */
sealed interface StoragePath {
    /**
     * A place inside shared storage. [file] is canonical (links resolved, still inside the root);
     * [segments] are the names as the browser asked for them, for the trail.
     */
    data class Inside(val file: File, val segments: List<String>) : StoragePath

    /** The value is not a plain relative path: `..`, `.`, absolute, empty parts or odd characters. */
    data object Invalid : StoragePath

    /** The value is well formed but a link takes it outside shared storage. */
    data object Outside : StoragePath
}

/** One row of a folder listing. [size] is 0 for folders. */
data class StorageEntry(val name: String, val isFolder: Boolean, val size: Long, val modifiedMillis: Long)

/**
 * The phone's shared storage as the LAN page sees it. Every path is checked twice: by its text (no `..`,
 * `.`, leading `/`, empty parts, backslashes or control characters) and by where it really leads after
 * links are resolved, which must be the root or below it.
 */
class SharedStorage(root: File) {
    val root: File = root.canonicalFile
    private val rootPrefix = this.root.path.let { if (it.endsWith(File.separator)) it else it + File.separator }

    /** Resolves a decoded `?path=` value; "" is the root. */
    fun resolve(relativePath: String): StoragePath {
        if (relativePath.isEmpty()) return StoragePath.Inside(root, emptyList())
        if (!isValidRelativePath(relativePath)) return StoragePath.Invalid
        val canonical = try {
            File(root, relativePath).canonicalFile
        } catch (e: IOException) {
            return StoragePath.Invalid
        }
        return if (isInside(canonical)) StoragePath.Inside(canonical, relativePath.split('/')) else StoragePath.Outside
    }

    /**
     * Lists [folder]: folders first, then files, each by name ignoring case. Entries whose links lead
     * outside shared storage, or nowhere, are left out. Null when the folder cannot be read.
     */
    fun list(folder: File): List<StorageEntry>? {
        val children = folder.listFiles() ?: return null
        return children.mapNotNull { child ->
            val canonical = try {
                child.canonicalFile
            } catch (e: IOException) {
                return@mapNotNull null
            }
            if (!isInside(canonical) || !canonical.exists()) return@mapNotNull null
            val isFolder = canonical.isDirectory
            StorageEntry(
                name = child.name,
                isFolder = isFolder,
                size = if (isFolder) 0L else canonical.length(),
                modifiedMillis = canonical.lastModified(),
            )
        }.sortedWith(
            compareByDescending<StorageEntry> { it.isFolder }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                .thenBy { it.name },
        )
    }

    private fun isInside(canonical: File): Boolean = canonical.path == root.path || canonical.path.startsWith(rootPrefix)

    companion object {
        /** The text check alone, with no disk access: "" (the root) or names joined by single slashes. */
        fun isValidRelativePath(relativePath: String): Boolean {
            if (relativePath.isEmpty()) return true
            if (relativePath.any { it == '\\' || it.code < 0x20 || it.code == 0x7F }) return false
            return relativePath.split('/').none { it.isEmpty() || it == "." || it == ".." }
        }
    }
}
