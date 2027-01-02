package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.ai.settings.CardRuleSettings
import com.aember.analyzer.domain.ai.settings.ChoiceSettings
import com.aember.analyzer.domain.ai.settings.CombatSettings
import com.aember.analyzer.domain.ai.settings.CoreWeights
import com.aember.analyzer.domain.ai.settings.HouseSettings
import com.aember.analyzer.domain.ai.settings.KeyRaceSettings
import com.aember.analyzer.domain.ai.settings.WipeSettings
import kotlin.reflect.KClass
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor

/**
 * Configurable parameters that drive [TacticalAI] decision-making.
 *
 * All weights are relative; higher values make the AI prefer that action type.
 * Settings are grouped by topic: one constructor cannot hold them all (the JVM caps a method at 255
 * parameter slots). Add a setting to its group; names stay unique across groups, so overrides are flat.
 */
data class AISettings(
    val name: String = "tactical",
    val core: CoreWeights = CoreWeights(),
    val house: HouseSettings = HouseSettings(),
    val wipes: WipeSettings = WipeSettings(),
    val keys: KeyRaceSettings = KeyRaceSettings(),
    val combat: CombatSettings = CombatSettings(),
    val picks: ChoiceSettings = ChoiceSettings(),
    val cards: CardRuleSettings = CardRuleSettings()
) {
    /**
     * Copy with overrides from a "key=value,key=value" spec (Boolean / Int / Double / String fields),
     * used for ladder-free A/B experiments: `aiA=tactical:burstHold=true,chotaHoldAsKeyCheat=false`.
     */
    fun withOverrides(spec: String): AISettings {
        val overrides =
            spec.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .associate { pair ->
                    val (key, value) =
                        pair.split('=', limit = 2)
                            .also { require(it.size == 2) { "bad AI override '$pair'" } }
                    key.trim() to value.trim()
        }
        val unused = overrides.keys.toMutableSet()
        val changes = mutableMapOf<String, Any?>()
        if (unused.remove("name")) changes["name"] = overrides.getValue("name")
        for (group in groups()) {
            val value = group.get(this)!!
            val mine = parsed(value::class, overrides).also { unused -= it.keys }
            if (mine.isNotEmpty()) changes[group.name] = copyOf(value, mine)
        }
        require(unused.isEmpty()) { "unknown AI setting '${unused.first()}'" }
        return copyOf(this, changes) as AISettings
    }

    private fun groups() = AISettings::class.memberProperties.filter { it.name != "name" }

    private fun parsed(type: KClass<*>, overrides: Map<String, String>): Map<String, Any?> =
        type.primaryConstructor!!.parameters.filter { it.name in overrides }.associate { param ->
            val raw = overrides.getValue(param.name!!)
            param.name!! to when (param.type.classifier) {
                Boolean::class -> raw.toBooleanStrict()
                Int::class -> raw.toInt()
                Double::class -> raw.toDouble()
                String::class -> raw
                else -> throw IllegalArgumentException("unsupported type for '${param.name}'")
            }
        }

    /** `data.copy(...)` by property name. */
    private fun copyOf(data: Any, changes: Map<String, Any?>): Any {
        val constructor = data::class.primaryConstructor!!
        val properties = data::class.memberProperties.associateBy { it.name }
        return constructor.callBy(constructor.parameters.associateWith { p ->
            if (p.name in changes) changes[p.name] else properties.getValue(p.name!!).getter.call(data)
        })
    }

    companion object {
        /**
         * Default tactical profile: balances reaping, fighting, and ability usage.
         */
        val DEFAULT = AISettings()

        /**
         * Aggressive profile: prioritizes board control and combat over amber generation.
         */
        val AGGRESSIVE = AISettings(
            name = "aggressive",
            core = CoreWeights(
                reapWeight = 0.8,
                fightWeight = 1.3,
                actionAbilityWeight = 1.0,
                boardControlWeight = 0.8,
                threatRemovalWeight = 1.0
            )
        )

        /**
         * Economic profile: prioritizes reaping and forging keys quickly.
         */
        val ECONOMIC = AISettings(
            name = "economic",
            core = CoreWeights(
                reapWeight = 1.4,
                fightWeight = 0.6,
                actionAbilityWeight = 0.6,
                forgeUrgencyBonus = 3.0
            )
        )
    }
}
