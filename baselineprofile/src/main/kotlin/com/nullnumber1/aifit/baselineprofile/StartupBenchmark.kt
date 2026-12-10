package com.nullnumber1.aifit.baselineprofile

import android.content.Intent
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold-start timing with and without the generated baseline profile, for the device measurement.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
  @get:Rule val benchmarkRule = MacrobenchmarkRule()

  @Test fun coldStartWithoutProfile() = measureColdStart(CompilationMode.None())

  @Test fun coldStartWithProfile() = measureColdStart(CompilationMode.Partial())

  private fun measureColdStart(compilationMode: CompilationMode) {
    benchmarkRule.measureRepeated(
      packageName = APP_PACKAGE,
      metrics = listOf(StartupTimingMetric()),
      compilationMode = compilationMode,
      iterations = 10,
      startupMode = StartupMode.COLD,
      setupBlock = { pressHome() },
    ) {
      val packageManager = InstrumentationRegistry.getInstrumentation().targetContext.packageManager
      val launchIntent = checkNotNull(packageManager.getLaunchIntentForPackage(packageName))
      startActivityAndWait(launchIntent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
    }
  }
}
