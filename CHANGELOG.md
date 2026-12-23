# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.2.0] - 2026-12-23

### Added

- Places: several training places, each with a type, its own equipment and an optional location (current position, search or a pin on a map). The check-in asks for the place and for the equipment you bring along.
- Places: a free-text note about the equipment and limits of a place, passed to the AI.
- Weather: for an outdoor place with a location, generation takes the hourly forecast into account.
- Running: start a run from Today without generating a workout, or let the AI suggest one.
- Catalog: outdoor running, treadmill and outdoor-park exercises, and alternative equipment for one exercise.
- Voice debrief: after a workout, say or type what you did. The AI fills in the results, asks up to three follow-up questions and shows a table to review and edit. Without a network or a key the debrief is saved and processed later.
- History detail shows the follow-up questions and answers of the debrief.
- "With a partner" at check-in allows partner exercises. Without it they are not generated.
- Training frequency: any number of workouts per week from 1 to 7.
- Run screen: swipe between the exercises of the current block, and skip rest in the app.
- Every exercise opens its technique and every block opens its exercises, on every screen.
- Today: the workout card and each block open the workout preview, also during a workout.
- Progress: running distance by week, pace, results of repeated runs and attendance by place.
- Rework can be cancelled while it is running.
- Onboarding shows the progress of the speech model download.

### Changed

- Nothing is logged during a workout any more. The run screen shows the plan with a Rest button, and the debrief collects the results.
- AI prompt v10: aware of the place, its equipment and the weather; workout text in the app language; relative dates and a shorter coach note.
- The timer notification is shown on the lock screen with its controls.
- The speech model downloads in the background, with a progress notification and Cancel. Without a connection it waits and can be cancelled.
- History: Workouts and Progress switch in place, without a back arrow.
- Today has a proper empty state when there is no workout.
- Only one workout can be in progress. Finish or cancel it before you start another one.
- In landscape and other low windows the buttons scroll with the content instead of covering it. The summary is an exception: in landscape with the keyboard open its button is visible, but the note is not.
- Scrolled content fades out under the headers instead of ending at a hard edge.
- The run screen says "Paused" while the timer is paused.
- Empty and error screens have an icon.
- Export and import include places, custom equipment, carried equipment and debriefs.
- Settings: "Seed" is now "About you and your goals".

### Fixed

- Time left counted calorie and distance exercises as zero, so it barely moved after the warm-up.
- Leaving the workout screen reset the round counter.
- A double tap on "Next block" counted a round in the next AMRAP before its timer started.
- Today showed an unfinished workout of an earlier day as the workout of the day, and kept old dates after midnight.
- Generated titles could contain check-in values such as the energy score.
- Generated workouts were in English in the Russian interface.
- After the microphone was denied for good, Dictate offered no way to the system settings.
- The speech model download did not check the free space first.
- The 2x2 widget cut the title and hid the blocks, and its chips ignored the app palette.
- The widget kept the old language, font size and number of days since the last workout until something else refreshed it.
- The launcher showed "Can't load widget" until the first update of a new widget.
- A failed generation on Today hid the check-in, and only Retry led out of it.
- Long AI answers could be cut off by the output limit. The limit is now 8192 tokens.
- Rework always failed when a completed block had an exercise that needs missing equipment.
- The coach journal skipped new workouts after a workout was deleted from the history.
- A finished For Time block showed 0 seconds instead of its time.
- A device that could not play the timer sound could crash the workout screen.
- Letters typed in "What should change?" could be reordered or lost.
- Typing in the middle of a text at its length limit deleted the end of the text.
- Back in the exercise picker dropped the changes made in the exercise editor.
- Exercises lost the search text and the filters when the system closed the app in the background.
- Two exercises tapped together opened two cards.
- The filters of Exercises showed a "0" badge and an active Clear button with nothing selected.
- The exercise picker, the exercise editor, Progress and the history showed English exercise names in the Russian interface, and the picker did not find Russian names.
- The interval of an EMOM block read "per side" instead of "per round" in the Russian interface.
- Screen readers got no name for the Base URL and Model fields and could not move the cursor in the exercise search.
- Exercise detail showed raw muscle keys.
- Cancel and confirm buttons of destructive dialogs were hard to tell apart.
- Long content could end under the navigation bar, and long Russian words broke in the middle at large font sizes.

## [0.1.1] - 2026-12-11

### Added

- Baseline profile for a faster start of the app.

### Changed

- AI prompt v4: the coach context contains the number of days since the last workout, and the prompt weighs the dates in the history.

## [0.1.0] - 2026-12-10

### Added

- AI-generated workouts from a check-in, history and equipment, with a JSON schema and validation.
- Warm-up, strength, metcon and mobility blocks with built-in work and rest timers.
- Exercise catalog with technique notes and movements confirmed before they join the catalog.
- Workout history with plan versus actual, feedback, working weight and volume charts.
- Offline Russian voice notes and English and Russian interface.
- Home screen widget and single-file JSON export and import.
- Signed release APKs for download from GitHub Releases.
