package com.sblashkov.yesnorandomizer.mode

import com.sblashkov.yesnorandomizer.widget.OUTCOME_NO
import com.sblashkov.yesnorandomizer.widget.OUTCOME_YES
import com.sblashkov.yesnorandomizer.widget.QuickDecisionEngine
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DieMechanicsTest {

  @Test
  fun allocateSixFacesPreservesClassicAlternatingYesNoAndRightHandedD6SumToSeven() {
    val yesNo = DieMechanics.previewYesNoPreset()
    val yesNoFaces = DieMechanics.allocateSixFaces(yesNo).map { it.key }
    assertEquals(
      listOf(OUTCOME_YES, OUTCOME_NO, OUTCOME_YES, OUTCOME_NO, OUTCOME_YES, OUTCOME_NO),
      yesNoFaces
    )

    val classicD6 = DiePreset(
      id = MODE_CLASSIC_D6,
      title = "Classic die",
      options = (1..6).map { pip ->
        DieOption(
          key = "$OUTCOME_D6_PREFIX$pip",
          label = pip.toString(),
          paletteSlot = DiePaletteSlot.fromIndex(pip - 1),
          isBuiltInLabel = true
        )
      },
      isBuiltIn = true
    )
    val d6Pips = DieMechanics.allocateSixFaces(classicD6).map { it.label.toInt() }
    assertEquals(listOf(1, 6, 2, 5, 3, 4), d6Pips)
    // Opposite cube pairs: (FRONT, BACK), (TOP, BOTTOM), (LEFT, RIGHT)
    assertEquals(7, d6Pips[0] + d6Pips[1])
    assertEquals(7, d6Pips[2] + d6Pips[3])
    assertEquals(7, d6Pips[4] + d6Pips[5])
  }

  @Test
  fun allocateSixFacesGuaranteesEveryOptionAppearsAndHonorsWeightsAcrossTwoToSixOptions() {
    // 3 equal options -> 2 opposite faces each [opt0, opt0, opt1, opt1, opt2, opt2]
    val threeWay = DiePreset(
      id = MODE_YES_NO_MAYBE,
      title = "Yes / No / Maybe",
      options = listOf(
        DieOption(OUTCOME_YES, "Yes", 1, DiePaletteSlot.SLOT_0, true),
        DieOption(OUTCOME_NO, "No", 1, DiePaletteSlot.SLOT_1, true),
        DieOption(OUTCOME_MAYBE, "Maybe", 1, DiePaletteSlot.SLOT_2, true)
      ),
      isBuiltIn = true
    )
    val threeFaces = DieMechanics.allocateSixFaces(threeWay).map { it.key }
    assertEquals(
      listOf(OUTCOME_YES, OUTCOME_YES, OUTCOME_NO, OUTCOME_NO, OUTCOME_MAYBE, OUTCOME_MAYBE),
      threeFaces
    )

    // Weighted 3-option die [4x, 1x, 1x] -> 4 faces for opt0, 1 for opt1, 1 for opt2
    val weightedThree = CustomDieRecord(
      id = "custom_1",
      title = "Lunch",
      options = listOf(
        DieOption("opt_1", "Pizza", weight = 4, paletteSlot = DiePaletteSlot.SLOT_0),
        DieOption("opt_2", "Sushi", weight = 1, paletteSlot = DiePaletteSlot.SLOT_1),
        DieOption("opt_3", "Tacos", weight = 1, paletteSlot = DiePaletteSlot.SLOT_2)
      )
    ).toPreset()
    val weightedCounts = DieMechanics.allocateSixFaces(weightedThree)
      .groupingBy { it.key }
      .eachCount()
    assertEquals(4, weightedCounts["opt_1"])
    assertEquals(1, weightedCounts["opt_2"])
    assertEquals(1, weightedCounts["opt_3"])

    // 4 and 5 equal options still give every option at least 1 physical cube face
    for (optionCount in 2..6) {
      val preset = DiePreset(
        id = "custom_$optionCount",
        title = "Custom $optionCount",
        options = (1..optionCount).map { idx ->
          DieOption(
            "opt_$idx",
            "Option $idx",
            weight = 1,
            paletteSlot = DiePaletteSlot.fromIndex(idx - 1)
          )
        },
        isBuiltIn = false
      )
      val faces = DieMechanics.allocateSixFaces(preset)
      assertEquals(6, faces.size)
      for (opt in preset.options) {
        assertTrue("Missing ${opt.key} on 6-face cube", faces.any { it.key == opt.key })
      }
    }
  }

  @Test
  fun chooseWeightedOptionMatchesExactWeightSharesEvenWhenNotDividingSix() {
    // 4 equal options -> exact 25% each (1/4), 5 equal options -> exact 20% each (1/5)
    val fiveOptions = (1..5).map { idx ->
      DieOption(
        "opt_$idx",
        "Item $idx",
        weight = 1,
        paletteSlot = DiePaletteSlot.fromIndex(idx - 1)
      )
    }
    val chosenFive = (0 until 5).map { bucket ->
      DieMechanics.chooseWeightedOption(fiveOptions) { total ->
        assertEquals(5, total)
        bucket
      }.key
    }
    assertEquals(listOf("opt_1", "opt_2", "opt_3", "opt_4", "opt_5"), chosenFive)

    // Weighted [3x, 2x, 1x] -> total 6: buckets 0..2 -> opt_1, 3..4 -> opt_2, 5 -> opt_3
    val weighted = listOf(
      DieOption("opt_1", "A", weight = 3),
      DieOption("opt_2", "B", weight = 2),
      DieOption("opt_3", "C", weight = 1)
    )
    val draws = (0 until 6).map { bucket ->
      DieMechanics.chooseWeightedOption(weighted) { bucket }.key
    }
    assertEquals(listOf("opt_1", "opt_1", "opt_1", "opt_2", "opt_2", "opt_3"), draws)
  }

  @Test
  fun customPresetCodecRoundTripsUnicodeEmojisAndReservedDelimitersLosslessly() {
    val original = listOf(
      CustomDieRecord(
        id = "custom_1",
        title = "Dinner; Night | 100% 🍕",
        options = listOf(
          DieOption("opt_1", "Pizza | 50%", weight = 5, paletteSlot = DiePaletteSlot.SLOT_0),
          DieOption("opt_2", "Sushi; 🍣", weight = 2, paletteSlot = DiePaletteSlot.SLOT_1),
          DieOption("opt_3", "Tacos\n🌮", weight = 1, paletteSlot = DiePaletteSlot.SLOT_2)
        )
      )
    )
    val encoded = DieMechanics.serializeCustomPresets(original)
    val decoded = DieMechanics.deserializeCustomPresets(encoded)
    assertEquals(original, decoded)
  }

  @Test
  fun tallyKeepsAllSixOptionsInPresetOrderAndLooksCountsUpByKey() {
    val options = (0..5).map { index ->
      DieOption(
        "option_$index",
        "A longer option name $index",
        paletteSlot = DiePaletteSlot.fromIndex(index)
      )
    }
    val preset = DiePreset("custom", "Weekend plans", options, isBuiltIn = false)
    var state = QuickDecisionState(modeId = preset.id)
    for (index in listOf(4, 4, 1, 3)) {
      state = QuickDecisionEngine.recordOptionOutcome(state, options[index], preset.id)
    }
    assertEquals(options, preset.tallyEntries(state).map { it.option })
    assertEquals(listOf(0, 1, 0, 1, 2, 0), preset.tallyEntries(state).map { it.count })
    val renamed = preset.copy(options = options.reversed().map { it.copy(label = "Renamed") })
    assertEquals(listOf(0, 2, 1, 0, 1, 0), renamed.tallyEntries(state).map { it.count })
  }

  @Test
  fun physicalSixFaceValidationAndFairnessInvariantsHoldForEveryPartition() {
    // Only exact divisors of 6 (2, 3, 6) map cleanly onto a 6-sided cube without rounding
    assertTrue(DieMechanics.isValidWeightTotal(2))
    assertTrue(DieMechanics.isValidWeightTotal(3))
    assertTrue(DieMechanics.isValidWeightTotal(6))
    for (invalid in listOf(0, 1, 4, 5, 7, 8, 10, 12)) {
      assertFalse("Expected $invalid to be invalid", DieMechanics.isValidWeightTotal(invalid))
    }

    assertEquals(5, DieMechanics.maxWeightForOptionCount(2))
    assertEquals(4, DieMechanics.maxWeightForOptionCount(3))
    assertEquals(3, DieMechanics.maxWeightForOptionCount(4))
    assertEquals(2, DieMechanics.maxWeightForOptionCount(5))
    assertEquals(1, DieMechanics.maxWeightForOptionCount(6))

    assertEquals(listOf(3, 3), DieMechanics.exactFaceCounts(listOf(1, 1)))
    assertEquals(listOf(4, 2), DieMechanics.exactFaceCounts(listOf(2, 1)))
    assertEquals(listOf(2, 2, 2), DieMechanics.exactFaceCounts(listOf(1, 1, 1)))
    assertNull(DieMechanics.exactFaceCounts(listOf(1, 1, 1, 1)))
    assertNull(DieMechanics.exactFaceCounts(listOf(3, 1)))
    assertNull(DieMechanics.exactFaceCounts(listOf(4, 3)))

    // Opposite cube pairs in DiceFace order: (FRONT=0, BACK=1), (TOP=2, BOTTOM=3), (LEFT=4, RIGHT=5)
    val oppositePairs = listOf(0 to 1, 2 to 3, 4 to 5)

    // Verify all 10 valid face partitions of 6 obey geometric fairness:
    // - any option with exactly 2 faces sits on an exact opposite pair
    // - any option with exactly 4 faces forms a 4-face equatorial band (2 full opposite pairs)
    val allPartitions = listOf(
      listOf(3, 3), listOf(4, 2), listOf(5, 1),
      listOf(2, 2, 2), listOf(3, 2, 1), listOf(4, 1, 1),
      listOf(2, 2, 1, 1), listOf(3, 1, 1, 1),
      listOf(2, 1, 1, 1, 1), listOf(1, 1, 1, 1, 1, 1)
    )
    for (weights in allPartitions) {
      val opts = weights.mapIndexed { i, w ->
        DieOption("opt_$i", "Opt $i", weight = w, paletteSlot = DiePaletteSlot.fromIndex(i))
      }
      val faces = DieMechanics.allocateSixFaces(DiePreset("p", "P", opts, isBuiltIn = false))
      assertEquals(6, faces.size)
      for ([i, w] in weights.withIndex()) {
        val key = "opt_$i"
        val indices = faces.indices.filter { faces[it].key == key }
        assertEquals("Exact face count for $weights[$i]", w, indices.size)
        if (w == 2) {
          assertTrue(
            "2-face option must sit on opposite cube faces for $weights (got $indices)",
            oppositePairs.any { [a, b] -> indices.contains(a) && indices.contains(b) }
          )
        }
        if (w == 4) {
          val fullOppositePairs = oppositePairs.count { [a, b] ->
            indices.contains(a) && indices.contains(b)
          }
          assertEquals(
            "4-face option must wrap a 4-face equatorial band (2 opposite pairs) for $weights",
            2,
            fullOppositePairs
          )
        }
      }
    }

    // Under-filled preview (sum=4) places 2 open '?' slots on opposite poles; sum=5 leaves 1 open slot
    val fourEqual = (0..3).map { DieOption("o$it", "O$it", weight = 1) }
    val preview4 = DieMechanics.previewSixFaces(fourEqual)
    val open4 = preview4.indices.filter { preview4[it] == null }
    assertEquals(2, open4.size)
    assertTrue(
      "2 open preview slots should be opposite poles (got $open4)",
      oppositePairs.any { [a, b] -> open4.contains(a) && open4.contains(b) }
    )
    val fiveEqual = (0..4).map { DieOption("o$it", "O$it", weight = 1) }
    assertEquals(1, DieMechanics.previewSixFaces(fiveEqual).count { it == null })
  }
}
