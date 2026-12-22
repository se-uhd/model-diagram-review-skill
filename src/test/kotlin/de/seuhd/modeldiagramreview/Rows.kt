package de.seuhd.modeldiagramreview

/** The place and the kind of each row of [rows], such as `"docs/A.svg" to "outdated-chart"`, with null for no place. */
fun placesAndKinds(rows: List<String>): List<Pair<String?, String>> =
    rows.map { row ->
        val match = checkNotNull(ROW.matchEntire(row)) { "The line is no row: $row" }
        match.groups[1]?.value to match.groupValues[2]
    }

private val ROW = Regex("""(?:(.+?): )?\[([a-z]+(?:-[a-z]+)*)] \S.*""", RegexOption.DOT_MATCHES_ALL)
