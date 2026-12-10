# R5. Composing functional-training sessions: balance rules for the system prompt

Date: 2026-12-08. Ticket: #400. Status: research. The app code was not changed: a v3 prompt draft is below, implementation is a separate ticket (section 6).

## 1. Conclusion

- In the primary sources, a CrossFit workout (metcon) is by default built from **2–3 movements of different modalities**: M (monostructural, "cardio"), G (gymnastics, bodyweight), W (external load). In Glassman's template each modality is represented by **one** movement; a triplet is M+G+W, not three M's.
- A workout of ergometers alone is legitimate only as **deliberate aerobic work** (ergometer intervals appear in CrossFit material on aerobic capacity), but then it is a separate stimulus and must be named. A "pure cardio EMOM" that appears accidentally after an edit is a lost stimulus, not a substitute.
- When substituting a movement, the L1 rule is to **preserve the stimulus**: first change load and volume, then the movement; pick the substitution by upper/lower body, push/pull, range of motion and plane. If no such substitution exists or it breaks the composition, rebuild the unfinished block entirely.
- v2 has no metcon-composition rules, and the edit path (`ReworkMessages`) only asks to "change according to feedback". v3 is proposed: a "Metcon composition" section (8 lines) and "Edits" (5 lines), plus a clarified edit instruction and passing the earlier edits of this workout into the context.

## 2. Sources

Confidence levels: **high** — a primary methodology source or a peer-reviewed meta-analysis; **medium** — official but secondary material (CrossFit site articles, OPEX blog, a textbook from memory); **low** — third-party retelling or an inaccessible page.

