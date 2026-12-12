package com.nullnumber1.aifit

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingViewModel
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel

/**
 * Factories of the screens whose unfinished input must survive process death. Each one hands the
 * ViewModel a registry-backed handle from [createSavedStateHandle]; a plain `SavedStateHandle()`
 * would lose everything when the process is killed.
 */
internal fun onboardingViewModelFactory(graph: AppGraph, seed: String): ViewModelProvider.Factory =
  viewModelFactory {
    initializer {
      OnboardingViewModel(
        defaultSeed = seed,
        profile = graph.profile,
        places = graph.places,
        settings = graph.settings,
        equipmentPool = graph.equipmentPool,
        checker = graph.connectionChecker,
        clients = graph.chatClients,
        clock = graph.clock(),
        zone = graph.zone(),
        dictation = graph.dictation,
        speechModels = graph.speechModels,
        savedState = createSavedStateHandle(),
      )
    }
  }

/** See [onboardingViewModelFactory]: the preview keeps its feedback line and open sheet. */
internal fun workoutPreviewViewModelFactory(
  graph: AppGraph,
  workoutId: String,
): ViewModelProvider.Factory = viewModelFactory {
  initializer {
    WorkoutPreviewViewModel(
      workoutId = workoutId,
      workouts = graph.workouts,
      catalog = graph.catalog,
      reworker = graph.workoutReworker,
      confirmer = graph.newExerciseConfirmer,
      clock = graph.clock(),
      zone = graph.zone(),
      appScope = graph.applicationScope,
      dictation = graph.dictation,
      speechModels = graph.speechModels,
      savedState = createSavedStateHandle(),
    )
  }
}
