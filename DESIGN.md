# DESIGN.md

Canonical Material 3 Expressive. Reference: the Voice audio player (we take approaches, not code: it is GPL). Rationale — `docs/requirements.md` §7.

## Theme (`:core:ui`)

- `AppTheme { }` — the single entry point. Inside: `MaterialExpressiveTheme`, `MotionScheme.expressive()`.
- The palette is built with MaterialKolor: `dynamicColorScheme(primary = palette.seed, style = palette.style, SPEC_2025)`. The seed becomes primary at **full saturation**, while secondary and tertiary are derived as on Android. Passing the seed as `seedColor` to TonalSpot is not allowed: primary gets muted to "beige" (analysis in `docs/research/voice-layout.md`). The style affects only the derived secondary/tertiary: `AppPalette.Classic` (default) preserves TonalSpot, other seeds use Vibrant/Expressive. The palette is selected in settings; dynamic wallpaper color is a separate option and takes priority over the palette. Palette and mode changes are animated (`animateColorScheme`).
- Modes: system / light / dark + "pure black" (only `background`, `surface`, `surfaceDim`, `surfaceContainerLowest` turn black).
- Two font families. **Interface** — Roboto (`Typography()`). **Content** — Roboto Flex (variable: weight, width, optical size): display/headline/titleLarge and their *Emphasized* variants are set in it. Numerals — `AppTheme.numerals.*` with tabular figures `tnum`. Details in "Hierarchy, color, typography".
- Spacing — `AppTheme.spacing.*`, sizes — `AppTheme.sizes.*`, colors — `MaterialTheme.colorScheme.*`, shapes — `MaterialTheme.shapes.*` and `MaterialShapes`.
- Depth — via `surfaceContainer*` / `primaryContainer` roles, not shadows. The screen background is `TonalBackground` (see below), not a flat `surface`.

## Hierarchy, color, typography

Goal: everything is distinguishable at a glance, nothing looks like a note on a phone. Reference: Voice; a breakdown of its techniques and a comparison with our screens are in `docs/research/voice-layout.md`. Every PR with UI is checked against this section. PR descriptions must include before/after screenshots.

### Text roles

| What | Style | Family |
|---|---|---|
| Greeting and screen title | `displaySmall` / `headlineLarge` (in `LargeFlexibleTopAppBar`) | content |
| Workout title in the hero card | `headlineSmallEmphasized` | content |
| Section and block title | `titleLarge` + counter badge when it is a list | content |
| Exercise name, list row | `titleMedium` | content |
| Caption under the name, description | `bodyMedium`, **at most one line in a list row** | interface |
| Buttons, chips, badges | `labelLarge` | interface |
| Unit under a number in a tile | `labelMedium` | interface |
| Numbers | `AppTheme.numerals.*` (numbers only, never words) | `tnum` |

Exercise names use title case: minor words (a, an, and, at, for, in, of, on, or, the, to, with) are lowercase after the first word.

### Color and contrast

- Text on a container — only the on-role of that same container (`onPrimaryContainer` on `primaryContainer`, etc.).
- `onSurfaceVariant` is allowed only from `bodyMedium` and larger. Small text (`bodySmall`, `label*`) is set in `onSurface` or the on-role of its own container.
- Minimum contrast: text 4.5:1, large text (from `titleLarge`) and icons 3:1. Formula (WCAG 2.x): relative luminance of linearised sRGB, then `(L1 + 0.05) / (L2 + 0.05)`, where the lighter colour is L1. Translucent colours are blended over the actual background before measuring.
- `ContrastTest` in `:core:ui` checks the formula for every token pair of every palette in light, dark and pure-black schemes. It cannot see a composable that paints a role on the wrong container: `onSurface` on a `tertiaryContainer` phase background passes every token-pair check. Therefore a pair is measured against the **actual rendered background** (the dominant colour around the glyphs in a captured golden), not against the token pair. Every screen and sheet golden calls `assertContrastGuard()` from the `:core:ui` test fixtures once per capture, next to `assertScreenLayout()`; a failure names the node, both colours and the ratio. Component-only goldens (a single chip, tile or icon) are outside this check.
- Static rule: text inside a recolouring container (`PhaseBackground` or another container that repaints its background) takes its colour from `LocalContentColor` or from the `on*` role of the container that the same composable paints. Do not use `colorScheme.onSurface` / `onSurfaceVariant` for text there — the guard above checks the rendered pair, and the run-phase goldens cover every phase, light and dark.
- Screen goldens also call `assertContrastGuardAcrossThemes()` on a state-backed `ThemeSettings`: pure black (dark, black background and surfaces) and one Vibrant seed (`Ember`) in light and dark. The composition reads that state so the guard measures the rendered pixels of each variant; the original theme is restored afterwards. The failure names the mode, pure-black flag and palette.
- Selected state of single choice (segments, `ButtonGroup`, `ChoiceButtonGroup`/`ChoiceRow`) — `primary` with text and checkmark in `onPrimary`. Multiple choice (filter chips) — `secondaryContainer` with a checkmark and a border at least 1 dp thick, or `primary` if `secondaryContainer` blends into the background. Selected must differ from unselected by more than the checkmark: the selected fill and the container background differ by at least 3:1. Inverse black and white fills are forbidden.
- Each block kind is bound to a scheme role and an icon: Warm-up — `tertiary`, Strength — `primary`, Metcon — `secondary`, Mobility — `tertiaryContainer` with `onTertiaryContainer`. Single source — `BlockKind.style()` in `:core:ui`.
- `TonalBackground`: the screen background is `surface` plus 2–3 soft spots of `primaryContainer`/`tertiaryContainer`/`secondaryContainer` (α 0.85 in light, 0.35 in dark). In "pure black" the spots are disabled. Spots are static; drift is allowed only on the workout screen during rest.

