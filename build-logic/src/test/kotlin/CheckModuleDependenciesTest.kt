import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.testfixtures.ProjectBuilder

class CheckModuleDependenciesTest {

  private data class Edge(val from: String, val to: String, val reason: String?)

  private data class Projects(val a: Project, val b: Project, val coreX: Project)

  @Test
  fun `allowed edges report no violation`() {
    assertEdges(
      Edge(":app", ":features:workout", null),
      Edge(":features:workout", ":core:data", null),
      Edge(":core:ui", ":core:model", null),
      Edge(":features:workout:impl", ":features:workout", null),
      Edge(":features:workout", ":features:workout", null),
    )
  }

  @Test
  fun `a feature cannot depend on another feature`() {
    val reason = "Features don't depend on other features."
    assertEdges(
      Edge(":features:workout", ":features:history", reason),
      Edge(":features:workout:impl", ":features:history:api", reason),
    )
  }

  @Test
  fun `only app can depend on a feature`() {
    val reason = "Only :app depends on features."
    assertEdges(
      Edge(":core:data", ":features:workout", reason),
      Edge(":widget", ":features:summary", reason),
    )
  }

  @Test
  fun `nothing can depend on app`() {
    val reason = "Nothing depends on :app."
    assertEdges(Edge(":features:workout", ":app", reason), Edge(":core:ui", ":app", reason))
  }

  @Test
  fun `adding a feature dependency to a feature fails at configuration`() {
    val projects = newProjects()
    projects.a.pluginManager.apply("java-library")
    checkModuleDependencies(projects.a)

    val failure =
      assertFailsWith<GradleException> {
        projects.a.dependencies.add("implementation", projects.a.project(projects.b.path))
      }
    assertTrue(
      ":features:a must not depend on :features:b" in failure.message.orEmpty(),
      failure.message,
    )
  }

  @Test
  fun `adding a core dependency to a feature is allowed`() {
    val projects = newProjects()
    projects.a.pluginManager.apply("java-library")
    checkModuleDependencies(projects.a)

    projects.a.dependencies.add("implementation", projects.a.project(projects.coreX.path))
    val added = projects.a.configurations.getByName("implementation").dependencies.single()
    assertEquals(":core:x", (added as ProjectDependency).path)
  }

  private fun assertEdges(vararg edges: Edge) {
    edges.forEach { edge ->
      assertEquals(edge.reason, violation(edge.from, edge.to), "${edge.from} -> ${edge.to}")
    }
  }

  private fun newProjects(): Projects {
    val root = ProjectBuilder.builder().build()
    val features = child(root, "features")
    val core = child(root, "core")
    return Projects(child(features, "a"), child(features, "b"), child(core, "x"))
  }

  private fun child(parent: Project, name: String) =
    ProjectBuilder.builder().withParent(parent).withName(name).build()
}
