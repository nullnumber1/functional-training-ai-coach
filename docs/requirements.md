# ai-fitness-assistant — requirements

Version 1. Product requirements for a functional-training AI coach.

This document is the source of truth for the product. If a task contradicts the document, the document wins unless explicitly changed.

---

## 1. Purpose

A personal AI coach for functional training in the gym, at home and outdoors. Open the app, see today's workout, perform it with the built-in timers, and record the result. The next workout takes everything that came before it into account.

**The product is built in full, with no MVP stage.** Scope is sections 4–5; what is out of scope is section 12.

---

## 2. Principles

1. **AI is the core.** Workouts are composed by AI. There is no deterministic generator. AI availability is assumed to be constant; protection against poor gym connectivity is pre-generation (F9).
2. **Nothing about the body or periodization is hardcoded.** Returning after a break, limitations, injuries, progression — this is context for the AI, not rules in code.
3. **The AI sees everything that matters**, but in a form it can digest (5.3).
4. **The app is a strict executor of the AI's response.** The response is validated against the schema and the catalog; an invalid response is never shown.
5. **Nativeness.** Canonical Material 3 Expressive, with the Voice audio player as the visual reference. No "vibecoding" artifacts (section 7).
6. **Architecture quality matters more than ease of development.**

---

## 3. Terms

| Term | Meaning |
|---|---|
| Workout | One training session at one place: a set of blocks |
| Place | Where a workout happens, with its type (gym, home, outdoors, outdoor park) and its own inventory (F17) |
| Equipment pool | Every equipment item the app knows plus the user's custom items; inventories pick from it (F2) |
| Carried equipment | Portable items the user can bring to any place: kettlebell, dumbbells, bands, jump rope (F17) |
| Run | Running as an exercise inside a workout or as a separate run session (F18) |
| Block | Part of a workout of one kind and format: warm-up, strength, metcon, mobility |
| Format | How a block is performed: `sets`, `amrap`, `emom`, `for_time`, `intervals`, `tabata`, `flow` |
| Item | An exercise inside a block with its dosage |
| Check-in | Input before generation: place, carried equipment, time, energy, sore spots, note |
| Seed | Starting text "about me", entered on first launch |
| Coach journal | A condensed summary of history written and rewritten by the AI itself |
| Plan / actual | What the AI prescribed / what was actually done, including edits |
| Catalog | The app's exercise reference |
| Inventory | The equipment of one place, available to the AI when that place is chosen |

---

## 4. Functional requirements

### F1. First launch
- Seed entry — free text about yourself, goals and experience. Pre-filled with an example, editable.
- Target frequency (1–7 times a week; 1, 2 and 3 are offered as quick choices, any other value is entered) — one structured field.
- Places (F17): the user adds the places they train at and fills each inventory from the pool with suggestions and search (F2). At least one place is required.
- AI settings: base URL, model, key (F14). Without them generation is unavailable; the screen explains why.

Seed is the starting data. After that the AI relies primarily on the workout chain: attendance, feedback, progress (5.3). The seed can be edited in settings.

### F2. Equipment pool and the inventory of a place
- **Equipment pool** — one list of every piece of equipment the app knows: barbell and plates, dumbbells, kettlebells, pull-up bar, parallel bars, monkey bars, low bar, bench, plyo box, medicine ball, wall ball, rings, bands, jump rope, rowing machine, SkiErg, air bike, Air Runner, treadmill, cable machine, running route, and so on. Bodyweight is not an item: it is always available.
- The user can add a **custom item** to the pool by name (e.g. "outdoor leg press"). Catalog exercises do not use custom items; the AI may use one only through `newExercise` (F5).
- **Inventory of a place** — any items from the pool, each marked "available" or "not checked". No place type restricts what can be added: a home may have a treadmill, an outdoor place may be a summer park with machines.
- Adding items: a place shows ~5 suggestions for its type (gym: barbell, dumbbells, kettlebells, pull-up bar, rower; home: dumbbells, kettlebell, bands, pull-up bar, jump rope; outdoors: running route, pull-up bar, parallel bars, bands, kettlebell; outdoor park: pull-up bar, parallel bars, monkey bars, low bar, bench); everything else is found by search in the pool.
- A new gym place starts from the current gym set (barbell and plates, dumbbells, kettlebells, pull-up bar, plyo box, medicine ball, rowing machine, SkiErg, air bike, Air Runner, jump rope; rings and a wall ball "not checked"); other place types start empty with the suggestions shown.
- The AI receives the inventory of the chosen place plus the carried equipment (F3); the catalog exposed to the AI is filtered by them.
- A place may carry one free-text note about counts, weights and limits of its equipment; the AI receives it for the chosen place.

