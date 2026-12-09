package com.sblashkov.yesnorandomizer.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.sblashkov.yesnorandomizer.R
import com.sblashkov.yesnorandomizer.history.RollMethod
import com.sblashkov.yesnorandomizer.mode.DieMechanics
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.widget.OUTCOME_YES
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
fun rememberAnswerDiceState(
  @StringRes initialAnswer: Int = if (Random.nextBoolean()) R.string.yes_value else R.string.no_value,
  onRollCommitted: (Int) -> Unit = {}
): AnswerDiceState {
  val scope = rememberCoroutineScope()
  val currentOnRollCommitted by rememberUpdatedState(onRollCommitted)
  return rememberSaveable(
    saver = Saver(
      save = { if (it.answerForRestore == R.string.yes_value) 1 else 0 },
      restore = {
        AnswerDiceState(
          initialAnswer = when (it) {
            1 -> R.string.yes_value
            0 -> R.string.no_value
            else -> initialAnswer // Compatibility with the old undecided sentinel.
          },
          scope = scope,
          onRollCommitted = { answer -> currentOnRollCommitted(answer) }
        )
      }
    )
  ) {
    AnswerDiceState(
      initialAnswer = initialAnswer,
      scope = scope,
      onRollCommitted = { answer -> currentOnRollCommitted(answer) }
    )
  }
}

@Composable
internal fun rememberPresetAnswerDiceState(
  initialPreset: DiePreset,
  initialOutcomeKey: String?,
  onRollStarted: () -> Unit,
  onOptionCommitted: (DiePreset, DieOption, RollMethod) -> Unit
): AnswerDiceState {
  val scope = rememberCoroutineScope()
  val currentPreset by rememberUpdatedState(initialPreset)
  val currentOnRollStarted by rememberUpdatedState(onRollStarted)
  val currentOnOptionCommitted by rememberUpdatedState(onOptionCommitted)
  return rememberSaveable(
    saver = Saver(
      save = { state -> state.optionKeyForRestore },
      restore = { savedKey ->
        AnswerDiceState.forPreset(
          preset = currentPreset,
          initialOutcomeKey = savedKey,
          scope = scope,
          onRollStarted = { currentOnRollStarted() },
          onOptionCommitted = { preset, option, method ->
            currentOnOptionCommitted(preset, option, method)
          }
        )
      }
    )
  ) {
    AnswerDiceState.forPreset(
      preset = initialPreset,
      initialOutcomeKey = initialOutcomeKey,
      scope = scope,
      onRollStarted = { currentOnRollStarted() },
      onOptionCommitted = { preset, option, method ->
        currentOnOptionCommitted(preset, option, method)
      }
    )
  }
}

