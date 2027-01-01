package de.seuhd.modeldiagramreview.statechart

/**
 * The label of a transition in the notation of UML, `trigger [guard]`, and its branch if the trigger leads to a choice.
 * UML tests a guard before the transition and a branch after the trigger. Both are conditions without their brackets.
 *
 * @property trigger the event, such as `cancel()`, `when payment is overdue`, or `after 5 min`
 * @property guard the condition on the state before the step, such as `seats are left`, or null
 * @property branch the condition on the state after the step, such as `order is empty` or `else`, or null
 */
data class TransitionLabel(
    val trigger: String,
    val guard: String? = null,
    val branch: String? = null
) {
    internal val beforeChoice: List<String> get() = listOfNotNull(trigger, guard?.let { "[$it]" })

    /** Returns the label as the report shows it, on one line and with the branch last. */
    override fun toString(): String =
        (beforeChoice + listOfNotNull(branch?.let { "[$it]" })).joinToString(" ") { oneLine(it) }
}
