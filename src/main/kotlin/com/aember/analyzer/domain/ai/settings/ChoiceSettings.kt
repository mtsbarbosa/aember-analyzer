package com.aember.analyzer.domain.ai.settings

/** Which card to take, return, copy, shuffle, archive or target. */
data class ChoiceSettings(
    /**
     * Mimicry and Nepenthe Seed (owner): copy / return the card that is worth most right now (steal when the opponent has
     * amber to take, a key cheat that forges, a wipe that pays, ...), hold Mimicry while nothing in the opponent's
     * discard is worth copying, and use the Seed after the good card of the turn is played so it can come back.
     */
    val discardPickSmart: Boolean = true,
    /** Glimmer / Gravid Cycle, decks with Martian Generosity and Key Abduction: take back the half of the pair we lack. */
    val recoverComboPiece: Boolean = true,
    /**
     * "Deal damage to a creature" (Orbital Bombardment, Mothergun, Yxilo Bolter, ...): kill the best creature the damage
     * can kill, else wound the one closest to dying for its worth; never one already dealt lethal damage.
     */
    val damageTargetSmart: Boolean = true,
    /** Neutron Shark: the enemy artifact or the creature worth most, not the biggest creature. */
    val destroyTargetSmart: Boolean = true,
    /** An artifact's worth against a creature's, for [destroyTargetSmart]. */
    val destroyArtifactWorth: Double = 0.6,
    /** Uxlyx / Sample Collection: abduct the creature worth most, not the biggest. */
    val abductByWorth: Boolean = true,
    /** Glyxl Proliferator, decks with Martian Generosity and Key Abduction: archive the half of the pair we lack. */
    val discardArchiveComboPiece: Boolean = true,
    val mimicryHold: Boolean = true,
    val mimicryMinValue: Double = 0.8,
    val mimicryKeep: Double = 0.2,
    val seedTiming: Boolean = true,
    val seedMinValue: Double = 0.8,
    val seedWaitMargin: Double = 0.6,
    val pickValueWeight: Double = 0.4,
    /**
     * Lost in the Woods (owner): the mandatory friendly picks are the least valuable creatures (a great Play: effect
     * counts as a reason to shuffle it, replayed sooner), enemy picks avoid creatures whose Play: effect would hurt us
     * again unless they hold amber, and the card is played before or after our creatures depending on which loses less.
     */
    val shuffleSmart: Boolean = true,
    val shuffleReplayValue: Double = 0.6,
    val shuffleEnemyPlayHarm: Double = 0.6,
    val shuffleWeight: Double = 0.5,
    val shuffleCap: Double = 1.2,
    /** Arise! returns the house worth replaying most (active house creatures can be replayed at once). */
    val ariseSmartHouse: Boolean = true,
    /** Arise! without a good discard (or a Gateway to Dis that will feed it) is only a chain: discard it instead (owner habit). */
    val ariseDiscardWhenDead: Boolean = true,
    val ariseMinValue: Double = 1.2,
    /** Archive-from-hand effects hide a dead Arise! (after key cheats and scalable amber controllers); it is picked up once the discard is rich. */
    val archiveDeadArise: Boolean = true,
    /**
     * With a card that taxes keys by the size of the archive in play (Edai-Edie 4x4) the archive is left alone while the hand is
     * still `archiveTaxHandMin` cards or more and the archive holds fewer than `archiveTaxMax` 6 (the humans took it 0.09 times a turn,
     * 3.4 cards at a time; the AI took it 0.22 times a turn, 1.4 cards).
     */
    val archiveTaxHold: Boolean = true,
    val archiveTaxHandMin: Int = 4,
    val archiveTaxMax: Int = 6,
    val ariseWaitPenalty: Double = 0.8,
    val ariseEmptyPenalty: Double = 1.2,
    val ariseReplayValue: Double = 0.8,
    val ariseOffHouseShare: Double = 0.5,
    /** Upgrade target choice (batch 51): static auras go to the creature that lives longest (elusive, powerful, armored), reap upgrades to a ready, surviving creature. */
    val upgradeTargeting: Boolean = true,
    /**
     * Hit and Run (batch 137): the friendly creature to return is the one whose Play: effect and bonus icon are worth
     * most when replayed, less its body and a ready reap ([bounceReadyLoss]); other houses count [bounceOffHouseShare].
     */
    val bounceReplaySmart: Boolean = true,
    val bounceBonusIconValue: Double = 1.0,
    val bounceOffHouseShare: Double = 0.3,
    val bounceReadyLoss: Double = 1.0,
    /**
     * Transporter Platform (batch 166): used only when returning a creature and playing it again is worth more than
     * [returnMinValue] after the amber on it goes to the opponent, and on that creature. Off, it returned any creature
     * every time.
     */
    val returnByWorth: Boolean = true,
    val returnMinValue: Double = 0.0,
    /**
     * Collar of Subordination (batch 135): the upgrade goes on the enemy creature worth most to take, valued as
     * [controlUpgradeBase] plus [controlUpgradeWeight] times its worth (the body leaves their board and joins ours).
     */
    val controlUpgrade: Boolean = true,
    val controlUpgradeBase: Double = 1.0,
    val controlUpgradeWeight: Double = 2.0,
    /** An upgrade that harms its wearer goes on the enemy creature it hurts most, never on our own. */
    val harmfulUpgradeTargeting: Boolean = true,
    /** Amber moved between creatures (Chant of Hubris) leaves ours for theirs, whose amber comes back to us. */
    val amberMoveTargets: Boolean = true,
    /** A bonus icon is resolved as a capture (Amphora Captura) when that stops the opponent's next forge. */
    val bonusCaptureDenial: Boolean = true,
    /** Discard-pick value of a card outside the active house (batch 51: Seed returned off-house Whispers 56% of the time) and of a steal that only follows a condition. */
    val pickOffHouseFactor: Double = 0.4,
    val pickConditionalStealShare: Double = 0.4,
    val upgradeSurvivalWeight: Double = 1.0,
    val upgradeReadyBonus: Double = 0.8,
    /** Vezyma Thinkdrone archives only when replaying or healing the card beats losing it from the board. */
    val vezymaSelective: Boolean = true,
    /**
     * Drummernaut and the like: of our creatures to take back, pick the one worth replaying. Off, the card takes
     * one with a Play: effect or the most damage, which could be an Alpha card that cannot be replayed.
     */
    val giantReturnSmart: Boolean = true,
    /**
     * Exhume picks by what the creature does now (a fight, a Giant back to hand, an off-house play). Off, it takes
     * the most power plus a bonus for a Play: ability, whatever is on the board.
     */
    val exhumeSmart: Boolean = true,
    /**
     * Tezmal and Restringuntus ban the house that costs the opponent most: what it has in play, a rough guess at
     * what they hold, and their steal and capture cards when we are about to forge. Off, only creatures in play count.
     */
    val houseBanSmart: Boolean = true,
    /**
     * Control the Weak names the house the opponent gets the least out of: what it has in play plus a rough guess at what
     * they hold, little of it right after they called it. Off, the card's own rule (board, then fewest discarded).
     */
    val forcedHouseSmart: Boolean = true,
    /**
     * Keyforgery (the owner reveals a random card from their hand and the forger must have named its house): the forger
     * names the house with the most cards of the owner's deck not yet seen on the table, in the discard pile or purged.
     * Off, it is a random house of the owner's deck.
     */
    val keyforgeryNaming: Boolean = true,
    /** How much the opponent's creatures and artifacts count against that guess at their hand. */
    val forcedHouseBoardWeight: Double = 0.5,
    /**
     * Not Finished with You shuffles back only the creatures of the house with the most to replay, so they are
     * drawn together. Off, every creature goes back.
     */
    val recursionOneHouse: Boolean = true,
    /**
     * Cards taken to hand, archived or thrown away (Eyegor, Sloppy Labwork, any archive from hand) by one ranking:
     * scaling amber control and reachable key cheats first, then a card to play now, then the strongest house.
     */
    val handPickPriorities: Boolean = true
)
