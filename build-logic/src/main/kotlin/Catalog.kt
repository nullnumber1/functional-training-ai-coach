import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension

internal val Project.libs: VersionCatalog
  get() = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")

internal fun VersionCatalog.version(alias: String): String =
  findVersion(alias).get().requiredVersion

internal fun VersionCatalog.lib(alias: String) = findLibrary(alias).get()

internal fun VersionCatalog.bundle(alias: String) = findBundle(alias).get()

/** Base package for namespaces: `:core:timer` -> `com.nullnumber1.aifit.core.timer`. */
internal fun Project.moduleNamespace(): String =
  "com.nullnumber1.aifit." + path.removePrefix(":").replace(':', '.')
