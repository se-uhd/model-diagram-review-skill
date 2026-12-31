# Roadmap

The maintainer decided on 2026-12-21 that a later release adds these two kinds of diagrams:

- A diff of the diagrams of two commits. It draws the newer class diagram or statechart with the added, changed, and
  removed elements in one color, and compares the elements of the PlantUML sources.
- UML sequence diagrams of the counterexamples that TLC finds. Each model then needs a mapping from its actions to
  messages, as a `ChartView` maps them to the labels of transitions. How a sequence diagram combines with object
  diagrams is open.

UML communication diagrams are not planned.
