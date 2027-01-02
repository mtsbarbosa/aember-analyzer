package com.aember.analyzer.domain.ai.settings

/** House choice. */
data class HouseSettings(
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
    val houseStealWeight: Double = 0.6,
    val houseStealCap: Double = 3.0,
    // The opponent can forge and this house's amber control in hand (Drumble, Shatter Storm, Hypnotic Command) stops it.
    val houseForgeAnswers: Boolean = true,
    val houseForgeAnswerBonus: Double = 3.0,
    // A key cheat of this house would forge this turn (with Martian Generosity for Key Abduction). 0 = off.
    val houseKeyCheatBonus: Double = 3.0,
    // Per amber above 1 that a Soldiers to Flowers of this house would net now (capped). 0 = off.
    val houseFlowersWeight: Double = 0.3,
    val houseFlowersCap: Double = 3.0,
    // Per removal card, scaled by how much enemy board worth exceeds ours (capped).
    val houseThreatWeight: Double = 0.2,
    val houseThreatCap: Double = 0.6,
    // How much a ready artifact counts toward choosing its house (1.0 = like any action ability; 0.5 won the paired A/B on cota and aoa).
    val houseArtifactFactor: Double = 0.5,
    // Artifacts listed in ai/support-artifacts.txt do not count: their action is no reason to choose the house.
    val houseSupportArtifacts: Boolean = true,
    // A creature in hand counts as a playable card plus this share of one more; a ready creature of the house counts
    // this share of (reap + fight weight).
    val houseHandCreatureFactor: Double = 0.7,
    val houseReadyCreatureFactor: Double = 0.3,
    // While the opponent's amber cannot be stolen (Odoac the Patrician, Discombobulator, The Vaultkeeper), a card
    // that only steals denies nothing: it is no reason to choose its house.
    val blockedStealHouse: Boolean = true,
    // A ready artifact of this house stops our forge and we can pay for a key (The Sting): choose it to destroy it. 0 = off.
    val houseForgeSkipBonus: Double = 3.0,
    // Per enemy creature wearing an upgrade of this house that destroys it when the house is chosen (Painmail), times
    // one plus its worth; our own wearers count against. 0 = off.
    val houseHarmUpgradeWeight: Double = 0.3,
    // Per counter, plus one, on a card of this house that forges a key at four ([REDACTED]). 0 = off.
    val houseChargeKeyWeight: Double = 0.5,
    // Added when this house's ready reapers and amber icons can take us to our third, winning key. 0 = off.
    val houseWinningKeyBonus: Double = 2.0
)
