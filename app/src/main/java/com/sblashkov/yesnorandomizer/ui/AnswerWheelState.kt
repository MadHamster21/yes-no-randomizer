package com.sblashkov.yesnorandomizer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import com.sblashkov.yesnorandomizer.history.RollMethod
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.mode.WheelSlice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign
import kotlin.random.Random

@Composable
internal fun rememberPresetAnswerWheelState(
  initialPreset: DiePreset,
  initialOutcomeKey: String?,
  initialEliminatedKeys: Set<String>,
  onSpinStarted: () -> Unit,
  onOptionCommitted: (DiePreset, DieOption, RollMethod) -> Unit
): AnswerWheelState {
  val scope = rememberCoroutineScope()
  val currentPreset by rememberUpdatedState(initialPreset)
  val currentEliminated by rememberUpdatedState(initialEliminatedKeys)
  val currentOnSpinStarted by rememberUpdatedState(onSpinStarted)
  val currentOnOptionCommitted by rememberUpdatedState(onOptionCommitted)
  return rememberSaveable(
    saver = Saver(
      save = { state ->
        listOf(
          state.optionKeyForRestore.orEmpty(),
          state.rotationDegrees
        )
      },
      restore = { saved ->
        val key = (saved.getOrNull(0) as? String)?.ifEmpty { null }
        val rot = (saved.getOrNull(1) as? Float) ?: 0f
        AnswerWheelState(
          initialPreset = currentPreset,
          initialOutcomeKey = key,
          initialEliminatedKeys = currentEliminated,
          initialRotationDeg = rot,
          scope = scope,
          onSpinStarted = { currentOnSpinStarted() },
          onOptionCommitted = { preset, option, method ->
            currentOnOptionCommitted(preset, option, method)
          }
        )
      }
    )
  ) {
    AnswerWheelState(
      initialPreset = initialPreset,
      initialOutcomeKey = initialOutcomeKey,
      initialEliminatedKeys = initialEliminatedKeys,
      initialRotationDeg = null,
      scope = scope,
      onSpinStarted = { currentOnSpinStarted() },
      onOptionCommitted = { preset, option, method ->
        currentOnOptionCommitted(preset, option, method)
      }
    )
  }
}

