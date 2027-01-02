package com.aember.analyzer.domain.ai.settings

/** Fighting, reaping and using creatures. */
data class CombatSettings(
    /** Killing a creature tagged WIPES_ON_DEATH (Harbinger of Doom) is valued as the board wipe it sets off. */
    val wipeOnDeathAware: Boolean = true,
    /** A creature tagged REBUILDS does not die in a fight while its side has another creature. */
    val rebuildAware: Boolean = true,
    /** Per amber a death pays its owner (tag DEATH_PAYS): a kill is worth that much less, our own death more. */
    val deathPaysWeight: Double = 1.0,
    /**
     * A creature tagged DEATH_FORGES (Keyfrog) that dies in the fight forges while we can pay for a key: the fight
     * is worth this much more. 0 = off.
     */
    val deathForgeWeight: Double = 6.0,
    /** Amber on an attacker that dies goes back to the opponent: the fight is worth this much less per amber. */
    val releasedAmberWeight: Double = 1.5,
    /** A fight that cannot kill alone counts when the other ready fighters finish the target (Ether Spider deals no damage). */
    /** A creature tagged LOCKS_OPPONENT=N (Ember Imp) is worth N x [lockWorthPerLevel] more than its body, so we attack it. */
    val lockTargets: Boolean = true,
    /** A creature tagged AMBER_ENGINE=N is worth N x [engineWorthPerLevel] more than its body, so it is attacked first. */
    val engineTargets: Boolean = true,
    val engineWorthPerLevel: Double = 0.5,
    val lockWorthPerLevel: Double = 0.5,
    /**
     * A creature tagged ARCHIVE_TAX (EDAI "Edie" 4x4: keys cost +1 per card in its controller's archives) is worth
     * this much more for each card archived there. 0 = only the fixed KEY_COST threat.
     */
    val archiveTaxWorthPerCard: Double = 0.6,
    val gangKill: Boolean = true,
    val gangKillShare: Double = 0.8,
    val gangKillMinCaptured: Int = 3,
    /** Reaping into an opposing Ether Spider (captures the amber) is worth only [capturedReapValue]. */
    val captureAwareReap: Boolean = true,
    /** Protectors are played beside the valuable creature they shield, and its corner is kept free for a protector to come. */
    val protectorPlacement: Boolean = true,
    val protectorPlacementBonus: Double = 0.3,
    /**
     * Ganger Chieftain style creatures go beside the neighbor most worth readying (Drummernaut above all), and a
     * creature that returns Giants is left on a flank while such a card may still come.
     */
    val neighborPlacement: Boolean = true,
    val neighborPlacementWeight: Double = 0.3,
    /**
     * A creature put into play by an effect (Exhume, Wild Wormhole, Masterplan) takes its flank by the same rules
     * as one played from hand. Off, it goes to the left flank.
     */
    val effectPlacement: Boolean = true,
    val capturedReapValue: Double = 0.3,
    /**
     * Fight scoring forecasts the real fight: unused elusive (no damage either way), Shadow Self
     * taking a neighbor's damage, existing damage, armor, skirmish and poison. Without it the AI
     * compared raw printed power and scored a kill into every elusive creature.
     */
    val fightForecast: Boolean = true,
    /** An elusive-blocked fight is worth this share of the kill when another ready creature can finish the target. */
    val elusivePopShare: Double = 0.4,
    /** Dimension Door waits until the opponent's bank covers the creatures left to reap, then goes before them. */
    val reapStealTiming: Boolean = true,
    val reapStealBonus: Double = 3.0,
    val reapStealWastePenalty: Double = 1.0,
    /** Fight cards (play-timing BEFORE_FIGHT) come before the fights they open or pay for, and not without one. */
    val fightTiming: Boolean = true,
    val fightTimingBonus: Double = 2.0,
    val fightTimingWastePenalty: Double = 1.0,
    /** A fight scoring at least this (the value of a reap) justifies a fight card. */
    val fightWorthwhile: Double = 1.0,
    /** A creature "Action:" that moves amber is weighed against reaping by its effect, not a flat score. */
    val creatureActionByEffect: Boolean = true,
    /** An Action damaging many creatures (Groupthink Tank) is used when it destroys more of theirs than of ours. */
    val areaActionByKills: Boolean = true,
    /** An Omni that only makes creatures usable (Mutagenic Serum) waits until it unlocks one. */
    val unlockNeedsTarget: Boolean = true,
    /** A creature takes the flank that keeps a "while in the center" creature (Captain Val Jericho) in the middle. */
    val centerPlacement: Boolean = true,
    val centerPlacementBonus: Double = 0.4,
    /** Value of each amber the action takes from the opponent, on top of what we gain. */
    val actionDenyShare: Double = 1.0,
    /** Extra value when taking that amber stops the opponent's next forge. */
    val actionForgeDenyBonus: Double = 1.0,
    /** Reap/Fight creatures whose amber is written <A> count as high value (worth placing behind a protector). */
    val highValueAmberSymbol: Boolean = true,
    /**
     * The board-control bonus of a killing fight goes to the side with more creatures. Off, it went to the
     * outnumbered side (unused enemy creatures minus our unused ones), the opposite of how people fight.
     */
    val fightBoardAhead: Boolean = true,
    /**
     * A fight that does not kill keeps its value only for a payoff: a "Fight:" ability, other ready fighters that
     * finish the target this turn, or a ward stripped for them. Off, any such fight scored the same whatever it did.
     */
    val fightPayoffOnly: Boolean = true,
    /** A "may ready and fight" (Ganger Chieftain, Sergeant Zakiel) is declined when the best fight loses value. */
    val declineBadOptionalFight: Boolean = true,
    /**
     * Titan Librarian archives only off a flank (human Griffin logs): a creature played onto the side where it stands on
     * the flank covers it, and it is played before the creatures that cover it. Off, 46% of its end-of-turn archives found it on a flank.
     */
    val offFlankEngine: Boolean = true,
    val offFlankCoverBonus: Double = 0.8,
    val offFlankFirstBonus: Double = 0.3,
    /**
     * Professor Sutterkin draws per friendly Logos creature at the time of the reap: creatures of the house are played
     * first (509 of 600 sim turns with a reap played a Logos creature afterward).
     */
    val reapDrawOrder: Boolean = true,
    val reapDrawBonus: Double = 0.5,
    val reapDrawCap: Double = 1.0,
    /**
     * Deploy creatures are placed by what their two sides are worth. Off, every position tied and the left flank was
     * taken, so Weasand died on entry and Code Monkey never had two neighbors.
     */
    val deployPlacement: Boolean = true,
    val deployCenterBonus: Double = 0.5,
    val deployFlankPenalty: Double = 1.0,
    val deployNeighborBonus: Double = 0.3
)
