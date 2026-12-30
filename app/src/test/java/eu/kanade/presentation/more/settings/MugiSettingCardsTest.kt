package eu.kanade.presentation.more.settings

import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.presentation.components.MugiAccent
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class MugiSettingCardsTest {
    private fun row(name: String, on: Boolean = true) = Preference.PreferenceItem.TextPreference(title = name, enabled = on)
    private val note = Preference.PreferenceItem.InfoPreference("note")

    @Test fun `a card for each part, and one for loose settings`() {
        val b = mugiSettingBlocks(listOf(row("a"), row("b"), Preference.PreferenceGroup("Part", preferenceItems = listOf(row("c"), row("hidden", false), note, row("d"))), Preference.PreferenceGroup("Off", enabled = false, preferenceItems = listOf(row("e")))))
        b.map { it.name to it.items.map { i -> i.title } } shouldBe listOf(null to listOf("a", "b"), "Part" to listOf("c"), null to listOf("note"), null to listOf("d"))
        b.map { it.bare } shouldBe listOf(false, false, true, false)
        b.map { it.start } shouldBe listOf(0, 2, 3, 4)
    }

    @Test fun `a part with nothing to show has no empty card`() {
        mugiSettingBlocks(listOf(Preference.PreferenceGroup("Part", preferenceItems = listOf(row("x", false))))) shouldBe emptyList()
    }

    @Test fun `neighbours have their own color`() {
        (0..12).forEach { MugiSettingPicture.color(it) shouldNotBe MugiSettingPicture.color(it + 1) }
    }

    @Test fun `every theme you can pick has a color of its own`() {
        AppTheme.entries.filter { it.titleRes != null && it != AppTheme.MONET && it != AppTheme.MONOCHROME }.map { MugiAccent.fixed(it) }.shouldBeUnique()
        MugiAccent.fixed(AppTheme.DEFAULT) shouldBe MugiAccent.Red
    }
}
