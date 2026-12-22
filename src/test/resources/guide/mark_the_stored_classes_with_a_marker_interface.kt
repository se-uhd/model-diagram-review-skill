// The code of the app that the examples of the section "Mark the stored classes with a marker interface" use.
package de.seuhd.modeldiagramreview.guide.mark_the_stored_classes_with_a_marker_interface

import de.seuhd.modeldiagramreview.alloy.AlloyModel
import java.net.URL

interface Identifiable<ID>

const val MODEL_PACKAGE = "com.example.domain.model"

val MODEL: AlloyModel get() = TODO()

fun entryNames(url: URL?): List<String> = TODO()
