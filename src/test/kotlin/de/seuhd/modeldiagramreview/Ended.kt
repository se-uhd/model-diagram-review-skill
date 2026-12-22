package de.seuhd.modeldiagramreview

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** The exit code of a process that ended, and the text of its standard output and of its standard error. */
class Ended(
    val code: Int,
    val output: String,
    val error: String
)

/**
 * Runs the process of this builder with [input] as its whole standard input and its output in files, so that it never
 * waits for a reader. At [seconds], kills the process and its descendants and fails with the output so far.
 */
fun ProcessBuilder.finish(
    seconds: Long,
    input: String = ""
): Ended {
    val dir = Files.createTempDirectory("model-diagram-review-process")
    try {
        val output = dir.resolve("output")
        val error = dir.resolve("error")
        val process =
            redirectInput(Files.writeString(dir.resolve("input"), input).toFile())
                .redirectOutput(output.toFile())
                .redirectError(error.toFile())
                .start()
        val ended = process.waitFor(seconds, TimeUnit.SECONDS)
        if (!ended) {
            process.descendants().forEach { it.destroyForcibly() }
            process.destroyForcibly().waitFor()
        }
        val result = Ended(process.waitFor(), text(output), text(error))
        check(ended) { "${command()} did not end within $seconds seconds: ${result.output}${result.error}" }
        return result
    } finally {
        dir.toFile().deleteRecursively()
    }
}

private fun text(file: Path): String = Files.readAllBytes(file).toString(Charsets.UTF_8)
