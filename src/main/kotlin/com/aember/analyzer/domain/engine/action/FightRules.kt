package com.aember.analyzer.domain.engine.action

import com.aember.analyzer.domain.engine.model.invulnerable
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.engine.model.keywordValue

/** What one instance of damage does to the creature receiving it. */
data class DamageHit(val effective: Int, val prevented: Int = 0, val warded: Boolean = false, val immune: Boolean = false)

/**
 * The outcome of a fight before it happens. [receiver] is the creature that takes the attacker's damage (the
 * defender, or a neighbor such as Shadow Self) and [kills] says whether it dies; [dies] is about the attacker.
 */
data class FightPreview(
    val elusive: Boolean,
    val receiver: InPlayCard,
    val kills: Boolean,
    val dies: Boolean,
    val dealt: Int = 0,
    val taken: Int = 0
)

/**
 * The damage and keyword rules of a fight, in one place: the engine applies them and [preview] reads them, so
 * whoever weighs a fight cannot drift from what the fight does.
 */
class FightRules(private val library: CardLibrary) {

    /** A neighbor that takes the creature's damage in its place (Shadow Self), else the creature. */
    fun damageReceiver(game: GameState, card: InPlayCard): InPlayCard {
        if (card.traits.contains("specter")) return card
        val creatures = game.player(card.controllerIndex).creatures
        val index = creatures.indexOf(card)
        if (index == -1) return card
        return listOfNotNull(creatures.getOrNull(index - 1), creatures.getOrNull(index + 1))
            .find { library.scriptOf(it).redirectsNeighborDamage() } ?: card
    }

    /** "Cannot be dealt damage", whatever the reason; [source] is the card dealing it. */
    fun immune(game: GameState, receiver: InPlayCard, source: InPlayCard?): Boolean =
        receiver.immuneToDamageThisTurn || receiver.invulnerable ||
            game.player(receiver.controllerIndex).creaturesCannotBeDamaged ||
            source != null && library.scriptOf(receiver).immuneToDamageFrom(source)

    /** [amount] (above zero) against [receiver]: immunity, then ward, then armor. */
    fun hit(
        game: GameState,
        receiver: InPlayCard,
        amount: Int,
        source: InPlayCard?,
        warded: Boolean = receiver.ward,
        armor: Int = receiver.armorLeft
    ): DamageHit {
        if (immune(game, receiver, source) || library.scriptOf(receiver).invulnerableWhileFighting()) return DamageHit(0, immune = true)
        if (warded) return DamageHit(0, warded = true)
        val total = amount + receiver.bonusDamageThisTurn
        val effective = (total - armor).coerceAtLeast(0)
        return DamageHit(effective, prevented = total - effective)
    }

    /**
     * Taunt protects the neighbors of a taunt creature that have no taunt themselves (keyteki `attackDueToTaunt`).
     * The rest of its line stays open, and the attacker's own taunt changes nothing.
     */
    fun shieldedByTaunt(line: List<InPlayCard>, target: InPlayCard): Boolean {
        if (target.hasKeyword(Keyword.TAUNT)) return false
        val at = line.indexOfFirst { it.instanceId == target.instanceId }
        if (at < 0) return false
        // Lady Loreena's reaches two places away as well
        return listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1)).any { it.hasKeyword(Keyword.TAUNT) } ||
            listOfNotNull(line.getOrNull(at - 2), line.getOrNull(at + 2)).any { library.scriptOf(it).tauntsNeighborsNeighbors() }
    }

    /** The first attack on an elusive creature each turn deals no fight damage either way. */
    fun isElusive(attacker: InPlayCard, defender: InPlayCard): Boolean =
        defender.hasKeyword(Keyword.ELUSIVE) && !defender.elusiveUsed &&
            !library.scriptOf(attacker).ignoresTauntAndElusiveWhenAttacking()

    fun attackerDamage(game: GameState, attacker: InPlayCard, defender: InPlayCard): Int =
        library.scriptOf(attacker).modifyFightDamage(true, attacker.power, game, defender)

    /** Skirmish: the attacker takes no fight damage. */
    fun defenderDamage(game: GameState, attacker: InPlayCard, defender: InPlayCard): Int =
        library.scriptOf(defender).modifyFightDamage(
            false, if (attacker.hasKeyword(Keyword.SKIRMISH)) 0 else defender.power, game, attacker
        )

    fun attackerIsPoisonous(game: GameState, attacker: InPlayCard, defender: InPlayCard): Boolean =
        attacker.hasKeyword(Keyword.POISON) || library.scriptOf(attacker).poisonWhenAttacking(game, defender)

    /**
     * The fight without side effects, in the engine's order: assault and hazardous, then (if both fighters live)
     * fight damage and poison. Triggered abilities (Before Fight, Evasion Sigil) are not simulated.
     */
    fun preview(game: GameState, attacker: InPlayCard, defender: InPlayCard): FightPreview {
        val elusive = isElusive(attacker, defender)
        val damage = mutableMapOf<String, Int>()
        val unwarded = mutableSetOf<String>()
        val armorSpent = mutableMapOf<String, Int>()
        val destroyed = mutableSetOf<String>()

        fun deal(target: InPlayCard, amount: Int, source: InPlayCard): Pair<InPlayCard, Int> {
            val receiver = damageReceiver(game, target)
            if (amount <= 0 || library.scriptOf(source).stealsInsteadOfDamage()) return receiver to 0
            val armor = (receiver.armorLeft - (armorSpent[receiver.instanceId] ?: 0)).coerceAtLeast(0)
            val result = hit(game, receiver, amount, source, receiver.ward && receiver.instanceId !in unwarded, armor)
            armorSpent.merge(receiver.instanceId, result.prevented, Int::plus)
            if (result.warded) unwarded += receiver.instanceId
            damage.merge(receiver.instanceId, result.effective, Int::plus)
            return receiver to result.effective
        }
        fun dead(card: InPlayCard) =
            card.instanceId in destroyed || card.damage + (damage[card.instanceId] ?: 0) >= card.power

        var (receiver, dealt) = deal(defender, attacker.keywordValue(Keyword.ASSAULT), attacker)
        var taken = deal(attacker, defender.keywordValue(Keyword.HAZARDOUS), defender).second
        if (!dead(attacker) && !dead(defender) && !elusive) {
            val (struck, struckDamage) = deal(attacker, defenderDamage(game, attacker, defender), defender)
            taken += struckDamage
            val (target, targetDamage) = deal(defender, attackerDamage(game, attacker, defender), attacker)
            receiver = target
            dealt += targetDamage
            if (targetDamage > 0 && attackerIsPoisonous(game, attacker, defender)) destroyed += target.instanceId
            if (struckDamage > 0 && defender.hasKeyword(Keyword.POISON)) destroyed += struck.instanceId
        }
        return FightPreview(elusive, receiver, dead(receiver), dead(attacker), dealt, taken)
    }
}
