package com.esmpfun.bettertrialchambers.utils

import java.io.File

/** Finds a chamber's snapshot again after the server folder has been moved or renamed. */
object SnapshotPaths {

    /**
     * The database holds the full path from when the snapshot was taken. If nothing is there
     * any more, the file of the same name in [snapshotsDir] is used; otherwise [stored] is
     * returned as it is.
     */
    fun resolve(stored: String?, snapshotsDir: File): String? {
        if (stored.isNullOrBlank() || File(stored).isFile) return stored
        val moved = File(snapshotsDir, stored.substringAfterLast('/').substringAfterLast('\\'))
        return if (moved.isFile) moved.absolutePath else stored
    }
}
