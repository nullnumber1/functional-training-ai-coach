package com.nullnumber1.aifit.widget.acceptance

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.widget.NextWorkoutWidgetReceiver
import com.nullnumber1.aifit.widget.WidgetDataSource
import com.nullnumber1.aifit.widget.WidgetDataSourceOwner
import com.nullnumber1.aifit.widget.WidgetSnapshot
import com.nullnumber1.aifit.widget.WidgetState
import com.nullnumber1.aifit.widget.isTouchLayer
import com.nullnumber1.aifit.widget.updateAllNextWorkoutWidgets
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

/** An application whose stored widget state the test replaces, as Room does in the real app. */
internal class LiveWidgetApp : Application(), WidgetDataSourceOwner {
  @Volatile var load: suspend () -> WidgetSnapshot = { WidgetSnapshot(WidgetState.NoNext(null)) }

  override val widgetDataSource: WidgetDataSource = WidgetDataSource { load() }

  fun store(state: WidgetState) {
    load = { WidgetSnapshot(state) }
  }
}

/** One visible view of the rendered widget, in dp relative to the cell. */
internal data class RenderedNode(
  val view: String,
  val text: String,
  val leaf: Boolean,
  /** The image without a description that Glance lays over the whole widget to show touches. */
  val touchLayer: Boolean,
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
  /** Height the text needs minus the height its view has; above zero the text is cut. */
  val cutText: Float,
)

/**
 * A pinned widget with a real Glance session: updates go through [updateAllNextWorkoutWidgets], the
 * session runs in its worker, and the views are the ones the app widget service received.
 *
 * Glance runs sessions in WorkManager, which is a process singleton. Other tests of the module may
 * have created it for an application that is already gone, so the host installs its own instance.
 * WorkManager is not on the compile classpath of this module, hence the reflection.
 */
internal class LiveWidgetHost(private val app: LiveWidgetApp, private val cell: DpSize) {
  private val executor: ExecutorService = Executors.newFixedThreadPool(WORK_THREADS)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val manager = AppWidgetManager.getInstance(app)

  /**
   * Never the id of an earlier host. Glance keeps the layout store of a widget for the whole
   * process. When a test ends while the store waits for the main looper, Robolectric drops that
   * task and the store never saves again: a session of the same id draws once and then takes no
   * updates.
   */
  private val widgetId = nextWidgetId.getAndIncrement()

  init {
    installWorkManager(app, executor)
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
  }

  /** Starts the session and checks that it drew [text]: a later failure is then not a setup one. */
  fun start(text: String) {
    update()
    assertTrue(
      pumpUntil { text in texts() },
      "setup: the widget session never drew \"$text\"; it shows ${texts()}",
    )
  }

  /** Sends one update to the pinned widgets and lets it reach the session. */
  fun update() {
    finish(updateAsync())
  }

  /** Sends an update without waiting for it. */
  fun updateAsync(): Deferred<Unit> = scope.async { updateAllNextWorkoutWidgets(app) }

  fun finish(update: Deferred<Unit>) {
    assertTrue(pumpUntil { update.isCompleted }, "setup: the widget update never returned")
    update.getCompleted()
  }

  /** Waits until the widget shows [text]. */
  fun assertShows(text: String) {
    assertTrue(pumpUntil { text in texts() }, "expected \"$text\", the widget shows ${texts()}")
  }

  /** Runs the main looper and lets background work progress until [condition] or the time limit. */
  fun pumpUntil(limitMs: Long = WAIT_MS, condition: () -> Boolean): Boolean {
    val deadline = System.nanoTime() + limitMs * NANOS_PER_MS
    while (!condition()) {
      if (System.nanoTime() > deadline) return false
      shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(PUMP_MS))
      runBlocking { delay(PUMP_MS) }
    }
    return true
  }

  /** Lets everything that is already sent settle. */
  fun settle() {
    pumpUntil(SETTLE_MS) { false }
  }

  /** Visible texts and content descriptions of the widget. */
  fun texts(): List<String> = nodes().map { it.text }.filter { it.isNotEmpty() }

  /** Every visible view of the widget, laid out at the cell size. */
  fun nodes(): List<RenderedNode> {
    val root = laidOutView() ?: return emptyList()
    val nodes = mutableListOf<RenderedNode>()
    collect(root, root, 0, 0, nodes)
    return nodes
  }

  /** The same views as [nodes], with the button and the texts told apart. */
  fun scene(): WidgetScene? =
    laidOutView()?.let { WidgetScene(it, app.resources.displayMetrics.density) }

  private fun laidOutView(): View? {
    val root: View = shadowOf(manager).getViewFor(widgetId) ?: return null
    root.measure(
      View.MeasureSpec.makeMeasureSpec(px(cell.width.value), View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(px(cell.height.value), View.MeasureSpec.EXACTLY),
    )
    root.layout(0, 0, root.measuredWidth, root.measuredHeight)
    return root
  }

  fun close() {
    scope.cancel()
    executor.shutdownNow()
  }

  private fun collect(
    root: View,
    view: View,
    offsetX: Int,
    offsetY: Int,
    nodes: MutableList<RenderedNode>,
  ) {
    if (view.visibility != View.VISIBLE) return
    val left = offsetX + view.left
    val top = offsetY + view.top
    val children = view as? ViewGroup
    val text = (view as? TextView)?.text?.toString().orEmpty()
    nodes +=
      RenderedNode(
        view = view.javaClass.simpleName,
        text = text.ifEmpty { view.contentDescription?.toString().orEmpty() },
        leaf = children == null || children.childCount == 0,
        touchLayer = left == 0 && top == 0 && isTouchLayer(root, view),
        left = dp(left),
        top = dp(top),
        right = dp(left + view.width),
        bottom = dp(top + view.height),
        cutText = (view as? TextView)?.let(::cutText) ?: 0f,
      )
    if (children != null) {
      for (index in 0 until children.childCount) {
        collect(root, children.getChildAt(index), left, top, nodes)
      }
    }
  }

  private fun cutText(view: TextView): Float =
    view.layout
      ?.takeIf { minOf(it.lineCount, view.maxLines) > 0 }
      ?.let { layout ->
        val bottom = layout.getLineBottom(minOf(layout.lineCount, view.maxLines) - 1)
        dp(bottom + view.compoundPaddingTop + view.compoundPaddingBottom - view.height)
      } ?: 0f

  private fun px(dp: Float): Int = (dp * app.resources.displayMetrics.density).toInt()

  private fun dp(px: Int): Float = px / app.resources.displayMetrics.density

  private companion object {
    val nextWidgetId = AtomicInteger(630)

    const val WORK_THREADS = 4
    const val WAIT_MS = 10_000L
    const val SETTLE_MS = 1_000L
    const val PUMP_MS = 25L
    const val NANOS_PER_MS = 1_000_000L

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

internal const val WORKOUT_TITLE = "Upper strength and row intervals"

internal fun runningWorkout(title: String = WORKOUT_TITLE): WidgetState.Next =
  WidgetState.Next(
    workoutId = "live-widget",
    title = title,
    blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon),
    inProgress = true,
    estimatedMinutes = 45,
    exerciseCount = 8,
  )
