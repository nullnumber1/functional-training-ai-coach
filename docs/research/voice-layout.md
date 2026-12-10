# Voice layout: analysis and comparison with the app screens (#195)

Source: github.com/PaulWoitaschek/Voice, `main` branch as of 06.12.2026. Eight screenshots from `fastlane/metadata/android/en-US/images/phoneScreenshots/` and the sources of `core/ui` and `features/*` were reviewed. Voice is distributed under the GPL, so we take techniques, not code. The decisions from this analysis are recorded in `DESIGN.md`, section "Hierarchy, color, typography".

## 1. Techniques from Voice

| # | Technique | Where in Voice | Decision |
|---|---|---|---|
| 1 | **Seed becomes primary at full saturation.** `dynamicColorScheme(primary = seed, style = TonalSpot, SPEC_2025)`; secondary and tertiary are derived as in Android from wallpaper colors | `core/ui/VoiceTheme.kt` (`themeColorScheme`) | **Take.** This is why the palette is beige: `seedColor` is passed into TonalSpot, which lowers primary chroma to ~36. The brand `#E5481E` becomes brick-beige. #192 |
| 2 | Palette selection: 6 seed colors + Dynamic, smooth scheme transition (`animateColorScheme`) | `ThemeColorScheme.kt`, `VoiceTheme.kt` | **Take** (#192). Palettes are shown as swatches, not as a list |
| 3 | **Content typeface.** "Words from the book" (title, author, chapters, section headings) are set in variable Literata with optical sizing in all display/headline/titleLarge styles and their *Emphasized* variants. The UI stays on Roboto | `VoiceTypography.kt` | **Take the technique, use our own font**: Roboto Flex (variable: weight, width, optical size; OFL). Workout, block and exercise names, screen and section headings are content |
| 4 | Tonal screen background: soft spots of `primary`/`tertiary`/`secondaryContainer` (α 0.85 in light, 0.35 in dark), slow drift; disabled in "pure black" | `AuroraBackground.kt` | **Take, static.** No stars or drift except on the performance screen during rest |
| 5 | Hero "Continue listening" card: primaryContainer→tertiaryContainer gradient, large cover, progress with labels "72% of book · 4:03:15 left", shaped play button (MaterialShapes) | library screen, `BookBar.kt`, `PlayButton.kt` | **Take**: "workout of the day" on Today |
| 6 | Greeting heading "Good morning" (content typeface) + context "3 books in progress" | library | **Take**: "Good evening" + "2 workouts this week" |
| 7 | Section heading + counter badge ("Current 2") | library | **Take** |
| 8 | List row: thumbnail, title in content typeface, one caption line, thin progress, small number on the right | library | **Take** for history and catalog. Instead of a thumbnail — a `ShapedIcon` of the workout type |
| 9 | `ShapedIcon`: icon in a `RoundedPolygon` container from `MaterialShapes`, color by meaning (heart, hexagon, "cookie") | `ShapedIcon.kt`, bookmarks, settings | **Take**: the anchor of every row and every event |
| 10 | Player: the whole screen is recolored (cover colors), segmented progress by chapters with labels, chapter pill with prev/next buttons, wave progress, "Back to 06:43" pill, large morph button, floating toolbar | `playbackScreen/view/*` | **Take for the performance screen**: background by phase (already present), segmented progress by blocks, current-block pill, floating toolbar (already in DESIGN) |
| 11 | View switcher — a pair of buttons with a counter ("Bookmarks 4 / History") | bookmarks | **Take** (history: "Workouts / Progress") |
| 12 | Filter chips with icon and counter ("Notes 1", "Favorites 1") | bookmarks | **Take** (catalog, history) |
| 13 | Current list item filled with primary ("You are here") | bookmarks | **Take**: current block and exercise on preview and performance |
| 14 | Event timeline: time on the left, icon node on a vertical line, node color by type, position as a tonal chip; groups "This morning / Last night" in islands | `BookmarkScreen.kt` (History) | **Take**: workout card in history, results |
| 15 | Accent island: an important settings section on `primaryContainer` with a heading in the content typeface; visual theme choice as a mini screen preview; palette swatches as quarter-circles with a checkmark in a shape | settings | **Take** |
| 16 | Onboarding: icon in a large MaterialShapes figure on a tonal background, centered displaySmall heading in the content typeface, centered text, input field, full-width pill button with an arrow | `OnboardingScaffold.kt` | **Take** |
| 17 | `Entrance`: when a section screen opens, elements appear in sequence (80 ms step, 40 dp, EaseOutBack), respecting "animations disabled" | `Entrance.kt`, `AnimationsEnabled.kt` | **Take** |
| 18 | `RollingText` / `MarqueeText`: digits roll when changed, long names scroll | `playbackScreen/view` | **Take RollingText** for timer and rep counters; no marquee |
| 19 | Confetti, "beating heart", dream stars | `Confetti.kt`, `BeatingHeart.kt` | **Do not take**, except one functional moment: workout completion (decision pending under #195) |
| 20 | Colors from the cover (`CoverTheme`) | `CoverTheme.kt` | **Do not take**: there are no covers. The analogue is color by timer phase |

## 2. App screens versus Voice

Roborazzi screenshots on `main` as of 06.12.

| Screen | What is visible now | What is missing (numbers from the table above) |
|---|---|---|
| **Today** (`today_ready`) | Heading, name, "45 min" and three lines "Warm-up · Flow · 3 exercises" on an empty background; a button at the bottom. Three quarters of the screen is empty, the main object is not highlighted | Hero card (5), greeting and context (6), tiles "45 min · 3 blocks · 9 exercises", blocks as `ShapedIcon` + caption (9), tonal background (4) |
| **Check-in** | Black inverted choice segments: on a warm background they look alien and dominate everything else. Body-zone chips barely differ from the background, the selected one is pale pink | Selected state on `primary`/`secondaryContainer` with a checkmark; anchor icons for sections (9), section headings in the content typeface (3) |
| **Preview** | Rationale is text on an almost invisible backing; dosage "3 × 8" in gray; blocks differ only by a colored title line | Dosage chips and timer tiles (#191), `ShapedIcon` of the block type, rationale in an accent island with an icon (15), current/locked block fill (13) |
| **Set log** | Table "60 × 5", "— × 12"; actual differs from planned only by color | Units ("60 kg · 5 reps"); actual in bold primary, plan in a small line above it; completed set — a row fill, not just a checkmark |
| **Results** | Slider "How hard was it?" + "8 / 10" small on the right; Easy/OK/Hard are shapeless drops; an input field | Large rating tile with a scale caption; workout summary tiles (time, sets, tonnage) at the top; blocks with `ShapedIcon` |
| **History** (PR #189) | Status set in a digital font larger than the name | Status badge, `ShapedIcon` of the type, counter in the month heading (7), weekly progress line |
| **All screens** | Flat peach-toned `surface`; small `onSurfaceVariant` on `surfaceContainer`; one font for everything | Tonal background (4), content typeface (3), contrast rules |

## 3. Contrast

The `onSurfaceVariant` + `surfaceContainer` pair in our TonalSpot scheme gives about 4.6:1, i.e. barely at AA. At `labelSmall`/`bodySmall` the text reads poorly: the caption "3 × 8 · Suggested by the coach" is set that way. Decisions:

- primary at full saturation (technique 1);
- small text (`bodySmall`, `labelSmall`, `labelMedium`) only `onSurface` or on the on-color of its own container;
- a unit test of contrast for all role pairs for every palette and mode (see `DESIGN.md`).