### F3. Check-in
Before generation:
- place (F17) — required; pre-selected with the place used on the same weekday most recently, otherwise the last used place;
- carried equipment (F17) — optional, only for places other than the gym; pre-selected with what was carried last time to this place;
- time: **60** or **40** minutes — required;
- energy 1–5 — optional (`ButtonGroup`);
- sore or painful areas — body parts by tap and/or free text — optional;
- free note (e.g. "the rack is taken", "I want more cardio") — optional.

### F4. Workout generation
- Request to the AI: system instructions + context (5.3) + check-in + response JSON Schema (5.2).
- Default structure: warm-up and mobility ~10 min → strength (1–2 compound movements) 15–20 min → metcon 10–20 min → stretching 8–10 min. For 40 minutes the AI scales this down proportionally. This is a guideline in the AI instructions, not a hard code rule.
- Every workout is full-body; there are no weekdays or splits. Movement-pattern rotation is driven by history, which includes the place and runs of every workout (5.3).
- When the place has a running route, the AI may put a run before, between or after blocks, e.g. a run to the park, bars there, a run back (F18).
- The response contains `rationale`: 2–3 lines on why the workout is the way it is.
- During generation — `LoadingIndicator`; an error shows a clear state with a retry.

### F5. Exercises from the catalog
- The AI selects exercises by `exerciseId` from the catalog filtered by the inventory of the chosen place and the carried equipment.
- An exercise can be done with one of several equipment sets (e.g. goblet squat with a dumbbell OR a kettlebell); it is available if any one set is available.
- If a needed exercise is missing, the AI returns `newExercise` (name, pattern, equipment, description). The app shows it as a suggestion; it enters the catalog only after user confirmation.
- Goal — a comparable history: one movement is one entity.

### F6. Editing a workout
Available before the start and during the workout:
1. **Manually**: replace an exercise, change sets, reps, load, timer parameters, delete or add an item.
2. **Via a feedback line**: "my shoulder hurts, remove overhead presses" → the AI rewrites the workout. During the workout the AI changes only uncompleted blocks; completed ones are fixed.

Editing uses one feedback line per rewrite; it is not a chat. The bounded follow-up exchange of the voice debrief (F19) is a separate, task-specific flow: the AI only asks about missing result fields and never gives advice there.

Every edit is stored as a "before → after" change with a source (`manual` / `ai_feedback` plus the feedback text). The AI sees these changes in the history.

### F7. Performing a workout and timers
**Workout screen**: current block, items, dose, technique cue (F12). Controls — `HorizontalFloatingToolbar` (start / pause / next block). Untimed `sets` blocks show the plan only: segmented groups per exercise with planned dose chips, no fact column, no tap-to-log and no set edit sheet (F8).

**One workout at a time.** Only one workout is in progress. While it is, no other workout can be started: not a generated one from Today, the preview or a widget, and not a free run (F18). The storage refuses such a start and changes nothing, and the interface says to finish or cancel the current workout first. Today offers neither a new plan nor a run until then. A generation that was started earlier still saves its plan, which becomes available after the workout. Starting the workout in progress again is allowed. A store that already holds two workouts in progress stays readable: Today shows the latest one first.

**Timer formats:**
| Format | Parameters | Behavior |
|---|---|---|
| AMRAP | duration | countdown; round counter by tap |
| EMOM | interval (60 s by default), number of intervals, alternating items | signal at each interval, current item shown |
| For Time | time cap | count up to the cap; round counter; "finish" button |
| Intervals | work, rest, rounds | phase switching |
| Tabata | 20/10 × 8 by default, configurable | same as Intervals |
| Rest between sets | duration from the plan (`restSec`) | started by one large "Rest" button under the current exercise; stores no fact |

Timed blocks (AMRAP, EMOM, for time, intervals, Tabata) keep their timers and round counters. When a timer ends, the counted rounds and the measured time are saved automatically as a timer draft of the block result; `MetconResultSheet` is no longer offered. Run sessions need no hand-entered run log to finish; measured elapsed time, if any, is kept as a draft. Actual results are written after the workout by the debrief (F19).

After a For Time block ends, the clock keeps the measured work time, the same value as in the timer draft.

