package com.scamalarm.core

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertTrue

/** The core module must stay plain Kotlin/JVM: no Android or AndroidX imports. */
class CorePurityTest {
    @Test fun `main sources import nothing from Android`() {
        val dir = File("src/main/kotlin")
        assertTrue(dir.isDirectory, "run from the core module directory")
        val offenders = dir.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            f.readLines().filter { it.trim().matches(Regex("import\\s+(android|androidx|com\\.google\\.android)\\..*")) }
                .map { "${f.name}: $it" }
        }.toList()
        assertTrue(offenders.isEmpty(), offenders.joinToString("\n"))
    }
}
