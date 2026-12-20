package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 7: Chief Engineer Walls, Thorium Plasmate, Malison, Fidgit, E'e on the Fringes
 * and Code Monkey. Moves on a battleline are scripted as keyteki's prompts: the creature, the creature to move next to
 * and the side (`confirmChooser` "move-left"). BLOCKED: Walls' Blaster cases (trigger-order prompts).
 */
class WcParityBatch7Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.picks(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.creaturePicker = { _, _, options: List<InPlayCard> ->
            offered += options.map { it.cardId }
            val want = left.removeFirstOrNull()
            options.firstOrNull { it.cardId == want }
        }
        return offered
    }

    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }

    /** Scripts the card choices: the wanted card ids in order (none = decline); records what was offered. */
    private fun Scenario.cards(vararg wanted: String?): MutableList<List<String>> {
        val left = wanted.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options
            val want = left.removeFirstOrNull()
            if (want == null) emptyList() else listOf(options.indexOf(want))
        }
        return offered
    }

    // ---- chief-engineer-walls
    private fun walls(inPlayWalls: Boolean) = scenario {
        player1 {
            house(House.STAR_ALLIANCE)
            if (inPlayWalls) { hand("lamindra"); inPlay("umbra"); inPlay("redlock"); inPlay("chief-engineer-walls") }
            else { hand("lamindra", "chief-engineer-walls"); inPlay("umbra"); inPlay("redlock") }
            discard("helper-bot", "bad-penny", "rocket-boots"); deck(*filler)
        }
        player2 { inPlay("dust-pixie"); inPlay("po-s-pixies"); deck(*filler) }
    }

    @Test
    fun `walls returns a robot or an upgrade when played`() {
        val s = walls(false)
        val offered = s.cards("helper-bot")
        s.play("chief-engineer-walls")
        assertThat(offered.single()).containsExactlyInAnyOrder("helper-bot", "rocket-boots")
        assertThat(s.p1.hand).contains("helper-bot")
        assertThat(s.p1.discard).doesNotContain("helper-bot")
    }

    @Test
    fun `walls returns a robot or an upgrade when it reaps`() {
        val s = walls(true)
        val offered = s.cards("helper-bot")
        s.reap("chief-engineer-walls")
        assertThat(offered.single()).containsExactlyInAnyOrder("helper-bot", "rocket-boots")
        assertThat(s.p1.hand).contains("helper-bot")
    }

    @Test
    fun `walls returns a robot or an upgrade when it fights`() {
        val s = walls(true)
        val offered = s.cards("helper-bot")
        s.fight("chief-engineer-walls", "dust-pixie")
        assertThat(offered.single()).containsExactlyInAnyOrder("helper-bot", "rocket-boots")
        assertThat(s.p1.hand).contains("helper-bot")
        assertThat(s.p1.creature("chief-engineer-walls").damage).isEqualTo(1)
        assertThat(s.p2.discard).contains("dust-pixie")
    }

    @Test
    fun `walls may decline to return a card`() {
        val s = walls(true)
        s.cards(null)
        s.reap("chief-engineer-walls")
        assertThat(s.p1.hand).doesNotContain("helper-bot", "rocket-boots")
    }

    // ---- thorium-plasmate
    private fun thorium(vararg enemies: String) = scenario {
        player1 { house(House.LOGOS); amber(1); hand("thorium-plasmate"); inPlay("narp"); inPlay("brain-eater"); deck(*filler) }
        player2 { amber(3); enemies.forEach { inPlay(it) }; deck(*filler) }
    }

    @Test
    fun `thorium plasmate moves an enemy creature left of another and deals no damage`() {
        val s = thorium("little-niff", "troll", "krump", "silver-key-imp")
        val offered = s.picks("troll", "little-niff")
        s.confirms(true)
        s.play("thorium-plasmate")
        assertThat(offered[0]).containsExactly("little-niff", "troll", "krump", "silver-key-imp")
        assertThat(s.p2.creatures.map { it.cardId }.take(3)).containsExactly("troll", "little-niff", "krump")
        assertThat(s.p2.creature("troll").damage).isEqualTo(0)
    }

    @Test
    fun `thorium plasmate deals 2 damage per neighbor sharing a house`() {
        val s = thorium("little-niff", "troll", "krump", "silver-key-imp")
        s.picks("troll", "little-niff")
        s.confirms(false)
        s.play("thorium-plasmate")
        assertThat(s.p2.creatures.map { it.cardId }.take(3)).containsExactly("little-niff", "troll", "krump")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
    }

    @Test
    fun `thorium plasmate moves correctly within the battleline`() {
        val s = thorium("little-niff", "alaka", "shorty", "krump")
        s.picks("alaka", "shorty")
        s.confirms(false)
        s.play("thorium-plasmate")
        assertThat(s.p2.creatures.map { it.cardId }).startsWith("little-niff", "shorty")
        assertThat(s.p2.creatures.map { it.cardId }).contains("krump")
    }

    // ---- malison
    private fun malison() = scenario {
        player1 { house(House.DIS); amber(1); inPlay("narp"); inPlay("malison"); deck(*filler) }
        player2 { amber(3); inPlay("shadow-self"); inPlay("troll"); inPlay("tezmal"); inPlay("silver-key-imp"); deck(*filler) }
    }

    @Test
    fun `malison moves an enemy to a flank and it captures from its own side`() {
        val s = malison()
        val offered = s.picks("troll", "shadow-self")
        s.confirms(true)
        s.fight("malison", "tezmal")
        assertThat(offered[0]).containsExactlyInAnyOrder("shadow-self", "troll", "tezmal", "silver-key-imp")
        assertThat(s.p2.creatures.map { it.cardId }.take(2)).containsExactly("troll", "shadow-self")
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `malison moved off a flank captures nothing`() {
        val s = malison()
        s.picks("troll", "shadow-self")
        s.confirms(false)
        s.fight("malison", "tezmal")
        assertThat(s.p2.creatures.map { it.cardId }.take(2)).containsExactly("shadow-self", "troll")
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // ---- fidgit
    private fun fidgit(deckTop: String? = null, archives: List<String> = emptyList(), discard: List<String> = emptyList()) = scenario {
        player1 { house(House.SHADOWS); inPlay("fidgit"); deck(*filler) }
        player2 {
            inPlay("maruck-the-marked"); hand("bulwark"); discard(*discard.toTypedArray())
            deck(*((if (deckTop != null) listOf(deckTop) else emptyList()) + filler.toList()).toTypedArray())
            archives(*archives.toTypedArray())
        }
    }

    @Test
    fun `fidgit does nothing when the deck and archives are empty`() {
        val s = fidgit()
        s.p2.library.clear()
        s.reap("fidgit")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.discard).isEmpty()
    }

    @Test
    fun `fidgit plays an action from the top of the deck`() {
        val s = fidgit(deckTop = "virtuous-works")
        s.confirms(false)
        s.reap("fidgit")
        assertThat(s.p2.discard).contains("virtuous-works")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `fidgit plays an action from the archives when the deck is empty`() {
        val s = fidgit(archives = listOf("clear-mind", "virtuous-works"))
        s.p2.library.clear()
        s.confirms(true)
        s.reap("fidgit")
        assertThat(s.p2.archives).hasSize(1)
        assertThat(s.p1.amber == 2 || s.p1.amber == 4).isTrue()
        assertThat(s.p2.discard).hasSize(1)
    }

    @Test
    fun `fidgit really plays an action it discards`() {
        val s = fidgit(deckTop = "virtuous-works")
        s.confirms(false)
        s.reap("fidgit")
        assertThat(s.game.log.map { it.message }).anyMatch { it.contains("plays Virtuous Works") }
    }

    @Test
    fun `fidgit discards a creature from the top of the deck without playing it`() {
        val s = fidgit(deckTop = "troll")
        s.confirms(false)
        s.reap("fidgit")
        assertThat(s.p2.discard).contains("troll")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `fidgit discards an artifact from the top of the deck without playing it`() {
        val s = fidgit(deckTop = "the-warchest", archives = listOf("clear-mind"))
        s.confirms(false)
        s.reap("fidgit")
        assertThat(s.p2.discard).contains("the-warchest")
        assertThat(s.p2.artifacts).isEmpty()
        assertThat(s.p2.archives).containsExactly("clear-mind")
    }

    @Test
    fun `fidgit leaves an alpha card in the discard pile`() {
        val s = fidgit(deckTop = "first-blood")
        s.confirms(false)
        s.reap("fidgit")
        assertThat(s.p2.discard).contains("first-blood")
        assertThat(s.game.log.map { it.message }).noneMatch { it.contains("plays First Blood") }
    }

    @Test
    fun `fidgit leaves an alpha card from the archives in the discard pile`() {
        val s = fidgit(archives = listOf("first-blood"))
        s.confirms(true)
        s.reap("fidgit")
        assertThat(s.p2.discard).contains("first-blood")
        assertThat(s.game.log.map { it.message }).noneMatch { it.contains("plays First Blood") }
    }

    @Test
    fun `fidgit returns an abducted creature to its owner instead of discarding it`() {
        val s = fidgit(archives = listOf("mother"))
        s.p2.abductedCardIds.add("mother")
        s.confirms(true)
        s.reap("fidgit")
        assertThat(s.p1.hand).contains("mother")
        assertThat(s.p2.discard).doesNotContain("mother")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    // ---- e-e-on-the-fringes
    private fun ee(house: House) = scenario {
        player1 { house(house); amber(4); hand("shooler", "redlock", "three-fates"); inPlay("e-e-on-the-fringes"); deck(*filler) }
        player2 { amber(5); deck(*filler) }
    }

    @Test
    fun `e e has no reaction to a card being played or a non Dis card discarded`() {
        val played = ee(House.SHADOWS)
        val offered = played.cards()
        played.play("redlock")
        assertThat(offered).isEmpty()
        assertThat(played.p1.amber).isEqualTo(4)
        val discarded = ee(House.SHADOWS)
        val offered2 = discarded.cards()
        discarded.discard("redlock")
        assertThat(offered2).isEmpty()
        assertThat(discarded.p2.amber).isEqualTo(5)
    }

    @Test
    fun `e e may decline to purge`() {
        val s = ee(House.DIS)
        s.p1.hand.remove("redlock"); s.p1.hand.remove("shooler"); s.p1.discard.addAll(listOf("redlock", "shooler"))
        val offered = s.cards(null)
        s.discard("three-fates")
        assertThat(offered.single()).containsExactlyInAnyOrder("shooler", "three-fates")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(5)
    }

    @Test
    fun `e e purges a Dis card and steals`() {
        val s = ee(House.DIS)
        s.p1.hand.remove("redlock"); s.p1.hand.remove("shooler"); s.p1.discard.addAll(listOf("redlock", "shooler"))
        s.cards("shooler")
        s.discard("three-fates")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p1.discard).contains("three-fates")
        assertThat(s.p1.purged).contains("shooler")
    }

    // ---- code-monkey
    private fun monkey(vararg line: String, amber: Int = 0) = scenario {
        player1 { house(House.LOGOS); amber(amber); hand("code-monkey"); line.forEach { inPlay(it) }; deck(*filler) }
        player2 { inPlay("snufflegator"); inPlay("halacor"); deck(*filler) }
    }

    @Test
    fun `code monkey archives neighbors sharing a house and gains 2`() {
        val s = monkey("helper-bot", "titan-mechanic", "bad-penny", "troll")
        s.play("code-monkey", flank = 1)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p1.archives).containsExactlyInAnyOrder("helper-bot", "titan-mechanic")
    }

    @Test
    fun `code monkey gains nothing when its neighbors share no house`() {
        val s = monkey("helper-bot", "titan-mechanic", "bad-penny", "troll")
        s.play("code-monkey", flank = 2)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.archives).containsExactlyInAnyOrder("titan-mechanic", "bad-penny")
    }

    @Test
    fun `code monkey alone gains nothing`() {
        val s = monkey()
        s.play("code-monkey")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.archives).isEmpty()
    }

    @Test
    fun `code monkey with 3 amber gains 2 more`() {
        val s = monkey("helper-bot", "titan-mechanic", amber = 3)
        s.play("code-monkey", flank = 1)
        assertThat(s.p1.amber).isEqualTo(5)
    }
}
