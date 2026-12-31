package de.seuhd.modeldiagramreview.statechart

/**
 * A transition of a chart, which stands for all steps with the same label from one chart state to another or to itself.
 *
 * @property from the path of the state at the start of the arrow
 * @property to the path of the state at the end of the arrow
 * @property label the label of the steps
 */
data class Arrow(
    val from: List<String>,
    val to: List<String>,
    val label: TransitionLabel
)
