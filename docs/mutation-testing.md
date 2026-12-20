# Mutation testing

Nightly mutation testing checks whether the unit tests of the pure JVM modules really fail when the logic changes. PIT injects small changes (mutants) into the main sources and runs the module's tests against each one; a mutant that no test catches survives.

- **Workflow.** `.github/workflows/nightly-mutation.yml` runs nightly at 23:17 UTC, on demand, and on pull requests that change the workflow or its convention plugin. A job is bounded to 45 minutes.
- **Modules.** `:core:model` and `:core:timer` only. PIT mutates just the module's own package, with two threads and `kotlin.jvm.internal` in `avoidCallsTo`.
- **Reports.** Each module writes HTML and XML to `<module>/build/reports/pitest`. The workflow uploads both directories as the `pitest-reports` artifact (14 days) and writes the mutation score and the number of surviving mutants per module to the job summary.
- **Not a gate.** No mutation threshold is configured, so the job reports a score but never fails on it. The PR gate (`testDebugUnitTest`, `verifyRoborazziDebug`, `detekt`) does not run PIT.
