/**
 * Pure rule behind `repoGuardCheck`: a module whose build script applies no `aifit.*` plugin skips
 * `checkModuleDependencies` entirely, so its edges are never checked. Kept free of Gradle and git
 * so it is unit-tested directly. The root build script and the `build-logic` directory are not
 * modules.
 */
object ModulePluginRules {
  private val pluginsBlock = Regex("""plugins\s*\{([^}]*)\}""")
  private val aifitPlugin = Regex("""id\s*\(\s*"aifit\.""")

  /** Paths of module build scripts that apply no `aifit.*` plugin. */
  fun modulesWithoutAifitPlugin(buildFiles: Map<String, String>): List<String> =
    buildFiles
      .filterKeys { path ->
        path != "build.gradle.kts" && path != "build-logic" && !path.startsWith("build-logic/")
      }
      .filter { (_, text) ->
        pluginsBlock.findAll(text).none { aifitPlugin.containsMatchIn(it.groupValues[1]) }
      }
      .keys
      .toList()
}
