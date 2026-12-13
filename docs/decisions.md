# Decision log

Decisions that shape the product and the implementation. One record per decision, newest first. Numbering continues D9, referenced in the project rules.

## D10 — Voice debrief replaces logging during the workout (2026-12-13, #229)

**Context.** Filling in actual results against the plan during the workout is not viable: a workout lasts about an hour and data entry does not belong in it. The user reports the results by voice after the workout, and the AI can extract the actuals from that report. A person may not mention everything, so the AI asks follow-up questions about the missing required fields, for a limited number of dialogue turns. The docs were the source of truth and contradicted this: section 12 ruled out post-workout AI analysis and multi-turn chat, F6 ruled out multi-turn chat entirely, F7 started rest after a set was marked and F8 described tap and long-press logging.

**Decision.** No logging during the workout. The run screen shows the plan only, rest is started by one "Rest" button, and timed results are kept as timer drafts. Actual results are collected after the workout in a voice debrief: the plan, the timer drafts and the debrief text go to the AI for structured extraction; the AI asks at most 3 bounded follow-up questions about missing required fields, with an "Enough" exit; unknown fields stay "Not recorded"; the review table is the only dense plan-versus-actual table. Offline or without a key, the debrief is saved as "Debrief pending" and extracted on the next start with network and a key, without follow-ups. See `docs/requirements.md` F6–F19 and section 12, and `DESIGN.md`.

**Consequences.**

- Facts are written before the workout is complete: the debrief follows the workout, so `Workout` facts appear only afterwards, and history shows "Debrief pending" until then.
- `MetconResultSheet` and tap logging during the workout are removed: the run screen has no fact column, no set edit sheet and no hand-entered run-log gate before the next block.
- Progression relies on debrief facts: the coach context and history consume results extracted from the debrief, not values entered during the workout.
