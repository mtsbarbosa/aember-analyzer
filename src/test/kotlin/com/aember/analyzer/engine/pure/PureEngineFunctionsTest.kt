package com.aember.analyzer.engine.pure

import com.aember.analyzer.domain.engine.dsl.AnyCreature
import com.aember.analyzer.domain.engine.dsl.CreaturesOfHouse
import com.aember.analyzer.domain.engine.dsl.CreaturesWithAmber
import com.aember.analyzer.domain.engine.dsl.CreaturesWithTrait
import com.aember.analyzer.domain.engine.dsl.DamagedCreatures
import com.aember.analyzer.domain.engine.dsl.ElusiveCreatures
import com.aember.analyzer.domain.engine.dsl.FriendlyCreature
import com.aember.analyzer.domain.engine.dsl.PowerAtLeast
import com.aember.analyzer.domain.engine.dsl.PowerAtMost
import com.aember.analyzer.domain.engine.dsl.Scope
import com.aember.analyzer.domain.engine.dsl.UndamagedCreatures
import com.aember.analyzer.domain.engine.dsl.allScope
import com.aember.analyzer.domain.engine.dsl.cheapestFirst
import com.aember.analyzer.domain.engine.dsl.defaultArchiveFromPlay
import com.aember.analyzer.domain.engine.dsl.matches
import com.aember.analyzer.domain.engine.dsl.stateSignature
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.Zone
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.domain.engine.model.randomWith
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.Random

/** Small engine functions that only read their arguments. */
class PureEngineFunctionsTest {

    private fun card(
        id: String = "c", power: Int = 0, damage: Int = 0, exhausted: Boolean = false, amber: Int = 0,
        type: CardType = CardType.CREATURE, house: House = House.DIS, traits: List<String> = emptyList(),
        keywords: Map<String, Int> = emptyMap()
    ) = InPlayCard(
        instanceId = id, cardId = id, ownerIndex = 0, controllerIndex = 0, zone = Zone.PLAY_AREA, house = house,
        type = type, exhausted = exhausted, power = power, damage = damage, capturedAmber = amber,
        traits = traits, keywords = keywords
    )

    @Test
    fun `a keyword has its value, and a missing one is zero`() {
        val creature = card(keywords = mapOf("assault" to 3))
        assertThat(creature.keywordValue(Keyword.ASSAULT)).isEqualTo(3)
        assertThat(creature.hasKeyword(Keyword.ASSAULT)).isTrue()
        assertThat(creature.keywordValue(Keyword.TAUNT)).isZero()
        assertThat(creature.hasKeyword(Keyword.TAUNT)).isFalse()
    }

    @Test
    fun `cost choices give up the weakest, then the exhausted, then the most damaged`() {
        val strong = card("strong", power = 5, exhausted = true)
        val ready = card("ready", power = 2)
        val tired = card("tired", power = 2, exhausted = true)
        val hurt = card("hurt", power = 2, exhausted = true, damage = 1)
        assertThat(listOf(strong, ready, tired, hurt).cheapestFirst()).containsExactly(hurt, tired, ready, strong)
    }

    @Test
    fun `creature filters`() {
        val hurt = card(power = 3, damage = 1)
        assertThat(matches(DamagedCreatures, hurt)).isTrue()
        assertThat(matches(UndamagedCreatures, hurt)).isFalse()
        assertThat(matches(PowerAtLeast(3), hurt)).isTrue()
        assertThat(matches(PowerAtLeast(4), hurt)).isFalse()
        assertThat(matches(PowerAtMost(3), hurt)).isTrue()
        assertThat(matches(PowerAtMost(2), hurt)).isFalse()
        assertThat(matches(ElusiveCreatures, card(keywords = mapOf("elusive" to 1)))).isTrue()
        assertThat(matches(CreaturesWithAmber, card(amber = 1))).isTrue()
        assertThat(matches(CreaturesWithAmber, hurt)).isFalse()
        assertThat(matches(CreaturesOfHouse(House.DIS), hurt)).isTrue()
        assertThat(matches(CreaturesOfHouse(House.MARS), hurt)).isFalse()
        assertThat(matches(CreaturesWithTrait("scientist"), card(traits = listOf("scientist")))).isTrue()
        assertThat(matches(CreaturesWithTrait("scientist"), hurt)).isFalse()
    }

    @Test
    fun `only a friendly selector is widened to all`() {
        assertThat(FriendlyCreature(Scope.ONE).allScope()).isEqualTo(FriendlyCreature(Scope.ALL))
        val any = AnyCreature(Scope.ONE)
        assertThat(any.allScope()).isSameAs(any)
    }

    @Test
    fun `archiving from play saves a damaged creature first, then the biggest, then an artifact`() {
        val artifact = card("artifact", type = CardType.ARTIFACT, damage = 9)
        val big = card("big", power = 6)
        val hurtSmall = card("small", power = 2, damage = 1)
        val hurtBig = card("medium", power = 3, damage = 1)
        assertThat(defaultArchiveFromPlay(listOf(artifact, big, hurtSmall, hurtBig))).isSameAs(hurtBig)
        assertThat(defaultArchiveFromPlay(listOf(artifact, card("p1", power = 1), big))).isSameAs(big)
        assertThat(defaultArchiveFromPlay(listOf(artifact))).isSameAs(artifact)
        assertThat(defaultArchiveFromPlay(emptyList())).isNull()
    }

    @Test
    fun `a seeded pick repeats, and an empty list gives nothing`() {
        val items = listOf("a", "b", "c", "d")
        assertThat(items.randomWith(Random(7))).isEqualTo(items.randomWith(Random(7))).isIn(items)
        assertThat(emptyList<String>().randomWith(Random(7))).isNull()
    }

    @Test
    fun `the progress signature changes with amber or with the number of creatures`() {
        val game = scenario {
            player1 { inPlay("urchin"); amber(1) }
            player2 { amber(2) }
        }.game
        val before = stateSignature(game)
        assertThat(stateSignature(game)).isEqualTo(before)

        game.players[1].amber += 1
        val richer = stateSignature(game)
        assertThat(richer).isNotEqualTo(before)

        game.players[0].creatures.clear()
        assertThat(stateSignature(game)).isNotEqualTo(richer)
    }

    @Test
    fun `three keys win`() {
        val player = scenario { player1 { keys(2) } }.p1
        assertThat(player.hasWon()).isFalse()
        player.keys = 3
        assertThat(player.hasWon()).isTrue()
    }
}
