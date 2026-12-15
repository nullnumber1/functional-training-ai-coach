# R4. Russian language: translating the exercise catalog and localization depth

Note: Russian text below is retained only as research data — original source titles and names, exercise-name terms, glossary entries and the `i18n/ru.json` translation sample. English glosses are given where needed.

Date: 2026-12-08. Ticket: #378. Status: research. The app code and `docs/requirements.md` were not changed: the choice of option and depth is a project decision still to be made.

## 1. Recommendation

- **Source of texts:** translate the current database using language models (option "a"), in a separate id-keyed translation layer. `free_exercise_db.json` itself is untouched. No suitable open database with Russian **names** was found (section 2).
- **Storage:** `catalog/i18n/ru.json` files in `:core:catalog`: `{id: {name, instructions[]}}` for 685 exercises and 32 movements from `functional.json`. Ids, history, images and the `tools/catalog/free_exercise_db.py` generator are unchanged.
- **Depth:** level 2 (names, instructions, technique cues) plus level 4 (AI notes and `rationale` in Russian). This fully covers "I don't understand the exercise": only UI elements remain in English on the workout screen. Level 3 (`values-ru` for the whole UI) is a later stage.
- **AI:** the catalog in the prompt stays in English (token budget, stable ids). The AI writes only user-visible text in Russian.
- **Scope:** 4 tickets, about 1.5–2 working days. Translation and review tokens cost under $10 at the prices from R1 (section 4).

## 2. Source options

