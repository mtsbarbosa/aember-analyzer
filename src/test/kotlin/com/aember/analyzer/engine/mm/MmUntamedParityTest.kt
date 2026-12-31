package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of 04-MM, Untamed. */
class MmUntamedParityTest {

    private fun Scenario.refresh() = EffectRegistry.recalculate(CoreCardLibrary.create(), game)

    // chonkers, eunoia

    @Test
    fun `chonkers gets a counter on play and doubles them after killing in a fight either way`() {
        val play = scenario {
            player1 { house(House.UNTAMED); hand("chonkers") }
            player2 { }
        }
        play.play("chonkers")
        assertThat(play.p1.creature("chonkers").powerCounters).isEqualTo(1)

        fun setup() = scenario {
            player1 { house(House.UNTAMED); inPlay("chonkers"); deck(*filler) }
            player2 { inPlay("grovekeeper") }
        }.also {
            it.p1.creature("chonkers").powerCounters = 3
            it.p1.creature("chonkers").basePower += 3
            it.refresh()
        }
        val attacking = setup()
        attacking.fight("chonkers", "grovekeeper")
        assertThat(attacking.p2.discard).contains("grovekeeper")
        assertThat(attacking.p1.creature("chonkers").powerCounters).isEqualTo(6)

        val defending = setup()
        defending.endTurn()
        defending.fight("grovekeeper", "chonkers")
        assertThat(defending.p2.discard).contains("grovekeeper")
        assertThat(defending.p1.creature("chonkers").powerCounters).isEqualTo(6)
    }

    @Test
    fun `eunoia gains 1 and heals 2 after killing in a fight either way`() {
        fun setup() = scenario {
            player1 { house(House.UNTAMED); inPlay("eunoia"); amber(2); deck(*filler) }
            player2 { amber(3); inPlay("grovekeeper") }
        }
        val attacking = setup()
        attacking.fight("eunoia", "grovekeeper")
        assertThat(attacking.p1.amber).isEqualTo(3)
        assertThat(attacking.p1.creature("eunoia").damage).isEqualTo(1)

        val defending = setup()
        defending.endTurn()
        defending.fight("grovekeeper", "eunoia")
        assertThat(defending.p1.amber).isEqualTo(3)
        assertThat(defending.p1.creature("eunoia").damage).isEqualTo(1)
    }

    // commune, dark-faerie

