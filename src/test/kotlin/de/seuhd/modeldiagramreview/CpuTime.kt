package de.seuhd.modeldiagramreview

import java.lang.management.ManagementFactory
import java.time.Duration

/** The wall-clock limit of a test of the running time, which only ends a hang. */
const val HANG_SECONDS = 120L

/**
 * The result of [action] and the CPU time that the current thread spends in it. A test of the running time bounds this
 * time, which the load of the machine cannot change, unlike the wall-clock time.
 */
fun <T> withCpuTime(action: () -> T): Pair<T, Duration> {
    val threads = ManagementFactory.getThreadMXBean()
    val start = threads.currentThreadCpuTime
    val result = action()
    return result to Duration.ofNanos(threads.currentThreadCpuTime - start)
}
