---
name: write-statecharts
description: "Model a flow of an app in TLA+, check its rules with TLC, and draw it as a PlantUML statechart for a stakeholder to review. Use when the user asks to model, check, or draw a flow, a workflow, or a state machine of an app, such as an order or a booking, to review a requirement as states and steps, to check a rule in every state, to show a bug as a path through states, or to find out why the replay test of a model fails. Also use it when the user asks only for a chart of the states. The commands that write and check a chart need the JVM library model-diagram-review, which works in any JVM build. Without the library, the skill runs TLC by hand. For the stored classes and the limits of their values, use write-domain-model."
license: MIT
metadata:
  version: "2026-12_rev1"
  homepage: https://github.com/se-uhd/model-diagram-review-skill
---

# Statechart

A statechart shows one flow of an app as states and transitions in the notation of UML, with the terms of the person
who judges the behavior: the stakeholder of a requirement, a student, or a reviewer. TLC checks the rules of the flow
in every state of a TLA+ model, and the chart marks the states in which a rule breaks. The principles are the rules in
`<skill-dir>/../../rules/models.toml` of the plugin model-diagram-review, also on [GitHub][catalog], except the
variations of `model-based-testing` for the classes and the value rules of a structure model. This skill applies them
with TLA+, TLC, and PlantUML.

[catalog]: https://github.com/se-uhd/model-diagram-review-skill/blob/main/plugins/model-diagram-review/rules/models.toml

## Settings and files

The file `model-diagram-review.toml` (or `.model-diagram-review.toml` or `config/model-diagram-review.toml`) sets each
path with one of the keys below, at the top level of the file before any `[rules.<rule ID>]` table. For a key that the
file does not set, use the files that the repository already has. For a new model, propose the default to the user,
and record the path in the file when the user chooses another one.

| Key | Default | Content |
| --- | --- | --- |
| `readme` | the existing README of the models, else `models/README.md` | the models, the commands that check them, and what they leave out |
| `tla` | the folder of the existing `.tla` files, else `models/tla` | `<Model>.tla`, the TLA+ module, and `<Model>.cfg`, its constants and INVARIANTS |
| `views` | the folder of the existing views | `<Chart>View`, the labels of the chart, which has the name of its model unless the model has several |
| `statecharts` | the folder of the existing charts, else `docs/statecharts` | `<Chart>.puml` and `<Chart>.svg`, the chart |
| `reports` | a folder that Git ignores, such as the build output of the repository | `<Model>/report.txt`, the report, next to the output of each run of TLC |

A table `[rules.<rule ID>]` of the file with `enabled = false` and a `reason` turns a rule of the catalog off, and the
skill then skips the rule with all its variations.

Read the `readme` file first. It lists each model with the requirements that it covers, the commands of the
repository, the replay tests, and what the models leave out. The repository lists the views of all charts
in one place, such as a map `VIEWS` in the `main` function of the models on the JVM.

## Run

