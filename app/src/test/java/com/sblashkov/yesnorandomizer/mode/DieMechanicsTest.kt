package com.sblashkov.yesnorandomizer.mode

import com.sblashkov.yesnorandomizer.widget.MODE_YES_NO
import com.sblashkov.yesnorandomizer.widget.OUTCOME_NO
import com.sblashkov.yesnorandomizer.widget.OUTCOME_YES
import com.sblashkov.yesnorandomizer.widget.QuickDecisionEngine
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import org.junit.Assert.assertEquals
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
      title = "1–6 Die",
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
  fun formatTallySummaryFormatsTwoThreeCustomAndNumericDiceCleanly() {
    // 1. Classic 2-option Yes / No keeps exact "#3 · 2 Yes · 1 No" and "2 Yes · 1 No"
    val yesNo = DieMechanics.previewYesNoPreset()
    var state = QuickDecisionState(modeId = MODE_YES_NO)
    state = QuickDecisionEngine.recordOptionOutcome(state, yesNo.options[0], MODE_YES_NO)
    state = QuickDecisionEngine.recordOptionOutcome(state, yesNo.options[0], MODE_YES_NO)
    state = QuickDecisionEngine.recordOptionOutcome(state, yesNo.options[1], MODE_YES_NO)
    assertEquals("#3 · 2 Yes · 1 No", DieMechanics.formatTallySummary(yesNo, state, true))
    assertEquals("2 Yes · 1 No", DieMechanics.formatTallySummary(yesNo, state, false))

    // 2. 4-option custom die hides 0-count options and orders by highest count
    val fourWay = DiePreset(
      id = "custom_lunch",
      title = "Lunch",
      options = listOf(
        DieOption("opt_1", "Pizza", 1, DiePaletteSlot.SLOT_0),
        DieOption("opt_2", "Tacos", 1, DiePaletteSlot.SLOT_1),
        DieOption("opt_3", "Sushi", 1, DiePaletteSlot.SLOT_2),
        DieOption("opt_4", "Salad", 1, DiePaletteSlot.SLOT_3)
      ),
      isBuiltIn = false
    )
    var lunchState = QuickDecisionState(modeId = fourWay.id)
    lunchState = QuickDecisionEngine.recordOptionOutcome(lunchState, fourWay.options[2], fourWay.id)
    lunchState = QuickDecisionEngine.recordOptionOutcome(lunchState, fourWay.options[2], fourWay.id)
    lunchState = QuickDecisionEngine.recordOptionOutcome(lunchState, fourWay.options[0], fourWay.id)
    assertEquals(
      "#3 · 2 Sushi · 1 Pizza",
      DieMechanics.formatTallySummary(fourWay, lunchState, includeTotalPrefix = true)
    )

    // 3. Classic 1-6 numeric die uses "4: 2 · 6: 1" so "2 4" never reads as "24"
    val classicD6 = DiePreset(
      id = MODE_CLASSIC_D6,
      title = "1–6 Die",
      options = (1..6).map { pip ->
        DieOption(
          "$OUTCOME_D6_PREFIX$pip",
          pip.toString(),
          1,
          DiePaletteSlot.fromIndex(pip - 1),
          true
        )
      },
      isBuiltIn = true
    )
    var d6State = QuickDecisionState(modeId = MODE_CLASSIC_D6)
    d6State =
      QuickDecisionEngine.recordOptionOutcome(d6State, classicD6.options[3], MODE_CLASSIC_D6)
    d6State =
      QuickDecisionEngine.recordOptionOutcome(d6State, classicD6.options[3], MODE_CLASSIC_D6)
    d6State =
      QuickDecisionEngine.recordOptionOutcome(d6State, classicD6.options[5], MODE_CLASSIC_D6)
    assertEquals(
      "#3 · 4: 2 · 6: 1",
      DieMechanics.formatTallySummary(classicD6, d6State, includeTotalPrefix = true)
    )
    assertEquals(
      "4: 2 · 6: 1",
      DieMechanics.formatTallySummary(classicD6, d6State, includeTotalPrefix = false)
    )
  }
}