**Common behavior:**
- 10-second countdown before start;
- sound and vibration on phase change and 3 s before it, plus accelerating beeps in the last 5 s (once per second, twice in the last 3 s);
- screen stays on;
- works with the screen locked: foreground service with controls in the notification;
- survives UI process death: timer state is restored from the start time, not from a tick counter;
- incoming call — pause and correct resume;
- on phase change the entire background is recolored (colors — section 7), visible from 2–3 meters;
- progress ring — `CircularWavyProgressIndicator`;
- digits — tabular (`tnum`), large typography style.

There are no voice prompts from the timer.

### F8. No logging during the workout
There is no result entry during the workout. `sets` blocks show the planned exercise groups with dose chips only: no fact column, no "no data" cells, no tap-to-log and no long-press load or reps edit. The Rest button (F7) starts rest and stores no fact. Timed blocks keep their timers and round counters; on the end of a timer the counted rounds and measured time are saved automatically as a timer draft. Run sessions need no hand-entered log to finish. "Next block" and "Block completed" marks stay.

Actual results are collected and written after the workout in the voice debrief (F19).

### F9. Pre-generation
- The next workout can be generated at any moment, e.g. at home the day before — with no check-in or with a preliminary one.
- In the gym it is enough to open it; if needed, adjust it with feedback (F6) or a check-in.
- A generated workout is stored locally; no connection is needed in the gym to perform it.

### F10. Workout summary
Screen after the workout:
- overall difficulty (effort) 1–10 — required;
- "how it went" — the voice debrief: dictated with on-device recognition (F11) or typed;
- per block "easy / ok / hard" — optional (`ButtonGroup`).

On "Continue" the app sends the plan, the timer drafts and the debrief text to the AI (F19). The answer holds the extracted actual results, the required fields still unknown and, if any are unknown, one short follow-up question. Follow-ups are bounded (at most 3 turns, "Enough" to stop), and the user reviews the extracted results before saving. "Save" writes the facts, then completes the workout. The extracted facts and the effort feedback are what the AI relies on next.

### F11. Dictation
- Voice input in Russian in "how it went" (F10), in the debrief answer field of every follow-up turn (F19) and in the F6 feedback line; in the debrief the user can dictate or type each answer.
- Recognition runs in an on-device model. Quality is the criterion.
- The engine and model are chosen by research R3. The model is downloaded on first use; size and progress are shown.

### F12. Exercise catalog
- Base: free-exercise-db (Unlicense) + functional movements added manually + confirmed `newExercise` entries.
- Fields: id, name, movement pattern (`squat`, `hinge`, `push_horizontal`, `push_vertical`, `pull_horizontal`, `pull_vertical`, `carry`, `core`, `locomotion`, `cardio`, `mobility`, `olympic`), equipment, muscles, level, instructions, images. Equipment is a list of alternative sets: the exercise needs every item of any one set.
- The catalog gets outdoor running (running route; distance, time or pace dosage), treadmill running and outdoor-park movements: dips on parallel bars, monkey-bar traverse, low-bar rows, step-ups and box jumps on a bench.
- Images and technique cues — only for exercises from free-exercise-db, bundled in the APK and working offline. Custom movements have text only.
- Russian catalog layer (`catalog/i18n/ru.json`): names of all exercises in Russian (from open sources or the glossary), technique steps — only from open sources (state physical-fitness standards, GTO, Wikipedia, with attribution); other exercises keep their steps in English.
- Catalog browse screen: search, filters by pattern and equipment, per-exercise history.

### F13. History and charts
- Workout list: date, place, duration, blocks, difficulty; run sessions (F18) are in the same list.
- Workout card: plan, actual, edits, feedback, `rationale`.
- A result the debrief could not extract is shown as "Not recorded"; it is never invented (F19).
- A workout whose debrief has not been extracted yet is marked "Debrief pending" in the list and the card until extraction completes; its facts appear afterwards (F19).
- Charts for key exercises: working weight and volume over time; results of repeated metcons.
- Attendance: workouts by week, split by place.
- Running: distance and pace by week; results of repeated runs.

### F14. Settings
- AI: base URL, model, key (stored in Android Keystore; absent from the APK and from export), context token budget, "check connection" button.
- Seed and target frequency.
- Places and their inventories (F17, F2); carried equipment; custom pool items.
- Theme: system / light / dark, "pure black", dynamic color (on/off).
- Speech recognition model: download / delete.
- Export / import (F15).