Run the commands that the `readme` file names. In a JVM build with the library `model-diagram-review`, the repository
runs the commands `write-statecharts <tla> <statecharts> <reports>` and
`check-statecharts <tla> <statecharts> <reports>` from the `main` function of its views
([`README.md`](https://github.com/se-uhd/model-diagram-review-skill/blob/main/README.md) of the library):

- A Gradle build runs them as tasks, such as `gradle writeStatecharts` and `gradle checkStatecharts`.
- Another build runs it with `java -cp`, with the jars of the library, PlantUML, ELK, the Kotlin standard library, and
  the classes of the views on the classpath.
- The environment variable `TLA2TOOLS` holds the path of the TLC jar. Without it, the library uses the jar that mise
  pins as `http:tla2tools`.

`write-statecharts` checks each model that has a view and writes the chart of each view. `check-statecharts` fails
when a rule breaks, or when a view has a sentence for a rule that the configuration does not check. It also fails when
a chart differs from its model, or when a chart has no view (`invariant`, `statechart`). Commit the `.puml` and the
`.svg` together with the model.

Without the library, run TLC by hand to write the state graph:

```shell
java -cp tla2tools.jar tlc2.TLC -config <Model>.cfg -dump dot,actionlabels <reports>/<Model>.dot <Model>.tla
```

Then write the PlantUML chart from the state graph with the labels that a view would give (below), and render it with
PlantUML. Tell the user that no check compares the chart with the model (`statechart`).

## Write the model

- Each model must cover one flow (`invariant`). The comment at the top of the module must name the
  requirements and the classes that the model follows.
- For a model of existing code, give each check in the code a named operator, and name the function in a comment, such
  as `CanCancel` for the function `cancel` of an order service (`invariant`).
- Each rule that the stakeholder accepts must be an INVARIANT in the `.cfg`. A rule about information that the model
  does not hold needs a new variable. A broken rule is an issue, so do not change the rule to make it hold
  (`invariant`).
- `Next` must be a disjunction of named actions, such as `Place \/ Pay \/ Cancel`, because the view labels each step
  by its action and the replay test maps each action to a function (`invariant`).
- To keep the number of states small, use small constants, such as `MaxItems = 2`, and an order of events instead of
  a clock. For example, a model of a time window can store the age of each payment as "recent" or "old" and close the
  windows in the order of the payments (`invariant`).
- The command reports a state without a next step as a break of the rule `NoDeadlock`. When such a state is a correct
  end, add an action that only this state enables and that leaves every variable unchanged. The command does not
  support a PROPERTY, or a CONSTRAINT, which makes TLC leave out the steps from the states at the bound.

## Write the view

The view labels the chart in the notation of UML and the terms of its reader (`statechart`). On the JVM, a view must
implement `ChartView` of the library `model-diagram-review`.

- `state()` maps a model state to the names of its composite states and its own name, such as
  `listOf("order is paid", "customer can cancel")`. A name must be the property that defines the state, short and in
  lower case, in the terms of `GLOSSARY.md` and not in the names of variables. Model states with the same names become
  one chart state.
- `title` must name the flow and its requirements in the words of the stakeholder, such as "Order of a customer (FR-2,
  FR-5)". The caption names the TLA+ model as the source of the chart. A reader then knows that TLC derived every
  state and step, and that a test checks the model against the code.
- `step()` maps a step to a `TransitionLabel` with a trigger and, where needed, a guard and a branch, or returns null to
  hide the step. The trigger must be one of these:
  - the call of an operation, always with parentheses, such as `cancel()`;
  - `when` and a condition that becomes true, such as `when payment is overdue`;
  - `after` and a duration, such as `after 5 min`.
- When a trigger leads from one chart state to several, each of these steps needs a different branch, such as
  `TransitionLabel("cancel()", branch = "order is paid")`, and one of them can have the branch `else`. The chart then
  draws a choice, a diamond with one transition for each branch. The command fails when two such steps have the same
  branch or one has none. UML tests a branch after the trigger, so the view reads it from the state after the step.
- When the app refuses a request in some model states of a chart state and accepts it in others, the accepted step needs
  a guard, such as `TransitionLabel("book()", guard = "seats are left")`. UML tests a guard before the transition, so
  the view reads it from the state before the step. Without the guard, the chart says that the app always accepts the
  request.
- A guard or a branch must name the thing whose property it tests, such as `most recent payment in refund period` in
  place of `in refund period`.
- Keep each label short, because long labels widen the chart. Name a limit by its constant in the code. The library
  breaks long labels into lines and chooses the order of the arrows, so do not edit the layout of a chart. To get a new
  layout for an unchanged model, delete the two files of the chart and write it again.
- A step that stays in one chart state becomes a transition from the state to itself. Hide a step that changes nothing
  for the reader, such as a refused request, because UML discards an event without an enabled transition. The report
  lists the hidden steps, and the caption says when a hidden step leads to another state.
- `rules` maps each INVARIANT to the sentence that the stakeholder accepted.
- `model` names the TLA+ model of a chart that has another name than its model. When the steps of one actor hide the
  flow of another, give each actor a chart. The views of both charts then name the same model, and each hides the steps
  of the other actor.
- A chart that the stakeholder cannot take in at once is hard to review. Merge states that behave the same for the
  stakeholder, and keep two states apart when they break different rules.

## Read the report

- TLC reports only the first rule that a state breaks, so the command checks each rule in a separate run, after a run
  that writes the complete state graph. A state of the graph without an outgoing step breaks the rule `NoDeadlock`.
  For each rule, the report gives the shortest path to a state that breaks the rule, with the labels of the chart.
- Red marks a chart state in which every model state breaks a rule, and orange a chart state in which only some do.
  The legend lists the rules.
- The run that writes the state graph does not check the rules, so the chart also contains the states that follow a
  state that breaks a rule.

## Link the model to the code

A model of existing code must have a replay test (`model-based-testing`), and the `readme` file names the replay
test of each model:

- The test runs TLC with a larger bound than the chart, in its own configuration, such as `<Model>Replay.cfg`. For
  each step, it builds the state before the step in the code in several ways. Examples are other orders of the earlier
  steps and, in a flow with a time window, the last instant of the window. Then it calls the function of the action and
  compares the result with the state after the step.
- Random walks start at the initial state and let the code build its own state. In a flow with a clock, they move the
  clock between the steps.
- A mapping names the function of each action, and the functions that change nothing. Two tests fail when an action of
  the model or a function of the port has no counterpart (`model-based-testing`).
- An input class of the model becomes a concrete value at its limit (`model-based-testing`). For example, the
  class "longest" becomes a note of the maximum length, and the class "too long" a note one character longer.
- When a bound of the model stands for a limit of the code, the test replays the bound at that limit. For a bound on
  the largest count that the code stores, the test builds each state a second time, with each count raised to that
  limit (`model-based-testing`).

A model of concurrent requests has no chart. It must extend the model of one request and compute the result of each
request with the operators of that model, which the replay test of that model checks against the code. Its rule
`Serializable` requires that the requests end in a state that the same requests also reach when they run one after
another in some order. When the code uses transactions, locks, or versions, the test must check the model with and
without each of these mechanisms. The test must also check each assumption of the model in the code, such as the
transaction of each function and the function that reads a row with a lock (`model-based-testing`).

[`docs/jvm.md`](https://github.com/se-uhd/model-diagram-review-skill/blob/main/docs/jvm.md) of the library shows how
a JVM app connects its functions to the actions and how the tests find them.

## Hand off

Give the stakeholder the SVG, and for each broken rule its sentence and its shortest path from the report. Name what
the model leaves out (`statechart`). When the replay test fails, compare the step with the requirement
before you change the model or the code.
