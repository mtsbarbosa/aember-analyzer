package com.aember.analyzer.domain.ai

import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor

/**
 * Configurable parameters that drive [TacticalAI] decision-making.
 *
 * All weights are relative; higher values make the AI prefer that action type.
 */
data class AISettings(
    val name: String = "tactical",
    val reapWeight: Double = 1.0,
    val fightWeight: Double = 1.0,
    val actionAbilityWeight: Double = 0.8,
    val playCardWeight: Double = 0.7,
    val discardWeight: Double = 0.1,
    val boardControlWeight: Double = 0.5,
    val threatRemovalWeight: Double = 0.6,
    val amberControlThreatWeight: Double = 1.0,
    val forgeUrgencyThreshold: Int = 5,
    val forgeUrgencyBonus: Double = 2.0,
    val secondKeyUrgencyBonus: Double = 1.0,
    // Phase 6a: situational (wipe) card valuation. Off by default so the
    // tactical profile stays reproducible; A/B via this flag.
    val situationalValuation: Boolean = true,
    val wipeSoftFactor: Double = 0.5,
    val wipeWastePenalty: Double = 0.5,
    val wipeKeepValue: Double = 0.0,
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
     * Lost in the Woods (owner): the mandatory friendly picks are the least valuable creatures (a great Play: effect
     * counts as a reason to shuffle it, replayed sooner), enemy picks avoid creatures whose Play: effect would hurt us
     * again unless they hold amber, and the card is played before or after our creatures depending on which loses less.
     */
    /**
     * Mimicry and Nepenthe Seed (owner): copy / return the card that is worth most right now (steal when the opponent has
     * amber to take, a key cheat that forges, a wipe that pays, ...), hold Mimicry while nothing in the opponent's
     * discard is worth copying, and use the Seed after the good card of the turn is played so it can come back.
     */
    val discardPickSmart: Boolean = true,
    val mimicryHold: Boolean = true,
    val mimicryMinValue: Double = 0.8,
    val mimicryKeep: Double = 0.2,
    val seedTiming: Boolean = true,
    val seedMinValue: Double = 0.8,
    val seedWaitMargin: Double = 0.3,
    val pickValueWeight: Double = 0.4,
    /**
     * Piranha Monkeys + Save the Pack (owner): with an area-damage creature of the active house in hand, Save the Pack
     * waits for it (the monkeys damage everything, the pack destroys the damaged) when the combined wipe pays on a
     * board disadvantage; the monkeys are played first. A chain wipe that kills too little and has no combo is fodder.
     */
    val damagerCombo: Boolean = true,
    val comboWaitPenalty: Double = 1.0,
    val comboPlayBonus: Double = 0.4,
    val deadChainWipeDiscard: Double = 0.15,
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
     * Alpha/Omega ordering (keywords that only AoA cards have, so CotA games are unaffected): a worthwhile
     * Alpha card is played first, an Omega card only when nothing else useful is left, and a card with both
     * (Swindle) replaces the turn only when its steal is worth more than the actions given up.
     */
    val alphaOmegaOrder: Boolean = true,
    val alphaFirstBonus: Double = 3.0,
    /** Wipe tags and victim lists for AoA cards (`ai/situational-cards-aoa.txt`). */
    val aoaWipes: Boolean = true,
    val shuffleSmart: Boolean = true,
    val shuffleReplayValue: Double = 0.6,
    val shuffleEnemyPlayHarm: Double = 0.6,
    val shuffleWeight: Double = 0.5,
    val shuffleCap: Double = 1.2,
    /** Bounce-all cards (Hysteria) credit our own creatures with a replayable Play: effect (human logs). */
    val replayBounce: Boolean = true,
    /** A fight that cannot kill alone counts when the other ready fighters finish the target (Ether Spider deals no damage). */
    val gangKill: Boolean = true,
    val gangKillShare: Double = 0.8,
    val gangKillMinCaptured: Int = 3,
    /** Reaping into an opposing Ether Spider (captures the amber) is worth only [capturedReapValue]. */
    val captureAwareReap: Boolean = true,
    /** Protectors are played beside the valuable creature they shield, and its corner is kept free for a protector to come. */
    val protectorPlacement: Boolean = true,
    /** Nature's Call style bounce is worth the amber stored on the creatures it returns and a stripped capture engine. */
    val bounceCaptured: Boolean = true,
    /** Amber gains above a "steal all but N" card's threshold cost risk-weighted points (bank restraint). */
    val bankRestraint: Boolean = false,
    /** Grommid's ban ends when it dies: its death counts as a gain while creatures are stuck in hand, Squawker shortens the ban. */
    val grommidExit: Boolean = true,
    /** Arise! returns the house worth replaying most (active house creatures can be replayed at once). */
    val ariseSmartHouse: Boolean = true,
    /** Arise! without a good discard (or a Gateway to Dis that will feed it) is only a chain: discard it instead (owner habit). */
    val ariseDiscardWhenDead: Boolean = true,
    val ariseMinValue: Double = 1.2,
    /** Archive-from-hand effects hide a dead Arise! (after key cheats and scalable amber controllers); it is picked up once the discard is rich. */
    val archiveDeadArise: Boolean = true,
    val ariseWaitPenalty: Double = 0.8,
    val ariseEmptyPenalty: Double = 1.2,
    val ariseReplayValue: Double = 0.8,
    val ariseOffHouseShare: Double = 0.5,
    val grommidStuckValue: Double = 0.2,
    /** Grommid is played after our other creatures and discarded on a weak or losing board (owner rule). */
    val grommidTiming: Boolean = true,
    val grommidPlayLastPenalty: Double = 0.3,
    val grommidDiscardPenalty: Double = 1.0,
    val grommidMinMars: Int = 2,
    val grommidBehindMargin: Double = 1.0,
    val grommidSquawkerShare: Double = 0.5,
    val bankRestraintWeight: Double = 1.0,
    val bounceCapturedWeight: Double = 0.4,
    val bounceCapturedCap: Double = 2.5,
    val bounceEngineBonus: Double = 0.5,
    val protectorPlacementBonus: Double = 0.3,
    val capturedReapValue: Double = 0.3,
    val replayValue: Double = 0.6,
    // Bonus per unit of net worth a favorable wipe removes (capped), so lost boards are wiped first.
    val wipeFavorBonus: Double = 0.4,
    val wipeFavorCap: Double = 1.5,
    // House choice reads the situation (key race, enemy board), not only hand counts.
    val houseSituational: Boolean = true,
    // Bonus when the house's ready reapers + amber icons can bring us to a key next turn.
    val houseKeyBonus: Double = 1.0,
    // Weight per expected amber, scaled by how close the key is (amber / key cost).
    val houseAmberWeight: Double = 0.15,
    // Per steal/capture/denial card when the opponent leads the race (x1 when it threatens a key).
    val houseDenialBonus: Double = 0.5,
    // House choice credits "steal all but N" cards with what they would take (weight per amber, capped).
    // The denial count of a house also includes steal/capture/opponent-loses cards written with <A>.
    val houseDenialSymbol: Boolean = true,
    val houseStealAware: Boolean = true,
    val houseStealWeight: Double = 0.3,
    val houseStealCap: Double = 3.0,
    // Per removal card, scaled by how much enemy board worth exceeds ours (capped).
    val houseThreatWeight: Double = 0.2,
    val houseThreatCap: Double = 0.6,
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
    /** Effervescent Principle only pays when the opponent loses clearly more amber than we do (human logs: 7/7 plays at +3 or more). */
    val halvingGate: Boolean = true,
    /** Jammer Pack (+2 key cost) is a timing card: best when the opponent is at the door of a forge (human logs: 6-7 amber vs cost 8). */
    val jammerTiming: Boolean = true,
    val jammerDenyBonus: Double = 1.0,
    val jammerEarlyPenalty: Double = 0.3,
    /** Upgrade target choice (batch 51): static auras go to the creature that lives longest (elusive, powerful, armored), reap upgrades to a ready, surviving creature. */
    val upgradeTargeting: Boolean = true,
    /** Discard-pick value of a card outside the active house (batch 51: Seed returned off-house Whispers 56% of the time) and of a steal that only follows a condition. */
    val pickOffHouseFactor: Double = 0.4,
    val pickConditionalStealShare: Double = 0.4,
    /** Cards that purge our own creatures for amber (One Last Job): every creature given up costs [purgeOwnCreatureValue] plus its worth, against 1A per steal (batch 51). */
    val purgeOwnCreatures: Boolean = true,
    val purgeOwnCreatureValue: Double = 2.0,
    /** Decks (name substrings separated by '|', '*' = every deck) that follow the rule: it is the owner's opinion for the Procione deck; in Urchin decks One Last Job is worth playing (paired A/B: Curtius -3.1, Public Butcher -4.5, Porthos -2.0). */
    val purgeOwnDecks: String = "Procione",
    val upgradeSurvivalWeight: Double = 1.0,
    val upgradeReadyBonus: Double = 0.8,
    val jammerEarlyAmber: Int = 3,
    val halvingMinSwing: Int = 2,
    val halvingPenaltyPerPoint: Double = 0.5,
    val halvingBonusPerPoint: Double = 0.3,
    val halvingBonusCap: Double = 1.0,
    val drawBeforeCheatBonus: Double = 0.8,
    /** Masterplan tucks a key cheat and its Omni waits until the cheat forges (human Torsen games). */
    val masterplanKeyCheat: Boolean = true,
    /** Cards whose play costs our own amber (Truebaru) are charged for it. */
    val selfAmberCost: Boolean = true,
    /**
     * Fight scoring forecasts the real fight: unused elusive (no damage either way), Shadow Self
     * taking a neighbor's damage, existing damage, armor, skirmish and poison. Without it the AI
     * compared raw printed power and scored a kill into every elusive creature.
     */
    val fightForecast: Boolean = true,
    /** Mulligan a starting hand that scores below the deck's average one-card-smaller hand ([MulliganEvaluator]). */
    val mulligan: Boolean = true,
    /** How far below that average the hand must be before it is thrown back. */
    val mulliganMargin: Double = 0.25,
    /** An elusive-blocked fight is worth this share of the kill when another ready creature can finish the target. */
    val elusivePopShare: Double = 0.4,
    val selfAmberCostPerAmber: Double = 0.3,
    val selfAmberCostForgePenalty: Double = 1.0,
    // "Each time you play a creature, gain 1A" cards (Full Moon, Hunting Witch) are played before the
    // creatures they pay for: bonus per other creature of the active house in hand (capped).
    val creatureTriggerSequencing: Boolean = true,
    val creatureTriggerBonus: Double = 0.3,
    val creatureTriggerBonusCap: Double = 1.2,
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
    // Burst decks (Full Moon, Nature's Call, Battle Fleet, archives, ...; see ai/burst-cards.txt) hold
    // key cheats from turn one instead of only while the amber on hand is close.
    val burstHold: Boolean = false,
    val burstThreshold: Int = 4,
    /** Dimension Door waits until the opponent's bank covers the creatures left to reap, then goes before them. */
    val reapStealTiming: Boolean = true,
    val reapStealBonus: Double = 3.0,
    val reapStealWastePenalty: Double = 1.0,
    /** A removal whose only legal targets are our own creatures is not played or used. */
    val ownRemovalGuard: Boolean = true,
    val ownRemovalPenalty: Double = 2.0,
    /** Vezyma Thinkdrone archives only when replaying or healing the card beats losing it from the board. */
    val vezymaSelective: Boolean = true,
    /** Cards counting ready creatures (play-timing BEFORE_USE) are played before those creatures are used. */
    val useCountTiming: Boolean = true,
    /** Fight cards (play-timing BEFORE_FIGHT) come before the fights they open or pay for, and not without one. */
    val fightTiming: Boolean = true,
    val fightTimingBonus: Double = 2.0,
    val fightTimingWastePenalty: Double = 1.0,
    /** A fight scoring at least this (the value of a reap) justifies a fight card. */
    val fightWorthwhile: Double = 1.0,
    /** A creature "Action:" that moves amber is weighed against reaping by its effect, not a flat score. */
    val creatureActionByEffect: Boolean = true,
    /** Value of each amber the action takes from the opponent, on top of what we gain. */
    val actionDenyShare: Double = 0.5,
    /** Extra value when taking that amber stops the opponent's next forge. */
    val actionForgeDenyBonus: Double = 1.0,
    val readyCountBonus: Double = 2.0,
    val readyCountWastePenalty: Double = 1.0,
    val readyCountKeep: Double = 0.2
) {
    /**
     * Copy with overrides from a "key=value,key=value" spec (Boolean / Int / Double / String fields),
     * used for ladder-free A/B experiments: `aiA=tactical:burstHold=true,chotaHoldAsKeyCheat=false`.
     */
    fun withOverrides(spec: String): AISettings {
        val ctor = AISettings::class.primaryConstructor!!
        val byName = ctor.parameters.associateBy { it.name }
        val values = mutableMapOf<kotlin.reflect.KParameter, Any?>()
        for (pair in spec.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
            val (k, v) = pair.split('=', limit = 2).also { require(it.size == 2) { "bad AI override '$pair'" } }
            val param = byName[k.trim()] ?: throw IllegalArgumentException("unknown AI setting '$k'")
            values[param] = when (param.type.classifier) {
                Boolean::class -> v.trim().toBooleanStrict()
                Int::class -> v.trim().toInt()
                Double::class -> v.trim().toDouble()
                String::class -> v.trim()
                else -> throw IllegalArgumentException("unsupported type for '$k'")
            }
        }
        val current = ctor.parameters.associateWith { p ->
            AISettings::class.memberProperties.first { it.name == p.name }.get(this)
        }
        return ctor.callBy(current + values)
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
            reapWeight = 0.8,
            fightWeight = 1.3,
            actionAbilityWeight = 1.0,
            boardControlWeight = 0.8,
            threatRemovalWeight = 1.0
        )

        /**
         * Economic profile: prioritizes reaping and forging keys quickly.
         */
        val ECONOMIC = AISettings(
            name = "economic",
            reapWeight = 1.4,
            fightWeight = 0.6,
            actionAbilityWeight = 0.6,
            forgeUrgencyBonus = 3.0
        )
    }
}
