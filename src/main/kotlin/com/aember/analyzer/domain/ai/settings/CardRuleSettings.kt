package com.aember.analyzer.domain.ai.settings

/** Single-card and play-order rules, and the mulligan. */
data class CardRuleSettings(
    /**
     * Magda the Rat (owner): a creature whose Play steals N but whose Leaves Play lets the opponent steal N back is not
     * worth playing unless the opponent leads by at least N amber; otherwise it is discarded.
     */
    val leaveStealGate: Boolean = true,
    /** true: the opponent must LEAD by the tax; false: the opponent only needs that much amber to steal. */
    val leaveStealNeedsLead: Boolean = false,
    val leaveStealPenalty: Double = 1.5,
    val leaveStealDiscard: Double = 0.2,
    /** Ablation switch (card ids separated by '|'): these cards are never played, only discarded. */
    val avoidPlays: String = "",
    /**
     * Faust the Great's "you may exalt" is taken only while the opponent is in check (amber at or above their key
     * cost). Off = whenever a creature without amber is there.
     */
    val keyTaxExaltInCheck: Boolean = true,
    /** "Play/Fight:", "Play/Reap:" and "Play/Fight/Reap:" creatures have a play effect worth replaying (Arise!, bounces, shuffles). */
    val playCombinedSeen: Boolean = true,
    /** Tag A/B (see [com.aember.analyzer.domain.model.TagChanges]): "card:+TAG=3|card:-TAG"; the variant's AI reads the changed tags. */
    val tags: String = "",
    /**
     * Alpha/Omega ordering (keywords that only AoA cards have, so CotA games are unaffected): a worthwhile
     * Alpha card is played first, an Omega card only when nothing else useful is left, and a card with both
     * (Swindle) replaces the turn only when its steal is worth more than the actions given up.
     */
    /** "If your opponent has fewer creatures" (Flaxia) waits for the creatures that would turn it on. */
    val countGatedLast: Boolean = true,
    val alphaOmegaOrder: Boolean = true,
    val alphaFirstBonus: Double = 3.0,
    /**
     * Infurnace (owner, batch 132; see [com.aember.analyzer.domain.ai.tactical.valuation.PurgeValuation]): the order of the purges by
     * case (opponent within [infurnaceDangerMargin] of a key / at least [infurnaceDrainMin] amber), each its own switch; below
     * that the card keeps its own default (the two biggest bonus icons).
     */
    val infurnaceDangerPick: Boolean = true,
    val infurnaceMidPick: Boolean = true,
    val infurnaceDangerMargin: Int = 3,
    val infurnaceDrainMin: Int = 3,
    val infurnaceThreatWeight: Double = 0.25,
    /** Grommid's ban ends when it dies: its death counts as a gain while creatures are stuck in hand, Squawker shortens the ban. */
    val grommidExit: Boolean = true,
    val grommidStuckValue: Double = 0.2,
    /** Grommid is played after our other creatures and discarded on a weak or losing board (owner rule). */
    val grommidTiming: Boolean = true,
    val grommidPlayLastPenalty: Double = 0.3,
    val grommidDiscardPenalty: Double = 2.0,
    val grommidMinMars: Int = 3,
    val grommidBehindMargin: Double = 1.0,
    val grommidSquawkerShare: Double = 0.5,
    /** Cards that purge our own creatures for amber (One Last Job): every creature given up costs [purgeOwnCreatureValue] plus its worth, against 1A per steal (batch 51). */
    val purgeOwnCreatures: Boolean = true,
    val purgeOwnCreatureValue: Double = 2.0,
    /** Decks (name substrings separated by '|', '*' = every deck) that follow the rule: it is the owner's opinion for the Procione deck; in Urchin decks One Last Job is worth playing (paired A/B: Curtius -3.1, Public Butcher -4.5, Porthos -2.0). */
    val purgeOwnDecks: String = "Procione",
    /** Mulligan a starting hand that scores below the deck's average one-card-smaller hand ([com.aember.analyzer.domain.ai.MulliganEvaluator]). */
    val mulligan: Boolean = true,
    /** How far below that average the hand must be before it is thrown back. */
    val mulliganMargin: Double = 0.25,
    // "Each time you play a creature, gain 1A" cards (Full Moon, Hunting Witch) are played before the
    // creatures they pay for: bonus per other creature of the active house in hand (capped).
    val creatureTriggerSequencing: Boolean = true,
    val creatureTriggerBonus: Double = 0.6,
    val creatureTriggerBonusCap: Double = 1.2,
    /** A removal whose only legal targets are our own creatures is not played or used. */
    val ownRemovalGuard: Boolean = true,
    val ownRemovalPenalty: Double = 2.0,
    /**
     * A removal only some creatures are open to (Beware the Ides, Fangs of Gizelhart) and Soul Fiddle are judged by those
     * creatures: all ours means the same as above. Off, any enemy creature made them look safe.
     */
    val ownTargetsByCandidates: Boolean = true,
    /** Rapid Evolution and the brews are not played while only the opponent has a creature to take the counters. */
    val forcedBuffGuard: Boolean = true,
    /**
     * A sacrifice is weighed on what it gets: Life for a Life is judged as a soft wipe (the creature given up
     * against the one 6D kills) and Skullion is only refused when it would destroy itself.
     */
    val sacrificeJudged: Boolean = true,
    /** Pandemonium is not played when it would cost us this much more amber than it takes (0 = off). */
    val mutualCaptureLimit: Int = 2,
    /** Soul Snatcher is not played when the opponent's deck holds more creatures than ours: each death pays its owner. */
    val soulSnatcherGate: Boolean = true,
    /**
     * Grump Buggy is not played against a Banner of Battle deck with clearly more big creatures than ours, unless it
     * is our only way to hold their amber back.
     */
    val grumpBuggyGate: Boolean = true,
    /** Cards counting ready creatures (play-timing BEFORE_USE) are played before those creatures are used. */
    val useCountTiming: Boolean = true,
    val readyCountBonus: Double = 2.0,
    val readyCountWastePenalty: Double = 2.0,
    val readyCountKeep: Double = 0.2,
    /** "Play: Deal 4<D>" counts as a Play effect worth replaying (the text never says "damage"). */
    val playDamageSeen: Boolean = true,
    /** Binate Rupture is played with Interdimensional Graft in hand when the forge it gives the opponent pays us. */
    val graftCombo: Boolean = true,
    /**
     * Crassosaurus captures 10A from any combination of the players and is purged when it holds fewer than 10,
     * which hands what it captured to the opponent: it is only worth playing when both banks together reach 10.
     */
    val crassosaurusGate: Boolean = true,
    val crassosaurusPenalty: Double = 3.0,
    /**
     * Creatures that "may be played as an upgrade" (Calv-1N, Explo-Rover) are played as upgrades, on the host the upgrade rules like
     * best, when their creature play is not legal (Quixxle Stone, Lifeward). Always on top of the creature play it lost win rate
     * (Bishop -5%), the body is worth more. Off, the AI only ever plays them as creatures.
     */
    val playAsUpgrade: Boolean = true,
    /**
     * Combat Pheromones / Sigil style Omnis (sacrifice, use cards of a house this turn) are fired only off that house and with a
     * ready card to use. Off, they went as soon as they could: 40% on a turn of their own house, half followed by no use.
     */
    val mayUseGuard: Boolean = true,
    /**
     * Half a gigantic creature is not discarded while the other half is held or archived. Waiting with a lone half
     * while the other is still in the deck lost (batch 162), and so did leaving it out of the house choice.
     */
    val giganticPair: Boolean = true,
    /** A creature Action that steals on a condition (Even Ivan) is weighed as the steal it would make now. */
    val conditionalSteals: Boolean = true,
    /**
     * Fission Bloom / Wild Bounty: used only with a card of the active house that has bonus icons, before it, and the
     * card with the most icons is played next.
     */
    val iconRepeatTiming: Boolean = true,
    /**
     * Exile: what giving away a creature costs, as a multiple of one plus the worth of the cheapest; not counted when
     * the card's amber completes a key. 0 = ignored.
     */
    val giveAwayCost: Double = 1.5,
    /**
     * A card that stops its controller forging (The Sting) is not played while they can pay for a key, and is destroyed
     * once they can.
     */
    val forgeSkipTiming: Boolean = true,
    /**
     * Added to Effervescent Principle, and to its house, when halving the opponent's amber takes their next forge
     * away (they can pay now and could not after it). 0 = off. Batch 172: +1.4% for its holders.
     */
    val halvingDenyForge: Double = 2.5,
    /** With [halvingDenyForge]: not when it also takes our own next forge and theirs would not win the game. */
    val halvingDenyKeepsOwnKey: Boolean = true,
    /** Taken off a wipe played into two empty boards on the first turn of the game, when only one card may go. 0 = off. */
    val openingWipePenalty: Double = 2.0,
    /**
     * Exile: amber on the creature given away comes back to us when that creature leaves play. Worth this much per
     * amber (the card's capture icon included) and the creature carrying the most is the one given. 0 = off: the
     * weakest is given, with amber counted as part of its worth. Batch 175: +2.8% for its holders.
     */
    val giveAwayAmberValue: Double = 1.0,
    /** With [giveAwayAmberValue]: amber we could spend off the creature is ours already, so giving it away costs it. */
    val giveAwayKeepsSpendable: Boolean = true)
