package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.CardDefinition

/** Every new Age of Ascension card; reprints keep their Core implementation. */
val aoaCards: List<Pair<String, CardDefinition>> = aoaBrobnarCards + aoaDisCards + aoaLogosCards + aoaMarsCards + aoaSanctumCards + aoaShadowsCards + aoaUntamedCards
