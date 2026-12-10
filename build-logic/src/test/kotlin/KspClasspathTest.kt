import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KspClasspathTest {
  private val classes = File("/p/core/data/build/generated/ksp/debug/classes")

  @Test
  fun `the class output of the task never stays on its classpath`() {
    assertFalse(KspClasspath.keep(classes, classes))
    assertFalse(
      KspClasspath.keep(File("/p/core/data/build/generated/ksp/debug/./classes"), classes),
    )
    assertFalse(KspClasspath.keep(File(classes, "com/example/Generated.class"), classes))
  }

  @Test
  fun `libraries and other variants stay on the classpath`() {
    assertTrue(KspClasspath.keep(File("/p/core/model/build/libs/model.jar"), classes))
    assertTrue(KspClasspath.keep(File("/p/core/data/build/generated/ksp/release/classes"), classes))
    assertTrue(KspClasspath.keep(File("/p/core/data/build/generated/ksp/debug/classes2"), classes))
  }

  @Test
  fun `only KSP processing tasks are matched`() {
    val names =
      listOf(
        "kspDebugKotlin",
        "kspDebugUnitTestKotlin",
        "kspReleaseKotlin",
        "kspKotlin",
        "kspDebugKotlinProcessorClasspath",
        "compileDebugKotlin",
      )
    assertEquals(
      listOf("kspDebugKotlin", "kspDebugUnitTestKotlin", "kspReleaseKotlin", "kspKotlin"),
      names.filter(KspClasspath::isKspTaskName),
    )
  }
}
