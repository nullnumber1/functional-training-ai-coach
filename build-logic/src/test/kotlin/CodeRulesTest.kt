import kotlin.test.Test
import kotlin.test.assertEquals

class CodeRulesTest {

  private fun prod(code: String) = CodeRules.scanSource(code.trimIndent(), production = true)

  private fun test(code: String) = CodeRules.scanSource(code.trimIndent(), production = false)

  private fun lines(violations: List<CodeRules.Violation>) = violations.map { it.line }.distinct()

  @Test
  fun `forbidden calls are caught in every source set`() {
    val code =
      """
      Thread.sleep(10)
      GlobalScope.launch { }
      val c = Channel<Int>(Channel.UNLIMITED)
      val d = Channel<Int>(UNLIMITED)
      """
    assertEquals(listOf(1, 2, 3, 4), lines(prod(code)))
    assertEquals(listOf(1, 2, 3, 4), lines(test(code)))
  }

  @Test
  fun `runBlocking and console output are caught in production only`() {
    val code =
      """
      fun main() = runBlocking { }
      println("x")
      print(1)
      System.out.write(1)
      kotlinx.coroutines.runBlocking { }
      """
    assertEquals(listOf(1, 2, 3, 4, 5), lines(prod(code)))
    assertEquals(emptyList(), test(code))
  }

  @Test
  fun `forbidden words in comments, strings and other names are ignored`() {
    val code =
      """
      // Thread.sleep(10) and GlobalScope in a comment
      val s = "runBlocking println(x) UNLIMITED"
      logger.print("ok")
      val unlimitedPlan = 1
      """
    assertEquals(emptyList(), prod(code))
  }

  @Test
  fun `a button with its own icon and text is caught in production only`() {
    val code =
      """
      Button(onClick = onSave, enabled = ready) {
        Icon(Icons.Default.Check, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Save")
      }
      OutlinedButton(onClick = {}, content = { Icon(add, null); Text("Add") })
      FilledTonalButton({}) {
        if (icon != null) Icon(icon, null)
        Text("Open")
      }
      ElevatedButton(onClick = {}) { Icon(add, null); Text("Add") }
      TextButton(
        onClick = {},
      )
      {
        Row { Icon(add, null); Text("Add") }
      }
      """
    val found = prod(code)
    assertEquals(listOf(1, 6, 7, 11, 12), lines(found))
    assertEquals(
      setOf("a button with its own Icon and Text; use ButtonIconLabel"),
      found.map { it.message }.toSet(),
    )
    assertEquals(emptyList(), test(code))
  }

  @Test
  fun `a button with the shared label, one part or neighbours of its own passes`() {
    val code =
      """
      Button(onClick = onSave) { ButtonIconLabel(Icons.Default.Check, "Save") }
      Button(onClick = onSave) { Text("Save") }
      IconButton(onClick = onBack) { Icon(back, null); Text("Back") }
      Icon(add, null)
      Button(onClick = {}) { Text("Add") }
      Icon(add, null)
      Button(onClick = {}) { Text("Icon(add, null)") } // Icon(add, null)
      @Composable private fun Button(label: String) { Icon(add, null); Text(label) }
      """
    assertEquals(emptyList(), prod(code))
  }

  @Test
  fun `documentation addresses are caught in production code and resources`() {
    val code =
      """
      val a = "https://example.com/v1"
      val b = "192.0.2.10"
      val c = "198.51.100.7"
      val d = "203.0.113.1"
      // see https://example.com in a comment
      val e = "https://api.example.org"
      """
    val found = prod(code)
    assertEquals(listOf(1, 2, 3, 4, 6), lines(found))
    assertEquals(
      setOf("documentation address outside tests (example.com, RFC 5737)"),
      found.map { it.message }.toSet(),
    )
    assertEquals(emptyList(), test(code))
    val resource = CodeRules.scanResource("<a>\n<b>http://example.net</b>\n</a>")
    assertEquals(listOf(2), lines(resource))
    assertEquals(
      listOf("documentation address outside tests (example.com, RFC 5737)"),
      resource.map { it.message },
    )
  }

  @Test
  fun `suppression on an expression with a reason passes`() {
    val code =
      """
      val x =
        // The value is a protocol constant.
        @Suppress("MagicNumber") 42
      try { run() } catch (
        // Failure boundary.
        @Suppress("TooGenericExceptionCaught") e: Exception,
      ) {}
      // Erased generic at the call boundary.
      call(@Suppress("UNCHECKED_CAST") (value as T))
      """
    assertEquals(emptyList(), prod(code))
  }

