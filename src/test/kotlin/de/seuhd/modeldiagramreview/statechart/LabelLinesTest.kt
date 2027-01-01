package de.seuhd.modeldiagramreview.statechart

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class LabelLinesTest {
    private fun lines(
        text: String,
        texts: List<String> = listOf(text),
        names: List<String> = emptyList()
    ) = LabelLines(texts, names).of(text)

    @Test
    fun `the longest text gets two lines of similar length, and only a text wider than these lines breaks`() {
        val longest = "when payment is overdue for a week"

        assertThat(lines(longest)).containsExactly("when payment is", "overdue for a week")
        assertThat(lines("[payment came in]", listOf(longest))).containsExactly("[payment came in]")
        assertThat(lines("[payment is overdue]", listOf(longest))).containsExactly("[payment is", "overdue]")
    }

    @Test
    fun `a text that is no longer than the longest state name stays on one line`() {
        val text = "when payment is overdue"

        assertThat(lines(text, names = listOf("order", "order waits for payment"))).containsExactly(text)
        assertThat(lines(text, names = listOf("order", "order waits")))
            .containsExactly("when payment", "is overdue")
    }

    @Test
    fun `of two breaks with equally wide lines, the later one applies`() {
        assertThat(lines("aaa b aaa")).containsExactly("aaa b", "aaa")
    }

    @Test
    fun `no line starts with an operator, because PlantUML reads an equals sign there as a heading`() {
        assertThat(lines("[count = 0]")).containsExactly("[count =", "0]")
    }

    @Test
    fun `a text without a place for a break stays on one line`() {
        assertThat(lines("correctCount(total)")).containsExactly("correctCount(total)")
        assertThat(lines("go()", texts = emptyList())).containsExactly("go()")
    }
}