| Option | Licence, APK | Coverage 685 + 32 | Russian text | Images, patterns | Ids and history | Maintenance | Cost |
|---|---|---|---|---|---|---|---|
| **(a) Id-keyed translation layer on top of free-exercise-db** | Unlicense: the translation is ours and can be embedded without conditions ([LICENSE](https://github.com/yuhonas/free-exercise-db/blob/main/LICENSE)) | 100%, including `functional.json` | Quality controlled by the project: glossary, review, correction of source errors | Existing images and patterns remain | Unchanged | New upstream ids get translated in a separate pass; upstream changes rarely: recent commits 30.08, 27.09, 06.12.2026 | < $10 in tokens + proofreading |
| (a′) Fork: fields `name_ru`, `instructions_ru` in the same JSON | As (a) | 100% | As (a) | As (a) | Unchanged | The generator overwrites the file on import: translation would have to be built into `free_exercise_db.py` and merged on every update. The file doubles in size, `functional.json` needs a separate edit | As (a) |
| (b1) [hasaneyldrm/exercises-dataset](https://github.com/hasaneyldrm/exercises-dataset) | Instruction text — MIT; media © Gym visual, "obtain your own license" ([LICENSE](https://github.com/hasaneyldrm/exercises-dataset/blob/main/LICENSE)). README: "does not claim ownership of the underlying exercise content" — provenance of the text is unconfirmed | 1324 of its own exercises, ids `0001`…; must be matched to our 685 manually by name | Instructions only (`instruction_steps.ru`), **no Russian names**. Machine translation: `hamstrings` — `подколенные сухожилия` (hamstrings), `floor` — `земля` (ground) | Images cannot be used without a separate licence, no patterns | Replacement breaks ids in plans and history, a migration table is needed | Someone else's update cycle | Manual matching of 717 records |
| (b2) [wger](https://wger.de) (API) | Data CC-BY-SA 4.0 (`license` in `/api/v2/exerciseinfo/`): share-alike and attribution for every exercise | 982 exercises ([`/api/v2/exercise/`](https://wger.de/api/v2/exercise/)) | **10 Russian translations** ([`/api/v2/exercise-translation/?language=5`](https://wger.de/api/v2/exercise-translation/?language=5)), checked 08.12 | Its own images, no patterns | As (b1) | As (b1) | Does not solve the task |
| (b3) [MuscleWiki API](https://api.musclewiki.com/pricing) | Paid: Russian only with the GROWTH plan, $39.99/month. API terms ([api-terms](https://musclewiki.com/api-terms)) unavailable (403): whether offline embedding in an APK is allowed is unverified | Unverified | Available (14 languages) | MuscleWiki videos | As (b1) | Subscription | ≥ $480/year |
| (b4) ExerciseDB v2 (RapidAPI) | Commercial; documentation ([notion](https://exercisedb.notion.site/Table-of-Contents-1a6983b728ca80b69e85c5c74133220e)) did not open | — | Russian unconfirmed | — | As (b1) | Subscription | — |
| (c) Hybrid: names from someone else's database + our own translation of instructions | — | — | No open database with Russian names for these exercises was found | — | — | — | Reduces to (a) |

No separate Russian fork of free-exercise-db was found by the search.

Example of the danger of replacing the database: in (b1), `air bike` is the lying "bicycle" crunch (`велосипед`), while our `air_bike_calories` is an arm-and-leg air bike. Matching by name yields the wrong exercise without any error.

**Terminology (checked against Russian-language sources).** The names in the example were checked against publications by T—Ж, Lifehacker and Sportmaster: [румынская тяга](https://t-j.ru/romanian-deadlift/) (Romanian deadlift), [мёртвый жук](https://t-j.ru/dead-bug/) (dead bug), [прогулка фермера](https://www.sportmaster.ru/media/articles/uprazhnenie-progulka-fermera--chto-eto-takoe-i-kak-ego-vypolnyat/) (farmer's walk), [ягодичный мостик](https://t-j.ru/glute-bridge/) (glute bridge), child's pose and bridge in a [Lifehacker complex](https://lifehacker.ru/health/kachestvo-zhizni/prokachka-232/amp/). Of the 20 exercises requested in the ticket, cross-checking was done for the 10 in the example; the other 10 are in the translation ticket (section 7).

## 3. Translation depth

| Level | What is in Russian | Scope of work | Covers "I don't understand the exercise" |
|---|---|---|---|
| 1 | Names of 717 exercises | Translation (≈ 5k output tokens), layer loader, display, search in both languages. 1 ticket | Partially: what to do is clear, how to do it is not |
| **2** | + instructions and technique cues (F12, #363) | + ≈ 460k characters to translate, validator, review. 2 tickets | Yes, for the catalog |
| 3 | + the whole UI, `values-ru` | Currently ≈ 85 lines in `res/values` and ≈ 190 literals in Kotlin (rough grep of `Text("…")`, `title = "…"`), although AGENTS.md requires resources. Move literals to resources, then translate. 2–4 tickets | No, but removes English from buttons and formats |
| **4** | + AI text: notes on blocks and positions, `rationale`, journal | In `SystemPrompts.kt`, the line "Write all text in English" → Russian, bump `prompt_version`, golden check. AI output costs ~1k more tokens (Cyrillic). 1 ticket | Yes: notes such as "Start light, flat back…" are visible on the workout screen |

Recommendation: 2 + 4 now, 3 in the next stage. AI-generated exercises created via `newExercise` are stored in Room with English names; at level 4 the AI must also supply a Russian name (a schema field), otherwise those exercises remain in English.

## 4. Model-assisted translation: cost and design

Source volume: 15,256 characters of names, 454,279 characters of instructions, `functional.json` ≈ 9.6k characters.

| Stage | Input, tokens | Output, tokens | Sonnet 5.5 ($2/$10) | Opus 5.5 ($4/$20) |
|---|---|---|---|---|
| Translation in batches of 20 (36 batches, glossary in each) | ≈ 120k text + ≈ 110k glossary and instructions | ≈ 200k (Cyrillic ≈ 2.5 characters per token) | ≈ $2.5 | ≈ $5 |
| Second-pass review (EN + RU) | ≈ 350k | ≈ 30k comments | ≈ $1 | ≈ $2 |
| Fixes from review | ≈ 50k | ≈ 30k | < $0.5 | ≈ $1 |

Estimate by character count, without a tokenizer measurement. Batches run in parallel, about 2–3 hours of processing time. Manual proofreading — section 6.

Data design:

- `core/catalog/src/main/assets/catalog/i18n/ru.json` — an object `{id: {"name": "...", "instructions": ["...", ...]}}`. The number of steps matches the source: this checks completeness and preserves step ↔ step correspondence.
- The catalog loader applies the layer when Russian is selected. Missing entry — show the English text (do not crash).
- Names on screen: Russian as the primary line, English as a separate secondary `Text` (caption) on the exercise card, not via "/" or "·" (the "No Unicode markup" rule). Catalog search works in both languages.
- The `free_exercise_db.py` generator is not changed. A check is added under `tools/catalog/`: every layer id exists in the catalog, every catalog id has a translation, step counts match, no forbidden characters (→ · • | × − …, "/" outside numbers), Latin letters only from the glossary allowlist.
- Upstream updates: import as before, the check reports ids without a translation, and a small separate ticket translates them. Source errors fixed in translation (for example, `by hour hands` in `Inchworm`) live only in the translation.

## 5. Storage and language selection

| Question | Options | Recommendation |
|---|---|---|
| Where catalog texts live | Fields in the same JSON; a separate id-keyed `ru.json`; Android resources | Separate `ru.json`: the generator and upstream are untouched; Android resources are awkward for 717 records with arrays of steps |
| Where UI texts live | `values-ru/strings.xml` | Standard Android mechanism, level 3 |
| How to select the language | System language; in-app setting (per-app language Android 13+, `LocaleManager`) | System language by default plus an item in F14. A simpler alternative is Russian by default |
| What the AI sees | Catalog in English; in Russian | English: ids and English names are already stable, Russian text costs roughly twice as many tokens and risks exceeding `CATALOG_TOKEN_LIMIT = 10_000` (`RealCatalogBudgetTest`). AI output — in Russian (level 4) |

## 6. Quality assurance

1. **Automated:** the validator from section 4, zero errors.
2. **Second reviewer (a different model)** over 100% of records, rubric: step meaning unchanged (side, grip, direction, breathing), terms follow the glossary, no calques (`земля` for `floor` — "ground", `подколенные сухожилия` for `hamstrings`), no symbol markup. All comments at the "changes meaning or safety" level are fixed.
3. **Manual spot-check:** 40 exercises, pattern by pattern, plus everything the AI assigned in recent workouts (ids from plans, without exporting workout data to external services).
4. **User check:** the list of 717 names in a single table (≈ 20 minutes) and two workouts on a phone.

Acceptance criteria: validator green; the reviewer found no meaning-changing errors; the user encountered no unclear exercise after two workouts.

## 7. Scope of work (option 2 + 4)

1. Edit `docs/requirements.md`: remove "Russian interface" from "out of scope" in the accepted scope and record the decision.
2. Glossary (section 8) + translation of 717 records into `i18n/ru.json` + validator under `tools/catalog/` + second review pass + cross-checking 10 more names against Russian-language sources. `code`/`build`, in batches.
3. Layer loader, Russian name display with English caption, instructions and technique cues, two-language search, tests. `impl:task`.
4. AI response language: system prompt, Russian name field for `newExercise`, `prompt_version`, golden check. `impl:task`.

Level 3 additionally: moving literals into resources module by module, `values-ru`, a "no untranslated keys" test. 2–4 tickets.

## 8. Draft glossary (31 terms)

Rule: CrossFit terms that Russian gyms write in Latin script are kept in Latin script; exercise names use established Russian names; transliteration is used only where no Russian word exists. No separator characters: `20 на 10`, not `20/10`.

| # | English | Russian | Method |
|---|---|---|---|
| 1 | RPE | RPE, in the cue `тяжесть по шкале от 1 до 10` | Latin script |
| 2 | RIR | `повторы в запасе` | translation |
| 3 | EMOM | EMOM | Latin script |
| 4 | AMRAP | AMRAP | Latin script |
| 5 | For Time | `На время` | translation |
| 6 | Tabata | `Табата` | transliteration |
| 7 | Intervals | `Интервалы` | translation |
| 8 | Time cap | `лимит времени` | translation |
| 9 | set | `подход` | translation |
| 10 | rep | `повторение`, not the abbreviation `повт.` | translation |
| 11 | round | `раунд` | translation |
| 12 | superset | `суперсет` | transliteration |
| 13 | warm-up, cool-down | `разминка, заминка` | translation |
| 14 | deadlift | `становая тяга` | translation |
| 15 | Romanian deadlift | `румынская тяга` | translation |
| 16 | row (exercise) | `тяга` (to the waist, bent over) | translation |
| 17 | rower, row (calories) | `Concept2` — keep the Latin name (owner, 15 Dec); the movement word may stay Russian (`гребля`) | Latin script |
| 18 | press | `жим` | translation |
| 19 | squat | `приседание` | translation |
| 20 | lunge | `выпад` | translation |
| 21 | farmer carry | `прогулка фермера` | translation |
| 22 | dead bug | `мёртвый жук` | translation |
| 23 | bridge (glute bridge) | `ягодичный мостик` | translation |
| 24 | inchworm | `гусеница` | translation |
| 25 | air bike | `Echo Bike` — keep the Latin name (owner, 15 Dec) | Latin script |
| 26 | SkiErg | `SkiErg` — keep the Latin name (owner, 15 Dec) | Latin script |
| 27 | wall ball | `броски мяча в мишень` | translation |
| 28 | pronated, supinated, neutral grip | `прямой, обратный, нейтральный хват` | translation |
| 29 | hamstrings, glutes, lats | `задняя поверхность бедра, ягодичные, широчайшие` | translation |
| 30 | hinge (pattern) | `наклон с отведением таза` | translation |
| 31 | Air Runner | `Air Runner` — keep the Latin name (owner, 15 Dec); the movement word may stay Russian (`бег`) | Latin script |

Other patterns for filters: `squat` — `присед`; push/pull horizontal and vertical — horizontal and vertical push and pull; `carry` — `перенос`; `core` — `кор`; `locomotion` — `перемещение`; `cardio` — `кардио`; `mobility` — `мобильность`; `olympic` — weightlifting.

## 9. Example: 10 exercises in `i18n/ru.json` format

Names and instructions are taken from the catalog by id. The source error `by hour hands` is corrected by meaning; for `Kneeling_Hip_Flexor`, the source's `колено вперёд` ("knee forward") is clearer than `правое колено вверх` ("right knee up").

```json
{
  "Romanian_Deadlift": {
    "name": "Румынская тяга",
    "instructions": [
      "Положите штангу на пол перед собой и возьмите её прямым хватом (ладони вниз) чуть шире плеч. Совет: при большом весе могут понадобиться лямки, а для полной амплитуды — подставка под ноги.",
      "Слегка согните колени, голени держите вертикально, таз отведите назад, спина прямая. Это исходное положение.",
      "Держа спину и руки всё время прямыми, на выдохе поднимите штангу движением таза. Совет: двигайтесь не быстро, плавно и подконтрольно.",
      "Выпрямившись полностью, опустите штангу, отводя таз назад и лишь слегка сгибая колени, в отличие от приседания. Совет: в начале движения сделайте глубокий вдох и держите грудь раскрытой; задержите дыхание при опускании и выдохните в конце подъёма.",
      "Повторите нужное число раз."
    ]
  },
  "Dumbbell_Incline_Row": {
    "name": "Тяга гантелей лёжа на наклонной скамье",
    "instructions": [
      "Лягте грудью на наклонную скамью.",
      "Возьмите по гантели в каждую руку нейтральным хватом, руки прямые. Это исходное положение.",
      "Сведите лопатки и, сгибая локти, подтяните гантели к бокам.",
      "Задержитесь в верхней точке и вернитесь в исходное положение."
    ]
  },
  "Dead_Bug": {
    "name": "Мёртвый жук",
    "instructions": [
      "Лягте на спину, руки вытяните вверх к потолку.",
      "Поднимите ноги так, чтобы в тазобедренных и коленных суставах был угол 90 градусов.",
      "С силой выдохните, опустите рёбра и прижмите поясницу к полу, подкрутив таз и напрягая ягодицы. Держите это положение всё упражнение. Это исходное положение.",
      "Выпрямите одну ногу в колене и тазобедренном суставе и опустите её почти до пола.",
      "Сохраняйте положение поясницы и таза: спина будет стремиться прогнуться.",
      "Не расслабляясь, верните рабочую ногу в исходное положение.",
      "Повторите другой ногой и чередуйте до конца подхода."
    ]
  },
  "Inchworm": {
    "name": "Гусеница",
    "instructions": [
      "Встаньте, ноги вместе. Не сгибая ног, наклонитесь и поставьте ладони на пол прямо перед собой. Это исходное положение.",
      "Медленно переступайте руками вперёд, поочерёдно левой и правой. Сгибайтесь только в тазобедренных суставах, ноги прямые.",
      "Продолжайте, пока тело не станет параллельно полу, как в упоре лёжа.",
      "Теперь руки оставьте на месте и мелкими шагами, по несколько сантиметров, подводите стопы к рукам.",
      "Идите, пока стопы не окажутся у ладоней, ноги всё время прямые."
    ]
  },
  "Butt_Lift_Bridge": {
    "name": "Ягодичный мостик",
    "instructions": [
      "Лягте на спину, руки вдоль тела, колени согнуты, стопы на ширине плеч. Это исходное положение.",
      "Отталкиваясь в основном пятками, поднимите таз от пола, спина прямая. На подъёме выдохните и задержитесь вверху на секунду.",
      "На вдохе медленно вернитесь в исходное положение."
    ]
  },
  "Kneeling_Hip_Flexor": {
    "name": "Растяжка сгибателей бедра стоя на колене",
    "instructions": [
      "Встаньте на колени на коврик, выведите правую ногу вперёд и поставьте стопу на пол, левую ногу отведите назад, тыльная сторона стопы лежит на полу.",
      "Перенесите вес вперёд, пока не почувствуете растяжение в бедре. Удерживайте 15 секунд, затем повторите на другую сторону."
    ]
  },
  "Childs_Pose": {
    "name": "Поза ребёнка",
    "instructions": [
      "Встаньте на четвереньки и переставьте руки вперёд.",
      "Опустите таз на пятки. Руки скользят по полу, пока вы садитесь назад и вытягиваете весь позвоночник.",
      "Сев на пятки, положите руки вдоль тела к стопам и расслабьтесь. Дышите в спину, лоб на полу. При проблемах с коленями это положение не выполняйте."
    ]
  },
  "air_bike_calories": {
    "name": "Аэробайк на калории",
    "instructions": [
      "Одновременно толкайте педали ногами и тяните рукояти руками.",
      "Держите ровный темп и контролируйте обратное движение."
    ]
  },
  "row_calories": {
    "name": "Гребля на калории",
    "instructions": [
      "Сначала оттолкнитесь ногами, затем подтяните рукоять к нижним рёбрам.",
      "Корпус держите прямо; на возврате сначала уведите руки вперёд над рукоятью."
    ]
  },
  "farmer_carry": {
    "name": "Прогулка фермера",
    "instructions": [
      "Возьмите по гантели в каждую руку, руки опущены вдоль тела.",
      "Идите прямо короткими ровными шагами, плечи на одном уровне."
    ]
  }
}
```

Quality observations: free-exercise-db instructions are sometimes long, with `Tip:` inside a step and typos; the translation may smooth these out but must not add technique absent from the source. Names like `Butt Lift (Bridge)` should be translated by meaning, not literally: `Ягодичный мостик` (glute bridge).

## 10. Not verified

- MuscleWiki API terms (403) and ExerciseDB v2 languages: whether embedding the data in an APK is allowed.
- Provenance of the English text in exercises-dataset (probably ExerciseDB); the suitability of its Russian instructions for reuse was not evaluated beyond a sample of 9 exercises.
- Token cost is estimated by character count, without a tokenizer measurement or a trial batch.
- Terminology cross-check against Russian-language sources: 10 of 20 names.
- Which exercises the AI assigns most often: workout data was not read, per the ticket constraint.

## R4b. Russian-language sources

Date: 2026-12-08. Ticket: #381. Project decision on Q-0004: take names and descriptions from a Russian-language source on CrossFit and functional training; do not invent translations with a model. This section supplements sections 1 and 2; the section 1 recommendation to translate with models is revised here.

### R4b.1. Outcome

- **No unified Russian exercise database with an open licence was found.** There are two official documents from the Ministry of Sport listing and standardizing CrossFit movements: the rules for "functional multi-event" and the KFU section of the GTO multi-event rules. These are official documents and are not protected by copyright (Civil Code of the Russian Federation, art. 1259, para. 6), so their names **and texts** may be embedded in an APK. They cover about 46 and 26 movements.
- A second open source is Russian Wikipedia (CC BY-SA 4.0): about 35 articles on exercise families, some with technique.
- Other sources are closed: KFU study guides, media (T—Ж, Lifehacker, Sportmaster), the CrossFit L1 guide. Only term names are taken from them; technique is paraphrased with a link.
- **Coverage on a sample of 50 ids** (section R4b.3): a name from some source — 38 (76%), from an open source — 32 (64%). A description from some source — 36 (72%), from an open source — 28 (56%). The sample is biased toward CrossFit: 29 of 50 are `functional.json` movements.
- **Whole catalog, estimate:** `functional.json` — an open name for about 22 of 32 (≈ 70%). `free_exercise_db.json` — an open name for ≈ 100–150 of 685 (15–22%); closed guides add ≈ 80 machine exercises. **≈ 450–500 of 685 remain unmatched:** isolation exercises, machines, stretching, grip and implement variations.

### R4b.2. Sources

| # | Source | Volume | Step-by-step technique | Format | Licence, terms |
|---|---|---|---|---|---|
| FM | [Rules of Sport "Functional Multi-Event"](https://legalacts.ru/doc/pravila-vida-sporta-funktsionalnoe-mnogobore-utv-prikazom-minsporta-rossii/), `Правила вида спорта «функциональное многоборье»`, Ministry of Sport order of 26.04.2019 No. 346 (amended No. 513 of 01.07.2019) | 46 exercises in three tables: 17 with free weights, 16 bodyweight, 13 cyclic; section 4 gives the standard for each | Yes, a judging standard: start and end position, execution, what is allowed and forbidden. For rowing and running — only allowed and forbidden | Normative act text, HTML mirrors | Official document: not an object of copyright ([Civil Code of the Russian Federation, art. 1259](https://www.consultant.ru/document/cons_doc_LAW_64629/be05678dc42ddc67aae5be9ba9beebd367fb9a3f/), para. 6). May be embedded with a reference to the document |
| GTO | [Rules of Sport "GTO Multi-Event"](https://pravo.ppt.ru/pravila/318619), `Правила вида спорта «Многоборье ГТО»`, Ministry of Sport order of 28.08.2025 No. 697, section 5.5.2 "Complex of functional exercises" | 26 exercises: rig, bodyweight, barbell and kettlebell, bag and ball, ergometers | Yes, the same standard format | As FM | As FM |
| RU-WP | [Russian Wikipedia](https://ru.wikipedia.org/wiki/Категория:Физические_упражнения), categories `Физические упражнения` (physical exercises), `Силовой тренинг` (strength training), `Упражнения с собственным весом` (bodyweight exercises) | ≈ 35 articles on families: squats, deadlift, bench press, overhead press, bar row, lat pulldown, pull-ups, push-ups, dips, burpees, lunges, plank, sit-ups, crunches, hyperextensions, snatch, clean and jerk, arm curls and extensions, etc. | Partially: 10–12 articles have a "Technique" section, with variants as subheadings | MediaWiki, API available | CC BY-SA 4.0: attribution and the same licence for derivative text. For a personal-use APK — a "Sources" screen or file with links to the articles |
| KFU-C | [Dits, Azizova, Nikitina. "CrossFit in the system of general physical training of students"](https://kpfu.ru/staff_files/F719309717/Krossfit_Dic__Nikitina__Azizova.pdf), `Кроссфит в системе ОФП студентов`, KFU, 2018, 34 pp. | ≈ 50 names in the list `Основные Crossfit упражнения` plus ≈ 34 cards "English name (Russian)" | No: one line of description | PDF | © authors and KFU, no licence. Name quality is uneven: cards contain calques such as `Dip (Погружаться)` and `Back Squat (на Корточках)`, while the list has normal terms |
| KFU-G | [Kamalieva, Fazleeva, Shalavina. "A–Z of the gym"](https://kpfu.ru/staff_files/F205597698/Kamalieva_Fazleeva__Shalavina._Azbuka_trenazhernogo_zala..pdf), `Азбука тренажёрного зала`, KFU, 2018, 70 pp. | ≈ 80 exercises: machines, barbell, dumbbells, by muscle group | Yes, a "Technique" section for each | PDF | © authors, no licence. Closest to the composition of free-exercise-db |
| Media | [T—Ж](https://t-j.ru/dead-bug/), [Lifehacker](https://lifehacker.ru/trastery/), [Sportmaster Media](https://www.sportmaster.ru/media/articles/uprazhnenie-progulka-fermera--chto-eto-takoe-i-kak-ego-vypolnyat/), Sport Mail | One article per exercise, hundreds of articles, but not a database | Yes, step by step with variations | HTML articles | Closed. Lifehacker's footer says `Копирование материалов запрещено` ("copying of materials is prohibited"). T—Ж has `Правила пользования сайтом` ("site terms of use"), the text was not reviewed |
| CF L1 | CrossFit Level 1 Training Guide, [guide page](https://www.crossfit.com/l1-training-guide/) | 255 pp., nine fundamental movements with faults and cues | Yes | PDF | A Russian translation is mentioned ([a blog about a 2014 seminar in Moscow](https://stevewhitmore9.blogspot.com/2015/12/crossfit-in-russia-level-1-certificate.html)), but the file was not found: `library.crossfit.com` returns 403. [Terms](https://www.crossfit.com/terms-and-conditions), section V: personal non-commercial use only, copying and scraping prohibited |
| — | [MuscleWiki ru-ru](https://musclewiki.com/ru-ru/exercises), fitwill.app/ru | Not checked | Not checked | Website | Both return 403 (Cloudflare). No bypass was attempted. MuscleWiki API terms — see section 2 (b3) |
| — | [FFM](https://www.vseffm.ru) | No glossary or standards on the site, only `Документы` ("Documents") | — | — | Terms not stated on the site |
| — | wger, exercises-dataset | See section 2: 10 Russian translations in wger; exercises-dataset has only machine-translated instructions without names | — | — | See section 2 |

An example of FM style, heading 4.2.13: `Сгибание-разгибание рук в упоре лёжа с выпрыгиванием (берпи)` ("push-up with a jump (burpee)"). The full name is formal, but **a short colloquial name is often given in brackets**: `трастеры` (thrusters), `берпи` (burpees), `отжимания от пола` (floor push-ups), `пистолетики` (pistol squats), `ассолтбайк` (Assault Bike). That short form is what we put in `name`; the full form goes into the first line of the description.

### R4b.3. Matching: 50 ids

Notation: **O** — open text (FM, GTO, RU-WP), **C** — closed (© without a licence), "—" — not found. The name in the table is as in the source; where the source gives a long form, a short one is suggested after ";".

| # | id | Name in source (RU) | Source | Description | Note |
|---|---|---|---|---|---|
| 1 | Romanian_Deadlift | `Румынская тяга` | T—Ж (C) | C | |
| 2 | Dumbbell_Incline_Row | — | — | — | In KFU-G the incline bench appears only for presses |
| 3 | Dead_Bug | `Мёртвый жук` | T—Ж (C) | C | |
| 4 | Inchworm | — | — | — | `Гусеница` was found only on the 403-protected fitwill site, not confirmed |
| 5 | Butt_Lift_Bridge | `Ягодичный мостик` | T—Ж (C) | C | |
| 6 | Kneeling_Hip_Flexor | — | — | — | |
| 7 | Childs_Pose | `Поза ребёнка` | Lifehacker (C) | C | |
| 8 | air_bike_calories | `Велотренажёр (ассолтбайк)` | FM 4.3.2, GTO (O) | O | **Ambiguity:** see no. 46 |
| 9 | row_calories | `Гребля на гребном тренажёре`; GTO: `на гребном эргометре` | FM 4.3.5, GTO (O) | C | FM has no technique, only allowed and forbidden; technique — Lifehacker, Sportmaster |
| 10 | farmer_carry | `Прогулка фермера` | KFU-C (C); FM 4.1.15 `Перенос … гантелей, гирь` (O) | O, partial | Only the general "carry" is open |
| 11 | burpee | `Берпи` | FM 4.2.13 (O), RU-WP `Бёрпи` | O | Spelling: FM `берпи`, RU-WP `бёрпи`, KFU-C `бурпи` |
| 12 | burpee_box_jump_over | — | — | O, partial | Composed of two FM standards: burpee and box jump |
| 13 | double_under | `Двойные прыжки через скакалку` | FM 4.2.3 (O) | O | |
| 14 | single_under | `Прыжки через скакалку, одинарные` | KFU-C (C) | — | In FM a single turn is mentioned only as a no-rep |
| 15 | ski_erg_calories | — | — | — | Not in FM or GTO. GTO's `Эллиптический тренажёр` is a different implement |
| 16 | air_runner_run | `Бег на механической дорожке` | FM, table 3 (O) | — | No standard. `Механическая` here means non-motorized; this is the apparatus available to the project |
| 17 | thruster | `Трастеры` | FM 4.1.2 (O), GTO `Выбросы штанги, гири` | O | |
| 18 | wall_ball | `Броски набивного мяча в цель` | FM 4.1.1, GTO `в мишень` (O); KFU-C `Броски медбола в мишень` | O | |
| 19 | kettlebell_swing_russian | `Русские махи гирей двумя руками` | FM 4.1.5, heading (O) | O, **ambiguous** | Standard 4.1.5 describes lifting the kettlebell overhead, i.e. the American variant; the Russian one is mentioned only in the heading |
| 20 | kettlebell_swing_american | `Махи гирей двумя руками` | FM 4.1.5 (O) | O | **Ambiguity:** in FM and GTO, `махи гирей` without qualification means an overhead lift; in a gym, `махи` usually mean the Russian swing. A qualifier is needed in the name |
| 21 | toes_to_bar | `Подъёмы ног к перекладине киппингом`; KFU-C: `подъём носков к перекладине` | FM 4.2.8, GTO (O) | O | |
| 22 | kipping_pull_up | `Подтягивания на перекладине киппингом` | FM 4.2.9 (O) | O | |
| 23 | strict_pull_up | `Подтягивания на перекладине строгие` | FM 4.2.9 (O) | O | |
| 24 | box_jump | `Запрыгивания на тумбу` | FM 4.2.4 (O) | O | |
| 25 | handstand_push_up_pike | — | FM 4.2.5 — only the full handstand | — | No pike variant found in the sources |
| 26 | devil_press | — | — | — | English-language sources only |
| 27 | dumbbell_snatch | `Рывок гантели в стойку или сед с пола` | FM 4.1.11 (O); KFU-C `силовой рывок гантели` | O | |
| 28 | push_up | `Сгибание-разгибание рук в упоре лёжа (отжимания от пола)` | FM 4.2.12 (O), RU-WP `Отжимания` | O | |
| 29 | air_squat | `Приседания без отягощения` | FM 4.2.11 (O); KFU-C `"Воздушные" приседания` | O | |
| 30 | walking_lunge | `Шагающие выпады` | KFU-C (C); RU-WP `Выпады`, FM 4.1.16 (O) | O | Only the general "lunges" is open |
| 31 | sit_up | `Подъём корпуса` | RU-WP (O); KFU-C `сит-апы` | O | |
| 32 | hollow_hold | — | — | — | **Ambiguity:** `лодочка` in KFU-C is an arm-and-leg lift lying prone, i.e. our `Superman`. Gyms also call hollow hold `лодочка` |
| 33 | plank | `Планка` | RU-WP (O) | O, partial | |
| 34 | ring_row | — | — | — | |
| 35 | sandbag_medicine_ball_carry | `Перенос набивного мяча, мешка` | FM 4.1.15 (O) | O | |
| 36 | hanging_knee_raise | `Подъёмы согнутых в коленях ног в висе` | KFU-G (C) | C | KFU-C's `колени к локтям` is a different range of motion |
| 37 | Barbell_Squat | `Приседания со штангой на плечах` | FM 4.1.9 (O), RU-WP | O | |
| 38 | Barbell_Deadlift | `Становая тяга штанги` | FM 4.1.13 (O), RU-WP | O | |
| 39 | Barbell_Bench_Press_-_Medium_Grip | `Жим штанги лёжа на горизонтальной скамье` | RU-WP `Жим лёжа` (O), KFU-G (C) | O | |
| 40 | Power_Clean | `Подъём штанги на грудь в стойку с пола`; GTO: `взятие в стойку` | FM 4.1.7, GTO (O) | O | |
| 41 | Snatch | `Рывок штанги в сед с пола` | FM 4.1.11 (O), RU-WP | O | |
| 42 | Clean_and_Jerk | `Толчок` | RU-WP (O); KFU-C `взятие и толчок` | O, partial | |
| 43 | Standing_Military_Press | `Жим над головой` | RU-WP (O); KFU-C `силовой жим стоя` | C | RU-WP has no step-by-step technique |
| 44 | Pullups | `Подтягивания` | FM 4.2.9, RU-WP (O) | O | |
| 45 | Ring_Dips | `Сгибание-разгибание рук в упоре на кольцах` | FM 4.2.6 (O) | O | |
| 46 | Air_Bike | — | — | — | **False match:** in our catalog this is the lying `core` crunch `велосипед` (bicycle). FM's `велотренажёр (ассолтбайк)` is no. 8, and FM 4.3.3's `велосипед` is cycling. Match by id and pattern only |
| 47 | Bent_Over_Barbell_Row | `Тяга штанги, стоя в наклоне` | KFU-G (C); RU-WP `Тяга к поясу` (O) | O | |
| 48 | Wide-Grip_Lat_Pulldown | `Тяга верхнего блока` | RU-WP (O), KFU-G (C) | C | `Широким хватом` is a qualifier from the RU-WP article, not verified |
| 49 | Face_Pull | — | — | — | |
| 50 | Russian_Twist | — | — | — | |

Totals. A name exists for 38 of 50, of which 32 come from open sources and 6 only from closed ones. A description exists for 36, of which 28 are open. Four ambiguous pairs: `велотренажёр` (air bike), `велосипед` (bicycle) and `Air_Bike`; Russian versus American kettlebell swings; `лодочка` (boat); hanging knee raise versus `колени к локтям` (knees to elbows). FM and GTO descriptions are judging standards, not coaching cues: they contain no breathing, tempo or common errors.

### R4b.4. Rights

- **Name** — a term, taken from any source; record `source`.
- **FM, GTO** — official documents; the text may be embedded verbatim or abridged. Link to the order.
- **RU-WP** — CC BY-SA 4.0. Verbatim or adapted text may be embedded, but with attribution (article, link, licence); derivative text remains under CC BY-SA. A separate attribution file is kept in the repository.
- **Closed (KFU, media, CrossFit)** — do not copy text into the repository. Lawful routes, decision to be made for the project:
  - (a) **Our own short steps** based on the source: 2–5 steps in our own words, technique and facts from the source, our own wording. `source` links to the page. Not "inventing": every step is checked against the source and the reviewer checks both closeness to the original (not a phrase-by-phrase retelling) and absence of new technique.
  - (b) **Request permission**: authors of the KFU guides (contacts on kpfu.ru), the editors of T—Ж and Lifehacker. Response time is unpredictable; the chance is decent for a non-commercial personal-use APK, but waiting is required.
  - (c) **Another open source**: FM, GTO, RU-WP where available; for the rest — translation of the original free-exercise-db text (Unlicense) using the glossary assembled from sources.

### R4b.5. Unmatched remainder (≈ 450–500 ids)

| Option | What the user sees | Assessment |
|---|---|---|
| 1. Keep the English name and text, marked "not translated" | English where it is now | Honest, but does not solve "I don't understand" for most of the catalog |
| 2. Transliteration (`Фейс пулл`, `Рашн твист`) | Cyrillic without meaning | Not recommended: no clearer than English |
| **3. Name from source terms + translation of free-exercise-db text using the glossary** | A Russian name such as `Тяга верхнего блока широким хватом` (wide-grip lat pulldown) with English as a caption; Russian steps | Recommended. The name is assembled from words all present in FM, RU-WP or KFU-G: implement, grip, position, movement. The model does not invent terms but fills them from the glossary; the validator rejects words outside it. `source` = `composed` plus the list of terms and their sources |
| 4. Option 3 for names only, texts stay English | Russian names, English technique | A compromise if no machine translation of text is desired |

Which exercises the AI assigns most often is unknown: workout data was not read. If the frequent exercises fall in the covered part (CrossFit, basics), the remainder will rarely appear on the workout screen.

### R4b.6. `i18n/ru.json` schema with source

```json
{
  "thruster": {
    "name": "Трастеры",
    "instructions": ["…"],
    "source": {
      "name": "fm-2019",
      "text": "fm-2019",
      "text_mode": "official"
    }
  }
}
```

Sources are listed once, in `catalog/i18n/sources.json`: `{"fm-2019": {"title": "Правила вида спорта «функциональное многоборье», приказ Минспорта № 346 от 26.04.2019", "url": "…", "license": "official-document"}}` (Rules of Sport "Functional Multi-Event", Ministry of Sport order No. 346 of 26.04.2019). `text_mode` takes the values `official`, `cc-by-sa`, `paraphrase` (our own steps based on a closed source), `translation` (translation of Unlicense text using the glossary) and `none` (English text). The validator from section 4 additionally checks that every record has a `source` and that the link points to an entry in `sources.json`. The "Sources" screen in settings shows this file and performs CC BY-SA attribution.

### R4b.7. Open question (options)

1. **Official rules and Wikipedia, everything else via option 3.** Embed FM, GTO and RU-WP texts; for closed sources use our own short steps with a link; for the remainder use source terms and a glossary-based translation of the source text. Covers 100%, all lawful.
2. **As 1, but without text translation for the remainder** (option 4): Russian names everywhere, English technique where no source exists.
3. **Only what was found:** Russian text for ≈ 30–40% of the catalog (CrossFit and basics), the rest in English with a marker. Minimum of model-generated text.
4. **Request permission from KFU and the media** and wait; until a reply arrives, use option 1 or 3.

### R4b.8. Not verified

- Is the 2019 edition of the FM rules still in force: no newer edition was found by search, and the official text on the Ministry of Sport site was not accessible (mirrors at legalacts.ru and pravo.ppt.ru were used).
- Russian translation of the CrossFit L1 Training Guide: the file was not found (403), its content and translation terms were not seen.
- MuscleWiki ru-ru and fitwill.app/ru: 403, volume, quality and terms not checked.
- T—Ж and Sportmaster Media site terms were not opened. Treated as closed by default, no licence.
- Exact volume of KFU-G (≈ 80 estimated from the number of "Technique" sections) and RU-WP coverage over all 685 ids — an estimate from a sample, not a full pass.
- The 450–500 remainder estimate is extrapolated from the composition of the catalog (`mobility` 105, `push_horizontal` 115, `pull_horizontal` 109 — mostly isolation and machine exercises), without matching every id.
