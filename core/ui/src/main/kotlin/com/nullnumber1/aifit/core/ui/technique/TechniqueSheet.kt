package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.AssetImage
import com.nullnumber1.aifit.core.ui.component.SheetSnackbarHost
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme

private const val IMAGE_WIDTH_TOKENS = 2

/** Test hook: the sheet's vertical scroller, distinct from the image carousel's horizontal one. */
const val TECHNIQUE_SCROLL_TAG = "technique_scroll"

/** Test hook for the Edit button's icon, so its gap to the label can be measured. */
const val TECHNIQUE_EDIT_ICON_TAG = "technique_edit_icon"

/**
 * Secondary choice shared by every feature that shows an exercise: the technique of one position
 * opens as a modal bottom sheet. [onEdit] is present when the caller can return to its editor.
 */
@Composable
fun TechniqueSheet(
  name: String,
  images: List<String>,
  instructions: List<String>,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  doseText: String? = null,
  note: String? = null,
  onEdit: (() -> Unit)? = null,
  nameEnglish: String? = null,
  source: Source? = null,
  snackbarHostState: SnackbarHostState? = null,
) {
  AppModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
    SheetSnackbarHost(snackbarHostState) {
      TechniqueSheetContent(
        name,
        images,
        instructions,
        doseText = doseText,
        note = note,
        onEdit = onEdit,
        nameEnglish = nameEnglish,
        source = source,
      )
    }
  }
}