The screen uses `LargeFlexibleTopAppBar` and "island" sections, as in Voice.

### F15. Export and import
- Full history, catalog, places with inventories, seed and coach journal — into a single JSON file via the system file picker (SAF). Import reads the same format with a schema version check.
- Android Auto Backup is enabled; the AI key is excluded.
- No cloud and no accounts.

### F16. Widget
- Glance, 2×2, resizable.
- A generated next workout exists → its name and block list; tap opens it.
- Otherwise → "Last workout: N days ago" and a "Generate" button.

### F17. Places
- A place has a name, a type and an inventory (F2). Types: gym, home, outdoors, outdoor park. The type only picks the equipment suggestions (F2) and tells the AI whether the place is indoors or outdoors (weather, surface, light); it never restricts equipment or exercises. The user may have several places of one type ("home", "parents' house", "summer park").
- **Location of a place** — optional point, set and edited at any time in the place settings: "my current location" (coarse location permission, asked once at that moment), city or address search, or a pin moved on a map; it can also be cleared. No background location access.
- **Weather.** For a place with a location and "weather matters" on (default on for outdoors and outdoor park, off for gym and home), the app fetches the forecast for the planned workout time at generation: temperature, feels-like, wind, precipitation, UV index, sunset. Source — Open-Meteo (no key); the request carries coordinates rounded to ~1 km. The AI gets only the weather summary, never coordinates. If the forecast is unavailable, generation goes on without it and the AI is told so. How weather changes the workout is the AI's decision (principle 2).
- **Carried equipment** — the user's portable items, picked from the pool once (kettlebell, dumbbells, bands, rope). In the check-in the user ticks what they bring this time.
- A workout belongs to exactly one place. Mixing places inside one workout (gym, then a run outside) is out of scope; a run that connects parts of a workout (run to the park, bars, run back) is part of that workout when the place has a running route (F18).
- Over a week the user trains wherever they want; there is no separate "combined mode". The AI balances load across places using history (5.3).
- Existing data migrates as one place "Gym" with the current inventory; all past workouts belong to it.

### F18. Running
- **Run as an exercise.** The AI may prescribe a run inside a workout when the place has a running route or a treadmill: distance, time or target pace, intervals included (e.g. 6 × 400 m, rest 90 s). The Intervals and For Time timers (F7) run it. The actual distance and time come from the debrief (F19); pace is computed. No run log is entered during the workout (F8).
- **Run session.** A separate workout of a single run block: the user starts it from Today without generation ("I'm going for a run") or the AI suggests one. Its distance and time are extracted in the debrief (F19), its effort and feedback come from the summary (F10), and it counts as cardio load in history.
- The AI treats runs as load: legs and conditioning in the rotation, the weekly volume in layer 2 (5.3).
- GPS tracking, Health Connect import and an external heart-rate monitor are separate follow-up tasks, in this order: Health Connect import, heart-rate monitor, GPS; without them distance and time come from the debrief (F19).

### F19. Voice debrief
Actual results are written after the workout, not during it (F8). The summary screen (F10) is the entry point. The user dictates the debrief on device (F11) or types it, then continues.

**Inputs to the AI** — one structured request (`json_schema` strict, as in 5.1/5.2):
- the plan of the workout: blocks and items with their prescribed values;
- the timer drafts saved during the workout: counted rounds and measured time of timed blocks, measured elapsed time of runs (F7);
- the debrief text: the "how it went" answer plus the answers to any follow-up questions.

**Required fields** — what the extraction must obtain:
- for each planned strength or hold item: whether each set was done and, when they differ from the plan, reps or hold time and load in kg;
- for each timed block: the score of its format (rounds and extra reps, or time, or over the cap with the work done);
- for each run: distance and time.

"As planned" stated by the user for an item, a block or the whole workout fills its fields with the plan values. The AI must not fill a field the user did not state or imply.

**Answer**: the extracted actual results per plan item and block, the list of required fields still unknown and, if any are unknown, one short follow-up question in the UI language that names the exercises concerned.

**Follow-up**: the question is shown above the answer field; the user answers by voice or text and the app sends the whole exchange again. At most 3 follow-up turns, and the user can stop at any time with "Enough". There is no free chat: the model only asks about missing required fields and never gives advice in this flow (F6, section 12).

**Review**: after the last turn a compact read-only table shows plan versus actual per item. Unknown fields are marked "Not recorded" and are never invented; tapping an item opens the existing set or result editor to fix a value. "Save" writes the facts, then completes the workout. Fields still unknown after the cap stay "Not recorded".

