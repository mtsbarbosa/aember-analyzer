package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.RemovalTargets
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.removalPenalty
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType

/** What a play would hit, and cards that have to be rationed or are switched off. */
internal object TargetRules {

    /** Removal cards that lack enough targets. */
    val removalWithoutTargets = PlayRule { play ->
        val penalty = removalPenalty(play.catalog, play.game)
        Adjustment(-penalty, if (penalty > 0) "removalPenalty=${format(penalty)}" else null, wastesCard = penalty > 0)
    }

    /** A destroy or purge whose only legal targets are our own creatures. */
    val onlyOwnTargets = PlayRule { play ->
        val effect = play.playEffect
        val ownOnly = play.settings.cards.ownRemovalGuard && effect != null &&
            RemovalTargets.onlyOwn(effect, play.game, play.player, play.settings.cards.sacrificeJudged)
        if (!ownOnly) return@PlayRule null
        val penalty = play.settings.cards.ownRemovalPenalty
        Adjustment(-penalty, "onlyOwnTargets -${format(penalty)}", wastesCard = true)
    }

    /** Exile: the creature given away is lost to us and gained by them (`cards.giveAwayCost`). */
    val givesCreature = PlayRule { play ->
        val cost = play.settings.cards.giveAwayCost
        if (cost == 0.0 || CardTag.GIVES_CREATURE !in play.catalog.tags) return@PlayRule null
        // Worth it when the card's own amber is what completes the key.
        val need = ForgeRules.keyCost(play.context.library, play.game, play.player)
        if (play.player.amber < need && play.player.amber + play.catalog.amber >= need) return@PlayRule null
        val cheapest = play.player.creatures.minOfOrNull { play.context.creatureValue.creatureWorth(it) }
            ?: return@PlayRule null
        val penalty = cost * (1.0 + cheapest)
        Adjustment(-penalty, "givesCreature -${format(penalty)}")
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
