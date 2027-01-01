package com.aember.analyzer.domain.ai.settings

/** Key cheats, forge timing and the amber race. */
data class KeyRaceSettings(
    /** Amber gains above a "steal all but N" card's threshold cost risk-weighted points (bank restraint). */
    val bankRestraint: Boolean = false,
    val bankRestraintWeight: Double = 1.0,
    // Key cheats (Key Charge, Chota Hazri, Key of Darkness) are held, not discarded as fodder,
    // while the amber on hand is within `keyCheatHoldWindow` of what they need.
    val keyCheatKeepValue: Double = 0.3,
    val keyCheatHoldWindow: Int = 4,
    // Playing a key cheat that forges right now.
    val keyCheatPlayBonus: Double = 1.5,
    // Chota Hazri is a creature, but it is treated like Key Charge: it is only played while its
    // forge is affordable (amber >= need); below that it waits in hand / archives or is discarded.
    val chotaHoldAsKeyCheat: Boolean = true,
    /** Key Abduction returns our Mars creatures to hand before it forges, so they count as hand-size discount. */
    val abductionCountsReturned: Boolean = true,
    /** Battle Fleet (BEFORE_KEY_CHEAT) is played before a Key Abduction that cannot forge yet; Abduction waits for it. */
    val drawBeforeCheat: Boolean = true,
    /**
     * Martian Generosity into Key Abduction (owner, Wimmer), in decks holding both: Generosity goes first when it makes
     * the Abduction forge, the Abduction and the non-creature cards wait, and an Abduction that needs no amber on hand
     * is seen to forge.
     */
    val generosityCombo: Boolean = true,
    /** In those decks the archives are left to grow until taking them makes a Key Abduction forge. */
    val comboArchiveHold: Boolean = true,
    /** Soldiers to Flowers is worth this much per amber it nets above 1, so it waits for a fuller discard pile. */
    val flowersGainWeight: Double = 0.3,
    /** Effervescent Principle only pays when the opponent loses clearly more amber than we do (human logs: 7/7 plays at +3 or more). */
    val halvingGate: Boolean = true,
    /** Jammer Pack (+2 key cost) is a timing card: best when the opponent is at the door of a forge (human logs: 6-7 amber vs cost 8). */
    val jammerTiming: Boolean = true,
    val jammerDenyBonus: Double = 1.0,
    val jammerEarlyPenalty: Double = 0.3,
    val jammerEarlyAmber: Int = 3,
    /**
     * Doorstep to Heaven is played at once while it takes more from the opponent than from us, before our own reaps
     * put us over the cap. A bad Doorstep is not held back: that lost.
     */
    val doorstepEager: Boolean = true,
    val doorstepBonusPerPoint: Double = 2.0,
    val doorstepSwingCap: Int = 4,
    val halvingMinSwing: Int = 2,
    val halvingPenaltyPerPoint: Double = 0.5,
    val halvingBonusPerPoint: Double = 0.6,
    val halvingBonusCap: Double = 1.0,
    val drawBeforeCheatBonus: Double = 0.8,
    /** Masterplan tucks a key cheat and its Omni waits until the cheat forges (human Torsen games). */
    val masterplanKeyCheat: Boolean = true,
    /** Cards whose play costs our own amber (Truebaru) are charged for it. */
    val selfAmberCost: Boolean = true,
    val selfAmberCostPerAmber: Double = 0.15,
    val selfAmberCostForgePenalty: Double = 1.0,
    // Play-score penalty for a steal/capture/"opponent loses" card played into an opponent with 0 amber:
    // actions are wasted (but for their pip), bodies and artifacts keep their board value.
    val oppAmberWasteAction: Double = 0.5,
    val oppAmberWasteBody: Double = 0.25,
    // Control cards whose effect is wasted unless a condition holds (Too Much to Protect, Lash of
    // Broken Dreams, Fogbank): held instead of played/discarded while the condition is not met.
    val conditionalHold: Boolean = false,
    val conditionalHoldKeep: Double = 0.3,
    // Too Much to Protect counts as useful once it steals at least this much (opponent amber >= 6 + n).
    val tmtpMinSteal: Int = 3,
    // Fogbank takes part in the conditional hold (switch to test the Too Much to Protect hold alone).
    val fogbankHold: Boolean = true,
    // Too Much to Protect is also useful below tmtpMinSteal when the other steal/capture/Doorstep cards
    // playable this turn take the opponent below their key cost after it (human Kadence rule); it then
    // gets tmtpComboBonus so it is played before those cards (they would shrink its steal).
    val tmtpComboDeny: Boolean = false,
    val tmtpComboBonus: Double = 0.5,
    // false: never hold Too Much to Protect (only the combo ordering bonus applies).
    val tmtpHold: Boolean = true,
    // Shatter Storm is held until it takes at least shatterStormMinTaken (three times our amber, capped by the
    // opponent's). It has its own switch and does not need conditionalHold.
    val shatterStormHold: Boolean = true,
    val shatterStormMinTaken: Int = 3,
    // Burst decks (Full Moon, Nature's Call, Battle Fleet, archives, ...; see ai/burst-cards.txt) hold
    // key cheats from turn one instead of only while the amber on hand is close.
    val burstHold: Boolean = false,
    val burstThreshold: Int = 4,
    /**
     * Epic Quest plan (human Griffin logs): with Epic Quest and archive power in the deck, play the artifact early,
     * archive Sanctum cards (our Knights included), pick the archive up on the turn 7 Sanctum plays are in reach
     * and play them all before the Omni forges. `epicQuestEarly`, `epicQuestStock` and `epicQuestFinish` switch the
     * three parts separately.
     */
    val epicQuestPlan: Boolean = true,
    val epicQuestEarly: Boolean = true,
    val epicQuestStock: Boolean = true,
    val epicQuestFinish: Boolean = true,
    val epicQuestMinArchivers: Int = 2,
    /** Epic Quest goes down early only when this many goal-house cards (hand, archive, own Knights) are in reach. */
    val epicQuestStartStock: Int = 6,
    /** Weight of an own Knight archived by Epic Quest while the plan is on (it comes back with the archive). */
    val epicQuestKnightWeight: Double = 0.15,
    /** The archive is taken at once when it holds a wipe or stun (Blinding Light) worth this much against the enemy board. */
    val epicQuestRelease: Boolean = true,
    val epicQuestReleaseMin: Double = 2.0,
    val epicQuestReleaseBonus: Double = 2.0,
    val epicQuestHouseBonus: Double = 3.0,
    val epicQuestPlayBonus: Double = 1.0,
    val epicQuestKeep: Double = 0.5,
    /** The wait for the count ends when the opponent has this many keys. */
    val epicQuestOpponentKeys: Int = 2,
    /** The AoA key forges from hand (Nightforge, Might Makes Right) are treated as key cheats. */
    val aoaKeyCheats: Boolean = true,
    /** The WC key forges from hand (Data Forge, Imperial Forge, Forging an Alliance) are treated as key cheats. */
    val wcKeyCheats: Boolean = true,
    /** A Key Imp is not played while the key it blocks is our next one and not the opponent's. */
    val keyImpSelfLock: Boolean = true
)
