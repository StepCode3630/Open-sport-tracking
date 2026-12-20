package org.ssmap

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun analysisFor(replay: WorkoutReplay): WorkoutAnalysis? =
    produceState<WorkoutAnalysis?>(null, replay) {
        value = withContext(Dispatchers.Default) { replay.analyze() }
    }.value

@Composable
internal fun splitsFor(replay: WorkoutReplay, workout: Workout, meters: Int, page: Int): SplitPage? =
    produceState<SplitPage?>(null, replay, meters, page) {
        value = withContext(Dispatchers.Default) { replay.splitPage(meters, page, workout.activeMillis) }
    }.value