    @Test
    fun `commune replaces your pool with 4`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber(1); hand("commune") }
            player2 { amber(1) }
        }
        s.play("commune")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `dark faerie gains 2 when fighting`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber(2); inPlay("dark-faerie") }
            player2 { amber(2); inPlay("lamindra") }
        }
        s.fight("dark-faerie", "lamindra")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // dark-harbinger

    @Test
    fun `dark harbinger readies after an untamed action only`() {
        fun setup(card: String) = scenario {
            player1 { house(House.UNTAMED); hand(card); inPlay("dark-harbinger") }
            player2 { deck(*filler) }
        }.also {
            it.reap("dark-harbinger")
            it.play(card)
        }
        assertThat(setup("fogbank").p1.creature("dark-harbinger").exhausted).isFalse()
        assertThat(setup("flaxia").p1.creature("dark-harbinger").exhausted).isTrue()
    }

    // dark-queen-gloriana

    @Test
    fun `dark queen gloriana returns a friendly non-untamed creature`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); inPlay("legatus-raptor"); inPlay("flaxia"); inPlay("lamindra")
                artifact("amphora-captura"); hand("dark-queen-gloriana")
            }
            player2 { }
        }
        val offered = s.picks("lamindra")
        s.play("dark-queen-gloriana")
        assertThat(offered.single()).containsExactlyInAnyOrder("legatus-raptor", "lamindra")
        assertThat(s.p1.hand).containsExactly("lamindra")
    }

    // dino-beast, dmo-beast, floomf

    @Test
    fun `dino-beast may exalt for 3 damage`() {
        fun setup() = scenario {
            player1 { house(House.UNTAMED); hand("dino-beast") }
            player2 { inPlay("troll") }
        }
        val yes = setup()
        yes.confirms(true)
        yes.picks("troll")
        yes.play("dino-beast")
        assertThat(yes.p1.creature("dino-beast").capturedAmber).isEqualTo(1)
        assertThat(yes.p2.creature("troll").damage).isEqualTo(3)

        val no = setup()
        no.confirms(false)
        no.play("dino-beast")
        assertThat(no.p1.creature("dino-beast").capturedAmber).isZero()
        assertThat(no.p2.creature("troll").damage).isZero()
    }

    @Test
    fun `dmo-beast steals for its controller when destroyed`() {
        val s = scenario {
            player1 { house(House.BROBNAR); amber(1); inPlay("troll") }
            player2 { inPlay("dmo-beast") }
        }
        s.fight("troll", "dmo-beast")
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `floomf gives a beast two power counters when fighting`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("ancient-bear"); inPlay("troll"); inPlay("floomf"); inPlay("niffle-queen") }
            player2 { inPlay("mighty-tiger"); inPlay("hunting-witch") }
        }
        val offered = s.picks("niffle-queen")
        s.fight("floomf", "hunting-witch")
        assertThat(offered.last()).contains("ancient-bear", "mighty-tiger", "niffle-queen")
            .doesNotContain("troll", "hunting-witch")
        assertThat(s.p1.creature("niffle-queen").powerCounters).isEqualTo(2)
    }

    // growth-surge

    @Test
    fun `growth surge gives 3, 2 and 1 counters along from a flank`() {
        val none = scenario {
            player1 { house(House.UNTAMED); hand("growth-surge") }
            player2 { amber(1) }
        }
        none.play("growth-surge")
        assertThat(none.p1.amber).isEqualTo(1)

        val pair = scenario {
            player1 { house(House.UNTAMED); inPlay("titan-mechanic"); hand("growth-surge") }
            player2 { inPlay("troll"); inPlay("krump") }
        }
        val offered = pair.picks("troll", "krump")
        pair.play("growth-surge")
        assertThat(offered.first()).containsExactlyInAnyOrder("titan-mechanic", "troll", "krump")
        assertThat(pair.p2.creature("troll").powerCounters).isEqualTo(3)
        assertThat(pair.p2.creature("krump").powerCounters).isEqualTo(2)

        val line = scenario {
            player1 { house(House.UNTAMED); inPlay("titan-mechanic"); hand("growth-surge") }
            player2 { inPlay("troll"); inPlay("groggins"); inPlay("krump"); inPlay("redlock"); inPlay("lamindra") }
        }
        val flanks = line.picks("troll", "groggins")
        line.play("growth-surge")
        assertThat(flanks.first()).containsExactlyInAnyOrder("titan-mechanic", "troll", "lamindra")
        assertThat(line.p2.creatures.map { it.powerCounters }).containsExactly(3, 2, 1, 0, 0)
    }

    // keyfrog

    private fun frog(amber: Int, keys: Int) = scenario {
        player1 { house(House.UNTAMED); inPlay("keyfrog"); deck(*filler) }
        player2 { inPlay("troll"); deck(*filler) }
    }.also {
        it.p1.amber = amber
        it.p1.keys = keys
    }

    @Test
    fun `keyfrog forges for its controller when destroyed, on either turn`() {
        val poor = frog(0, 1)
        poor.fight("keyfrog", "troll")
        assertThat(poor.p1.discard).containsExactly("keyfrog")
        assertThat(poor.p1.keys).isEqualTo(1)

        val rich = frog(6, 1)
        rich.fight("keyfrog", "troll")
        assertThat(rich.p1.keys).isEqualTo(2)
        assertThat(rich.p1.amber).isZero()

        val theirs = frog(0, 1)
        theirs.endTurn()
        theirs.p1.amber = 6
        theirs.fight("troll", "keyfrog")
        assertThat(theirs.p1.keys).isEqualTo(2)
        assertThat(theirs.p2.keys).isZero()

        val last = frog(6, 2)
        last.fight("keyfrog", "troll")
        assertThat(last.p1.keys).isEqualTo(3)
    }

    @Test
    fun `two keyfrogs fighting each forge for their own controller`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("keyfrog") }
            player2 { inPlay("keyfrog") }
        }
        s.p1.amber = 6
        s.p2.amber = 6
        s.p1.keys = 1
        s.fight("keyfrog", "keyfrog")
        assertThat(s.p1.keys).isEqualTo(2)
        assertThat(s.p2.keys).isEqualTo(1)
    }

    // look-what-i-found, lumilu

    @Test
    fun `look what i found returns one card of each type`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); hand("look-what-i-found")
                discard("world-tree", "regrowth", "bigtwig", "earthbind")
            }
            player2 { }
        }
        s.play("look-what-i-found")
        assertThat(s.p1.hand).containsExactlyInAnyOrder("regrowth", "world-tree", "bigtwig", "earthbind")
    }

    @Test
    fun `lumilu gains 1 for each other friendly beast on reap`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); amber(1)
                listOf("lumilu", "flaxia", "bumblebird", "ancient-bear", "buzzle", "floomf", "harmonia", "dharna")
                    .forEach { inPlay(it) }
            }
            player2 { amber(1); inPlay("tantadlin"); inPlay("code-monkey") }
        }
        s.reap("lumilu")
        assertThat(s.p1.amber).isEqualTo(6)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // mberlution

    @Test
    fun `mberlution destroys everything and puts every creature in hand into play ready`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); hand("mberlution", "senator-shrix", "bigtwig", "city-gates")
                inPlay("gargantodon"); inPlay("paraguardian")
            }
            player2 { amber(1); inPlay("tantadlin"); inPlay("chain-gang"); hand("umbra", "bulleteye", "fogbank") }
        }
        s.play("mberlution")
        assertThat(s.p1.board()).containsExactlyInAnyOrder("senator-shrix", "bigtwig")
        assertThat(s.p2.board()).containsExactlyInAnyOrder("umbra", "bulleteye")
        assertThat(s.p1.creatures + s.p2.creatures).allSatisfy { assertThat(it.exhausted).isFalse() }
        assertThat(s.p1.hand).containsExactly("city-gates")
        assertThat(s.p2.hand).containsExactly("fogbank")
    }

    // mercy-malkin-queen

    @Test
    fun `mercy readies a friendly beast after fighting and wards friendly cats that enter play`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("floomf"); inPlay("mercy-malkin-queen"); inPlay("knoxx"); inPlay("teliga") }
            player2 { inPlay("troll") }
        }
        s.reap("knoxx")
        val offered = s.picks("knoxx")
        s.fight("mercy-malkin-queen", "troll")
        assertThat(offered.single()).containsExactly("knoxx")
        assertThat(s.p1.creature("knoxx").exhausted).isFalse()
        s.play("floomf")
        assertThat(s.p1.creature("floomf").ward).isTrue()

        val enemy = scenario {
            player1 { house(House.UNTAMED); hand("floomf") }
            player2 { inPlay("mercy-malkin-queen") }
        }
        enemy.play("floomf")
        assertThat(enemy.p1.creature("floomf").ward).isFalse()
        assertThat(enemy.p2.creature("mercy-malkin-queen").ward).isFalse()
    }

    // mushroom-with-a-view, pismire

    @Test
    fun `mushroom with a view heals 1 from each friendly creature`() {
        val s = scenario {
            player1 {
                house(House.DIS); inPlay("envy", damage = 2); inPlay("pride", damage = 1)
                artifact("mushroom-with-a-view"); inPlay("troll", damage = 1)
            }
            player2 { inPlay("desire", damage = 2) }
        }
        s.omni("mushroom-with-a-view")
        assertThat(s.p1.creatures.map { it.damage }).containsExactly(1, 0, 0)
        assertThat(s.p2.creature("desire").damage).isEqualTo(2)
    }

    @Test
    fun `pismire raises the opponent's key cost while you have more mutants`() {
        fun setup() = scenario {
            player1 { house(House.UNTAMED); inPlay("pismire"); inPlay("flaxia"); hand("fandangle"); deck(*filler) }
            player2 { amber(8); inPlay("bull-wark"); inPlay("bulwark"); deck(*filler) }
        }
        val even = setup()
        even.endTurn()
        assertThat(even.p2.amber).isEqualTo(2)

        val more = setup()
        more.play("fandangle")
        more.endTurn()
        assertThat(more.p2.amber).isZero()
    }

    // rapid-evolution, resurgence, savage-clash

    @Test
    fun `rapid evolution gives a counter per amber you have`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber(4); inPlay("flaxia"); hand("rapid-evolution") }
            player2 { inPlay("odoac-the-patrician") }
        }
        s.picks("flaxia")
        s.play("rapid-evolution")
        assertThat(s.p1.creature("flaxia").powerCounters).isEqualTo(5)
        assertThat(s.p2.creature("odoac-the-patrician").powerCounters).isZero()
    }

    @Test
    fun `resurgence returns a creature, and a second one if it was a mutant`() {
        fun setup(vararg pile: String) = scenario {
            player1 { house(House.UNTAMED); hand("resurgence"); discard(*pile) }
            player2 { }
        }
        fun play(s: Scenario, vararg chosen: String): Scenario {
            s.chooses(*chosen)
            s.play("resurgence")
            return s
        }
        assertThat(play(setup()).p1.hand).isEmpty()
        assertThat(play(setup("regrowth")).p1.hand).isEmpty()
        assertThat(play(setup("flaxia", "regrowth")).p1.hand).containsExactly("flaxia")
        assertThat(play(setup("bull-wark", "regrowth")).p1.hand).containsExactly("bull-wark")
        assertThat(play(setup("flaxia", "bull-wark"), "flaxia").p1.hand).containsExactly("flaxia")
        assertThat(play(setup("flaxia", "bull-wark"), "bull-wark", "flaxia").p1.hand)
            .containsExactlyInAnyOrder("bull-wark", "flaxia")
    }

    @Test
    fun `savage clash spares the most powerful enemy and the least powerful friend`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); inPlay("bot-bookton"); inPlay("bonesaw"); inPlay("hystricog")
                inPlay("eldest-bear"); hand("savage-clash")
            }
            player2 { inPlay("daughter"); inPlay("ember-imp"); inPlay("barrister-joya") }
        }
        val offered = mutableListOf<List<String>>()
        s.game.creaturePicker = { _, _, options ->
            offered += options.map { it.cardId }
            options.firstOrNull { it.cardId == "bot-bookton" }
        }
        s.play("savage-clash")
        assertThat(offered.first()).contains("barrister-joya").doesNotContain("ember-imp")
        assertThat(s.p1.board()).hasSize(1)
        assertThat(s.p2.board()).containsExactly("barrister-joya")
    }

    // techno-beast, trimble, vault-s-blessing, xeno-beast

    @Test
    fun `techno-beast discards and draws on reap, nothing with an empty hand`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("techno-beast"); hand("troll"); deck(*filler) }
            player2 { }
        }
        s.reap("techno-beast")
        assertThat(s.p1.discard).containsExactly("troll")
        assertThat(s.p1.hand).containsExactly("dust-pixie")

        val empty = scenario {
            player1 { house(House.UNTAMED); inPlay("techno-beast"); deck(*filler) }
            player2 { }
        }
        empty.reap("techno-beast")
        assertThat(empty.p1.hand).isEmpty()
    }

    @Test
    fun `trimble gives every mutant skirmish`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("cephaloist"); inPlay("trimble") }
            player2 { inPlay("dextre"); inPlay("bull-wark"); inPlay("urchin") }
        }
        s.refresh()
        fun skirmish(player: Int, id: String) = s.game.players[player].creature(id).keywordValue(Keyword.SKIRMISH)
        assertThat(skirmish(0, "cephaloist")).isEqualTo(1)
        assertThat(skirmish(0, "trimble")).isEqualTo(1)
        assertThat(skirmish(1, "dextre")).isZero()
        assertThat(skirmish(1, "bull-wark")).isEqualTo(1)
        assertThat(skirmish(1, "urchin")).isZero()
    }

    @Test
    fun `vault's blessing pays each player for their mutants`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); hand("vault-s-blessing")
                listOf("flaxia", "chonkers", "chronus", "dextre", "hapsis", "dysania").forEach { inPlay(it) }
            }
            player2 { amber(1); inPlay("troll"); inPlay("umbra"); inPlay("splinter"); inPlay("boss-zarek") }
        }
        s.play("vault-s-blessing")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `xeno-beast looks at the top three on fight`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("xeno-beast"); deck("archimedes", "titan-mechanic", "eyegor", "troll") }
            player2 { inPlay("lamindra") }
        }
        s.chooses("archimedes", "eyegor")
        s.fight("xeno-beast", "lamindra")
        assertThat(s.p1.hand).containsExactly("archimedes")
        assertThat(s.p1.library).containsExactly("titan-mechanic", "troll", "eyegor")
    }

    // edge cases of the specs above

    @Test
    fun `keyfrog destroyed by the controller of a stolen frog forges for that player`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("keyfrog"); deck(*filler) }
            player2 { house(House.DIS); hand("collar-of-subordination", "beasts--bane"); deck(*filler) }
        }
        s.endTurn()
        s.p2.amber = 5
        s.p2.keys = 2
        s.attach("collar-of-subordination", "keyfrog", House.DIS)
        s.picks("keyfrog")
        s.play("beasts--bane")
        assertThat(s.p2.keys).isEqualTo(3)
        assertThat(s.p1.keys).isZero()
    }

    @Test
    fun `keyfrog can spend senator shrix's amber on the forge`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("keyfrog"); inPlay("senator-shrix"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        s.endTurn()
        s.p1.amber = 4
        s.p1.creature("senator-shrix").capturedAmber = 10
        s.p1.keys = 1
        s.fight("troll", "keyfrog")
        assertThat(s.p1.keys).isEqualTo(2)
        assertThat(s.p1.amber + s.p1.creature("senator-shrix").capturedAmber).isEqualTo(8)
    }

    @Test
    fun `look what i found takes what there is and xeno-beast handles a short deck`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("look-what-i-found"); discard("regrowth", "bigtwig", "earthbind") }
            player2 { }
        }
        s.play("look-what-i-found")
        assertThat(s.p1.hand).containsExactlyInAnyOrder("regrowth", "bigtwig", "earthbind")

        listOf(emptyArray<String>(), arrayOf("archimedes")).forEach { pile ->
            val x = scenario {
                player1 { house(House.UNTAMED); inPlay("xeno-beast"); deck(*pile) }
                player2 { inPlay("lamindra") }
            }
            x.fight("xeno-beast", "lamindra")
            assertThat(x.p1.hand).isEqualTo(pile.toList())
        }
    }
}
