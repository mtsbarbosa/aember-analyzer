package com.aember.analyzer.domain.ai.settings

/** Board wipes, bounces and area damage. */
data class WipeSettings(
    // Phase 6a: situational (wipe) card valuation. Off by default so the
    // tactical profile stays reproducible; A/B via this flag.
    val situationalValuation: Boolean = true,
    val wipeSoftFactor: Double = 0.5,
    /** Epic Quest ("archive each friendly Knight") is judged by the own creatures it takes off the board, like a wipe of ours. */
    val archiveOwnGuard: Boolean = true,
    /**
     * An Omni that only does something once a number of cards of a house were played this turn (Epic Quest) is used when
     * that is true, and the card is played for it when the count is reachable.
     */
    val omniConditionGuard: Boolean = true,
    /**
     * Blinding Light ("choose a house, stun each creature of it"): the house is the one that costs them most and us
     * least (it was the house with the most creatures of both sides), and the play is judged on that stun, not on the board.
     */
    val stunHouseSmart: Boolean = true,
    /** What one stunned creature costs its owner (one use), plus [stunPowerShare] per point of power. */
    val stunUseValue: Double = 1.0,
    val stunPowerShare: Double = 0.1,
    val wipeWastePenalty: Double = 0.5,
    /** Each victim of a wipe counts this much for its body on top of its worth, so numbers matter in a trade. */
    val wipeBodyValue: Double = 1.0,
    val wipeKeepValue: Double = 0.0,
    /** "Omni: sacrifice, destroy each creature" (Key to Dis) is fired only when they lose `omniWipeMinWorth` more board worth than we do. */
    val omniWipeGuard: Boolean = true,
    val omniWipeMinWorth: Double = 2.5,
    // Ablation switch: waste-avoidance penalty on/off independent of the discard keep-value.
    val wipeWasteAvoidance: Boolean = true,
    // A full wipe must beat its chain cost (Gateway: 3 chains) by this much worth to be played.
    val wipeFullMinDelta: Double = 0.3,
    /** Full wipes judged by creature counts (human Gateway logs) instead of worth alone. */
    val wipeByCount: Boolean = true,
    /** Three Fates ("destroy the 3 most powerful creatures", both sides) is valued as a soft wipe by its real victims (batch 50). */
    val mostPowerfulWipe: Boolean = true,
    val wipeFullMinEnemy: Int = 2,
    val wipeCountSlack: Int = 1,
    /** Chain wipes (Gateway to Dis, Coward's End, Save the Pack) must beat their chain cost and count captured amber as a full swing (owner). */
    val wipeChainAware: Boolean = true,
    val wipeChainUnit: Double = 0.4,
    val wipeCapturedWeight: Double = 1.0,
    /**
     * Piranha Monkeys + Save the Pack (owner): with an area-damage creature of the active house in hand, Save the Pack
     * waits for it (the monkeys damage everything, the pack destroys the damaged) when the combined wipe pays on a
     * board disadvantage; the monkeys are played first. A chain wipe that kills too little and has no combo is fodder.
     */
    val damagerCombo: Boolean = true,
    val comboWaitPenalty: Double = 1.0,
    val comboPlayBonus: Double = 0.4,
    val deadChainWipeDiscard: Double = 0.15,
    /** Wipe tags and victim lists for AoA cards (`ai/situational-cards-aoa.txt`). */
    val aoaWipes: Boolean = true,
    /** Wipe tags and victim lists for WC cards (`ai/situational-cards-wc.txt`). */
    val wcWipes: Boolean = true,
    /** Wipe tags for MM cards (`ai/situational-cards-mm.txt`). */
    val mmWipes: Boolean = true,
    /** Quintrino Flux is judged as a soft wipe (batch 136): it always costs a friendly creature, so it needs a net gain. */
    val quintrinoJudged: Boolean = true,
    /** Bounce-all cards (Hysteria) credit our own creatures with a replayable Play: effect (human logs). */
    val replayBounce: Boolean = true,
    /** Nature's Call style bounce is worth the amber stored on the creatures it returns and a stripped capture engine. */
    val bounceCaptured: Boolean = true,
    val bounceCapturedWeight: Double = 0.4,
    val bounceCapturedCap: Double = 2.5,
    val bounceEngineBonus: Double = 0.5,
    val replayValue: Double = 0.6,
    // Bonus per unit of net worth a favorable wipe removes (capped), so lost boards are wiped first.
    val wipeFavorBonus: Double = 0.4,
    val wipeFavorCap: Double = 1.5
)
