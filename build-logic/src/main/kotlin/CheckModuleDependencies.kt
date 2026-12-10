import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency

/**
 * Module graph rules, enforced at configuration time:
 * - only `:app` depends on features;
 * - features never depend on other features;
 * - `:core:*` never depends on features or `:app`.
 */
fun checkModuleDependencies(target: Project) {
  val from = target.path
  target.configurations.configureEach {
    dependencies.withType(ProjectDependency::class.java).configureEach {
      violation(from, path)?.let { throw GradleException("$from must not depend on $path. $it") }
    }
  }
}

/** Reason why [from] may not depend on [to], or null when the edge is allowed. */
internal fun violation(from: String, to: String): String? {
  val toFeature = to.feature()
  return when {
    to == from -> null
    to == ":app" -> "Nothing depends on :app."
    from == ":app" -> null
    toFeature != null && from.feature() == null -> "Only :app depends on features."
    toFeature != null && toFeature != from.feature() -> "Features don't depend on other features."
    else -> null
  }
}

private fun String.feature(): String? {
  val segments = removePrefix(":").split(":")
  return if (segments.size >= 2 && segments.first() == "features") segments[1] else null
}
