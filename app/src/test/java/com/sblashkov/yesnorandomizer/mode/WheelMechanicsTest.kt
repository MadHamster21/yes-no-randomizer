package com.sblashkov.yesnorandomizer.mode

import com.sblashkov.yesnorandomizer.ui.AnswerWheelState
import com.sblashkov.yesnorandomizer.ui.resolveQuickSwitchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WheelMechanicsTest {

  private fun options(count: Int, weights: List<Int>? = null): List<DieOption> =
    List(count) { i ->
      DieOption(
        key = "opt_${i + 1}",
        label = "Option ${i + 1}",
        weight = weights?.getOrNull(i) ?: 1,
        paletteSlot = DiePaletteSlot.fromIndex(i),
        isBuiltInLabel = false,
        enabled = true
      )
    }

  @Test
  fun computeSlicesCoversFullCircleAndRespectsWeights() {
    val opts = options(4, listOf(1, 2, 3, 4))
    val slices = WheelMechanics.computeSlices(opts)
    assertEquals(4, slices.size)
    assertEquals(360f, slices.sumOf { it.sweepAngleDeg.toDouble() }.toFloat(), 0.05f)
    assertEquals(36f, slices[0].sweepAngleDeg, 0.05f)
    assertEquals(72f, slices[1].sweepAngleDeg, 0.05f)
    assertEquals(108f, slices[2].sweepAngleDeg, 0.05f)
    assertEquals(144f, slices[3].sweepAngleDeg, 0.05f)
    assertEquals(0f, slices[0].startAngleDeg, 0.01f)
    assertEquals(360f, slices.last().startAngleDeg + slices.last().sweepAngleDeg, 0.05f)
  }

  @Test
  fun seamAntiCollisionPreventsMatchingAdjacentOrWrapAroundPaletteSlots() {
    // With 12 curated palette slots, a 13-option wheel naturally wraps slot 0 at both index 0 and index 12.
    val slices = WheelMechanics.computeSlices(options(13))
    assertEquals(13, slices.size)
    assertEquals(12, DiePaletteSlot.entries.size)
    assertNotEquals(slices.first().option.paletteSlot, slices.last().option.paletteSlot)
    for (i in 1 until slices.size) {
      assertNotEquals(slices[i - 1].option.paletteSlot, slices[i].option.paletteSlot)
    }

    // Eliminating middle options on a 14-option wheel still guarantees no touching identical colors.
    val afterElim = WheelMechanics.computeSlices(
      options(14),
      eliminatedKeys = setOf(
        "opt_2",
        "opt_3",
        "opt_4",
        "opt_5",
        "opt_6",
        "opt_7",
        "opt_8",
        "opt_9",
        "opt_10",
        "opt_11",
        "opt_12"
      )
    )
    for (i in 1 until afterElim.size) {
      assertNotEquals(afterElim[i - 1].option.paletteSlot, afterElim[i].option.paletteSlot)
    }
    assertNotEquals(afterElim.first().option.paletteSlot, afterElim.last().option.paletteSlot)
  }

  @Test
  fun targetRotationRoundTripsToExactSliceAcrossSizesAndWeights() {
    val testCases = listOf(
      options(2, listOf(1, 1)),
      options(3, listOf(1, 4, 10)),
      options(6, listOf(1, 2, 3, 4, 5, 6)),
      options(17),
      options(50)
    )
    for (opts in testCases) {
      val slices = WheelMechanics.computeSlices(opts)
      for ([idx, slice] in slices.withIndex()) {
        val rot = WheelMechanics.targetRotationForSlice(
          currentRotationDeg = 137.5f,
          slice = slice,
          extraSpins = 4,
          positionFraction = 0.5f
        )
        assertTrue(
          "Target rotation must advance clockwise by at least 4 turns",
          rot > 137.5f + 4 * 360f
        )
        val landedIdx = WheelMechanics.sliceIndexAtRotation(slices, rot)
        assertEquals("Size=${opts.size} slice=$idx landed on $landedIdx", idx, landedIdx)
      }
    }
  }

  @Test
  fun pegAnglesSubdivideSmallWheelsAndCountCrossingsBothDirections() {
    val twoSlices = WheelMechanics.computeSlices(options(2))
    val twoPegs = WheelMechanics.pegAngles(twoSlices)
    assertEquals(8, twoPegs.size)

    val sixSlices = WheelMechanics.computeSlices(options(6))
    val sixPegs = WheelMechanics.pegAngles(sixSlices)
    assertEquals(6, sixPegs.size)

    // Full clockwise turn crosses every peg once.
    assertEquals(6, WheelMechanics.countPegCrossings(sixPegs, 10f, 370f))
    // Full counter-clockwise turn also crosses every peg once.
    assertEquals(6, WheelMechanics.countPegCrossings(sixPegs, 370f, 10f))
    // Half turn from 5° to 185° crosses 3 pegs (60° spacing).
    assertEquals(3, WheelMechanics.countPegCrossings(sixPegs, 5f, 185f))
    // Tiny movement inside a wedge crosses 0 pegs.
    assertEquals(0, WheelMechanics.countPegCrossings(sixPegs, 10f, 25f))
  }

  @Test
  fun weightedSlicesEmitUniformUnitPegsOuterNotchesAndAvoidPegLandings() {
    val weighted = WheelMechanics.computeSlices(options(6, listOf(5, 1, 1, 1, 1, 1)))
    val pegs = WheelMechanics.wheelPegs(weighted)
    assertEquals(10, pegs.size)
    assertEquals(6, pegs.count { it.isBoundary })
    assertEquals(4, pegs.count { !it.isBoundary })
    // Every peg sits strictly 36° apart around the entire rim (360 / 10).
    for (i in pegs.indices) {
      assertEquals(i * 36f, pegs[i].angleDeg, 0.05f)
    }
    val notches = WheelMechanics.unitNotchAngles(weighted)
    assertEquals(listOf(36f, 72f, 108f, 144f), notches.map { kotlin.math.round(it) })

    // Safe landing fractions span widely toward both edges while steering off peg boundaries.
    val lowEdge1 = AnswerWheelState.pickSafePositionFraction(weight = 1) { 0.0f }
    val highEdge1 = AnswerWheelState.pickSafePositionFraction(weight = 1) { 1.0f }
    assertTrue("Unit slice must allow near-start landings, got $lowEdge1", lowEdge1 <= 0.10f)
    assertTrue("Unit slice must allow near-end landings, got $highEdge1", highEdge1 >= 0.90f)

    val lowEdge4 = AnswerWheelState.pickSafePositionFraction(weight = 4) { 0.0f }
    val highEdge4 = AnswerWheelState.pickSafePositionFraction(weight = 4) { 0.999f }
    assertTrue("Weighted slice must reach outer slots cleanly, got $lowEdge4", lowEdge4 <= 0.08f)
    assertTrue(
      "Weighted slice must reach far outer slot cleanly, got $highEdge4",
      highEdge4 >= 0.92f
    )

    val landedEven2 = AnswerWheelState.pickSafePositionFraction(weight = 2) { 0.5f }
    assertTrue(
      "Must not sit on 0.50 peg boundary, got $landedEven2",
      abs(landedEven2 - 0.5f) >= 0.06f
    )
    val landedEven4 = AnswerWheelState.pickSafePositionFraction(weight = 4) { 0.5f }
    assertTrue(
      "Must not sit on 0.50 peg boundary, got $landedEven4",
      abs(landedEven4 - 0.5f) >= 0.05f
    )
  }

  @Test
  fun eligibleOptionsRespectsEnabledFlagAndElimination() {
    val opts = listOf(
      DieOption("a", "A", 1, DiePaletteSlot.SLOT_0, false, enabled = true),
      DieOption("b", "B", 1, DiePaletteSlot.SLOT_1, false, enabled = false),
      DieOption("c", "C", 1, DiePaletteSlot.SLOT_2, false, enabled = true),
      DieOption("d", "D", 1, DiePaletteSlot.SLOT_3, false, enabled = true)
    )
    assertEquals(listOf("a", "c", "d"), WheelMechanics.eligibleOptions(opts).map { it.key })
    assertEquals(
      listOf("c", "d"),
      WheelMechanics.eligibleOptions(opts, eliminatedKeys = setOf("a")).map { it.key }
    )
    // If every active option is eliminated, falls back safely to the active pool rather than empty.
    assertEquals(
      listOf("a", "c", "d"),
      WheelMechanics.eligibleOptions(opts, eliminatedKeys = setOf("a", "c", "d")).map { it.key }
    )
  }

  @Test
  fun parseBulkOptionsHandlesNewlinesCommasSemicolonsBulletsAndCap() {
    val raw = """
      1. Pizza
      2) Ramen
      - Tacos
      • Sushi, Burger; Salad
      * Pasta
      
    """.trimIndent()
    assertEquals(
      listOf("Pizza", "Ramen", "Tacos", "Sushi", "Burger", "Salad", "Pasta"),
      WheelMechanics.parseBulkOptions(raw)
    )
    assertEquals(3, WheelMechanics.parseBulkOptions(raw, maxCount = 3).size)
  }

  @Test
  fun customWheelJsonRoundTripPreservesEnabledAndWeights() {
    val records = listOf(
      CustomWheelRecord(
        id = "wheel_custom_1",
        title = "Lunch",
        options = listOf(
          DieOption("wopt_1", "Pizza", 5, DiePaletteSlot.SLOT_0, false, enabled = true),
          DieOption("wopt_2", "Salad", 1, DiePaletteSlot.SLOT_6, false, enabled = false),
          DieOption("wopt_3", "Ramen", 10, DiePaletteSlot.SLOT_7, false, enabled = true)
        )
      )
    )
    val encoded = WheelMechanics.serializeCustomWheels(records)
    val decoded = WheelMechanics.deserializeCustomWheels(encoded)
    assertEquals(records, decoded)
  }

  @Test
  fun quickSwitchPrefersPreviousToolAndCyclesSequentially() {
    assertEquals(
      DecisionTool.WHEEL,
      resolveQuickSwitchTarget(DecisionTool.DICE, previousTool = null, inRapidCycle = false)
    )
    assertEquals(
      DecisionTool.DICE,
      resolveQuickSwitchTarget(
        DecisionTool.WHEEL,
        previousTool = DecisionTool.DICE,
        inRapidCycle = false
      )
    )
    assertEquals(
      DecisionTool.WHEEL,
      resolveQuickSwitchTarget(
        DecisionTool.DICE,
        previousTool = DecisionTool.WHEEL,
        inRapidCycle = false
      )
    )
    assertEquals(
      DecisionTool.DICE,
      resolveQuickSwitchTarget(
        DecisionTool.WHEEL,
        previousTool = DecisionTool.DICE,
        inRapidCycle = true
      )
    )
  }
}