/** Hosts the [TechniqueSheetTarget] a feature holds, so no feature copies the sheet. */
@Composable
fun TechniqueSheetHost(
  target: TechniqueSheetTarget?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  snackbarHostState: SnackbarHostState? = null,
) {
  val open = target ?: return
  TechniqueSheet(
    name = open.content.name,
    images = open.content.images,
    instructions = open.content.instructions,
    doseText = open.doseText,
    note = open.note,
    onEdit = open.onEdit,
    nameEnglish = open.content.nameEnglish,
    source = open.content.source,
    onDismiss = onDismiss,
    modifier = modifier,
    snackbarHostState = snackbarHostState,
  )
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
fun TechniqueSheetContent(
  name: String,
  images: List<String>,
  instructions: List<String>,
  modifier: Modifier = Modifier,
  doseText: String? = null,
  note: String? = null,
  onEdit: (() -> Unit)? = null,
  nameEnglish: String? = null,
  source: Source? = null,
) {
  val uriHandler = LocalUriHandler.current

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .testTag(TECHNIQUE_SCROLL_TAG)
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .sheetBottomInset(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(
      name,
      style =
        MaterialTheme.typography.titleLarge.copy(
          lineBreak = LineBreak.Paragraph,
          hyphens = Hyphens.Auto,
        ),
      modifier = Modifier.semantics { heading() },
    )
    // The English name is a separate line, not a separator inside the headline. bodySmall uses
    // onSurface rather than onSurfaceVariant (DESIGN.md, color and contrast).
    if (!nameEnglish.isNullOrEmpty() && nameEnglish != name) {
      Text(
        nameEnglish,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
    if (images.isNotEmpty()) {
      HorizontalMultiBrowseCarousel(
        state = rememberCarouselState { images.size },
        preferredItemWidth = AppTheme.sizes.emptyStateIcon * IMAGE_WIDTH_TOKENS,
        itemSpacing = AppTheme.spacing.s,
        modifier = Modifier.fillMaxWidth(),
      ) { index ->
        val imageLabel = stringResource(R.string.technique_image, index + 1)
        // The placeholder has no painter, so the description lives on the carousel item: it is
        // announced both before and after the bundled bitmap is decoded.
        Box(
          Modifier.height(AppTheme.sizes.emptyStateIcon * IMAGE_WIDTH_TOKENS).semantics(
            mergeDescendants = true,
          ) {
            contentDescription = imageLabel
          },
        ) {
          AssetImage(
            path = images[index],
            contentDescription = null,
            modifier =
              Modifier.fillMaxWidth().height(AppTheme.sizes.emptyStateIcon * IMAGE_WIDTH_TOKENS),
          )
        }
      }
    }
    if (doseText != null) {
      Text(doseText, style = MaterialTheme.typography.labelLarge)
    }
    instructions.forEachIndexed { index, step ->
      Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
        // Both lines share their first baseline: a larger numeral must not sit lower than the step.
        Text(
          (index + 1).toString(),
          style = AppTheme.numerals.metric,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.alignBy(FirstBaseline),
        )
        Text(
          step,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f).alignBy(FirstBaseline),
        )
      }
    }
    // Attribution is only for local steps. Label and value are separate elements; the title is a
    // link to the source, not text decorated with a colon or other markup symbols.
    if (source != null) {
      // Label and value wrap as whole elements; a narrow column must not squeeze either into
      // a break inside a word.
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        Text(
          stringResource(R.string.technique_source),
          style = MaterialTheme.typography.bodySmall,
        )
        val sourceStyle =
          MaterialTheme.typography.bodySmall.copy(
            lineBreak = LineBreak.Paragraph,
            hyphens = Hyphens.Auto,
          )
        if (source.url.isNotBlank()) {
          Text(
            source.title,
            style = sourceStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
              Modifier.heightIn(min = AppTheme.sizes.touchTarget)
                .clickable { uriHandler.openUri(source.url) }
                .semantics { role = Role.Button },
          )
        } else {
          Text(source.title, style = sourceStyle)
        }
      }
      if (source.mode == TextMode.CC_BY_SA) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        ) {
          Text(
            stringResource(R.string.technique_license),
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            stringResource(R.string.technique_license_cc_by_sa),
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    }
    if (note != null) {
      Text(note, style = MaterialTheme.typography.bodyLarge)
    }
    if (instructions.isEmpty() && note == null) {
      Text(
        stringResource(R.string.technique_empty),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (onEdit != null) {
      Button(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget),
      ) {
        Icon(
          Icons.Default.Edit,
          contentDescription = null,
          modifier = Modifier.testTag(TECHNIQUE_EDIT_ICON_TAG),
        )
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(R.string.technique_edit))
      }
    }
  }
}

private val sampleTechniqueSteps =
  listOf("Brace your core before the descent.", "Descend until your hips break parallel.")
private val sampleTechniqueImages = listOf("missing.png")

@Preview(name = "Technique modal sheet")
@Composable
private fun TechniqueModalPreview() {
  AppTheme {
    TechniqueSheet(
      "Back squat",
      sampleTechniqueImages,
      sampleTechniqueSteps,
      doseText = "4 sets, 6 reps",
      onEdit = {},
      onDismiss = {},
    )
  }
}

@Preview(name = "Technique sheet with image")
@Composable
private fun TechniqueWithImagePreview() {
  AppTheme {
    Surface {
      TechniqueSheetContent("Back squat", sampleTechniqueImages, sampleTechniqueSteps)
    }
  }
}

@Preview(name = "Technique sheet without image but with note")
@Composable
private fun TechniqueWithoutImagePreview() {
  AppTheme {
    Surface {
      TechniqueSheetContent(
        "Air bike",
        emptyList(),
        emptyList(),
        doseText = "12 cal",
        note = "Minute 2, steady pace",
        onEdit = {},
      )
    }
  }
}

@Preview(name = "Technique sheet without description")
@Composable
private fun TechniqueEmptyPreview() {
  AppTheme { Surface { TechniqueSheetContent("New movement", emptyList(), emptyList()) } }
}

@Preview(name = "Technique host")
@Composable
private fun TechniqueHostPreview() {
  AppTheme {
    Surface {
      TechniqueSheetHost(
        target =
          TechniqueSheetTarget(
            techniqueContent(null, "New movement"),
            note = "Keep your back flat",
          ),
        onDismiss = {},
      )
    }
  }
}