### Data and numbers

- A number always comes with a unit: "8 reps", "60 kg", "40 s work", "90 s rest", "45 min". The symbols "×", "/", ":" between numbers are forbidden, except `m:ss` in the live timer and in time input fields. Captions are assembled only in `core/ui/label`.
- Key numbers are shown in a `StatTile` (number large in `numerals`, unit `labelMedium` below it) or a `DoseChip`, not inside a line of text.
- Progress — a linear or wavy indicator with captions at the edges ("6 of 9 exercises" on the left, "18 min left" on the right). Divide the workout progress scale into segments by blocks.
- Plan vs actual: actual large in `primary`, plan as a small `onSurface` line nearby. A completed set or block is filled with a container, not marked with a single checkmark.

### Anchors and structure

- `ShapedIcon` — an icon in a `MaterialShapes` figure on a tonal container. It sits next to a settings row, block kind, status, timeline event and empty state. Bare text in a row without an anchor is allowed only in the debrief review table, the single dense plan-versus-actual table.
- One hero card per screen: the workout of the day on Today, the current block during execution. Fill — a gradient `primaryContainer` → `tertiaryContainer`. If `onPrimaryContainer` on `tertiaryContainer` does not reach 4.5:1 (dark scheme), the gradient end falls back to `secondaryContainer`. Everything else is islands.
- **Accent island** — a section more important than its neighbors, on `primaryContainer` (coach rationale, "Appearance" in settings). At most one per screen.
- The active list item (current block or exercise) is filled with `primary`, text `onPrimary`.
- Spacing rhythm: `spacing.xl` between sections, `spacing.s` from section title to group, `spacing.xxs` between island segments, `spacing.l` horizontally and `spacing.m` vertically inside a row. Equal spacing everywhere is a sign of missing hierarchy.
- Header: `LargeFlexibleTopAppBar`, title in the content font, contextual subtitle ("2 workouts this week"). Collapses on scroll (`nestedScroll` + `exitUntilCollapsedScrollBehavior`). Exception: on screens with a shared-element title transition the header is `TwoRowsTopAppBar` from M3 1.5.0 with a separate expanded title; the shared-element key applies only to expanded; spacing and height visually match `LargeFlexibleTopAppBar`. Settings and Exercises use `SettledFlexibleTopAppBar`, the same bar on `TwoRowsTopAppBar`: it stays fully expanded or fully collapsed after a font size or language change.
- View switcher — `ButtonGroup` with counters. Filters — `FilterChip` with icon and counter.
- Events in time (summary, history card) — a timeline: time on the left, a `ShapedIcon` node on a vertical line, the value in a tonal chip. Time groups ("This morning", "Dec 5") are shown as islands.
- Choice among visual variants (theme, palette) — swatches (mini previews, color-sample circles with a checkmark in a figure), not a radio list.
- Empty state and onboarding step: a `ShapedIcon` of size `emptyStateIcon` on a tonal background, a centered `displaySmall` title in the content font, centered text, a full-width pill button with an icon at the bottom.
- Primary action — a full-width pill button `primaryAction` with an icon (play, arrow), in the bottom third of the screen. Secondary — tonal or text below it.

### Motion

- `Entrance`: on first opening of a screen, sections rise in turn (80 ms step, 40 dp offset, `EaseOutBack`). If system animations are disabled, content appears immediately.
- Timer and set counters roll their digits (`RollingText`) rather than being replaced.
- Selected buttons morph their shape (`ButtonGroup`). A timer phase change recolors the background (`animateColorAsState`).
- Screen transitions — `ScreenNavDisplay` from `:core:ui` (tokens in `theme/Motion.kt`). Forward and back — shared axis X: the incoming screen shifts 30 dp and fades in after the outgoing one has faded out (the first 35% of 300 ms); two semi-transparent screens are never shown at once. Bottom tabs — fade through via a `TabTransitionMetadata` record: the outgoing screen disappears completely, then the incoming one fades in scaling from 0.92. Predictive back — the outgoing screen becomes a card: scales from 1 to 0.9 along the gesture, shifts along the gesture (one twentieth of the width minus 8 dp), corners round up to `shapes.extraLarge`, with its own `surface` background under the content; the incoming screen lies under the card without fading, and cancellation returns the card smoothly. The shared-element title stays part of the card during the gesture and does not fly off in an overlay; it does not travel to its place in the list — the list row is already in place under the card.

