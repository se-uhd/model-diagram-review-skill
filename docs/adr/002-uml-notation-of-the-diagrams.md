# Which notation do the diagrams use?

## Decision Metadata

### Status

Accepted

### Date

2026-12-31

### Involved

* Sebastian Baltes (decision)
* Claude Code (analysis, proposal of the layout, and implementation)

## Context

Until the release 2026-12, a statechart labeled each arrow with a sentence for a stakeholder, such as "a user undoes
their most recent coffee". It did not show guards or choices, and it left out the steps that stay in one state. For a
model with two actors, it drew each state once per actor in two composite states. A class diagram marked an enumeration
with a letter in a circle and put the name of a field in the middle of the association, where UML has the name of the
association. A reader who knows UML therefore misreads these diagrams.

Coffee Kitty shows the diagrams in a lecture on UML. The maintainer decided on 2026-12-20 that the statecharts follow
the notation of that lecture, and on 2026-12-14 how a class diagram shows enumerations and field names. With the
notation of UML, a statechart has more arrows and shorter labels. In such a chart of Coffee Kitty, the layout engine
Smetana of PlantUML drew arrows through labels, and it put each label to the right of its arrow.

## Considered Options

* Keep the sentences, and explain the notation in each chart.
* Use the notation of UML 2.5.1 with the layout of Smetana.
* Use the notation of UML 2.5.1 with the layout of ELK, which PlantUML also supports.

## Decision(s)

The third option, because UML already defines how to read a trigger, a guard, and a choice, and because ELK reserves a
place for each label next to its arrow, while Smetana puts every label to the right of its arrow.

* The label of a transition is `trigger [guard]`, and UML tests the guard before the transition. A trigger that leads to
  several states leads to a choice, and UML tests the guards behind it after the trigger. A view therefore names the two
  kinds apart, as `guard` and `branch`. The library refuses a trigger that leads to several states with missing or equal
  guards.
* A chart shows each state once. A model with two actors has two charts.
* ELK places the arrows by their order in the source, and PlantUML gives no access to the spacing of ELK. Finding the
  layout with the fewest crossings is NP-hard, so the library does not look for the best order. It draws 500 random
  orders and keeps the drawing that is the easiest to read. The criteria are, in this order, arrows through texts,
  arrows that overlap, labels on the wrong side of their arrow, crossings, bends, and the size of the chart. A label
  belongs on the left of an arrow that points down and on the right of one that points up. In nine charts of four
  domains, a search with 3,000 orders and five random seeds found only smaller charts after the first 255 orders, and
  nothing better by the other criteria.
* The best order depends on the fonts of the platform. The commands therefore keep the order of a committed chart when
  the chart has no other difference from its model.
* A line of a label is at most as wide as the longest state name or, if that is more, as the widest line that remains
  when each label of the chart breaks into two lines. The width therefore comes from the chart, and a view places no
  line breaks.
* ELK puts the transitions from a state to itself on the left of the state, one inside the other. A state with several
  of them is high enough that none of them runs through the label of another. PlantUML draws their arrowheads along the
  border of the state, so the library turns these arrowheads to the state in the SVG.
* A class diagram keeps Smetana, because ELK draws the labels of association ends across neighboring arrows. The library
  moves these labels in the SVG, as before.
* A repository declares ELK itself, as ADR 001 requires for every dependency. The POM of ELK does not name the library
  xbase, so a repository declares it too.

## Consequences

* Every repository rewrites its views and adds two dependencies, which bring twelve more jars, at its next update of the
  library.
* A stakeholder has to know the UML notation of triggers, guards, and choices.
* PlantUML does not fail without ELK but draws an error. `renderSvg` therefore checks that PlantUML drew the diagram.
