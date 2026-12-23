package com.esmpfun.bettertrialchambers.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class SnapshotPathsTest {

    @TempDir
    lateinit var dir: File

    @Test
    fun `a file that is still there keeps its stored path`() {
        val elsewhere = File(dir, "old").apply { mkdirs() }
        val stored = File(elsewhere, "main.dat").apply { writeText("x") }
        File(dir, "main.dat").writeText("y")
        assertEquals(stored.path, SnapshotPaths.resolve(stored.path, dir))
    }

    @Test
    fun `a moved server finds the file by name`() {
        val here = File(dir, "main.dat").apply { writeText("x") }
        assertEquals(here.absolutePath, SnapshotPaths.resolve("/old/host/plugins/TrialChamberPro/snapshots/main.dat", dir))
        assertEquals(here.absolutePath, SnapshotPaths.resolve("C:\\server\\plugins\\snapshots\\main.dat", dir))
    }

    @Test
    fun `a file that is nowhere keeps its stored path`() {
        assertEquals("/old/main.dat", SnapshotPaths.resolve("/old/main.dat", dir))
        assertNull(SnapshotPaths.resolve(null, dir))
    }
}
