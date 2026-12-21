import org.gradle.api.tasks.testing.Test

plugins {
  id("aifit.jvm.library")
  id("aifit.mutation")
}

// Deliberate contract changes only: the normal `test` task still compares against the snapshots.
tasks.register<Test>("updateSchemaSnapshot") {
  group = "verification"
  description = "Regenerates the committed JSON schema snapshots for a deliberate contract change."
  val testTask = tasks.named<Test>("test").get()
  testClassesDirs = testTask.testClassesDirs
  classpath = testTask.classpath
  filter { includeTestsMatching("*JsonSchemaTest") }
  systemProperty(
    "aifit.updateSchemaSnapshot",
    layout.projectDirectory.dir("src/test/resources").asFile.absolutePath,
  )
}
