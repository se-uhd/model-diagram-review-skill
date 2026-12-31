package de.seuhd.modeldiagramreview.statechart

/**
 * The title, labels, and rule sentences of a chart of a TLA+ model, in the notation of UML and the terms of the
 * glossary instead of variable names. The repository passes each view to [runStatecharts] under the name of its chart.
 */
interface ChartView {
    /** The name of the TLA+ model, or null for a chart with the name of its model. */
    val model: String? get() = null

    /** The title at the top of the chart. */
    val title: String

    /** The sentence that states each rule of the model for the reader, by the name of its INVARIANT. */
    val rules: Map<String, String>

    /**
     * Returns the path of the chart state for [state]: the names of its composite states, followed by its own name,
     * such as `order is paid`. Model states with the same path form one chart state.
     *
     * @param state a state of the model
     */
    fun state(state: ModelState): List<String>

    /**
     * Returns the label of the transition for a step, or null to hide the step. A trigger that leads from one chart
     * state to several needs a different guard for each, and the chart then draws a choice.
     *
     * @param action the name of the TLA+ action that takes the step
     * @param from the state before the step
     * @param to the state after the step
     */
    fun step(
        action: String,
        from: ModelState,
        to: ModelState
    ): TransitionLabel?
}
