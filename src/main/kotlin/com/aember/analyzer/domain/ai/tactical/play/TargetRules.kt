package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.tactical.blocksOwnForge
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.RemovalTargets
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.removalPenalty
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.BonusIcon
import com.aember.analyzer.domain.model.CardType

/** What a play would hit, and cards that have to be rationed or are switched off. */
internal object TargetRules {
    private const val NEVER = -20.0
    private const val FORGE_BLOCK = 2.0
    private const val TAKES_FORGE = 1.0

    /** Removal cards that lack enough targets. */
    val removalWithoutTargets = PlayRule { play ->
        val penalty = removalPenalty(play.catalog, play.game)
        Adjustment(-penalty, if (penalty > 0) "removalPenalty=${format(penalty)}" else null, wastesCard = penalty > 0)
    }

    /** A destroy or purge whose only legal targets are our own creatures. */
    val onlyOwnTargets = PlayRule { play ->
        val effect = play.playEffect
        val ownOnly = play.settings.cards.ownRemovalGuard && effect != null &&
            RemovalTargets.onlyOwn(
                effect, play.game, play.player, play.settings.cards.sacrificeJudged,
                play.context.library.takeIf { play.settings.cards.ownTargetsByCandidates })
        if (!ownOnly) return@PlayRule null
        val penalty = play.settings.cards.ownRemovalPenalty
        Adjustment(-penalty, "onlyOwnTargets -${format(penalty)}", wastesCard = true)
    }

    /** Rapid Evolution with no creature of ours: the counters would have to go to an enemy. */
    val forcedBuff = PlayRule { play ->
        if (!play.settings.cards.forcedBuffGuard || CardTag.FORCED_BUFF !in play.catalog.tags) return@PlayRule null
        if (play.player.creatures.isNotEmpty() || play.game.opponent().creatures.isEmpty()) return@PlayRule null
        val penalty = play.settings.cards.ownRemovalPenalty
        Adjustment(-penalty, "wouldBuffEnemy -${format(penalty)}", wastesCard = true)
    }

    /** Exile: the creature given away is lost to us and gained by them (`cards.giveAwayCost`). */
    val givesCreature = PlayRule { play ->
        val cost = play.settings.cards.giveAwayCost
        val value = play.settings.cards.giveAwayAmberValue
        if ((cost == 0.0 && value == 0.0) || CardTag.GIVES_CREATURE !in play.catalog.tags) return@PlayRule null
        // Worth it when the card's own amber is what completes the key.
        val need = ForgeRules.keyCost(play.context.library, play.game, play.player)
        if (play.player.amber < need && play.player.amber + play.catalog.amber >= need) return@PlayRule null
        if (value > 0.0) {
            val gift = play.context.creatureValue.creatureToGive(play.game, play.player, play.player.creatures)
                ?: return@PlayRule null
            // The card's capture icon resolves first, and the creature that takes it is then the one to give.
            val icon = BonusIcon.CAPTURE in play.context.library.bonusIcons(play.action.cardId)
            val regained = play.context.creatureValue.amberRegained(play.game, play.player, gift)
            val amber = regained + if (icon && play.opponent.amber > 0 && regained >= 0) 1 else 0
            if (amber > 0) {
                val body = cost * (1.0 + play.context.creatureValue.bodyWorth(gift))
                return@PlayRule Adjustment(value * amber - body, "givesAmber $amber ${format(value * amber - body)}")
            }
        }
        val cheapest = play.player.creatures.minOfOrNull { play.context.creatureValue.creatureWorth(it) }
            ?: return@PlayRule null
        val penalty = cost * (1.0 + cheapest)
        Adjustment(-penalty, "givesCreature -${format(penalty)}")
    }

    /**
     * The Sting stops our own forge: not while one is close (`cards.forgeSkipTiming`). Wanted when the opponent is
     * about to pay for theirs, which then comes to us.
     */
    val skipsOwnForge = PlayRule { play ->
        if (!play.settings.cards.forgeSkipTiming || CardTag.SKIPS_OWN_FORGE !in play.catalog.tags) return@PlayRule null
        if (play.context.blocksOwnForge(play.game, play.player, play.catalog.amber)) {
            return@PlayRule Adjustment(-FORGE_BLOCK, "blocksOwnForge -${format(FORGE_BLOCK)}", wastesCard = true)
        }
        val opponent = play.game.opponent()
        val theyForge = opponent.amber >= ForgeRules.keyCost(play.context.library, play.game, opponent)
        if (theyForge) Adjustment(TAKES_FORGE, "takesTheirForge ${format(TAKES_FORGE)}") else null
    }