internal class AnswerWheelState(
  initialPreset: DiePreset,
  initialOutcomeKey: String?,
  initialEliminatedKeys: Set<String>,
  initialRotationDeg: Float?,
  private val scope: CoroutineScope,
  private val onSpinStarted: () -> Unit = {},
  private val onOptionCommitted: (DiePreset, DieOption, RollMethod) -> Unit = { _, _, _ -> }
) {
  var activePreset by mutableStateOf(initialPreset)
    private set

  var eliminatedKeys by mutableStateOf(initialEliminatedKeys)
    private set

  // Keep the just-won slice visible under the top pointer until the next spin starts
  // so Elimination mode feels grounded rather than making the winner vanish on settle.
  private var retainedWinnerKey by mutableStateOf(
    initialOutcomeKey?.takeIf { it in initialEliminatedKeys }
  )

  var slices by mutableStateOf(
    computeDisplaySlices(initialPreset, initialEliminatedKeys, retainedWinnerKey)
  )
    private set

  var pegAngles by mutableStateOf(WheelMechanics.pegAngles(slices))
    private set

  var rotationDegrees by mutableFloatStateOf(
    initialRotationDeg ?: rotationForOptionKey(slices, initialOutcomeKey)
  )
    private set

  var pointerDeflectionDeg by mutableFloatStateOf(0f)
    private set

  var activeOption by mutableStateOf(
    resolveOptionAtRotation(slices, rotationDegrees, initialOutcomeKey)
  )
    private set

  var isSpinning by mutableStateOf(false)
    private set

  var answerGeneration by mutableIntStateOf(0)
    private set

  var tickFeedback by mutableIntStateOf(0)
    private set

  var lastTickSpeedFactor by mutableFloatStateOf(0.5f)
    private set

  var settleFeedback by mutableIntStateOf(0)
    private set

  private var motionJob: Job? = null
  private var deflectionJob: Job? = null
  private var motionGeneration = 0
  private var dragging = false
  private var pendingOption: DieOption? = null
  private var rollMethod = RollMethod.RANDOM

  val optionKeyForRestore: String?
    get() = pendingOption?.key ?: activeOption?.key

  fun syncPreset(
    preset: DiePreset,
    eliminated: Set<String>,
    desiredOutcomeKey: String?,
    snapToDesiredOutcome: Boolean
  ) {
    val presetChanged = activePreset.id != preset.id
    val optionsChanged = activePreset.options != preset.options
    activePreset = preset
    eliminatedKeys = eliminated

    // If all eliminations were cleared (e.g. Restore button), immediately show all slices.
    if (eliminated.isEmpty() || presetChanged || optionsChanged) {
      retainedWinnerKey = desiredOutcomeKey?.takeIf { it in eliminated }
    } else if (retainedWinnerKey != null && retainedWinnerKey !in eliminated) {
      retainedWinnerKey = null
    }

    if (isSpinning && !snapToDesiredOutcome && !presetChanged && !optionsChanged) {
      return
    }

    val updatedSlices = computeDisplaySlices(preset, eliminated, retainedWinnerKey)
    slices = updatedSlices
    pegAngles = WheelMechanics.pegAngles(updatedSlices)

    if (!snapToDesiredOutcome && !presetChanged && !optionsChanged) {
      val currentSlice = sliceAt(updatedSlices, rotationDegrees)
      activeOption = currentSlice?.option ?: activeOption
      return
    }

    cancelMotion()
    isSpinning = false
    dragging = false
    pendingOption = null
    pointerDeflectionDeg = 0f

    val targetKey = desiredOutcomeKey ?: activeOption?.key
    val currentUnderPointer = sliceAt(updatedSlices, rotationDegrees)?.option
    if (targetKey != null && currentUnderPointer?.key != targetKey) {
      rotationDegrees = rotationForOptionKey(updatedSlices, targetKey)
    } else if (targetKey == null && presetChanged) {
      rotationDegrees = rotationForOptionKey(updatedSlices, updatedSlices.firstOrNull()?.option?.key)
    }
    activeOption = sliceAt(updatedSlices, rotationDegrees)?.option ?: updatedSlices.firstOrNull()?.option
  }

  fun spinToOption(
    selectedOption: DieOption,
    speed: RollSpeed,
    animate: Boolean = true,
    method: RollMethod = RollMethod.RANDOM,
    nextEliminatedKeys: Set<String> = eliminatedKeys
  ) {
    if (isSpinning && animate) return
    val generation = cancelMotion()
    rollMethod = method
    if (animate) onSpinStarted()

    // Drop the previous winner cleanly at the start of the next spin.
    retainedWinnerKey = null
    eliminatedKeys = nextEliminatedKeys
    val activeSlices = computeDisplaySlices(activePreset, eliminatedKeys, retainedWinner = null)
    slices = activeSlices
    pegAngles = WheelMechanics.pegAngles(activeSlices)

    val targetSlice = activeSlices.firstOrNull { it.option.key == selectedOption.key }
      ?: activeSlices.firstOrNull()
      ?: return

    val positionFraction = 0.30f + Random.nextFloat() * 0.40f
    val extraSpins = when {
      !animate || speed == RollSpeed.INSTANT -> 0
      speed == RollSpeed.QUICK -> 3 + Random.nextInt(2)
      else -> 5 + Random.nextInt(3)
    }
    val targetRotation = WheelMechanics.targetRotationForSlice(
      currentRotationDeg = rotationDegrees,
      slice = targetSlice,
      extraSpins = extraSpins,
      positionFraction = positionFraction
    )

    pendingOption = targetSlice.option
    isSpinning = true

    val durationMs = when {
      !animate || speed == RollSpeed.INSTANT -> 0
      speed == RollSpeed.QUICK -> 1450
      else -> 3250
    }
    if (durationMs <= 0) {
      rotationDegrees = normalizeDegrees(targetRotation)
      finishSpin(targetSlice.option, feedback = animate, recordRoll = animate)
      return
    }

    val startRotation = rotationDegrees
    val currentPegs = pegAngles
    motionJob = scope.launch {
      var prevRotation = startRotation
      val anim = Animatable(startRotation)
      anim.animateTo(
        targetValue = targetRotation,
        animationSpec = tween(durationMillis = durationMs, easing = SPIN_EASING)
      ) {
        if (generation != motionGeneration) return@animateTo
        val current = value
        val frameDelta = current - prevRotation
        val crossings = WheelMechanics.countPegCrossings(currentPegs, prevRotation, current)
        rotationDegrees = current
        if (crossings > 0) {
          val speedFactor = (abs(frameDelta) / 14f).coerceIn(0.08f, 1f)
          triggerPegTick(speedFactor = speedFactor, spinDirection = 1f)
        }
        prevRotation = current
      }
      if (generation == motionGeneration) {
        rotationDegrees = normalizeDegrees(targetRotation)
        finishSpin(targetSlice.option, feedback = true, recordRoll = true)
      }
    }
  }

  fun beginDrag(nextEliminatedKeys: Set<String> = eliminatedKeys) {
    val wasIdle = !isSpinning
    cancelMotion()
    rollMethod = RollMethod.SWIPE
    pendingOption = null
    if (wasIdle) {
      onSpinStarted()
      retainedWinnerKey = null
      eliminatedKeys = nextEliminatedKeys
      val activeSlices = computeDisplaySlices(activePreset, eliminatedKeys, retainedWinner = null)
      slices = activeSlices
      pegAngles = WheelMechanics.pegAngles(activeSlices)
    }
    dragging = true
    isSpinning = true
  }

  fun dragBy(deltaDegrees: Float) {
    if (!dragging || deltaDegrees == 0f) return
    val prev = rotationDegrees
    val next = prev + deltaDegrees
    rotationDegrees = next
    val crossings = WheelMechanics.countPegCrossings(pegAngles, prev, next)
    if (crossings > 0) {
      val speedFactor = (abs(deltaDegrees) / 12f).coerceIn(0.12f, 1f)
      triggerPegTick(speedFactor = speedFactor, spinDirection = sign(deltaDegrees))
    }
    activeOption = sliceAt(slices, next)?.option ?: activeOption
  }

  fun release(angularVelocityDegPerSec: Float) {
    if (!dragging) return
    dragging = false
    val generation = cancelMotion()
    val clampedVel = angularVelocityDegPerSec.coerceIn(-MAX_FLICK_VEL, MAX_FLICK_VEL)
    val absVel = abs(clampedVel)
    val currentSlices = slices
    val currentPegs = pegAngles

    if (absVel < MIN_FLICK_VEL) {
      val landed = sliceAt(currentSlices, rotationDegrees)?.option
      if (landed != null) {
        rotationDegrees = normalizeDegrees(rotationDegrees)
        finishSpin(landed, feedback = true, recordRoll = true)
      } else {
        isSpinning = false
      }
      return
    }

    val durationMs = (950 + (absVel / MAX_FLICK_VEL * 2400f).toInt()).coerceIn(950, 3400)
    val coastDeg = clampedVel * (durationMs / 1000f) * 0.42f
    val startRotation = rotationDegrees
    val targetRotation = startRotation + coastDeg
    val expectedLanding = sliceAt(currentSlices, targetRotation)?.option
    pendingOption = expectedLanding

    val direction = sign(clampedVel)
    motionJob = scope.launch {
      var prevRotation = startRotation
      val anim = Animatable(startRotation)
      anim.animateTo(
        targetValue = targetRotation,
        animationSpec = tween(durationMillis = durationMs, easing = FLICK_EASING)
      ) {
        if (generation != motionGeneration) return@animateTo
        val current = value
        val frameDelta = current - prevRotation
        val crossings = WheelMechanics.countPegCrossings(currentPegs, prevRotation, current)
        rotationDegrees = current
        if (crossings > 0) {
          val speedFactor = (abs(frameDelta) / 14f).coerceIn(0.08f, 1f)
          triggerPegTick(speedFactor = speedFactor, spinDirection = direction)
        }
        prevRotation = current
      }
      if (generation == motionGeneration) {
        rotationDegrees = normalizeDegrees(targetRotation)
        val landed = sliceAt(currentSlices, rotationDegrees)?.option ?: expectedLanding
        if (landed != null) {
          finishSpin(landed, feedback = true, recordRoll = true)
        } else {
          isSpinning = false
        }
      }
    }
  }

  /** Finish any in-flight spin or drag cleanly when Android hides the UI. */
  fun settleForBackground() {
    if (!isSpinning) return
    val landed = pendingOption ?: sliceAt(slices, rotationDegrees)?.option
    cancelMotion()
    dragging = false
    pointerDeflectionDeg = 0f
    if (landed != null) {
      rotationDegrees = rotationForOptionKey(slices, landed.key)
      finishSpin(landed, feedback = false, recordRoll = true)
    } else {
      isSpinning = false
    }
  }

  private fun triggerPegTick(speedFactor: Float, spinDirection: Float) {
    lastTickSpeedFactor = speedFactor
    tickFeedback++
    // Clockwise spin moves the 9 o'clock rim upward and the RTL 3 o'clock rim downward,
    // deflecting the bezel pawl counter-clockwise (-deg) around its outer pivot in both LTR & RTL.
    val kick = -(16f + speedFactor * 14f) * (if (spinDirection >= 0f) 1f else -1f)
    deflectionJob?.cancel()
    deflectionJob = scope.launch {
      pointerDeflectionDeg = kick
      val anim = Animatable(kick)
      anim.animateTo(
        targetValue = 0f,
        animationSpec = spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium
        )
      ) {
        pointerDeflectionDeg = value
      }
    }
  }

  private fun finishSpin(option: DieOption, feedback: Boolean, recordRoll: Boolean) {
    activeOption = option
    retainedWinnerKey = option.key
    pendingOption = null
    dragging = false
    isSpinning = false
    motionJob = null
    answerGeneration++
    if (feedback) settleFeedback++
    if (recordRoll) {
      onOptionCommitted(activePreset, option, rollMethod)
    }
  }

  private fun cancelMotion(): Int {
    motionGeneration++
    motionJob?.cancel()
    motionJob = null
    return motionGeneration
  }

  companion object {
    private val SPIN_EASING = CubicBezierEasing(0.12f, 0.88f, 0.20f, 1.0f)
    private val FLICK_EASING = CubicBezierEasing(0.10f, 0.86f, 0.22f, 1.0f)
    private const val MIN_FLICK_VEL = 75f
    private const val MAX_FLICK_VEL = 2400f

    internal fun computeDisplaySlices(
      preset: DiePreset,
      eliminatedKeys: Set<String>,
      retainedWinner: String?
    ): List<WheelSlice> {
      val effectiveEliminated = if (retainedWinner != null) {
        eliminatedKeys - retainedWinner
      } else {
        eliminatedKeys
      }
      return WheelMechanics.computeSlices(preset.options, effectiveEliminated)
    }

    internal fun rotationForOptionKey(slices: List<WheelSlice>, optionKey: String?): Float {
      if (slices.isEmpty()) return 0f
      val target = optionKey?.let { key -> slices.firstOrNull { it.option.key == key } }
        ?: slices.first()
      return normalizeDegrees(360f - target.midAngleDeg)
    }

    internal fun sliceAt(slices: List<WheelSlice>, rotationDeg: Float): WheelSlice? {
      val index = WheelMechanics.sliceIndexAtRotation(slices, rotationDeg)
      return slices.getOrNull(index)
    }

    private fun resolveOptionAtRotation(
      slices: List<WheelSlice>,
      rotationDeg: Float,
      fallbackKey: String?
    ): DieOption? = sliceAt(slices, rotationDeg)?.option
      ?: fallbackKey?.let { key -> slices.firstOrNull { it.option.key == key }?.option }
      ?: slices.firstOrNull()?.option

    private fun normalizeDegrees(degrees: Float): Float = ((degrees % 360f) + 360f) % 360f
  }
}
