package com.nullnumber1.aifit.acceptance

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.os.PowerManager
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.widget.NextWorkoutWidgetReceiver
import com.nullnumber1.aifit.widget.WidgetDataSource
import com.nullnumber1.aifit.widget.WidgetDataSourceOwner
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

/** One visible view of the drawn widget, in px relative to its cell. */
internal data class PinnedView(
  val name: String,
  val text: String,
  val leaf: Boolean,
  val left: Int,
  val top: Int,
  val right: Int,
  val bottom: Int,
)

/**
 * The context that Glance runs in: the real app, but [beforeLoad] can hold back the reading of the
 * widget state, as a slow disk or a throttled background process does.
 */
internal class SlowWidgetApp(private val app: AifitApp) :
  ContextWrapper(app), WidgetDataSourceOwner {
  @Volatile var beforeLoad: suspend () -> Unit = {}

  override val widgetDataSource: WidgetDataSource = WidgetDataSource {
    beforeLoad()
    app.widgetDataSource.load()
  }

  override fun getApplicationContext(): Context = this

  override fun onPinnedWidgetsChanged() = app.onPinnedWidgetsChanged()
}

/**
 * A widget pinned in a [cell] with a real Glance session of the real app: the app sends the
 * updates, the session runs in its worker, and the views are the ones the app widget service got.
 *
 * WorkManager is a process singleton and is not on the compile classpath of this module, so every
 * widget installs its own instance by reflection.
 */
internal class LivePinnedWidget(private val app: AifitApp, private val cell: DpSize) {
  val context = SlowWidgetApp(app)
  /**
   * Never shut down: Glance holds the session lock of the process until WorkManager answers, so an
   * update of the app that a stopped executor drops would block every later widget.
   */
  private val executor: Executor =
    Executors.newFixedThreadPool(WORK_THREADS) { Thread(it).apply { isDaemon = true } }
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val manager = AppWidgetManager.getInstance(app)
  private val widgetId = nextPinnedId.getAndIncrement()

