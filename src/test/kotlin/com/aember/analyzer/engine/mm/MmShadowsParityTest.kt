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

/** keyteki specs of 04-MM, Shadows. */
class MmShadowsParityTest {

    private fun Scenario.refresh() = EffectRegistry.recalculate(CoreCardLibrary.create(), game)

    private fun Scenario.elusive(player: Int, card: String): Int {
        refresh()
        return game.players[player].creature(card).keywordValue(Keyword.ELUSIVE)
    }

    @Test
    fun `bo nithing steals 1 per forged enemy key`() {
        fun setup(keys: Int) = scenario {
            player1 { house(House.SHADOWS); hand("bo-nithing") }
            player2 { amber(4); keys(keys) }
        }.also { it.play("bo-nithing") }
        assertThat(setup(1).p2.amber).isEqualTo(3)
        assertThat(setup(2).p2.amber).isEqualTo(2)
    }

    @Test
    fun `borrow takes an enemy artifact and makes it shadows`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("borrow"); artifact("the-sting") }
            player2 { artifact("city-gates"); artifact("customs-office") }
        }
        val offered = s.picks("city-gates")
        s.play("borrow")
        assertThat(offered.single()).containsExactlyInAnyOrder("city-gates", "customs-office")
        val gates = s.p1.artifact("city-gates")
        assertThat(gates.controllerIndex).isZero()
        assertThat(gates.house).isEqualTo(House.SHADOWS)
    }

    @Test
    fun `boss zarek gives elusive to friendly creatures with amber`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(3); inPlay("flaxia"); inPlay("senator-shrix", capturedAmber = 1); hand("boss-zarek") }
            player2 { inPlay("dextre", capturedAmber = 1); inPlay("urchin") }
        }
        s.play("boss-zarek")
        assertThat(s.elusive(0, "boss-zarek")).isZero()
        assertThat(s.elusive(0, "flaxia")).isZero()
        assertThat(s.elusive(0, "senator-shrix")).isEqualTo(1)
        assertThat(s.elusive(1, "dextre")).isZero()
        assertThat(s.elusive(1, "urchin")).isEqualTo(1)
    }

    @Test
    fun `dark amber vault boosts friendly mutants and draws when you play one`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); amber(3); inPlay("cephaloist"); inPlay("flaxia"); artifact("dark-mber-vault")
                hand("bumblebird", "fandangle", "fertility-chant", "sacro-beast", "shooler", "gub")
                deck(*filler)
            }
            player2 { inPlay("dextre"); inPlay("bull-wark"); hand("bot-bookton"); deck(*filler) }
        }
        s.refresh()
        assertThat(s.p1.creature("cephaloist").power).isEqualTo(6)
        assertThat(s.p1.creature("flaxia").power).isEqualTo(4)
        assertThat(s.p2.creature("bull-wark").power).isEqualTo(4)
        val expected = listOf("bumblebird" to 5, "fandangle" to 5, "fertility-chant" to 4, "sacro-beast" to 4)
        expected.forEach { (card, size) ->
            s.play(card)
            assertThat(s.p1.hand).describedAs(card).hasSize(size)
        }

        s.endTurn()
        val mine = s.p1.hand.size
        val theirs = s.p2.hand.size
        s.play("bot-bookton", house = House.LOGOS)
        assertThat(s.p1.hand).hasSize(mine)
        assertThat(s.p2.hand).hasSize(theirs - 1)
    }

    @Test
    fun `dark wave deals 2 to each non-mutant`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("dark-wave"); inPlay("troll"); inPlay("ardent-hero"); inPlay("bull-wark") }
            player2 { inPlay("shooler"); inPlay("sacro-beast") }
        }
        s.play("dark-wave")
        assertThat(s.p1.creature("troll").damage).isEqualTo(2)
        assertThat(s.p1.creature("ardent-hero").damage).isEqualTo(2)
        assertThat(s.p2.creature("shooler").damage).isEqualTo(2)
        assertThat(s.p1.creature("bull-wark").damage).isZero()
        assertThat(s.p2.creature("sacro-beast").damage).isZero()
    }

    @Test
    fun `dino-thief may exalt for 3 damage`() {
        fun setup() = scenario {
            player1 { house(House.SHADOWS); hand("dino-thief") }
            player2 { inPlay("troll") }
        }
        val yes = setup()
        yes.confirms(true)
        yes.picks("troll")
        yes.play("dino-thief")
        assertThat(yes.p1.creature("dino-thief").capturedAmber).isEqualTo(1)
        assertThat(yes.p2.creature("troll").damage).isEqualTo(3)

        val no = setup()
        no.confirms(false)
        no.play("dino-thief")
        assertThat(no.p1.creature("dino-thief").capturedAmber).isZero()
    }

    @Test
    fun `dmo-thief steals when destroyed`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(4); inPlay("dmo-thief") }
            player2 { amber(1); inPlay("troll") }
        }
        s.fight("dmo-thief", "troll")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `doom sigil gives every creature poison and dies with the last creature`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("collector-worm"); artifact("doom-sigil"); deck(*filler) }
            player2 { inPlay("flaxia"); inPlay("gub"); hand("gateway-to-dis"); deck(*filler) }
        }
        s.refresh()
        listOf(s.p1.creature("collector-worm"), s.p2.creature("flaxia"), s.p2.creature("gub")).forEach {
            assertThat(it.keywordValue(Keyword.POISON)).isEqualTo(1)
        }
        s.fight("collector-worm", "flaxia")
        assertThat(s.p2.discard).contains("flaxia")
        s.endTurn()
        s.play("gateway-to-dis")
        assertThat(s.p1.creatures + s.p2.creatures).isEmpty()
        assertThat(s.p1.discard).contains("doom-sigil")
    }

    @Test
    fun `francis the economist gives each player 1 after a fight`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(4); inPlay("francis-the-economist") }
            player2 { amber(3); inPlay("dust-pixie") }
        }
        s.fight("francis-the-economist", "dust-pixie")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `liam say may deal 1 damage at the start of your turn`() {
        fun setup() = scenario {
            player1 { house(House.SHADOWS); inPlay("liam-say"); inPlay("troll"); deck(*filler) }
            player2 { inPlay("flaxia"); inPlay("ancient-bear"); deck(*filler) }
        }.also {
            it.endTurn()
        }
        val s = setup()
        s.p2.creatures.forEach { it.damage = 0 }
        s.p1.creatures.forEach { it.damage = 0 }
        s.confirms(true)
        val offered = s.picks("ancient-bear")
        s.endTurn()
        assertThat(offered.single()).containsExactlyInAnyOrder("liam-say", "troll", "flaxia", "ancient-bear")
        assertThat(s.p2.creature("ancient-bear").damage).isEqualTo(1)

        val no = setup()
        val before = (no.p1.creatures + no.p2.creatures).sumOf { it.damage }
        no.confirms(false)
        no.endTurn()
        assertThat((no.p1.creatures + no.p2.creatures).sumOf { it.damage }).isEqualTo(before)
    }

    @Test
    fun `look over there steals only if the creature survives`() {
        fun setup() = scenario {
            player1 { house(House.SHADOWS); hand("look-over-there") }
            player2 { amber(1); inPlay("dodger"); inPlay("bad-penny") }
        }
        val lives = setup()
        lives.picks("dodger")
        lives.play("look-over-there")
        assertThat(lives.p1.amber).isEqualTo(1)
        assertThat(lives.p2.amber).isZero()
        assertThat(lives.p2.creature("dodger").damage).isEqualTo(2)

        val dies = setup()
        dies.picks("bad-penny")
        dies.play("look-over-there")
        assertThat(dies.p1.amber).isZero()
        assertThat(dies.p2.amber).isEqualTo(1)
        assertThat(dies.p2.hand).contains("bad-penny")

        val nothing = scenario {
            player1 { house(House.SHADOWS); hand("look-over-there") }
            player2 { amber(1) }
        }
        nothing.play("look-over-there")
        assertThat(nothing.p2.amber).isEqualTo(1)
    }

    @Test
    fun `look over there steals when a ward or a replacement saves the creature`() {
        fun setup() = scenario {
            player1 { house(House.SHADOWS); hand("look-over-there") }
            player2 { amber(3); inPlay("the-grey-rider"); inPlay("lamindra"); inPlay("shadow-self", damage = 8) }
        }
        val warded = setup()
        warded.p2.creature("the-grey-rider").ward = true
        warded.picks("the-grey-rider")
        warded.play("look-over-there")
        assertThat(warded.p2.creature("the-grey-rider").ward).isFalse()
        assertThat(warded.p1.amber).isEqualTo(1)

        val redirected = setup()
        redirected.picks("lamindra")
        redirected.play("look-over-there")
        assertThat(redirected.p2.board()).contains("lamindra")
        assertThat(redirected.p2.discard).contains("shadow-self")
        assertThat(redirected.p1.amber).isEqualTo(1)
    }

    @Test
    fun `mastermindy collects scheme counters and steals that much`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(3); hand("mastermindy"); deck(*filler) }
            player2 { amber(2); deck(*filler) }
        }
        s.play("mastermindy")
        assertThat(s.p1.creature("mastermindy").counters["scheme"]).isNull()
        s.endTurn()
        assertThat(s.p1.creature("mastermindy").counters["scheme"]).isEqualTo(1)
        s.endTurn()
        assertThat(s.p1.creature("mastermindy").counters["scheme"]).isEqualTo(1)
        s.p1.creature("mastermindy").counters["scheme"] = 4
        s.p1.creature("mastermindy").exhausted = false
        s.p1.amber = 3
        s.p2.amber = 2
        s.action("mastermindy")
        assertThat(s.p1.creature("mastermindy").counters["scheme"]).isNull()
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `miasma bomb is destroyed and the opponent skips one forge step`() {
        val s = scenario {
            player1 { house(House.SHADOWS); artifact("miasma-bomb"); deck(*filler) }
            player2 { amber(7); inPlay("snufflegator"); deck(*filler) }
        }
        s.action("miasma-bomb")
        assertThat(s.p1.discard).containsExactly("miasma-bomb")
        s.endTurn()
        assertThat(s.p2.keys).isZero()
        assertThat(s.p2.amber).isEqualTo(7)
        s.endTurn()
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
    }

    @Test
    fun `opportunist gives elusive and the host captures 1 from its opponent`() {
        fun setup() = scenario {
            player1 { house(House.SHADOWS); amber(3); inPlay("senator-shrix"); hand("opportunist") }
            player2 { amber(2); inPlay("urchin"); inPlay("dextre") }
        }
        val own = setup()
        own.attach("opportunist", "senator-shrix", House.SHADOWS)
        assertThat(own.elusive(0, "senator-shrix")).isEqualTo(1)
        assertThat(own.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        assertThat(own.p1.amber).isEqualTo(4)
        assertThat(own.p2.amber).isEqualTo(1)

        val enemy = setup()
        enemy.attach("opportunist", "urchin", House.SHADOWS)
        assertThat(enemy.p2.creature("urchin").capturedAmber).isEqualTo(1)
        assertThat(enemy.p1.amber).isEqualTo(3)
        assertThat(enemy.p2.amber).isEqualTo(2)
    }

    @Test
    fun `pincerator damages the flank creatures at the end of each turn`() {
        val s = scenario {
            player1 { house(House.SHADOWS); artifact("pincerator"); inPlay("troll"); inPlay("lamindra"); inPlay("alaka"); deck(*filler) }
            player2 { inPlay("flaxia"); inPlay("fuzzy-gruen"); inPlay("ancient-bear"); deck(*filler) }
        }
        fun damage(player: Int) = s.game.players[player].creatures.associate { it.cardId to it.damage }
        s.endTurn()
        assertThat(damage(0)).containsEntry("alaka", 1)
            .containsEntry("troll", 1).containsEntry("lamindra", 0)
        assertThat(damage(1)).containsEntry("flaxia", 1).containsEntry("ancient-bear", 1).containsEntry("fuzzy-gruen", 0)
        s.endTurn()
        assertThat(damage(1)).containsEntry("flaxia", 2).containsEntry("ancient-bear", 2)
    }

    @Test
    fun `rad penny steals on play and shuffles itself back when destroyed`() {
        val play = scenario {
            player1 { house(House.SHADOWS); hand("rad-penny") }
            player2 { amber(2) }
        }
        play.play("rad-penny")
        assertThat(play.p1.amber).isEqualTo(1)
        assertThat(play.p2.amber).isEqualTo(1)

        val dies = scenario {
            player1 { house(House.SHADOWS); inPlay("rad-penny"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        dies.endTurn()
        dies.fight("troll", "rad-penny")
        assertThat(dies.p1.library).contains("rad-penny")
        assertThat(dies.p1.discard).doesNotContain("rad-penny")
    }

    @Test
    fun `ransack repeats while the discarded card is shadows`() {
        fun setup(theirs: Int, vararg top: String) = scenario {
            player1 { house(House.SHADOWS); hand("ransack"); deck(*top) }
            player2 { amber(theirs) }
        }.also { it.play("ransack") }

        val none = setup(0, "dextre")
        assertThat(none.p1.discard).contains("dextre")
        assertThat(none.p1.amber).isZero()

        val empty = setup(3)
        assertThat(empty.p1.amber).isEqualTo(1)
        assertThat(empty.p2.amber).isEqualTo(2)

        val stops = setup(3, "urchin", "dextre")
        assertThat(stops.p1.amber).isEqualTo(2)
        assertThat(stops.p2.amber).isEqualTo(1)
        assertThat(stops.p1.discard).contains("urchin", "dextre")

        val many = setup(3, "urchin", "miasma-bomb", "miasma", "shadow-self", "lamindra", "dextre")
        assertThat(many.p1.amber).isEqualTo(3)
        assertThat(many.p2.amber).isZero()
        assertThat(many.p1.discard).contains("urchin", "miasma-bomb", "miasma", "shadow-self", "lamindra", "dextre")
    }

    @Test
    fun `reckless rizzo steals 2 and loses elusive until your next turn`() {
        fun setup(theirs: Int) = scenario {
            player1 { house(House.SHADOWS); amber(1); inPlay("reckless-rizzo"); deck(*filler) }
            player2 { amber(theirs); inPlay("lamindra"); deck(*filler) }
        }
        val s = setup(4)
        assertThat(s.elusive(0, "reckless-rizzo")).isEqualTo(1)
        s.action("reckless-rizzo")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.elusive(0, "reckless-rizzo")).isZero()
        s.endTurn()
        assertThat(s.elusive(0, "reckless-rizzo")).isZero()
        s.endTurn()
        assertThat(s.elusive(0, "reckless-rizzo")).isEqualTo(1)

        val dry = setup(0)
        dry.action("reckless-rizzo")
        assertThat(dry.elusive(0, "reckless-rizzo")).isZero()
    }

    @Test
    fun `safe house archives a friendly creature`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("lamindra"); artifact("safe-house"); inPlay("sinder"); inPlay("ember-imp") }
            player2 { inPlay("shooler") }
        }
        val offered = s.picks("sinder")
        s.action("safe-house")
        assertThat(offered.single()).containsExactlyInAnyOrder("sinder", "ember-imp")
        assertThat(s.p1.archives).containsExactly("sinder")
    }

    @Test
    fun `shadowsaurus gives the creature's amber to the opponent and takes it as shadows`() {
        fun setup() = scenario {
            player1 { house(House.SHADOWS); inPlay("shadowsaurus") }
            player2 { inPlay("krump"); inPlay("senator-bracchus") }
        }
        val dry = setup()
        dry.picks("krump")
        dry.action("shadowsaurus")
        assertThat(dry.p2.board()).contains("krump")
        assertThat(dry.p2.amber).isZero()

        val held = setup()
        held.p2.creature("senator-bracchus").capturedAmber = 10
        held.picks("senator-bracchus")
        held.action("shadowsaurus")
        assertThat(held.p2.amber).isEqualTo(10)
        val taken = held.p1.creature("senator-bracchus")
        assertThat(taken.controllerIndex).isZero()
        held.refresh()
        assertThat(taken.house).isEqualTo(House.SHADOWS)
    }

    @Test
    fun `subtle otto discards a random card from the opponent`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("subtle-otto", "knoxx") }
            player2 { hand("troll", "groggins") }
        }
        s.play("subtle-otto")
        assertThat(s.p1.hand).hasSize(1)
        assertThat(s.p2.hand).hasSize(1)
    }

    @Test
    fun `techno-thief discards and draws on reap`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("techno-thief"); hand("troll"); deck(*filler) }
            player2 { }
        }
        s.reap("techno-thief")
        assertThat(s.p1.discard).containsExactly("troll")
        assertThat(s.p1.hand).containsExactly("dust-pixie")
    }

    @Test
    fun `tempting offer returns an enemy creature and pays 1 unless warded`() {
        fun setup() = scenario {
            player1 { house(House.SHADOWS); inPlay("reckless-rizzo"); hand("tempting-offer"); amber(1) }
            player2 { inPlay("lamindra"); amber(3) }
        }
        val s = setup()
        val offered = s.picks("lamindra")
        s.play("tempting-offer")
        assertThat(offered.single()).containsExactly("lamindra")
        assertThat(s.p2.hand).containsExactly("lamindra")
        assertThat(s.p2.amber).isEqualTo(4)

        val warded = setup()
        warded.p2.creature("lamindra").ward = true
        warded.play("tempting-offer")
        assertThat(warded.p2.creature("lamindra").ward).isFalse()
        assertThat(warded.p2.amber).isEqualTo(3)

        val empty = setup()
        empty.p2.creatures.clear()
        empty.play("tempting-offer")
        assertThat(empty.p2.amber).isEqualTo(3)
    }

    @Test
    fun `the shadowsmith gives every mutant elusive`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("cephaloist"); inPlay("the-shadowsmith") }
            player2 { inPlay("dextre"); inPlay("bull-wark"); inPlay("urchin") }
        }
        assertThat(s.elusive(0, "cephaloist")).isEqualTo(1)
        assertThat(s.elusive(0, "the-shadowsmith")).isEqualTo(1)
        assertThat(s.elusive(1, "dextre")).isZero()
        assertThat(s.elusive(1, "bull-wark")).isEqualTo(1)
        assertThat(s.elusive(1, "urchin")).isEqualTo(1)
    }

    @Test
    fun `vandalize discards one of the opponent's top three and orders the rest`() {
        fun setup(vararg top: String) = scenario {
            player1 { house(House.SHADOWS); hand("vandalize") }
            player2 { hand("brain-eater"); deck(*top) }
        }
        val s = setup("troll", "bumpsy", "titan-mechanic")
        val offered = s.chooses("bumpsy", "titan-mechanic")
        s.play("vandalize")
        assertThat(offered.first()).containsExactly("troll", "bumpsy", "titan-mechanic")
        assertThat(s.p2.discard).containsExactly("bumpsy")
        assertThat(s.p2.library).containsExactly("titan-mechanic", "troll")

        val two = setup("troll", "bumpsy")
        two.chooses("bumpsy")
        two.play("vandalize")
        assertThat(two.p2.discard).containsExactly("bumpsy")
        assertThat(two.p2.library).containsExactly("troll")

        val one = setup("bumpsy")
        one.play("vandalize")
        assertThat(one.p2.discard).containsExactly("bumpsy")
        assertThat(one.p2.library).isEmpty()

        val none = setup()
        none.play("vandalize")
        assertThat(none.p2.hand).containsExactly("brain-eater")
        assertThat(none.p1.discard).containsExactly("vandalize")
    }

    @Test
    fun `xeno-thief looks at the top three on fight`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("xeno-thief"); deck("archimedes", "titan-mechanic", "eyegor", "troll") }
            player2 { inPlay("lamindra") }
        }
        s.chooses("archimedes", "eyegor")
        s.fight("xeno-thief", "lamindra")
        assertThat(s.p1.hand).containsExactly("archimedes")
        assertThat(s.p1.library).containsExactly("titan-mechanic", "troll", "eyegor")
    }

    // edge cases of the specs above

    @Test
    fun `borrow gives any borrowed artifact the shadows house`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("borrow") }
            player2 { artifact("customs-office") }
        }
        s.play("borrow")
        assertThat(s.p1.artifact("customs-office").house).isEqualTo(House.SHADOWS)
    }

    @Test
    fun `look over there steals when armageddon cloak saves the creature`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("armageddon-cloak"); inPlay("bingle-bangbang"); deck(*filler) }
            player2 { house(House.SHADOWS); hand("look-over-there"); deck(*filler) }
        }
        s.attach("armageddon-cloak", "bingle-bangbang", House.SANCTUM)
        s.endTurn()
        val before = s.p1.amber
        s.picks("bingle-bangbang")
        s.play("look-over-there", house = House.SHADOWS)
        assertThat(s.p1.board()).containsExactly("bingle-bangbang")
        assertThat(s.p1.creature("bingle-bangbang").upgrades).isEmpty()
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(before - 1)
    }

    @Test
    fun `xeno-thief does nothing with an empty deck`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("xeno-thief") }
            player2 { inPlay("lamindra") }
        }
        s.fight("xeno-thief", "lamindra")
        assertThat(s.p1.hand).isEmpty()
    }
}
