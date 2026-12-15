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
   * Import from a file: an arrow entering a door, the counterpart of [Logout] on the export row.
   * Material Icons "login", 24 px, filled variant. Source: google/material-design-icons,
   * src/action/login/materialicons/24px.svg (Apache 2.0). The door frame spans y 3 to 21, matching
   * the export glyph, and is expressed with absolute commands so its bounds are measurable in
   * tests.
   */
  val Login: ImageVector =
    icon(
      "Login",
      "M11,7L9.6,8.4L12.2,11L2,11L2,13L12.2,13L9.6,15.6L11,17L16,12L11,7z" +
        "M20,19L12,19L12,21L20,21C21.1,21 22,20.1 22,19L22,5C22,3.9 21.1,3 20,3" +
        "L12,3L12,5L20,5L20,19z",
    )

  /**
   * Export to a file: an arrow leaving a door, the mirror pair of [Login]. Material Icons "logout",
   * 24 px, filled variant. Source: google/material-design-icons,
   * src/action/logout/materialicons/24px.svg (Apache 2.0). The path is copied verbatim so the arrow
   * points away from the bracket while the import arrow points into it.
   */
  val Logout: ImageVector =
    icon(
      "Logout",
      "M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5z" +
        "M4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z",
    )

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

  /**
   * Appearance row: a paint palette. Material Symbols Sharp, 24 px, filled variant. Source:
   * google/material-design-icons,
   * symbols/android/palette/materialsymbolssharp/palette_fill1_24px.xml (Apache 2.0).
   */
  val Palette: ImageVector =
    symbol(
      "Palette",
      "M480,880Q398,880 325,848.5Q252,817 197.5,762.5Q143,708 111.5,635Q80,562 80,480Q80,397 " +
        "112.5,324Q145,251 200.5,197Q256,143 330,111.5Q404,80 488,80Q568,80 639,107.5Q710,135 " +
        "763.5,183.5Q817,232 848.5,298.5Q880,365 880,442Q880,557 810,618.5Q740,680 640,680L566,680Q557,680 " +
        "553.5,685Q550,690 550,696Q550,708 565,730.5Q580,753 580,782Q580,832 552.5,856Q525,880 " +
        "480,880ZM260,520Q286,520 303,503Q320,486 320,460Q320,434 303,417Q286,400 260,400Q234,400 " +
        "217,417Q200,434 200,460Q200,486 217,503Q234,520 260,520ZM380,360Q406,360 423,343Q440,326 " +
        "440,300Q440,274 423,257Q406,240 380,240Q354,240 337,257Q320,274 320,300Q320,326 337,343Q354,360 " +
        "380,360ZM580,360Q606,360 623,343Q640,326 640,300Q640,274 623,257Q606,240 580,240Q554,240 " +
        "537,257Q520,274 520,300Q520,326 537,343Q554,360 580,360ZM700,520Q726,520 743,503Q760,486 " +
        "760,460Q760,434 743,417Q726,400 700,400Q674,400 657,417Q640,434 640,460Q640,486 657,503Q674,520 " +
        "700,520Z",
    )

  /**
   * Pure black row: a half-filled circle. Material Symbols Sharp, 24 px, filled variant. Source:
   * google/material-design-icons,
   * symbols/android/contrast/materialsymbolssharp/contrast_fill1_24px.xml (Apache 2.0).
   */
  val Contrast: ImageVector =
    symbol(
      "Contrast",
      "M480,880Q397,880 324,848.5Q251,817 197,763Q143,709 111.5,636Q80,563 80,480Q80,397 111.5,324Q143,251 " +
        "197,197Q251,143 324,111.5Q397,80 480,80Q563,80 636,111.5Q709,143 763,197Q817,251 848.5,324Q880,397 " +
        "880,480Q880,563 848.5,636Q817,709 763,763Q709,817 636,848.5Q563,880 480,880ZM520,797Q639,782 " +
        "719.5,692.5Q800,603 800,480Q800,357 719.5,267.5Q639,178 520,163L520,797Z",
    )

  /**
   * Dynamic color row: a paint roller. Material Symbols Sharp, 24 px, filled variant. Source:
   * google/material-design-icons,
   * symbols/android/colorize/materialsymbolssharp/colorize_fill1_24px.xml (Apache 2.0).
   */
  val Colorize: ImageVector =
    symbol(
      "Colorize",
      "M120,840L120,650L478,292L420,236L478,180L554,256L706,104L856,254" +
        "L705,405L781,483L724,540L668,482L310,840L120,840Z" +
        "M200,760L278,760L610,426L534,350L200,682L200,760Z",
    )

  /**
   * Language row: a globe. Material Symbols Sharp, 24 px, filled variant. Source:
   * google/material-design-icons,
   * symbols/android/language/materialsymbolssharp/language_fill1_24px.xml (Apache 2.0).
   */
  val Language: ImageVector =
    symbol(
      "Language",
      "M480,880Q398,880 325,848.5Q252,817 197.5,762.5Q143,708 111.5,635Q80,562 80,480Q80,397 " +
        "111.5,324.5Q143,252 197.5,197.5Q252,143 325,111.5Q398,80 480,80Q563,80 635.5,111.5Q708,143 " +
        "762.5,197.5Q817,252 848.5,324.5Q880,397 880,480Q880,562 848.5,635Q817,708 762.5,762.5Q708,817 " +
        "635.5,848.5Q563,880 480,880ZM480,798Q506,762 525,723Q544,684 556,640L404,640Q416,684 435,723Q454,762 " +
        "480,798ZM376,782Q358,749 344.5,713.5Q331,678 322,640L204,640Q233,690 276.5,727Q320,764 " +
        "376,782ZM584,782Q640,764 683.5,727Q727,690 756,640L638,640Q629,678 615.5,713.5Q602,749 " +
        "584,782ZM170,560L306,560Q303,540 301.5,520.5Q300,501 300,480Q300,459 301.5,439.5Q303,420 " +
        "306,400L170,400Q165,420 162.5,439.5Q160,459 160,480Q160,501 162.5,520.5Q165,540 " +
        "170,560ZM386,560L574,560Q577,540 578.5,520.5Q580,501 580,480Q580,459 578.5,439.5Q577,420 " +
        "574,400L386,400Q383,420 381.5,439.5Q380,459 380,480Q380,501 381.5,520.5Q383,540 " +
        "386,560ZM654,560L790,560Q795,540 797.5,520.5Q800,501 800,480Q800,459 797.5,439.5Q795,420 " +
        "790,400L654,400Q657,420 658.5,439.5Q660,459 660,480Q660,501 658.5,520.5Q657,540 " +
        "654,560ZM638,320L756,320Q727,270 683.5,233Q640,196 584,178Q602,211 615.5,246.5Q629,282 " +
        "638,320ZM404,320L556,320Q544,276 525,237Q506,198 480,162Q454,198 435,237Q416,276 " +
        "404,320ZM204,320L322,320Q331,282 344.5,246.5Q358,211 376,178Q320,196 276.5,233Q233,270 204,320Z",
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