class AnswerDiceState internal constructor(
  @StringRes initialAnswer: Int,
  private val scope: CoroutineScope,
  private val onRollCommitted: (Int) -> Unit = {},
  initialPreset: DiePreset? = null,
  initialFaceOverride: DiceFace? = null,
  private val onRollStarted: () -> Unit = {},
  private val onOptionCommitted: ((DiePreset, DieOption, RollMethod) -> Unit)? = null
) {
  private val initialFace = initialFaceOverride
    ?: if (initialAnswer == R.string.yes_value) DiceFace.FRONT else DiceFace.BACK

  internal var activePreset by mutableStateOf(initialPreset)
    private set

  internal var faceOptions: List<DieOption> by mutableStateOf(
    initialPreset?.let(DieMechanics::allocateSixFaces) ?: emptyList()
  )
    private set

  internal var activeOption: DieOption? by mutableStateOf(
    faceOptions.getOrNull(initialFace.ordinal)
  )
    private set

  internal val activeAnswerLabel: String?
    get() = activeOption?.label

  @get:StringRes
  var answer by mutableIntStateOf(initialAnswer)
    internal set

  // Repeated landings on the same option still animate the floating answer.
  var answerGeneration by mutableIntStateOf(0)
    internal set

  var isRolling by mutableStateOf(false)
    private set

  internal var orientation by mutableStateOf(initialFace.orientation)
    private set

  internal var rotationXDegrees by mutableFloatStateOf(normalizeDegrees(initialFace.rotationX))
    private set
  internal var rotationYDegrees by mutableFloatStateOf(normalizeDegrees(initialFace.rotationY))
    private set
  internal var landingFeedback by mutableIntStateOf(0)
    private set

  private var landedFace: DiceFace = initialFace
  private var motion: Job? = null
  private var motionGeneration = 0
  private var dragging = false
  private var pendingFace: DiceFace? = null
  private var rollMethod = RollMethod.RANDOM

  // Restore a definite upright result, including recreation while held/coasting.
  internal val answerForRestore: Int
    get() = pendingFace?.let(::answerResForFace)
      ?: if (dragging) answerResForFace(orientation.nearestFace()) else answer

  internal val optionKeyForRestore: String
    get() {
      val face = pendingFace ?: if (dragging) orientation.nearestFace() else landedFace
      return faceOptions.getOrNull(face.ordinal)?.key
        ?: if (answerForRestore == R.string.yes_value) OUTCOME_YES else "no"
    }

  fun rollTo(
    @StringRes selectedAnswer: Int,
    animate: Boolean = true,
    durationMillis: Int = RollSpeed.CLASSIC.durationMillis
  ) {
    if (isRolling && animate) return
    val target = DiceFace.entries.filter { answerResForFace(it) == selectedAnswer }
      .ifEmpty { DiceFace.entries }
      .random()
    startRollToFace(
      target = target,
      preselectedAnswer = selectedAnswer,
      preselectedOption = faceOptions.getOrNull(target.ordinal),
      animate = animate,
      durationMillis = durationMillis
    )
  }

  internal fun rollToOption(
    selectedOption: DieOption,
    animate: Boolean = true,
    durationMillis: Int = RollSpeed.CLASSIC.durationMillis,
    method: RollMethod = RollMethod.RANDOM
  ) {
    if (isRolling && animate) return
    val matchingFaces = DiceFace.entries.filter { face ->
      faceOptions.getOrNull(face.ordinal)?.key == selectedOption.key
    }
    val target = matchingFaces.ifEmpty { listOf(DiceFace.FRONT) }.random()
    val resolvedOption = faceOptions.getOrNull(target.ordinal) ?: selectedOption
    startRollToFace(
      target = target,
      preselectedAnswer = answerResForOptionKey(resolvedOption.key),
      preselectedOption = resolvedOption,
      animate = animate,
      durationMillis = durationMillis,
      method = method
    )
  }

  /**
   * Updates the 6-face preset (e.g. on locale refresh, weight edit, or mode switch) while
   * preserving exact 3D pose whenever the active face still represents the desired outcome.
   */
  internal fun syncPreset(
    preset: DiePreset,
    desiredOutcomeKey: String?,
    snapToDesiredOutcome: Boolean
  ) {
    val newFaces = DieMechanics.allocateSixFaces(preset)
    val samePresetId = activePreset?.id == preset.id
    activePreset = preset
    faceOptions = newFaces

    if (!snapToDesiredOutcome && samePresetId) {
      val currentFace = pendingFace ?: landedFace
      val updatedOption = newFaces.getOrNull(currentFace.ordinal)
      if (updatedOption != null) {
        activeOption = updatedOption
        answer = answerResForOptionKey(updatedOption.key)
      }
      return
    }

    val targetKey = desiredOutcomeKey ?: activeOption?.key?.takeIf { key ->
      newFaces.any { it.key == key }
    }
    val currentFaceOption = newFaces.getOrNull(landedFace.ordinal)
    if (!isRolling && targetKey != null && currentFaceOption?.key == targetKey) {
      activeOption = currentFaceOption
      answer = answerResForOptionKey(currentFaceOption.key)
      return
    }

    val targetFace = if (targetKey != null) {
      DiceFace.entries.firstOrNull { newFaces[it.ordinal].key == targetKey } ?: DiceFace.FRONT
    } else {
      DiceFace.FRONT
    }
    cancelMotion()
    finish(targetFace, feedback = false, recordRoll = false)
  }

  private fun startRollToFace(
    target: DiceFace,
    @StringRes preselectedAnswer: Int,
    preselectedOption: DieOption?,
    animate: Boolean,
    durationMillis: Int,
    method: RollMethod = RollMethod.RANDOM
  ) {
    val generation = cancelMotion()
    rollMethod = method
    if (animate) onRollStarted()
    pendingFace = target
    isRolling = true
    // Button outcomes are selected in advance, preserving the existing saved-state contract.
    // Gesture outcomes are committed only after they land.
    answer = preselectedAnswer
    if (preselectedOption != null) {
      activeOption = preselectedOption
    }
    if (!animate || durationMillis <= 0) {
      finish(target, feedback = animate, recordRoll = animate)
      return
    }
    val startX = rotationXDegrees
    val startY = rotationYDegrees
    val deltaX = 360f + normalizeDegrees(target.rotationX - startX)
    val deltaY = 360f + normalizeDegrees(target.rotationY - startY)
    motion = scope.launch {
      animateProgress(durationMillis, generation, smooth = true) { progress ->
        rotationXDegrees = startX + deltaX * progress
        rotationYDegrees = startY + deltaY * progress
        orientation = DiceOrientation.fromEuler(rotationXDegrees, rotationYDegrees)
      }
      if (generation == motionGeneration) finish(target, feedback = true)
    }
  }

  internal fun catchIfMoving(): Boolean {
    if (!isRolling) return false
    beginDrag()
    return true
  }

  internal fun beginDrag() {
    if (!isRolling) onRollStarted()
    cancelMotion()
    rollMethod = RollMethod.SWIPE
    pendingFace = null
    dragging = true
    isRolling = true
  }

  internal fun dragBy(horizontalDegrees: Float, verticalDegrees: Float) {
    if (dragging) orientation = orientation.dragged(horizontalDegrees, verticalDegrees)
  }

  internal fun release(horizontalVelocity: Float, verticalVelocity: Float) {
    if (!dragging) return
    val fling = DiceFling(orientation, horizontalVelocity, verticalVelocity)
    val generation = cancelMotion()
    dragging = false
    pendingFace = fling.landing
    motion = scope.launch {
      if (fling.durationMillis > 0) {
        animateProgress(fling.durationMillis, generation) { orientation = fling.orientationAt(it) }
      }
      val start = orientation
      animateProgress(DiceFling.SETTLE_MILLIS, generation, smooth = true) {
        orientation = start.towards(fling.landing.orientation, it)
      }
      if (generation == motionGeneration) finish(fling.landing, feedback = true)
    }
  }

  /** Do not leave a held or half-animated die behind when Android hides the UI. */
  internal fun settleForBackground() {
    if (!isRolling) return
    val face = pendingFace ?: orientation.nearestFace()
    cancelMotion()
    finish(face, feedback = false)
  }

  private fun cancelMotion(): Int {
    motionGeneration++
    motion?.cancel()
    motion = null
    return motionGeneration
  }

  private suspend fun animateProgress(
    duration: Int,
    generation: Int,
    smooth: Boolean = false,
    update: (Float) -> Unit
  ) {
    // Compose's animation clock also honors Android's animator duration scale,
    // including "Remove animations". Physics chooses the same result either way.
    Animatable(0f).animateTo(
      1f, tween(
        duration,
        easing = if (smooth) FastOutSlowInEasing else LinearEasing
      )
    ) {
      if (generation == motionGeneration) update(value)
    }
  }

  private fun finish(face: DiceFace, feedback: Boolean, recordRoll: Boolean = true) {
    landedFace = face
    orientation = face.orientation
    rotationXDegrees = normalizeDegrees(face.rotationX)
    rotationYDegrees = normalizeDegrees(face.rotationY)
    val committedOption = faceOptions.getOrNull(face.ordinal)
    activeOption = committedOption
    answer = answerResForFace(face)
    answerGeneration++
    dragging = false
    pendingFace = null
    isRolling = false
    motion = null
    if (feedback) landingFeedback++
    if (recordRoll) {
      onRollCommitted(answer)
      val preset = activePreset
      if (preset != null && committedOption != null) {
        onOptionCommitted?.invoke(preset, committedOption, rollMethod)
      }
    }
  }

  @StringRes
  private fun answerResForFace(face: DiceFace): Int {
    val option = faceOptions.getOrNull(face.ordinal) ?: return face.answer
    return answerResForOptionKey(option.key)
  }

  companion object {
    @StringRes
    internal fun answerResForOptionKey(key: String?): Int =
      if (key == OUTCOME_YES) R.string.yes_value else R.string.no_value

    internal fun forPreset(
      preset: DiePreset,
      initialOutcomeKey: String?,
      scope: CoroutineScope,
      onRollStarted: () -> Unit,
      onOptionCommitted: (DiePreset, DieOption, RollMethod) -> Unit
    ): AnswerDiceState {
      val faces = DieMechanics.allocateSixFaces(preset)
      val matchedFace = if (initialOutcomeKey != null) {
        DiceFace.entries.firstOrNull { faces[it.ordinal].key == initialOutcomeKey }
      } else {
        null
      }
      val resolvedFace = matchedFace ?: DiceFace.entries[Random.nextInt(DiceFace.entries.size)]
      val resolvedOption = faces[resolvedFace.ordinal]
      return AnswerDiceState(
        initialAnswer = answerResForOptionKey(resolvedOption.key),
        scope = scope,
        initialPreset = preset,
        initialFaceOverride = resolvedFace,
        onRollStarted = onRollStarted,
        onOptionCommitted = onOptionCommitted
      )
    }
  }
}

private fun normalizeDegrees(degrees: Float) = ((degrees % 360f) + 360f) % 360f
