package com.nullnumber1.aifit.detektrules

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import dev.detekt.api.RuleSet
import dev.detekt.api.RuleSetId
import dev.detekt.api.RuleSetProvider
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.psiUtil.getStrictParentOfType

private const val CORE_UI_PACKAGE = "com.nullnumber1.aifit.core.ui"
private val TEXT_CALLS = setOf("Text", "BasicText")
private val TEXT_PARAMETERS = setOf("text", "label", "title", "contentDescription")
private val TEST_PATH = Regex("""/(?:test|testFixtures|androidTest|commonTest|jvmTest)/""")
private val FORMAT_ONLY = Regex("""^(?:%[0-9$]*(?:\.[0-9]+)?[a-zA-Z%])+$""")
private val EXEMPT_ANNOTATIONS = setOf("Preview", "Test")
private const val MESSAGE = "Visible UI text must come from string resources (use stringResource)."

/**
 * Reports string literals passed as visible text to Compose calls: the positional or `text`
 * argument of `Text`/`BasicText`, and the `text`, `label`, `title` or `contentDescription` argument
 * of a composable from `core/ui`. Previews, tests and test fixtures are design-time samples, and
 * digit/punctuation-only or format-token literals are not translatable text, so all are exempt.
 */
class NoHardcodedUiText(config: Config) :
  Rule(config, "Reports string literals passed as Compose text arguments.") {

  private var coreUiNames: Set<String> = emptySet()
  private var inCoreUiPackage = false
  private var skipFile = false

  override fun preVisit(root: KtFile) {
    skipFile = TEST_PATH.containsMatchIn(root.virtualFile?.path.orEmpty())
    coreUiNames =
      root.importDirectives
        .mapNotNull { it.importedFqName?.asString() }
        .filter { it.startsWith("$CORE_UI_PACKAGE.") && !it.endsWith(".*") }
        .map { it.substringAfterLast('.') }
        .toSet()
    inCoreUiPackage = root.packageFqName.asString().startsWith(CORE_UI_PACKAGE)
  }

  override fun visitCallExpression(expression: KtCallExpression) {
    super.visitCallExpression(expression)
    if (skipFile || expression.isInTestOrPreview()) return

    val name = expression.calleeExpression?.text ?: return
    val isTextCall = name in TEXT_CALLS
    val isCoreUiCall =
      name in coreUiNames || (inCoreUiPackage && name.firstOrNull()?.let { it in 'A'..'Z' } == true)
    if (!isTextCall && !isCoreUiCall) return

    if (isTextCall) {
      expression.valueArguments
        .firstOrNull { it.getArgumentName() == null }
        ?.getArgumentExpression()
        ?.let(::reportIfLiteral)
    }
    expression.valueArguments.forEach { argument ->
      if (argument.getArgumentName()?.text in TEXT_PARAMETERS) {
        argument.getArgumentExpression()?.let(::reportIfLiteral)
      }
    }
  }

  private fun KtCallExpression.isInTestOrPreview(): Boolean =
    getStrictParentOfType<KtNamedFunction>()?.annotationEntries?.any { entry ->
      entry.typeReference?.text?.substringAfterLast('.') in EXEMPT_ANNOTATIONS
    } == true

  private fun reportIfLiteral(value: KtExpression) {
    val literal = value.literalText() ?: return
    if (literal.any { it.isLetter() } && !FORMAT_ONLY.matches(literal)) {
      report(Finding(Entity.from(value), MESSAGE))
    }
  }

  private fun KtExpression.literalText(): String? {
    if (this !is KtStringTemplateExpression || hasInterpolation()) return null
    val entries = entries
    if (entries.isEmpty() || entries.any { it !is KtLiteralStringTemplateEntry }) return null
    return entries.joinToString("") { it.text }
  }
}

/** Loaded through `META-INF/services/dev.detekt.api.RuleSetProvider` by the detekt plugin. */
class UiTextRuleSetProvider : RuleSetProvider {
  override val ruleSetId: RuleSetId = RuleSetId("ui-text")

  override fun instance(): RuleSet = RuleSet(ruleSetId, listOf(::NoHardcodedUiText))
}
