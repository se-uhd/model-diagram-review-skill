package de.seuhd.modeldiagramreview

import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.readText
import kotlin.io.path.relativeTo

/** The exit code of `scripts/install-skills.sh` for arguments that it refuses before it writes a file. */
const val INSTALL_USAGE_ERROR = 2

/** Runs the install script [script] with the root [project] and the skills [folders], after [configure]. */
fun installSkills(
    script: Path,
    project: Path,
    folders: List<String>,
    configure: ProcessBuilder.() -> Unit = {}
): Ended = ProcessBuilder(listOf("sh", "$script", "$project") + folders).apply(configure).finish(HANG_SECONDS)

/** The text of each regular file below [dir] by its path relative to [dir], without following a symbolic link. */
fun filesBelow(dir: Path): Map<String, String> =
    Files.walk(dir).use { files ->
        files
            .filter { it.isRegularFile(LinkOption.NOFOLLOW_LINKS) }
            .toList()
            .associate { "${it.relativeTo(dir)}" to it.readText() }
    }
