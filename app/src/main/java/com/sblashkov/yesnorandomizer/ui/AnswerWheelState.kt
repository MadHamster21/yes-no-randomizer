package com.sblashkov.yesnorandomizer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import com.sblashkov.yesnorandomizer.mode.MAX_WHEEL_WEIGHT
import com.sblashkov.yesnorandomizer.mode.WheelMechanics
import com.sblashkov.yesnorandomizer.mode.WheelPeg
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

  // Keep the just-won slice visible under the 9 o'clock pawl until the next spin starts
  // so Elimination mode stays truthful at rest and collapses smoothly on launch.
  private var retainedWinnerKey by mutableStateOf(
    initialOutcomeKey?.takeIf { it in initialEliminatedKeys }
  )

  private var targetSlices: List<WheelSlice> =
    computeDisplaySlices(initialPreset, initialEliminatedKeys, retainedWinnerKey)

  var slices by mutableStateOf(targetSlices)
    private set

  var pegs by mutableStateOf(WheelMechanics.wheelPegs(targetSlices))
    private set

  var pegAngles by mutableStateOf(pegs.map { it.angleDeg })
    private set

  var unitNotches by mutableStateOf(WheelMechanics.unitNotchAngles(targetSlices))
    private set

  var sliceLabelAlphas by mutableStateOf<Map<String, Float>>(emptyMap())
    private set

  var spokeAlpha by mutableFloatStateOf(1f)
    private set

  var finaleHeroSlice by mutableStateOf<WheelSlice?>(null)
    private set

  var finaleHeroProgress by mutableFloatStateOf(0f)
    private set

  var rotationDegrees by mutableFloatStateOf(
    initialRotationDeg ?: rotationForOptionKey(targetSlices, initialOutcomeKey)
  )
    private set

  var pointerDeflectionDeg by mutableFloatStateOf(0f)
    private set

  var activeOption by mutableStateOf(
    resolveOptionAtRotation(targetSlices, rotationDegrees, initialOutcomeKey)
  )
    private set

  var isSpinning by mutableStateOf(false)
    private set

  var isMorphing by mutableStateOf(false)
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
  private var morphJob: Job? = null
  private var deflectionJob: Job? = null
  private var motionGeneration = 0
  private var morphGeneration = 0
  private var dragging = false
  private var pendingOption: DieOption? = null
  private var rollMethod = RollMethod.RANDOM

  val optionKeyForRestore: String?
    get() = pendingOption?.key ?: activeOption?.key

  private fun applyRenderedSlices(
    rendered: List<WheelSlice>,
    labelAlphas: Map<String, Float> = emptyMap(),
    overridePegs: List<WheelPeg>? = null
  ) {
    slices = rendered
    val nextPegs = overridePegs ?: WheelMechanics.wheelPegs(rendered)
    pegs = nextPegs
    pegAngles = nextPegs.map { it.angleDeg }
    unitNotches = WheelMechanics.unitNotchAngles(rendered)
    sliceLabelAlphas = labelAlphas
  }

  private fun cancelMorph(snapToTarget: Boolean = false) {
    morphGeneration++
    morphJob?.cancel()
    morphJob = null
    isMorphing = false
    spokeAlpha = 1f
    finaleHeroSlice = null
    finaleHeroProgress = 0f
    if (snapToTarget) {
      applyRenderedSlices(targetSlices)
    } else {
      sliceLabelAlphas = emptyMap()
    }
  }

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

    // Keep the latest committed eliminated winner anchored at rest (including external Widget/Tile/PiP spins).
    if (eliminated.isEmpty() || presetChanged || optionsChanged || snapToDesiredOutcome) {
      retainedWinnerKey = desiredOutcomeKey?.takeIf { it in eliminated }
    } else if (retainedWinnerKey != null && retainedWinnerKey !in eliminated) {
      retainedWinnerKey = null
    }

    if ((isSpinning || isMorphing) && !snapToDesiredOutcome && !presetChanged && !optionsChanged) {
      return
    }

    val updatedSlices = computeDisplaySlices(preset, eliminated, retainedWinnerKey)
    targetSlices = updatedSlices

    if (!snapToDesiredOutcome && !presetChanged && !optionsChanged) {
      if (!isMorphing) {
        applyRenderedSlices(updatedSlices)
      }
      val currentSlice = sliceAt(updatedSlices, rotationDegrees)
      activeOption = currentSlice?.option ?: activeOption
      return
    }

    cancelMotion()
    cancelMorph(snapToTarget = false)
    isSpinning = false
    dragging = false
    pendingOption = null
    pointerDeflectionDeg = 0f
    applyRenderedSlices(updatedSlices)

    val targetKey = desiredOutcomeKey ?: activeOption?.key
    val currentUnderPointer = sliceAt(updatedSlices, rotationDegrees)?.option
    if (targetKey != null && currentUnderPointer?.key != targetKey) {
      rotationDegrees = rotationForOptionKey(updatedSlices, targetKey)
    } else if (targetKey == null && presetChanged) {
      rotationDegrees =
        rotationForOptionKey(updatedSlices, updatedSlices.firstOrNull()?.option?.key)
    }
    activeOption =
      sliceAt(updatedSlices, rotationDegrees)?.option ?: updatedSlices.firstOrNull()?.option
  }

  /**
   * Smoothly fans eliminated slices back into the 360° disc around the currently anchored option
   * when tapping Restore in Elimination mode (calibrated to [RollSpeed]).
   */
  fun animateRestoreEliminated(preset: DiePreset, speed: RollSpeed) {
    if (isSpinning) return
    val previousSlices = slices
    val previousKeys = previousSlices.map { it.option.key }.toSet()
    val anchorKey = activeOption?.key

    activePreset = preset
    eliminatedKeys = emptySet()
    retainedWinnerKey = null
    val fullSlices = computeDisplaySlices(preset, emptySet(), retainedWinner = null)
    targetSlices = fullSlices

    val durationMs = when (speed) {
      RollSpeed.INSTANT -> 0
      RollSpeed.QUICK -> 200
      RollSpeed.CLASSIC -> 320
    }
    val returningKeys = fullSlices.map { it.option.key }.toSet() - previousKeys
    if (durationMs <= 0 || returningKeys.isEmpty() || previousSlices.isEmpty()) {
      cancelMorph(snapToTarget = false)
      applyRenderedSlices(fullSlices)
      rotationDegrees = rotationForOptionKey(fullSlices, anchorKey)
      activeOption =
        sliceAt(fullSlices, rotationDegrees)?.option ?: fullSlices.firstOrNull()?.option
      return
    }

    cancelMorph(snapToTarget = false)
    val generation = ++morphGeneration
    isMorphing = true
    val weightedBase = fullSlices.map { slice ->
      slice.option to slice.option.clampedWeight(MAX_WHEEL_WEIGHT).toFloat()
    }
    val anchorOffsetRatio = anchorKey?.let { key ->
      val prevAnchor = previousSlices.firstOrNull { it.option.key == key }
      if (prevAnchor != null && prevAnchor.sweepAngleDeg > 0.01f) {
        val ptrAngle = WheelMechanics.pointerWheelAngle(rotationDegrees)
        ((ptrAngle - prevAnchor.startAngleDeg) / prevAnchor.sweepAngleDeg).coerceIn(0.15f, 0.85f)
      } else null
    } ?: 0.5f

    morphJob = scope.launch {
      val anim = Animatable(0f)
      anim.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
      ) {
        if (generation != morphGeneration) return@animateTo
        val t = value.coerceIn(0f, 1f)
        val frameWeighted = weightedBase.map { [opt, fullWeight] ->
          val w = if (opt.key in returningKeys) fullWeight * t else fullWeight
          opt to w
        }
        val frameSlices = WheelMechanics.computeAnimatedSlices(frameWeighted)
        val returningAlpha = ((t - 0.45f) / 0.55f).coerceIn(0f, 1f)
        val alphas = returningKeys.associateWith { returningAlpha }
        applyRenderedSlices(frameSlices, alphas)
        // Anchor the current slice under the pawl so restored slices bloom symmetrically around it.
        if (anchorKey != null) {
          val anchored = frameSlices.firstOrNull { it.option.key == anchorKey }
          if (anchored != null) {
            val ptrPos = anchored.startAngleDeg + anchored.sweepAngleDeg * anchorOffsetRatio
            rotationDegrees = normalizeDegrees(360f - ptrPos)
          }
        }
      }
      if (generation == morphGeneration) {
        isMorphing = false
        morphJob = null
        applyRenderedSlices(fullSlices)
        if (anchorKey != null) {
          val anchored = fullSlices.firstOrNull { it.option.key == anchorKey }
          if (anchored != null) {
            val ptrPos = anchored.startAngleDeg + anchored.sweepAngleDeg * anchorOffsetRatio
            rotationDegrees = normalizeDegrees(360f - ptrPos)
          }
        }
        activeOption =
          sliceAt(fullSlices, rotationDegrees)?.option ?: fullSlices.firstOrNull()?.option
      }
    }
  }

  private fun startLaunchMorphIfNeeded(
    previousSlices: List<WheelSlice>,
    nextSlices: List<WheelSlice>,
    outgoingWinnerKey: String?,
    collapseDurationMs: Int,
    bloomDurationMs: Int
  ) {
    cancelMorph(snapToTarget = false)
    val isEliminationCollapse = collapseDurationMs > 0 &&
        outgoingWinnerKey != null &&
        previousSlices.any { it.option.key == outgoingWinnerKey } &&
        nextSlices.none { it.option.key == outgoingWinnerKey } &&
        nextSlices.isNotEmpty()
    val previousKeys = previousSlices.map { it.option.key }.toSet()
    val returningKeys = nextSlices.map { it.option.key }.toSet() - previousKeys
    val isAutoRestoreBloom = bloomDurationMs > 0 &&
        returningKeys.isNotEmpty() &&
        previousSlices.isNotEmpty()

    if (!isEliminationCollapse && !isAutoRestoreBloom) {
      applyRenderedSlices(nextSlices)
      return
    }

    val generation = ++morphGeneration
    isMorphing = true
    if (isEliminationCollapse) {
      val nextColorByKey = nextSlices.associate { it.option.key to it.option.paletteSlot }
      val ordered = previousSlices.map { slice ->
        val stableOption = nextColorByKey[slice.option.key]?.let { slot ->
          slice.option.copy(paletteSlot = slot)
        } ?: slice.option
        stableOption to stableOption.clampedWeight(MAX_WHEEL_WEIGHT).toFloat()
      }
      morphJob = scope.launch {
        val anim = Animatable(0f)
        anim.animateTo(
          targetValue = 1f,
          animationSpec = tween(durationMillis = collapseDurationMs, easing = FastOutSlowInEasing)
        ) {
          if (generation != morphGeneration) return@animateTo
          val t = value.coerceIn(0f, 1f)
          val frameWeighted = ordered.map { [opt, fullWeight] ->
            val w = if (opt.key == outgoingWinnerKey) fullWeight * (1f - t) else fullWeight
            opt to w
          }
          val fadeAlpha = (1f - (t / 0.35f)).coerceIn(0f, 1f)
          applyRenderedSlices(
            WheelMechanics.computeAnimatedSlices(frameWeighted),
            mapOf(outgoingWinnerKey to fadeAlpha)
          )
        }
        if (generation == morphGeneration) {
          isMorphing = false
          morphJob = null
          applyRenderedSlices(nextSlices)
        }
      }
    } else {
      val ordered = nextSlices.map { slice ->
        slice.option to slice.option.clampedWeight(MAX_WHEEL_WEIGHT).toFloat()
      }
      morphJob = scope.launch {
        val anim = Animatable(0f)
        anim.animateTo(
          targetValue = 1f,
          animationSpec = tween(durationMillis = bloomDurationMs, easing = FastOutSlowInEasing)
        ) {
          if (generation != morphGeneration) return@animateTo
          val t = value.coerceIn(0f, 1f)
          val frameWeighted = ordered.map { [opt, fullWeight] ->
            val w = if (opt.key in returningKeys) fullWeight * t else fullWeight
            opt to w
          }
          val fadeInAlpha = ((t - 0.45f) / 0.55f).coerceIn(0f, 1f)
          applyRenderedSlices(
            WheelMechanics.computeAnimatedSlices(frameWeighted),
            returningKeys.associateWith { fadeInAlpha }
          )
        }
        if (generation == morphGeneration) {
          isMorphing = false
          morphJob = null
          applyRenderedSlices(nextSlices)
        }
      }
    }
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

    val previousSlices = slices
    val outgoingWinnerKey = retainedWinnerKey

    retainedWinnerKey = null
    eliminatedKeys = nextEliminatedKeys
    val activeSlices = computeDisplaySlices(activePreset, eliminatedKeys, retainedWinner = null)
    targetSlices = activeSlices

    val targetSlice = activeSlices.firstOrNull { it.option.key == selectedOption.key }
      ?: activeSlices.firstOrNull()
      ?: return

    val isFinalSurvivorSpin = activeSlices.size == 1
    if (isFinalSurvivorSpin) {
      pendingOption = targetSlice.option
      isSpinning = true
      val revealMs = when {
        !animate || speed == RollSpeed.INSTANT -> 0
        speed == RollSpeed.QUICK -> 340
        else -> 480
      }
      if (revealMs <= 0) {
        cancelMorph(snapToTarget = false)
        applyRenderedSlices(activeSlices)
        rotationDegrees =
          normalizeDegrees(rotationForOptionKey(activeSlices, targetSlice.option.key))
        finishSpin(targetSlice.option, feedback = animate, recordRoll = animate)
        return
      }

      // Curtain Close -> Crowned Bloom: zero wheel spinning, zero radial-to-top teleport!
      cancelMorph(snapToTarget = false)
      val finalPegs = WheelMechanics.wheelPegs(activeSlices)
      val outgoingSlice = outgoingWinnerKey?.let { key ->
        previousSlices.firstOrNull { it.option.key == key }
      }
      val hasCurtainCollapse = outgoingSlice != null && previousSlices.size >= 2
      val anchorMidCanvasDeg =
        outgoingSlice?.let { rotationDegrees + it.midAngleDeg } ?: rotationDegrees
      val ordered = if (hasCurtainCollapse) {
        previousSlices.map { slice ->
          val stableOpt = if (slice.option.key == targetSlice.option.key) {
            slice.option.copy(paletteSlot = targetSlice.option.paletteSlot)
          } else {
            slice.option
          }
          stableOpt to stableOpt.clampedWeight(MAX_WHEEL_WEIGHT).toFloat()
        }
      } else {
        emptyList()
      }

      val morphGen = ++morphGeneration
      isMorphing = true
      motionJob = scope.launch {
        val anim = Animatable(0f)
        anim.animateTo(
          targetValue = 1f,
          animationSpec = tween(durationMillis = revealMs, easing = FastOutSlowInEasing)
        ) {
          if (generation != motionGeneration || morphGen != morphGeneration) return@animateTo
          val t = value.coerceIn(0f, 1f)
          if (hasCurtainCollapse) {
            val outKey = checkNotNull(outgoingWinnerKey)
            val remainingWeight = (1f - t).coerceAtLeast(0.0005f)
            val frameWeighted = ordered.map { [opt, fullWeight] ->
              val w = if (opt.key == outKey) fullWeight * remainingWeight else fullWeight
              opt to w
            }
            val frameSlices = WheelMechanics.computeAnimatedSlices(frameWeighted)
            val curOut = frameSlices.firstOrNull { it.option.key == outKey }
            if (curOut != null) {
              // Pin outgoing slice midpoint in place so both spokes close symmetrically into the pawl
              // while the surviving slice stays 100% stationary (zero spinning text).
              rotationDegrees = normalizeDegrees(anchorMidCanvasDeg - curOut.midAngleDeg)
            }
            val outLabelAlpha = (1f - (t / 0.25f)).coerceIn(0f, 1f)
            val survivorRadialAlpha = (1f - (t / 0.35f)).coerceIn(0f, 1f)
            val alphas = mapOf(
              outKey to outLabelAlpha,
              targetSlice.option.key to survivorRadialAlpha
            )
            applyRenderedSlices(frameSlices, labelAlphas = alphas, overridePegs = finalPegs)
            spokeAlpha = (1f - ((t - 0.70f) / 0.25f)).coerceIn(0f, 1f)
            val heroRaw = ((t - 0.48f) / 0.52f).coerceIn(0f, 1f)
            if (heroRaw > 0.001f) {
              finaleHeroSlice = targetSlice
              finaleHeroProgress = FastOutSlowInEasing.transform(heroRaw)
            } else {
              finaleHeroSlice = null
              finaleHeroProgress = 0f
            }
          } else {
            applyRenderedSlices(
              activeSlices,
              labelAlphas = mapOf(targetSlice.option.key to 0f),
              overridePegs = finalPegs
            )
            spokeAlpha = 0f
            finaleHeroSlice = targetSlice
            finaleHeroProgress = FastOutSlowInEasing.transform(t)
          }
        }
        if (generation == motionGeneration) {
          isMorphing = false
          morphJob = null
          spokeAlpha = 1f
          finaleHeroSlice = null
          finaleHeroProgress = 0f
          applyRenderedSlices(activeSlices)
          rotationDegrees =
            normalizeDegrees(rotationForOptionKey(activeSlices, targetSlice.option.key))
          finishSpin(targetSlice.option, feedback = true, recordRoll = true)
        }
      }
      return
    }

    val weight = targetSlice.option.clampedWeight(MAX_WHEEL_WEIGHT)
    val allEqualUnit = activeSlices.all { it.option.clampedWeight(MAX_WHEEL_WEIGHT) == 1 }
    val pegSubdivisions = when {
      weight > 1 -> weight
      allEqualUnit && activeSlices.size <= 2 -> 4
      allEqualUnit && activeSlices.size <= 4 -> 2
      else -> 1
    }
    val positionFraction = pickSafePositionFraction(pegSubdivisions)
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
      cancelMorph(snapToTarget = false)
      applyRenderedSlices(activeSlices)
      rotationDegrees = normalizeDegrees(targetRotation)
      finishSpin(targetSlice.option, feedback = animate, recordRoll = animate)
      return
    }

    val collapseMs = if (speed == RollSpeed.QUICK) 150 else 240
    val bloomMs = if (speed == RollSpeed.QUICK) 160 else 260
    startLaunchMorphIfNeeded(
      previousSlices = previousSlices,
      nextSlices = activeSlices,
      outgoingWinnerKey = outgoingWinnerKey,
      collapseDurationMs = collapseMs,
      bloomDurationMs = bloomMs
    )

    val startRotation = rotationDegrees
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
        val crossings = WheelMechanics.countPegCrossings(pegAngles, prevRotation, current)
        rotationDegrees = current
        if (crossings > 0) {
          val speedFactor = (abs(frameDelta) / 14f).coerceIn(0.08f, 1f)
          triggerPegTick(speedFactor = speedFactor, spinDirection = 1f)
        }
        prevRotation = current
      }
      if (generation == motionGeneration) {
        cancelMorph(snapToTarget = true)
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
      val previousSlices = slices
      val outgoingWinnerKey = retainedWinnerKey
      retainedWinnerKey = null
      eliminatedKeys = nextEliminatedKeys
      val activeSlices = computeDisplaySlices(activePreset, eliminatedKeys, retainedWinner = null)
      targetSlices = activeSlices
      startLaunchMorphIfNeeded(
        previousSlices = previousSlices,
        nextSlices = activeSlices,
        outgoingWinnerKey = outgoingWinnerKey,
        collapseDurationMs = 180,
        bloomDurationMs = 220
      )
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
    activeOption = sliceAt(targetSlices, next)?.option ?: activeOption
  }

  fun release(angularVelocityDegPerSec: Float) {
    if (!dragging) return
    dragging = false
    val generation = cancelMotion()
    val clampedVel = angularVelocityDegPerSec.coerceIn(-MAX_FLICK_VEL, MAX_FLICK_VEL)
    val absVel = abs(clampedVel)
    val finalSlices = targetSlices

    if (absVel < MIN_FLICK_VEL) {
      cancelMorph(snapToTarget = true)
      val landed = sliceAt(finalSlices, rotationDegrees)?.option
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
    val expectedLanding = sliceAt(finalSlices, targetRotation)?.option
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
        val crossings = WheelMechanics.countPegCrossings(pegAngles, prevRotation, current)
        rotationDegrees = current
        if (crossings > 0) {
          val speedFactor = (abs(frameDelta) / 14f).coerceIn(0.08f, 1f)
          triggerPegTick(speedFactor = speedFactor, spinDirection = direction)
        }
        prevRotation = current
      }
      if (generation == motionGeneration) {
        cancelMorph(snapToTarget = true)
        rotationDegrees = normalizeDegrees(targetRotation)
        val landed = sliceAt(finalSlices, rotationDegrees)?.option ?: expectedLanding
        if (landed != null) {
          finishSpin(landed, feedback = true, recordRoll = true)
        } else {
          isSpinning = false
        }
      }
    }
  }

  /** Finish any in-flight spin, morph, or drag cleanly when Android hides the UI. */
  fun settleForBackground() {
    if (!isSpinning && !isMorphing) return
    val wasSpinning = isSpinning
    val landed = pendingOption ?: sliceAt(targetSlices, rotationDegrees)?.option
    cancelMotion()
    cancelMorph(snapToTarget = true)
    dragging = false
    pointerDeflectionDeg = 0f
    if (wasSpinning && landed != null) {
      rotationDegrees = rotationForOptionKey(targetSlices, landed.key)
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

    /**
     * Picks an organic landing fraction across the wide interior of a slice (up to ~84–95% of
     * slice width) while keeping clear of both outer boundary pegs and intra-slice unit pegs
     * (`k / weight`), so button spins feel as natural as hand flicks without resting on a peg.
     */
    internal fun pickSafePositionFraction(
      weight: Int,
      nextRandomFloat: () -> Float = Random::nextFloat
    ): Float {
      val clampedWeight = weight.coerceIn(1, MAX_WHEEL_WEIGHT)
      val sample = nextRandomFloat().coerceIn(0f, 0.999999f)
      if (clampedWeight <= 1) {
        return 0.08f + sample * 0.84f
      }
      val scaled = sample * clampedWeight
      val slot = scaled.toInt().coerceIn(0, clampedWeight - 1)
      val local = scaled - slot
      val slotMargin = (0.065f * clampedWeight).coerceIn(0.13f, 0.22f)
      val safeLocal = slotMargin + local * (1f - 2f * slotMargin)
      return (slot + safeLocal) / clampedWeight
    }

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