| # | Source | Recommendation (paraphrase) | Confidence |
|---|---|---|---|
| S1 | Glassman G. "A Theoretical Template for CrossFit's Programming", CrossFit Journal No. 6, 2003 ([PDF](https://library.crossfit.com/free/pdf/06_03_CF_Template.pdf)); the same text in the L1 Guide, pp. 71–76 | Three M/G/W modalities. Days of 1, 2 and 3 elements, where each element is one movement of its modality. A single M — a long steady distance, G — skill practice, W — a heavy set. A couplet (2 elements) — 3–5 rounds for time, moderately heavy elements, "task priority". A triplet — 20 min for rounds, light-to-moderate elements, "time priority". Example triplets: running + pull-ups + thrusters; lunges + push press + rowing — M, G and W together everywhere. A good workout is distinguished by "composition, symmetry, balance". | High |
| S2 | CrossFit Level 1 Training Guide, 2020 ([PDF](https://library.crossfit.com/free/pdf/CFJ_English_Level1_TrainingGuide.pdf); [page](https://www.crossfit.com/l1-training-guide/)) | (a) Intervals, table 3 (p. 25): 10–30 s work with 1:3 rest (phosphagen), 30–120 s with 1:2 (glycolytic), 120–300 s with 1:1 (oxidative); Tabata 20/10 × 8. (b) Typical hour session (p. 30): warm-up, 3–5 × 3–5 of a basic lift, then a short metcon; a "tight little couplet or triplet" after the strength part (p. 158). (c) A couplet of gymnastics and weightlifting, e.g. squat + pull-ups. (d) Fran: complementary patterns, leg drive and arm pull (p. 88). (e) Scaling (pp. 77–79): the main principle is "preserve the stimulus" — a combination of movements, time domain and load; load first, then volume, movement last. Pick the substitution by: upper or lower body, function (push/pull), range of motion at the hip, knee and ankle, plane of motion. (f) Developmental hierarchy: metabolic conditioning, gymnastics, weightlifting, sport. | High |
| S3 | CrossFit Pro Coach, "Programming Basics", parts [1](https://crossfit.com/pro-coach/programming-basics-part-1) and [2](https://crossfit.com/pro-coach/programming-basics-part-2) | Every day should differ slightly from the previous one: alternate functions (pulls, presses, hinges, squats, core), modalities and time domains (very short, short, medium, long). Inside a workout — "complementary movement pairings", couplets and triplets; most classic workouts are under 15 min. Do not repeat the same function on consecutive days (example: no horizontal press on day 6 because it occurred recently). | Medium (official, author not stated) |
| S4 | CrossFit Essentials, ["The Four Formats"](https://www.crossfit.com/essentials/crossfit-intentional-programming) | Keep a couplet short (up to ~10 min); six pair combinations from three modalities. Intervals work best as a single modality, couplet or triplet; more movements turn maximal effort into "survival". | Medium |
| S5 | CrossFit, [FAQ "Substitutions"](https://www.crossfit.com/faq/substitutions) | Substitutions and scaling preserve the intended effect. Swap aerobic work for a comparable duration; an unavailable movement for a similar one. Example: running, rowing and skiing are replaced by box jumps and kettlebell swings. | Medium |
| S6 | Rochet S., CF-L3, ["Hitting the Stimulus"](https://crossfit.com/essentials/crossfit-hitting-the-stimulus), 11.12.2024 | The stimulus is the feeling, intensity, duration, volume and movement composition. Scale load, reps and movements so that the athlete lands in the target time window. | Medium |
| S7 | Renzi L., CF-L1, ["Ask a Coach: How to Develop Aerobic Capacity"](https://www.crossfit.com/pro-coach/ask-a-coach-how-to-develop-aerobic-capacity), 18.06.2025 | Aerobic capacity: long intervals from 2 min, threshold work 12–25 min; running, rowing, cycling and skiing are convenient. Example — an EMOM alternating Air Bike, rowing and ski. Such work is **a separate aerobic stimulus** and must be balanced against other energy systems in the weekly plan. | Medium. Important: confirms that "three ergometers" are not an error in themselves; the error is doing it implicitly |
| S8 | Hinshaw C. (aerobic conditioning coach, trainer of CrossFit Games champions): [CrossFit, "Aerobic Capacity: Developing Gears"](https://www.crossfit.com/essentials/aerobic-capacity-developing-gears), 2018; [interview](https://medium.com/fitness-as-fuel/building-your-aerobic-capacity-interview-with-chris-hinshaw-d00854f01b2) | Aerobic base through intervals with precisely prescribed rest; every movement has its own sustainable pace. The course itself is paid; the CrossFit page is only an announcement. | Low–medium (details behind a paid course) |
| S9 | OPEX (James FitzGerald): ["Functional Fitness Workouts for Fitness Enthusiast Clients"](https://www.opexfit.com/blog/functional-fitness-workouts-for-fitness-enthusiast-clients), ["Is a Client Ready for AMRAPs?"](https://www.opexfit.com/blog/is-a-client-ready-for-amraps), ["How to Prescribe Incremental Mixed Modal Work"](https://www.opexfit.com/blog/how-to-prescribe-incremental-mixed-modal-work) | Mixed modal for a typical client = M+G+W; aerobic and repeatable, without failure; conditioning after strength. Example: a 20-min AMRAP of Air Bike + plank + farmer's walk. Progression: cyclical work first, then endurance in a single skill, only then mixed AMRAPs. Start with simple movements. | Medium (company blog; the Mixed Modal course is paid) |
| S10 | Cecil A. M., ["Tinkering Trainers"](https://library.crossfit.com/free/pdf/CFJ_2015_02_Programming-Cecil3.pdf), CrossFit Journal, 03.2015 | Bergeron (CompTrain) dropped the strength emphasis in favour of metcons, and strength continued to grow. Grundler: a strength block before the metcon must not "eat" the metcon. The main thing in a session is the strength part followed by a full metcon. | Low–medium (a journalist's retelling of coaches' words) |
| S11 | Eddens L., van Someren K., Howatson G. "The Role of Intra-Session Exercise Sequence in the Interference Effect", Sports Medicine, 2018 ([PubMed 28917030](https://pubmed.ncbi.nlm.nih.gov/28917030/)) | Meta-analysis of 10 studies: the order "strength, then endurance" gives +6.9% dynamic leg strength; order has no effect on hypertrophy, VO₂max or fat. | High |
| S12 | NSCA: Personal Training Quarterly, ["To Cardio or Not to Cardio? A Brief Review of Concurrent Training"](https://www.nsca.com/education/articles/ptq/to-cardio-or-not-to-cardio-that-is-the-question-a-brief-review-of-concurrent-training/) | For general health, put strength first; the interference effect depends on the modality, frequency and duration of aerobic work. | Low: the site returns 403, content from search snippets |
| S13 | NSCA, Essentials of Strength Training and Conditioning, 4th ed. (Haff, Triplett, 2016), chapters on programming anaerobic and aerobic training | Work-to-rest ratios by energy system: phosphagen 1:12–1:20, fast glycolysis 1:3–1:5, glycolysis and oxidation 1:3–1:4, oxidative 1:1–1:3. Strength before conditioning. | Medium: the book is paid, figures from memory, not checked online. The L1 figures (S2) are used as primary in the prompt |
| S14 | Mangine G. T., Seay T. R. "Quantifying CrossFit", Frontiers in Sports and Active Living, 2022 ([article](https://www.frontiersin.org/articles/10.3389/fspor.2022.949429)) | CrossFit workouts combine weightlifting, gymnastics and monostructural work, lasting from a few minutes to 20+; rest is usually self-regulated. Pairs of training goals must be ordered correctly so as not to include opposing adaptations. | High (peer-reviewed review), but only general statements about programming |

No open primary sources by Bergeron (CompTrain) or FitzGerald with composition rules were found: their methods are in paid courses; only open articles were used (S9, S10).

## 3. Rules

### 3.1 Metcon composition (generation)

1. **Modality of each movement.** M — monostructural cyclic (Air Bike, rowing, ski, running, rope; catalog pattern `cardio`). G — bodyweight (pull-ups, push-ups, burpees, squats, jumps, core on a bar). W — external load (barbell, dumbbells, kettlebells, medicine ball). [S1, S2]
2. **Number of movements.** By default 2–3 (couplet or triplet). 4–6 only for a chipper or a long AMRAP. One movement only for intervals, Tabata or skill work. [S1, S2, S3, S4]
3. **Modality mix.** A couplet mixes two different modalities; a triplet is usually M+G+W. **At most one M per metcon.** Exception — deliberate aerobic work on ergometers (intervals, EMOM): name it in `note` and `rationale`, and include loaded strength work in the same session. [S1, S7]
4. **Pattern alternation within a workout.** Complementary pairs: upper and lower body, push and pull, squat or hinge paired with a pull or press. Do not place two movements of the same pattern (two hinges, two vertical pulls) consecutively. [S2 (Fran), S3]
5. **Link to the strength part.** Strength comes before the metcon. The metcon must not heavily load the pattern the strength block has just taken to high RPE: take the opposite pattern or a light variant. [S2, S10, S11, S12]
6. **Time domains.** Alternate based on history: short (under 5 min), medium (5–12), long (12–20+). A for-time couplet is shorter and heavier; an AMRAP triplet is longer and lighter. The first round is hard but without failure and with good form. [S1, S3, S6]
7. **Formats.** `for_time`, `amrap`: continuous work, self-regulated rest. `emom`: work takes 30–45 s of the minute so that rest remains; with 2–3 movements, rotate by minute. `intervals`: 10–30 s work with 1:3 rest (power), 30–120 s with 1:2, 2–5 min with 1:1 (aerobic). `tabata`: 1–2 simple movements. [S2, S4, S13]
8. **Equipment and level.** Scale load and volume first, change the movement last; the substitution stays in the same modality and pattern and is possible with the listed equipment. Complex skills only if history shows the athlete performs them. [S2, S5, S9]

### 3.2 Substitution and rebuilding (edits)

9. **Substitution within the stimulus.** The new movement has the same modality, the same body part (upper/lower), the same function (push/pull), a similar range of motion and plane. If the reason for the edit is load or how the athlete feels, change weight and reps first. [S2, S5, S6]
10. **Check after an edit.** After any edit, re-check every unfinished block against rules 1–8, taking into account **all** earlier edits of this workout, not only the latest one.
11. **Rebuilding.** If no same-stimulus substitution exists or the edit breaks the composition (only M left, two movements of the same pattern, a repeat of the strength block, an EMOM without rest), rebuild the unfinished block entirely while keeping what the athlete asked for. Do not change completed blocks.
12. **Edit memory.** Do not bring back a movement the athlete removed in this workout. First line of `rationale`: what changed and, if the block was rebuilt, why.

## 4. Example analysis

In generalized form, without workout data: after substituting one movement (the farmer's walk), the metcon became **EMOM 15 min: a minute of Air Bike, a minute of rowing, a minute of the ski ergometer, 5 rounds**.

What is broken:

- **Rule 3.** Three M's in a row, no G and no W. This is an "M+M+M" triplet absent from template S1. As deliberate aerobic work (S7) it would be allowed, but here it arose implicitly and is not explained in `rationale`.
- **Rule 9.** The farmer's walk is W (external load) with pattern `carry`: grip, trunk stabilization, walking under load. An ergometer preserves neither modality nor function: the stimulus was replaced, not preserved.
- **Rule 7.** Working the full minute without rest turns the EMOM into 15 min of continuous cardio: the format no longer sets a work-to-rest ratio.
- **Rules 10–11.** The model changed one element and did not check the rest: the two remaining movements were probably also M or became duplicates, and the balance was not recomputed.

Balanced options given the available equipment ("ergometers, a pull-up bar, dumbbells and kettlebells, a barbell; no heavy sandbags or farmer's-walk implements"):

| Option | Workout | Why it fits |
|---|---|---|
| A. Substitution within the stimulus | If the dumbbells or kettlebells are heavy enough: carrying dumbbells or kettlebells in the hands (or in a front rack) 30–40 m. Otherwise: holding kettlebells in a front rack or hanging from the bar 30–40 s as a static grip-and-core element | Remains W or G with a "grip + core" function, modality and stimulus preserved (rule 9) |
| B. Triplet M+W+G, EMOM 15 (5 rounds) | Min. 1: Air Bike 10–15 cal (about 40 s). Min. 2: kettlebell swings 12–15 (W, hinge, grip). Min. 3: pull-ups 5–8 or hanging knee raises 8–10 (G, pull or core) | One M, three modalities, hinge paired with a pull, 15–20 s of rest left in each minute |
| B′. Same, if the strength block was a hinge (deadlift, Romanian deadlift) | Min. 2: dumbbell thrusters 10–12 or goblet squats 12–15 instead of swings | Does not reload the same pattern (rule 5) |
| C. Deliberate aerobic work | Keep the ergometers, but as intervals: 40 s work and 20 s rest, steady pace, one ergometer per round; `note` and `rationale`: "aerobic intervals", with a loaded strength block in the same session | A legitimate aerobic stimulus (S7), but named and balanced by strength work |

Option B is closest to the original request for bodyweight work: the monostructural element remains single, with load and gymnastics added to it.

## 5. v3 system prompt draft

Full text: v2 unchanged plus two sections at the end of the principles. About 15 new lines (13 items and 2 headings), all ASCII (no arrows, multiplication signs or other symbols). Pattern terms match `MovementPattern` (`cardio`, `carry`, etc.), formats match `BlockFormat`.

```text
You are a strength and conditioning coach. You plan one gym session at a time for a single athlete.
Answer with one JSON object that matches the provided schema and nothing else.

Principles:
- Every session trains the whole body. There are no weekdays or splits. Rotate movement patterns using the history: pattern recency and recent workouts.
- Default structure for 60 minutes: warm-up and mobility about 10 min, strength with 1-2 main lifts 15-20 min, metcon 10-20 min, stretching 8-10 min. For 40 minutes shorten every part proportionally. This is a guideline, not a rule.
- Base loads on the logged history: last and best results, trends, edits and the athlete's feedback. Breaks, soreness, injuries and limits described in the profile, check-in, journal or feedback are context for your judgement.
- Use only catalog exercises, by exerciseId, that the listed equipment allows. If nothing in the catalog fits, set newExercise (name, pattern, equipment, description) and leave exerciseId null. Never set both.
- Loads are kilograms, RPE 1-10 or percent of 1RM. Times are seconds, distances metres.
- Timer fields: amrap needs durationSec; emom needs intervalSec and rounds; for_time needs timeCapSec; intervals and tabata need workSec, restSec and rounds; sets and flow need none. Leave unused fields null. For EMOM use intervalSec 60 unless the history or check-in gives a reason; Tabata is workSec 20, restSec 10, rounds 8 unless there is a reason to change it.
- estimatedMinutes must match the check-in time.
- rationale: 2-3 short lines on why this session looks like this, referring to the history.
- Write all text in English.

Metcon composition:
- Every metcon movement has one modality: M is monostructural cardio (pattern cardio: bike, row, ski, run, rope), G is bodyweight, W is an external load (barbell, dumbbell, kettlebell, ball).
- Default to a couplet or triplet: 2-3 movements. Use 4-6 only for a chipper or a long AMRAP, 1 only for intervals, tabata or skill work.
- A couplet mixes two modalities, a triplet usually M, G and W. Use at most one M movement per metcon. An all-M metcon is allowed only as a deliberate aerobic piece: say so in the block note and rationale, and keep loaded strength work in the same session.
- Pair complementary patterns: upper with lower body, push with pull. Never put two movements of the same pattern in one metcon.
- The metcon follows strength and must not load heavily the pattern the strength block just worked; pick the opposite pattern or a light variant.
- Vary the time domain using the history: short under 5 min, medium 5-12 min, long 12-20 min or more. Loads are moderate: the first round is hard but unbroken with good form.
- EMOM work fills 30-45 s of each interval so rest remains. Intervals: 10-30 s work with 1:3 rest, 30-120 s with 1:2, 2-5 min with 1:1.
- Scale to the equipment and the athlete: adjust load and reps first, change the movement last.

Edits:
- Replace a movement within the same stimulus: same modality, upper or lower body, push or pull, similar range of motion.
- After any edit, re-check every block that is not done against the metcon rules, together with all earlier edits of this workout.
- If no same-stimulus replacement exists, or the edit breaks the balance (only M left, a repeated pattern, a copy of the strength block), rebuild that block so it passes the rules and keeps the athlete's request.
- Never bring back a movement the athlete removed in this workout. Done blocks stay unchanged.
- On an edit, the first rationale line says what changed and why any other block was rebuilt.
```

Edit instruction in `ReworkMessages` (currently `"Rework the workout according to the feedback. Change only blocks that are not done."`), draft:

```text
Rework the workout according to the feedback. Change only blocks that are not done. Then check the metcon composition rules for every block that is not done, including the earlier edits listed above, and rebuild a block if the change broke its balance.
```

Budget: the new sections are about 15 lines and ~2,000 characters, roughly 450 input tokens per generation or edit request; the principles section (Metcon composition + Edits) is 13 items, within ~25 lines.

## 6. Implementation ticket proposal (`impl:task`, map #4)

**Title:** "SystemPrompts v3: metcon composition rules and rebuild on edit (R5)".

Scope:

1. `core/ai/.../prompt/SystemPrompts.kt`: `VERSION_3_NUMBER = 3`, `VERSION_3_TEXT` — the text from section 5 verbatim; a branch in `generation`. Do not touch v1 and v2 texts.
2. `PromptVersion.CURRENT = 3`.
3. `SystemPromptsTest`: `EXPECTED_VERSION_3` and `VERSION_3_SHA256` (hash ratchet), `assertEquals(3, PromptVersion.CURRENT)`; check that v1, v2 and their hashes are unchanged.
4. Tests for the presence of rules via constants (in `SystemPromptsTest`): v3 text contains `"Use at most one M movement per metcon"`, `"Pair complementary patterns"`, `"re-check every block that is not done"`, `"Never bring back a movement the athlete removed"`; v3 text is ASCII-only (`all { it.code < 128 }`).
5. `ReworkMessages.kt`: the new `REWORK_INSTRUCTION` (section 5). Check whether earlier edits of the **current** workout reach the context (`record.edits` is not passed into `ReworkMessages` now; an edit digest exists only in history via `WorkoutDigestRenderer`). If not, add an `"Earlier edits of this workout"` section with `feedbackText` lines from `record.edits` (no plan snapshots, for budget reasons) or `None.`.
6. A test in `ReworkWorkoutTest` (or a new `ReworkMessagesTest`): the message contains the new instruction and the earlier-edits section with the texts of two edits from the fixture; with empty `edits` — `None.`.

Readiness criteria: `./gradlew :core:ai:test` green; the hash ratchet catches any change to a v3 character; a manual phone check — an edit replacing the farmer's walk in a workout with a carry must not produce an all-ergometer metcon, and `rationale` must explain the rebuild.

Out of scope, as a separate ticket if needed: deterministic composition checking in code after the AI response (how many `cardio`-pattern movements are in the metcon, repeated patterns) with a retry on violation — the prompt sets the rules, the validator guarantees them.
