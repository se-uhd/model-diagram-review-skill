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
* The library writes the arrows that point up before those that point down, and each group from the last state to the
  first. In the charts of Coffee Kitty, ELK then puts the arrow that points down on the left of each pair and its label
  left of it.
* A class diagram keeps Smetana, because ELK draws the labels of association ends across neighboring arrows. The library
  moves these labels in the SVG, as before.
* A repository declares ELK itself, as ADR 001 requires for every dependency. The POM of ELK does not name the library
  xbase, so a repository declares it too.

## Consequences

* Every repository rewrites its views and adds two dependencies, which bring twelve more jars, at its next update of the
  library.
* A stakeholder has to know the UML notation of triggers, guards, and choices.
* PlantUML does not fail without ELK but draws an error. `renderSvg` therefore checks that PlantUML drew the diagram.