    /**
     * Where an upgrade goes (owner, Jammer Pack: it must sit on an elusive / powerful creature, the aura dies with
     * the host). Static upgrades value the host's expected lifetime; upgrades granting a Reap: ability also want a
     * creature that can reap this turn. Relative to the mean of our creatures, so the play level against
     * discarding is unchanged.
     */
    val upgradeHost = PlayRule { play ->
        if (!play.settings.picks.upgradeTargeting || play.catalog.type != CardType.UPGRADE) return@PlayRule null
        val adjust = upgradeValue(play)
        Adjustment(adjust, if (adjust != 0.0) "upgradeTarget ${format(adjust)}" else null)
    }

    /**
     * "Purge each friendly <house> creature, steal 1 per creature" (One Last Job): the owner never plays it with
     * those creatures on board, they are worth more than the one-off steal.
     */
    val purgesOwn = PlayRule { play ->
        if (!play.settings.cards.purgeOwnCreatures || !purgeRuleApplies(play)) return@PlayRule null
        val penalty = purgePenalty(play)
        Adjustment(-penalty, if (penalty > 0) "purgesOwn -${format(penalty)}" else null)
    }

    /** Cards an A/B run asks the AI not to play. */
    val avoided = PlayRule { play ->
        val avoid = play.settings.cards.avoidPlays
        if (avoid.isNotEmpty() && play.cardId in avoid.split('|')) Adjustment(-20.0) else null
    }

    private fun upgradeValue(play: PlayContext): Double {
        val creatures = play.player.creatures
        if (CardTag.CONTROL_UPGRADE in play.catalog.tags) return controlValue(play)
        harmfulValue(play)?.let { return it }
        val target = creatures.firstOrNull { it.instanceId == play.action.targetCreatureId } ?: return 0.0
        val reapUpgrade = CardTag.GRANTS_REAP in play.catalog.tags
        fun score(c: InPlayCard) = ScoringFormulas.upgradeHostScore(c, reapUpgrade, play.settings.picks)
        return score(target) - creatures.map(::score).average()
    }

    /** An upgrade that takes its host: worth the creature taken, nothing on our own creature. */
    private fun controlValue(play: PlayContext): Double {
        if (!play.settings.picks.controlUpgrade) return 0.0
        val target = play.game.opponent().creatures.firstOrNull { it.instanceId == play.action.targetCreatureId }
            ?: return -play.settings.picks.controlUpgradeBase
        val picks = play.settings.picks
        return picks.controlUpgradeBase + picks.controlUpgradeWeight * play.context.creatureValue.creatureWorth(target)
    }

    /** Null for a helpful upgrade. With the switch off the enemy's creatures are not considered. */
    private fun harmfulValue(play: PlayContext): Double? {
        val tags = play.catalog.tags
        val harms = CardTag.HARMS_HOST in tags
        if (!harms && CardTag.LENDS_HOST_AMBER !in tags) return null
        val target = play.game.opponent().creatures.firstOrNull { it.instanceId == play.action.targetCreatureId }
        if (!play.settings.picks.harmfulUpgradeTargeting) return if (target == null) null else NEVER
        if (target == null) {
            val own = play.player.creatures.firstOrNull { it.instanceId == play.action.targetCreatureId }
            return if (harms && own != null) -(1.0 + play.context.creatureValue.creatureWorth(own)) else -0.5
        }
        return if (harms) 0.5 + play.context.creatureValue.creatureWorth(target)
        else 0.3 + 0.5 * target.capturedAmber
    }

    private fun purgeRuleApplies(play: PlayContext): Boolean {
        val decks = play.settings.cards.purgeOwnDecks
        return decks == "*" ||
            decks.split('|').any { it.isNotBlank() && play.player.deck.name.contains(it, ignoreCase = true) }
    }

    /** What is given up minus what is stolen. */
    private fun purgePenalty(play: PlayContext): Double {
        val purge = play.playEffect?.let(play.context.traits::purgeOwnEffect) ?: return 0.0
        val victims = play.player.creatures.filter { it.house == purge.house }
        if (victims.isEmpty()) return 0.0
        val lost = victims.sumOf {
            play.settings.cards.purgeOwnCreatureValue + play.context.creatureValue.creatureWorth(it)
        }
        val gained = minOf(victims.size, play.game.opponent().amber).toDouble()
        return maxOf(0.0, lost - gained)
    }
}