  @Test
  fun `suppression on a file or declaration is caught`() {
    val code =
      """
      // The Gradle DSL inspection is intentional at this version.
      @file:Suppress("UnstableApiUsage")
      // This generated DAO has a wide surface.
      @Suppress("TooManyFunctions")
      interface Dao
      // The screen is a single declarative block.
      @Suppress("LongMethod") @Composable
      private fun Screen() {}
      // The platform API is available on the minimum SDK.
      @SuppressLint("NewApi") val x = 1
      """
    val messages = prod(code).map { it.line to it.message.substringBefore(';') }
    assertEquals(
      listOf(
        2 to "file-level suppression",
        4 to "suppression on a declaration",
        7 to "suppression on a declaration",
        10 to "suppression on a declaration",
      ),
      messages,
    )
  }

  @Test
  fun `suppression without a reason is caught`() {
    val code =
      """
      val x =
        @Suppress("MagicNumber") 42
      val y = 1 // a trailing comment of the previous line is not a reason
      val z = @Suppress("MagicNumber") 7
      """
    assertEquals(
      listOf(
        2 to "suppression without a reason comment",
        4 to "suppression without a reason comment",
      ),
      prod(code).map { it.line to it.message },
    )
  }

  @Test
  fun `fully qualified console calls are caught in production but not on loggers`() {
    val code =
      """
      println("x")
      kotlin.io.println("x")
      kotlin.io.print(1)
      logger.print("ok")
      kotlin.io.print (2)
      """
    assertEquals(listOf(1, 2, 3, 5), lines(prod(code)))
    assertEquals(emptyList(), test(code))
  }

  @Test
  fun `qualified and use-site suppressions are caught`() {
    val code =
      """
      // A file-level suppression is never allowed.
      @file:kotlin.Suppress("UnstableApiUsage")
      // This interface has a wide public surface.
      @kotlin.Suppress("TooManyFunctions")
      interface Dao
      // The getter is generated by the compiler.
      @get:Suppress("Unused")
      val x = 1
      // The setter is generated by the compiler.
      @set:kotlin.Suppress("Unused")
      var y = 2
      // The backing field is generated by the compiler.
      @field:Suppress("Unused")
      var z = 3
      // The property is generated by the compiler.
      @property:kotlin.Suppress("Unused")
      val p = 4
      fun f(
        @param:Suppress("UnusedParameter") q: Int,
      ) {}
      """
    val messages = prod(code).map { it.line to it.message.substringBefore(';') }
    assertEquals(
      listOf(
        2 to "file-level suppression",
        4 to "suppression on a declaration",
        7 to "suppression on a declaration",
        10 to "suppression on a declaration",
        13 to "suppression on a declaration",
        16 to "suppression on a declaration",
        19 to "suppression without a reason comment",
      ),
      messages,
    )
  }

  @Test
  fun `a reason must be a non-empty comment directly above the annotation`() {
    val code =
      """
      @Suppress("MagicNumber") // a trailing comment is not a reason
      val a = 1
      // stale reason

      @Suppress("MagicNumber") 42
      // val b = 2
      @Suppress("MagicNumber") 43
      //
      @Suppress("MagicNumber") 44
      // counter = 1
      @Suppress("MagicNumber") 45
      // logger.print("x")
      @Suppress("MagicNumber") 46
      // This value is a protocol constant.
      @Suppress("MagicNumber") 47
      """
    val missing = prod(code).filter { it.message == "suppression without a reason comment" }
    assertEquals(listOf(1, 5, 7, 9, 11, 13), missing.map { it.line })
    assertEquals(false, 15 in lines(prod(code)))
  }

  @Test
  fun `lower-case reasons and prose with parentheses are not commented-out code`() {
    val code =
      """
      val a =
        // for API 26 and above this call is available
        @Suppress("NewApi") 1
      val b =
        // return a typed error when the request is malformed
        @Suppress("MagicNumber") 2
      val c =
        // Kotlin (JVM) erases generics at the call boundary
        @Suppress("UNCHECKED_CAST") 3
      val d =
        // The value is stable across releases
        // for API 26 and later (see the platform docs)
        @Suppress("MagicNumber") 4
      val e =
        // Keep the historical wire format for old clients
        // default = 4
        @Suppress("MagicNumber") 5
      """
    val missing = prod(code).filter { it.message == "suppression without a reason comment" }
    assertEquals(emptyList(), missing.map { it.line })
  }

  @Test
  fun `commented-out code is not a reason even across a comment block`() {
    val code =
      """
      val a =
        // val x = foo()
        @Suppress("MagicNumber") 1
      val b =
        // val y = bar()
        // private val z = baz()
        @Suppress("MagicNumber") 2
      val c =
        // @Composable
        @Suppress("MagicNumber") 3
      """
    val missing = prod(code).filter { it.message == "suppression without a reason comment" }
    assertEquals(listOf(3, 7, 10), missing.map { it.line })
  }
}