## Timer phase colors

| Phase | Background role | Text |
|---|---|---|
| work | `primaryContainer` | `onPrimaryContainer` |
| rest | `tertiaryContainer` | `onTertiaryContainer` |
| countdown | `surfaceContainerHighest` | `onSurface` |

The entire screen background is recolored (`animateColorAsState`); hardcoding green and red is forbidden.

## Components

| Where | Component |
|---|---|
| timer ring | `CircularWavyProgressIndicator` |
| workout generation | `LoadingIndicator` |
| choices in check-in and summary | `ButtonGroup` with shape morph |
| workout controls | `HorizontalFloatingToolbar` (no FAB) |
| empty states, onboarding | `EmptyState` / `ShapedIcon` from `:core:ui` (`MaterialShapes` figure) |
| workout of the day | hero card (container gradient) with `StatTile` tiles |
| dosage and parameters | `DoseChip`, `StatTile`, `BlockHeader` |
| button with an icon and a text | `ButtonIconLabel` inside the Material button: one centered group, the icon stays on the first line of a wrapped label |
| statuses | `StatusBadge` (tonal container + `labelLarge`), not text in the numeral font |
| events in time | timeline with `ShapedIcon` nodes |
| row groups, settings | segmented shapes, island sections, `LargeFlexibleTopAppBar` |
| secondary choice | `ModalBottomSheet`, not a dialog |
| run-screen plan list | segmented groups per exercise with planned dose chips and a Rest button; no fact column and no table |
| debrief review | compact read-only plan-versus-actual table with separators, no cards; unknown fields marked "Not recorded" — the only dense table |

Edge-to-edge, predictive back, Navigation3 shared-element transitions.

Input field and keyboard: when focused, the field and the confirm button are visible above the keyboard on every screen and sheet. A sheet with an input field uses `rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))` with no partially expanded state and `imePadding()` on the sheet's scrollable content (`verticalScroll`), not only on the bottom button; reference — `RunAdjustSheet.kt`. Requirement for new PRs with an input field: a behavior test, not a modifier-presence test — with the keyboard shown, the field node and the button node are above its top edge.

## Code rules (enforced)

- In `:features:*`, color literals (`Color(0x…)`, `Color.Red`, …) and `dp` except `0.dp` are forbidden — the `designTokenCheck` task (part of `detekt`).
- Strings — only in resources (`HardcodedText` = error).
- Every new composable — `@Preview` and a Roborazzi screenshot test (light and dark themes).
- Every new screen or sheet screenshot test calls `assertScreenLayout()` from the `:core:ui` test fixtures in both `en` and real `ru` locale at fontScale 1 and 2. The check fails on touching sibling elements and on clipped single-line text.
- Touch targets ≥ `AppTheme.sizes.touchTarget`; primary actions — `AppTheme.sizes.primaryAction`, in the bottom third of the screen.
- Every exercise and every block opens from any screen. An exercise name opens its technique (in the catalog, the exercise card): the name itself is the target (`TechniqueNameLink` or a clickable row), or, when its tap already does something else, a `TechniqueInfoButton` stands beside it. A block whose exercises are not listed in place carries the `BlockSummary` semantics key and opens a view that lists them (the shared `BlockSheetHost`, unless the screen has its own block view); a block listed in place needs no extra tap. `assertLayoutInvariants` fails on a `BlockSummary` without a click action and on plain text equal to one of the `exerciseNames` passed to it.
- A scroll-edge fade (`fadeOverflowToBackground`) ends only over a container that is transparent on the same `TonalBackground`: no tinted header and no opaque pinned surface at the boundary. A screen on one colour, such as the run screen, uses `fadeOverflowToColor` with the colour of the current frame. A faded container with a text field adds `keepCursorClearOfFades` after its `verticalScroll`, and a field that is higher than the viewport takes `followCursor` and `plainSemantics` of `rememberLimitedInput`, so the line with the cursor never stops under the fade (#722).
- Every screen has loading, empty and error states.

## Forbidden (vibecoding artifacts)

- hardcoded gradients and gradient text. Only the hero card and `TonalBackground` from scheme roles are allowed;
- inverse black and white selected fills;
- a text line instead of structure: dosage, parameters and statuses glued into supporting text;
- numbers without units and with "×", "/", ":";
- a flat `surface` across the whole screen with text on top and empty space below;
- everything in identical cards with shadows, a card inside a card;
- equal spacing and radii without hierarchy;
- neon, glow, glassmorphism, 3D blobs;
- emoji and Unicode symbols (arrows, "·", "×", "−", "•", checkmarks) instead of icons, chips and layout; enforced by the gate;
- text as pure information with no formatting tools inside; where a process must be shown — animation (`LoadingIndicator`, `LoadingDots`, progress), not text markup; truncation of long text — `fadeOverflow`, not `TextOverflow.Ellipsis`;
- colored strips and dots without meaning;
- faceless texts ("Unlock your potential");
- the same fade everywhere; animation only when functional (phase changes, progress, transitions).
