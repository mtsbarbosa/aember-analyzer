package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.engine.dsl.AnyCreature
import com.aember.analyzer.domain.engine.dsl.CardDefinition
import com.aember.analyzer.domain.engine.dsl.DslCardScript
import com.aember.analyzer.domain.engine.dsl.EnemyCreature
import com.aember.analyzer.domain.engine.dsl.FriendlyCreature
import com.aember.analyzer.domain.engine.dsl.Scope
import com.aember.analyzer.domain.engine.dsl.fidelity
import com.aember.analyzer.domain.engine.dsl.play
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Qualifier lint (wipe audit follow-up). The generator once turned "Destroy each
 * undamaged creature" into "destroy every creature" and declared it FULL. This lint
 * flags DSL cards declared FULL whose text restricts an "each/all ... creature" set
 * (damaged, elusive, "with power", "other", a house/trait, ...) while the effect tree
 * uses a plain, unfiltered `Scope.ALL` selector (AnyCreature/EnemyCreature/FriendlyCreature).
 * Real unfiltered cases need no entry; a genuine exception goes in [ACCEPTED] with a reason.
 */
class QualifierLintTest {

    private val library = CoreCardLibrary.create()

    private val qualified = Regex(
        """\b(each|all)\s+(?:(?:other|enemy|friendly)\s+)*(?!creatures?\b|other\b|enemy\b|friendly\b)\w+\s+creatures?""" +
            """|\b(each|all)\s+(?:(?:other|enemy|friendly)\s+)*creatures?\s+(with|that|not|which|of|sharing|on|in|you|your)\b""" +
            """|\beach other creature\b|\b(each|all) (undamaged|damaged)\b""",
        RegexOption.IGNORE_CASE
    )

    /** Reviewed exceptions: the qualified part is honoured by another effect, or the ALL selector is correct. */
    private val accepted = mapOf(
        "the-common-cold" to "1 damage to ALL creatures is right; the Mars clause is DestroyEach(CreaturesOfHouse)",
        "unguarded-camp" to "'each creature cannot capture more than 1' is a cap, handled by CaptureEach maxTargets",
        "hypnotic-command" to "per friendly Mars creature via CaptureEach; the ALL selector scopes the enemy side",
        "cooperative-hunting" to "'each friendly creature' only sizes the damage pool (DealDividedDamage)",
        "total-recall" to "FriendlyCreature(Scope.ALL) is friendly-only; 'ready' qualifies the amber count (RepeatCount)"
    ).keys

    @Test
    fun `FULL cards with a qualified each-creature text do not use an unfiltered Scope ALL selector`() {
        val offenders = CoreCardLibrary.auditedCards.mapNotNull { card ->
            val script = library.scriptFor(card.id) as? DslCardScript ?: return@mapNotNull null
            val def = script.definition
            if (def.fidelity.level != FidelityLevel.FULL) return@mapNotNull null
            if (!qualified.containsMatchIn(card.text)) return@mapNotNull null
            if (!usesPlainScopeAll(def)) return@mapNotNull null
            card.id
        }.filter { it !in accepted }
        assertThat(offenders)
            .describedAs("FULL cards whose text qualifies 'each creature' but whose effect hits every creature")
            .isEmpty()
    }

    @Test
    fun `lint detects the original generator bug shape`() {
        val old = com.aember.analyzer.domain.engine.dsl.card("save-the-pack") {
            play(com.aember.analyzer.domain.engine.dsl.Destroy(AnyCreature(Scope.ALL)))
            fidelity(FidelityLevel.FULL, "x")
        }.second
        assertThat(qualified.containsMatchIn("Play: Destroy each damaged creature. Gain 1 chain.")).isTrue()
        assertThat(qualified.containsMatchIn("Play: Destroy each creature. Gain 3 chains.")).isFalse()
        assertThat(usesPlainScopeAll(old)).isTrue()
    }

    private fun usesPlainScopeAll(def: CardDefinition): Boolean {
        val roots = listOf(
            def.playEffect, def.reapEffect, def.fightEffect, def.destroyedEffect, def.beforeFightEffect,
            def.afterFightEffect, def.beforeReapEffect, def.afterReapEffect, def.omniEffect
        ) + def.actionAbilities.map { it.second }
        return roots.any { containsPlainAll(it, mutableSetOf()) }
    }

    private fun containsPlainAll(node: Any?, seen: MutableSet<Int>): Boolean {
        if (node == null) return false
        when (node) {
            is AnyCreature -> if (node.scope == Scope.ALL) return true
            is EnemyCreature -> if (node.scope == Scope.ALL) return true
            is FriendlyCreature -> if (node.scope == Scope.ALL) return true
        }
        if (node is Iterable<*>) return node.any { containsPlainAll(it, seen) }
        if (node is Pair<*, *>) return containsPlainAll(node.first, seen) || containsPlainAll(node.second, seen)
        if (!node.javaClass.name.startsWith("com.aember.analyzer.domain.engine.dsl")) return false
        if (!seen.add(System.identityHashCode(node))) return false
        return node.javaClass.declaredFields.any { f ->
            f.isAccessible = true
            containsPlainAll(f.get(node), seen)
        }
    }
}
