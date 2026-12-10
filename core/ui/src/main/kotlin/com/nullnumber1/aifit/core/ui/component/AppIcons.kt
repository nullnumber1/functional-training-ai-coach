package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Glyphs the core Material icon set lacks. Paths are the Material Symbols shapes (Apache 2.0); the
 * extended icon artifact is not a dependency, so the few icons the design needs live here.
 */
object AppIcons {
  /** Strength block: a dumbbell. */
  val Dumbbell: ImageVector =
    icon(
      "Dumbbell",
      "M20.57,14.86L22,13.43 20.57,12 17,15.57 8.43,7 12,3.43 10.57,2 9.14,3.43 7.71,2 5.57,4.14 " +
        "4.14,2.71 2.71,4.14l1.43,1.43L2,7.71l1.43,1.43L2,10.57 3.43,12 7,8.43 15.57,17 12,20.57 " +
        "13.43,22l1.43,-1.43L16.29,22l2.14,-2.14 1.43,1.43 1.43,-1.43 -1.43,-1.43L22,16.29z",
    )

  /**
   * Warm-up block: a flame. Material Symbols Sharp, 24 px, filled variant. Source:
   * google/material-design-icons, symbols/android/local_fire_department/materialsymbolssharp/
   * local_fire_department_fill1_24px.xml (Apache 2.0).
   */
  val LocalFireDepartment: ImageVector =
    symbol(
      "LocalFireDepartment",
      "M160,560Q160,455 210,373Q260,291 320,235Q380,179 430,149.5Q480,120 480,120L480,252Q480,289 505,310.5 " +
        "Q530,332 561,332Q578,332 593.5,325Q609,318 622,302L640,280Q712,322 756,396.5Q800,471 800,560Q800,648 " +
        "757,720.5Q714,793 644,835Q661,811 670.5,782.5Q680,754 680,722Q680,682 665,646.5Q650,611 622,583L480,444 " +
        "L339,583Q310,612 295,647Q280,682 280,722Q280,754 289.5,782.5Q299,811 316,835Q246,793 203,720.5 " +
        "Q160,648 160,560ZM480,556L565,639Q582,656 591,677Q600,698 600,722Q600,771 565,805.5 " +
        "Q530,840 480,840Q430,840 395,805.5Q360,771 360,722Q360,699 369,677.5Q378,656 395,639L480,556Z",
    )

  /** Metcon block: a lightning bolt. */
  val Bolt: ImageVector = icon("Bolt", "M7,2v11h3v9l7,-12h-4l4,-8z")

  /**
   * Remove an item. The Material Icons "remove" glyph (Apache 2.0); the core icon artifact has no
   * Remove, and a minus reads better than a cross for a deleted plan item.
   */
  val Remove: ImageVector = icon("Remove", "M19,13H5v-2h14v2z")

  /**
   * Mobility block: a seated stretch. Material Symbols Sharp, 24 px. Source:
   * google/material-design-icons,
   * symbols/android/self_improvement/materialsymbolssharp/self_improvement_24px.xml (Apache 2.0).
   */
  val SelfImprovement: ImageVector =
    symbol(
      "SelfImprovement",
      "M272,800Q242,800 221,779Q200,758 200,728Q200,707 212,688.5Q224,670 244,662L400,600L400,510 " +
        "Q346,573 274.5,606.5Q203,640 120,640L120,560Q188,560 243.5,532Q299,504 344,452L398,388 " +
        "Q410,374 426,367Q442,360 460,360L500,360Q518,360 534,367Q550,374 562,388L616,452 " +
        "Q661,504 716.5,532Q772,560 840,560L840,640Q757,640 685.5,606.5Q614,573 560,510L560,600 " +
        "L716,662Q736,670 748,688.5Q760,707 760,728Q760,758 739,779Q718,800 688,800L400,800L400,780 " +
        "Q400,754 417,737Q434,720 460,720L580,720Q589,720 594.5,714.5Q600,709 600,700Q600,691 594.5,685.5 " +
        "Q589,680 580,680L460,680Q418,680 389,709Q360,738 360,780L360,800L272,800Z " +
        "M480,320Q447,320 423.5,296.5Q400,273 400,240Q400,207 423.5,183.5Q447,160 480,160 " +
        "Q513,160 536.5,183.5Q560,207 560,240Q560,273 536.5,296.5Q513,320 480,320Z",
    )

  /** Timer parameters of a block. */
  val Stopwatch: ImageVector =
    icon(
      "Stopwatch",
      "M15,1H9v2h6V1zM11,14h2V8h-2v6zM19.03,7.39l1.42,-1.42c-0.43,-0.51 -0.9,-0.99 -1.41,-1.41" +
        "l-1.42,1.42C16.07,4.74 14.12,4 12,4c-4.97,0 -9,4.03 -9,9s4.02,9 9,9 9,-4.03 9,-9" +
        "c0,-2.12 -0.74,-4.07 -1.97,-5.61zM12,20c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7 " +
        "-3.13,7 -7,7z",
    )

  /** Dictation into a text field: a microphone. */
  val Mic: ImageVector =
    icon(
      "Mic",
      "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z" +
        "M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28" +
        "c3.28,-0.48 6,-3.3 6,-6.72h-1.7z",
    )

  /** Technique hint of the current exercise. Material Symbols "info", 24 px, filled variant. */
  val Info: ImageVector =
    icon(
      "Info",
      "M12,2c-5.51,0 -10,4.49 -10,10s4.49,10 10,10 10,-4.49 10,-10S17.51,2 12,2z" +
        "M11,7h2v2h-2V7zM11,11h2v6h-2v-6z",
    )

  /** Stop an active dictation. Material Symbols "stop", 24 px, filled variant. */
  val Stop: ImageVector =
    icon(
      "Stop",
      "M8,5h8q0.83,0 1.42,0.58Q18,6.17 18,7v10q0,0.83 -0.58,1.42Q16.83,19 16,19H8" +
        "q-0.83,0 -1.42,-0.58Q6,17.83 6,17V7q0,-0.83 0.58,-1.42Q7.17,5 8,5z",
    )

  private fun icon(name: String, path: String): ImageVector = vector(name, path, viewport = 24f)

  /** Material Symbols ship 960-unit paths; Compose scales them into the 24 dp glyph. */
  private fun symbol(name: String, path: String): ImageVector =
    vector(name, path, viewport = SYMBOL_VIEWPORT)

  private fun vector(name: String, path: String, viewport: Float): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = viewport,
        viewportHeight = viewport,
      )
      .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
      .build()

  private const val SYMBOL_VIEWPORT = 960f
}