  init {
    installWorkManager(context, executor)
    val info =
      AppWidgetProviderInfo().apply {
        provider = ComponentName(app, NextWorkoutWidgetReceiver::class.java)
        minWidth = px(cell.width.value)
        minHeight = px(cell.height.value)
      }
    shadowOf(manager).setAlwaysRecreateViewsDuringUpdate(true)
    shadowOf(manager).addBoundWidget(widgetId, info)
    val width = cell.width.value
    val height = cell.height.value
    manager.updateAppWidgetOptions(
      widgetId,
      Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width.toInt())
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width.toInt())
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height.toInt())
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height.toInt())
        putParcelableArrayList(
          AppWidgetManager.OPTION_APPWIDGET_SIZES,
          arrayListOf(SizeF(width, height)),
        )
      },
    )
    announcePin()
  }

  /**
   * The system sends this when a widget is pinned, and Glance learns its receiver only from it: the
   * refreshes of the app start ran without a widget and left an empty list of receivers behind.
   */
  private fun announcePin() {
    app.sendBroadcast(
      Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
        .setComponent(ComponentName(app, NextWorkoutWidgetReceiver::class.java))
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(widgetId)),
    )
    shadowOf(Looper.getMainLooper()).idle()
  }

  /** Starts the session and waits until the widget shows a text that starts [text]. */
  fun start(text: String) {
    val update = scope.async { app.widgetUpdater.updateAll() }
    assertTrue(pumpUntil { update.isCompleted }, "setup: the widget update never returned")
    update.getCompleted()
    assertTrue(
      pumpUntil { texts().any { text.startsWith(it) } },
      "setup: the widget never drew \"$text\", it shows ${texts()}",
    )
    settle()
  }

  /** A narrow cell may show only the first words of [text]. */
  fun assertShows(text: String, after: String) {
    val shown = pumpUntil { texts().any { text.startsWith(it) } }
    assertTrue(shown, "$after: no \"$text\", the widget shows ${texts()}")
  }

  /** Waits for [expected], which another widget drew in a cell of the same size. */
  fun assertDrawn(expected: List<PinnedView>, after: String) {
    pumpUntil { views() == expected }
    assertEquals(expected, views(), "$after: the widget is not drawn for the new configuration")
  }

  /** Every view with content is inside the padding of 8 dp. */
  fun assertInsidePadding(after: String) {
    val start = px(PADDING_DP) - ROUNDING_PX
    val right = px(cell.width.value - PADDING_DP) + ROUNDING_PX
    val bottom = px(cell.height.value - PADDING_DP) + ROUNDING_PX
    val outside =
      views()
        .filter { it.leaf && it.right > it.left && it.bottom > it.top }
        .filter { it.left < start || it.top < start || it.right > right || it.bottom > bottom }
    assertEquals(emptyList(), outside, "$after: outside the content padding")
  }

  /** The widget service gets no new views while nothing changes. */
  fun assertQuiet() {
    settle()
    val drawn = manager.drawn()
    pumpUntil(QUIET_MS) { manager.drawn() !== drawn }
    assertTrue(manager.drawn() === drawn, "the widget is drawn again without a change")
  }

  /** In an idle device a session ends after five seconds instead of 45. */
  fun setDeviceIdle(idle: Boolean) {
    val power = app.getSystemService(Context.POWER_SERVICE) as PowerManager
    shadowOf(power).setIsDeviceIdleMode(idle)
    app.sendBroadcast(Intent(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED))
  }

  /** Runs the main looper and lets background work progress until [condition] or the limit. */
  fun pumpUntil(limitMs: Long = WAIT_MS, condition: () -> Boolean): Boolean {
    val deadline = System.nanoTime() + limitMs * NANOS_PER_MS
    while (!condition()) {
      if (System.nanoTime() > deadline) return false
      shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(PUMP_MS))
      runBlocking { delay(PUMP_MS) }
    }
    return true
  }

  fun settle() {
    pumpUntil(SETTLE_MS) { false }
  }

  fun texts(): List<String> = views().map { it.text }.filter { it.isNotEmpty() }

  fun views(): List<PinnedView> {
    val root = manager.drawn() ?: return emptyList()
    root.measure(
      View.MeasureSpec.makeMeasureSpec(px(cell.width.value), View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(px(cell.height.value), View.MeasureSpec.EXACTLY),
    )
    root.layout(0, 0, root.measuredWidth, root.measuredHeight)
    val views = mutableListOf<PinnedView>()
    collect(root, root, 0, 0, views)
    return views
  }

  fun close() {
    scope.cancel()
  }

  private fun AppWidgetManager.drawn(): View? = shadowOf(this).getViewFor(widgetId)

  private fun collect(root: View, view: View, x: Int, y: Int, views: MutableList<PinnedView>) {
    if (view.visibility != View.VISIBLE) return
    val left = x + view.left
    val top = y + view.top
    val children = (view as? ViewGroup)?.let { group -> List(group.childCount, group::getChildAt) }
    // Glance lays an image without content over the whole widget to show touches.
    val touchLayer =
      view is ImageView &&
        view.contentDescription.isNullOrEmpty() &&
        view.width == root.width &&
        view.height == root.height
    val text = (view as? TextView)?.text?.toString().orEmpty()
    views +=
      PinnedView(
        name = view.javaClass.simpleName,
        text = text.ifEmpty { view.contentDescription?.toString().orEmpty() },
        leaf = children.isNullOrEmpty() && !touchLayer,
        left = left,
        top = top,
        right = left + view.width,
        bottom = top + view.height,
      )
    children?.forEach { collect(root, it, left, top, views) }
  }

  private fun px(dp: Float): Int = (dp * app.resources.displayMetrics.density).toInt()

  private companion object {
    /** Glance keeps the layout store of an id for the whole process, so no id is used twice. */
    val nextPinnedId = AtomicInteger(721_000)

    const val WORK_THREADS = 4
    const val WAIT_MS = 10_000L
    const val QUIET_MS = 3_000L
    const val SETTLE_MS = 1_000L
    const val PUMP_MS = 25L
    const val NANOS_PER_MS = 1_000_000L
    const val PADDING_DP = 8f
    const val ROUNDING_PX = 1

    fun installWorkManager(context: Context, executor: Executor) {
      val builderClass = Class.forName("androidx.work.Configuration\$Builder")
      val builder = builderClass.getConstructor().newInstance()
      builderClass.getMethod("setExecutor", Executor::class.java).invoke(builder, executor)
      builderClass.getMethod("setTaskExecutor", Executor::class.java).invoke(builder, executor)
      val configuration = builderClass.getMethod("build").invoke(builder)

      val taskExecutor =
        Class.forName("androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor")
          .getConstructor(Executor::class.java)
          .newInstance(executor)
      val managerClass = Class.forName("androidx.work.impl.WorkManagerImpl")
      val useInMemoryDatabase = true
      val workManager =
        managerClass
          .getConstructor(
            Context::class.java,
            Class.forName("androidx.work.Configuration"),
            Class.forName("androidx.work.impl.utils.taskexecutor.TaskExecutor"),
            Boolean::class.javaPrimitiveType,
          )
          .newInstance(context, configuration, taskExecutor, useInMemoryDatabase)
      managerClass.getMethod("setDelegate", managerClass).invoke(null, workManager)
    }
  }
}