**Offline and no key**: the debrief text and the timer drafts are saved, the workout completes and its facts are "Debrief pending". On the next app start with network and a key, extraction runs automatically, without follow-up turns. History shows "Debrief pending" until the facts are written (F13).

---

## 5. AI layer (`:core:ai`)

### 5.1. Client
- Provider-independent, OpenAI-compatible protocol (`/chat/completions`). Base URL, model and key come from settings. Default provider and model selection — research R1.
- Ktor client. Tests use only `MockEngine`, no real keys or requests.
- Timeouts, cancellation, retry on network errors with exponential backoff.
- Prompts are versioned in code; the prompt version is saved with the workout.

### 5.2. Structured response
- The workout schema is Kotlin `@Serializable` classes; the JSON Schema for the request is generated from them so the schema and the code cannot diverge.
- Prefer `response_format: json_schema` (verified in R2). Fallback: schema in the prompt → parsing → validation → retry with the error text (up to 2 times).
- Validation after parsing: all `exerciseId` values exist in the catalog and are available at the chosen place with the carried equipment (a run needs a running route or a treadmill); timer parameters are within allowed limits; the sum of block times matches the check-in within a tolerance.

Schema sketch:
```
Workout   { title, rationale, estimatedMinutes, blocks[] }
Block     { kind: warmup|strength|metcon|mobility,
            format: sets|amrap|emom|for_time|intervals|tabata|flow,
            timer: { durationSec?, timeCapSec?, intervalSec?, workSec?, restSec?, rounds? },
            items[] , note? }
Item      { exerciseId? | newExercise?, sets?, reps?, timeSec?, distanceM?, calories?,
            load: { kg? | rpe? | percent1rm? }, restSec?, note? }
NewExercise { name, pattern, equipment[], description }
```
The exact schema is fixed in the scaffold.

### 5.3. Context
Every request receives:
1. system instructions (coach role, workout structure, principles of section 2);
2. the seed and target frequency;
3. the chosen place with its type, inventory and weather summary (F17), the carried equipment and the list of the user's other places;
4. the check-in;
5. history in three layers:
   - **layer 1** — the last ~10 workouts and run sessions in full: place, plan, actual, edits, feedback, dates;
   - **layer 2** — a summary per exercise: last and best result, trend, when each pattern was last trained; attendance by week and place; running distance by week. Computed by the app — accurately and for free;
   - **layer 3** — the coach journal: a short summary the AI rewrites every ~5 workouts (a separate request). Old workouts leave layer 1; their meaning stays here.

The token budget is set in settings. Before sending, the app estimates the size and, if it exceeds the budget, trims layer 1 without touching layers 2–3.

---

## 6. Data (`:core:data`)

- Room, schema exports in the repository, a migration test for every schema change.
- Main entities: `Exercise`, `Equipment`, `EquipmentItem` (pool: built-in and custom), `Place` (name, type, inventory, optional location, weather matters), `CarriedEquipment`, `Profile` (seed, frequency), `Workout` (place, plan, prompt version, `rationale`, status: generated / in progress / completed / cancelled), `Block`, `Item`, `SetLog`, `MetconResult`, `Edit` (before/after/source), `RunLog` (distance, time), `Checkin` (place, carried equipment), `Feedback`, `CoachJournal`.
- Active timer state survives process death.

---

## 7. Design

Reference: Voice (github.com/PaulWoitaschek/Voice, GPL-3.0: we take approaches, not code).

**Theme**
- `MaterialExpressiveTheme`, Material 3 ≥ 1.5, standard Expressive tokens; no hand-made palettes or shapes.
- Palette from a single seed color via MaterialKolor (`TonalSpot`). The seed is a saturated orange-red (to be specified in the scaffold); dynamic color is an option.
- Modes: system / light / dark + "pure black" (only backgrounds and surfaces turn black). Theme changes are animated.
- Two font families: interface roles — Roboto; content roles (display*, headline*, titleLarge and their Emphasized variants) and timer digits — Roboto Flex with `opsz` driven by size, timer digits with tabular figures (DESIGN.md).
- Depth — via `surfaceContainer*` / `primaryContainer` roles, without shadows.

**Timer phase colors** — roles of the same palette: work `primaryContainer`, rest `tertiaryContainer`, countdown `surfaceContainerHighest`. No hardcoded green or red.

