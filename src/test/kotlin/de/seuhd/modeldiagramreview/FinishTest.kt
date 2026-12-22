package de.seuhd.modeldiagramreview

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** The helper that runs a process of a test to its end or to its time limit, as in the tests of the CLI. */
@Timeout(value = HANG_SECONDS, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class FinishTest {
    @TempDir
    lateinit var work: Path

    @Test
    fun `fails at the time limit and kills a process that does not end, together with its child`() {
        val pids = work.resolve("pids")
        val shell = ProcessBuilder("sh", "-c", "echo \$\$ > \"\$PIDS\"; sleep 600 & echo \$! >> \"\$PIDS\"; wait")
        shell.environment()["PIDS"] = pids.toString()

        assertThatThrownBy { shell.finish(1) }.isInstanceOf(IllegalStateException::class.java)

        val alive =
            Files.readAllLines(pids).map { pid ->
                ProcessHandle.of(pid.toLong()).map { it.onExit().get(TIMEOUT, TimeUnit.SECONDS).isAlive }.orElse(false)
            }
        assertThat(alive).containsExactly(false, false)
    }

    private companion object {
        const val TIMEOUT = 60L
    }
}
