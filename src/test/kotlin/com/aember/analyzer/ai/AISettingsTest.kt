package com.aember.analyzer.ai

import com.aember.analyzer.domain.ai.AISettings
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor

class AISettingsTest {

    private val base = AISettings()

    @Test
    fun `an empty spec changes nothing`() {
        assertThat(base.withOverrides("")).isEqualTo(base)
        assertThat(base.withOverrides(" , ,")).isEqualTo(base)
    }

    @Test
    fun `boolean, int and double settings are parsed`() {
        val changed = base.withOverrides("bankRestraint=true,keyCheatHoldWindow=7,reapWeight=1.75")

        assertThat(changed.keys.bankRestraint).isTrue()
        assertThat(changed.keys.keyCheatHoldWindow).isEqualTo(7)
        assertThat(changed.core.reapWeight).isEqualTo(1.75)
    }

    @Test
    fun `only the named settings change`() {
        val changed = base.withOverrides("reapWeight=1.75,bankRestraint=true")

        assertThat(changed).isEqualTo(
            base.copy(core = base.core.copy(reapWeight = 1.75), keys = base.keys.copy(bankRestraint = true))
        )
    }

    @Test
    fun `the original is left untouched`() {
        base.withOverrides("reapWeight=1.75")

        assertThat(base).isEqualTo(AISettings())
    }

    @Test
    fun `overrides apply on top of a profile`() {
        val changed = AISettings.AGGRESSIVE.withOverrides("reapWeight=2.0")

        assertThat(changed).isEqualTo(AISettings.AGGRESSIVE.copy(core = AISettings.AGGRESSIVE.core.copy(reapWeight = 2.0)))
    }

    @Test
    fun `the profile name can be overridden`() {
        assertThat(base.withOverrides("name=variant")).isEqualTo(base.copy(name = "variant"))
    }

    @Test
    fun `spaces around pairs, keys and values are ignored`() {
        assertThat(base.withOverrides(" reapWeight = 1.75 , bankRestraint = true "))
            .isEqualTo(base.withOverrides("reapWeight=1.75,bankRestraint=true"))
    }

    @Test
    fun `a value may contain an equals sign`() {
        assertThat(base.withOverrides("name=a=b").name).isEqualTo("a=b")
    }

    @Test
    fun `the last of repeated keys wins`() {
        assertThat(base.withOverrides("reapWeight=1.5,reapWeight=2.5").core.reapWeight).isEqualTo(2.5)
    }

    @Test
    fun `a pair without a value is rejected`() {
        assertThatThrownBy { base.withOverrides("reapWeight") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("bad AI override 'reapWeight'")
    }

    @Test
    fun `an unknown setting is rejected`() {
        assertThatThrownBy { base.withOverrides("reapWeight=2.0,noSuchSetting=1") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("unknown AI setting 'noSuchSetting'")
    }

    @Test
    fun `a group name is not a setting`() {
        assertThatThrownBy { base.withOverrides("core=1") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessage("unknown AI setting 'core'")
    }

    @Test
    fun `values of the wrong type are rejected`() {
        listOf("bankRestraint=yes", "bankRestraint=TRUE", "keyCheatHoldWindow=1.5", "reapWeight=high").forEach { spec ->
            assertThatThrownBy { base.withOverrides(spec) }
                .describedAs(spec)
                .isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    /** Overrides are flat, so a name used by two groups would change both. */
    @Test
    fun `setting names are unique across groups`() {
        val names = AISettings::class.memberProperties
            .filter { it.name != "name" }
            .flatMap { group -> group.get(base)!!::class.primaryConstructor!!.parameters.map { it.name!! } }

        assertThat(names).doesNotHaveDuplicates()
    }

    @Test
    fun `every setting can be overridden with its own value`() {
        AISettings::class.memberProperties.filter { it.name != "name" }.forEach { group ->
            val settings = group.get(base)!!
            // A comma separates pairs, so a value holding one cannot be written in a spec.
            val spec = settings::class.memberProperties
                .map { it.name to it.getter.call(settings).toString() }
                .filterNot { (_, value) -> ',' in value }
                .joinToString(",") { (key, value) -> "$key=$value" }

            assertThat(base.withOverrides(spec)).describedAs(group.name).isEqualTo(base)
        }
    }

    @Test
    fun `the profiles have their own names and leaning`() {
        assertThat(AISettings.DEFAULT).isEqualTo(base)
        assertThat(AISettings.AGGRESSIVE.name).isEqualTo("aggressive")
        assertThat(AISettings.AGGRESSIVE.core.fightWeight).isGreaterThan(AISettings.AGGRESSIVE.core.reapWeight)
        assertThat(AISettings.ECONOMIC.name).isEqualTo("economic")
        assertThat(AISettings.ECONOMIC.core.reapWeight).isGreaterThan(AISettings.ECONOMIC.core.fightWeight)
    }
}