**Expressive elements**
- timer ring — `CircularWavyProgressIndicator`;
- generation — `LoadingIndicator`;
- check-in and summary choices — `ButtonGroup` with shape morph;
- workout controls — `HorizontalFloatingToolbar`, no FAB;
- empty states — icons in `MaterialShapes`;
- row groups — segmented shapes;
- secondary choices — bottom sheet, not dialogs;
- edge-to-edge, predictive back, shared-element transitions.

**Forbidden** (vibecoding artifacts): purple-blue gradients and gradient text; everything in identical cards with shadows, cards inside cards; equal spacing without hierarchy; neon and glow; emoji instead of icons; glassmorphism; colored strips and dots without meaning; faceless texts; missing empty, loading and error states; the same fade everywhere.

**Rules in code**
- colors, spacing and typography — only from the theme; color and `dp` literals in `:features:*` are forbidden by a detekt/lint rule;
- strings — only in resources;
- every new composable — `@Preview` and a screenshot test;
- the run screen shows the plan only; the debrief review is the single dense plan-versus-actual table, not cards;
- touch targets ≥ 48 dp, primary actions — in the bottom third of the screen.
- low window (below 480 dp of height: landscape, split screen, a form above the keyboard): actions scroll with the content instead of being pinned, and the clock of a timed block is fully visible together with its controls; orientation is not locked.

All of this is fixed in `DESIGN.md`.

---

## 8. Architecture and stack

| Area | Choice |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, M3 Expressive |
| DI | Metro |
| State | UDF: immutable `UiState` + events, `StateFlow`, no logic in composables |
| Navigation | Navigation3 |
| Data | Room, kotlinx.serialization |
| Network | Ktor client |
| Widget | Glance |
| Build | convention plugins, `checkModuleDependencies` (features do not depend on each other) |
| Quality | ktfmt, detekt, compose-lint-checks |
| Tests | unit tests (domain, timer engine, AI validation), Roborazzi (JVM), migration tests; instrumentation — separate track |
| Performance | baseline profile, R8 in release |
| SDK | minSdk 35, latest targetSdk |

**Modules**: `:app`, `:navigation`, `:core:ui` (theme, shared components), `:core:data`, `:core:ai`, `:core:timer`, `:core:catalog`, `:core:speech`, `:features:onboarding`, `:features:checkin`, `:features:workout`, `:features:summary`, `:features:history`, `:features:catalog`, `:features:settings`, `:widget`.

---

## 9. Non-functional requirements

- **Offline**: performing an already generated workout, timers, the plan list, history, catalog and dictation work without a network. The debrief text and timer drafts are saved offline; a connection is needed for generation, rewrites, the coach journal and extraction of the debrief (F19).
- **Timer reliability**: ±100 ms accuracy per phase; recovery after process death; correct behavior with the screen locked and during calls.
- **Privacy**: the AI key is in Keystore; no data leaves the device except requests to the AI provider and weather requests with rounded coordinates (F17); place coordinates are never sent to the AI; the key is absent from export.
- **Responsiveness**: cold start and transitions use a baseline profile; generation does not block the UI.

---

## 11. Research

| # | Question | Result |
|---|---|---|
| R1 | Which model, from which provider and with which payment model to use for a single user; current practices for products with AI integration | recommendation with the price of a typical generation and defaults for F14; a list of practices applicable to section 5 |
| R2 | Does the chosen provider and model support `response_format: json_schema` | a test request with the workout schema; choice of the primary or fallback path of 5.2 |
| R3 | Local Russian speech recognition: GigaAM-v3 (sherpa-onnx), Whisper large-v3-turbo (whisper.cpp), T-one + a cloud baseline | word error rate on a representative set of recordings, speed on a mid-range device, model size; choice for F11 |

---

## 12. Out of scope

- General multi-turn chat with the AI. The voice debrief (F19) has a bounded, task-specific follow-up exchange (at most 3 turns) about missing result fields only; it is not a chat and the AI gives no advice there.
- Post-workout AI analysis for advice or programming. Structured extraction of actual results from the debrief after the workout is in scope (F19).
- Health Connect, watches, GPS and heart-rate monitors until their tasks (F18).
- Several places inside one workout (F17).
- Voice prompts from the timer (F7).
- Cloud, accounts, multiple users, iOS, Wear OS.

Russian is in scope: exercise names in Russian, steps from open sources; the UI is localized in slices (`values` and `values-ru`).
