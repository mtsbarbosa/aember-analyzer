package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of 04-MM, Logos. */
class MmLogosParityTest {

    private fun Scenario.keyCost(player: Int): Int {
        val library = CoreCardLibrary.create()
        EffectRegistry.recalculate(library, game)
        return com.aember.analyzer.domain.engine.ForgeRules.keyCost(library, game, game.players[player])
    }

    // auto-encoder

    @Test
    fun `auto-encoder archives the top card after your card is discarded from hand`() {
        fun setup() = scenario {
            player1 { house(House.DIS); hand("shooler", "mind-barb"); artifact("auto-encoder"); deck(*filler) }
            player2 { hand("mind-barb"); deck(*filler) }
        }
        val own = setup()
        own.chooseHouse(House.DIS)
        own.discard("shooler")
        assertThat(own.p1.archives).hasSize(1)

        val theirs = setup()
        theirs.endTurn()
        theirs.play("mind-barb", house = House.DIS)
        assertThat(theirs.p1.archives).hasSize(1)

        val barb = setup()
        barb.play("mind-barb")
        assertThat(barb.p2.archives).isEmpty()
        assertThat(barb.p1.archives).isEmpty()
    }

    // auto-vac-5150

    private fun vac() = scenario {
        player1 { house(House.LOGOS); amber(6); inPlay("dextre"); artifact("auto-vac-5150"); hand("lumilu", "dust-pixie") }
        player2 { amber(6); inPlay("keyfrog"); hand("remote-access", "drumble"); deck(*filler) }
    }.also {
        it.p1.library.addAll(filler)
        it.chooseHouse(House.LOGOS)
        it.p1.archives.addAll(listOf("groke", "mother"))
    }

    @Test
    fun `auto-vac discards from archives to raise the opponent's next key by 3`() {
        val s = vac()
        s.confirms(true)
        s.chooses("groke")
        s.action("auto-vac-5150")
        s.endTurn()
        assertThat(s.p1.discard).containsExactly("groke")
        assertThat(s.p1.archives).containsExactly("mother")
        assertThat(s.p2.keys).isZero()
        assertThat(s.p2.amber).isEqualTo(6)

        val rich = vac()
        rich.p2.amber = 10
        rich.confirms(true)
        rich.action("auto-vac-5150")
        rich.endTurn()
        assertThat(rich.p2.keys).isEqualTo(1)
        assertThat(rich.p2.amber).isEqualTo(1)
    }

    @Test
    fun `auto-vac does not raise the cost on the current turn`() {
        val s = vac()
        s.confirms(true)
        s.action("auto-vac-5150")
        s.fight("dextre", "keyfrog")
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `auto-vac may archive instead, and must with empty archives`() {
        val s = vac()
        s.confirms(false)
        s.chooses("lumilu")
        s.action("auto-vac-5150")
        s.endTurn()
        assertThat(s.p1.archives).contains("lumilu")
        assertThat(s.p2.keys).isEqualTo(1)

        val empty = vac()
        empty.p1.archives.clear()
        empty.action("auto-vac-5150")
        empty.endTurn()
        assertThat(empty.p2.keys).isEqualTo(1)
        assertThat(empty.p2.amber).isZero()
    }

    @Test
    fun `auto-vac used by remote access works against the other player`() {
        val s = vac()
        s.p1.amber = 6
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.p2.archives.add("daughter")
        s.confirms(true)
        s.chooses("daughter")
        s.play("remote-access")
        s.endTurn()
        assertThat(s.p2.discard).contains("daughter")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(6)
    }

    // bot-bookton

    private fun bookton(top: String, vararg enemies: String = arrayOf("inka-the-spider", "lifeward"), extra: String? = null) =
        scenario {
            player1 {
                house(House.LOGOS); inPlay("bot-bookton"); extra?.let { inPlay(it) }
                deck(top, *filler)
            }
            player2 {
                enemies.forEach { if (it == "lifeward") artifact(it) else inPlay(it) }
                deck(*filler)
            }
        }

    @Test
    fun `bot bookton plays the top card of the deck`() {
        val creature = bookton("dextre")
        creature.reap("bot-bookton")
        assertThat(creature.p1.board()).contains("dextre")
        assertThat(creature.p1.amber).isEqualTo(1)

        val artifact = bookton("gauntlet-of-command")
        artifact.reap("bot-bookton")
        assertThat(artifact.p1.artifacts.map { it.cardId }).containsExactly("gauntlet-of-command")

        val upgrade = bookton("way-of-the-bear")
        upgrade.reap("bot-bookton")
        assertThat(upgrade.p1.creature("bot-bookton").upgrades.map { it.cardId }).containsExactly("way-of-the-bear")
        assertThat(upgrade.p1.amber).isEqualTo(2)

        val action = bookton("anger")
        action.reap("bot-bookton")
        assertThat(action.p1.discard).contains("anger")
    }

    @Test
    fun `bot bookton leaves an unplayable card on top`() {
        listOf("eureka", "kelifi-dragon").forEach { card ->
            val s = bookton(card)
            s.reap("bot-bookton")
            assertThat(s.p1.library.first()).isEqualTo(card)
            assertThat(s.p1.amber).isEqualTo(1)
        }
    }

    @Test
    fun `bot bookton honours lifeward and quixxle stone`() {
        fun warded(top: String) = bookton("dust-pixie").also {
            it.endTurn()
            it.chooseHouse(House.DIS)
            it.omni("lifeward")
            it.endTurn()
            it.p1.library.add(0, top)
            it.chooseHouse(House.LOGOS)
            it.reap("bot-bookton")
        }
        assertThat(warded("way-of-the-bear").p1.creature("bot-bookton").upgrades).hasSize(1)
        assertThat(warded("dextre").p1.library.first()).isEqualTo("dextre")

        fun stoned(top: String) = scenario {
            player1 { house(House.LOGOS); inPlay("bot-bookton"); inPlay("helper-bot"); deck(top, *filler) }
            player2 { inPlay("inka-the-spider"); artifact("quixxle-stone") }
        }.also { it.reap("bot-bookton") }
        assertThat(stoned("dextre").p1.library.first()).isEqualTo("dextre")
        assertThat(stoned("gauntlet-of-command").p1.artifacts).hasSize(1)
        assertThat(stoned("foggify").p1.discard).contains("foggify")
    }

    // causal-loop

    @Test
    fun `causal loop archives a card and itself`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("phase-shift", "virtuous-works", "causal-loop") }
            player2 { }
        }
        s.chooses("virtuous-works")
        s.play("causal-loop")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("virtuous-works", "causal-loop")
        assertThat(s.p1.discard).isEmpty()

        val alone = scenario {
            player1 { house(House.LOGOS); hand("causal-loop") }
            player2 { }
        }
        alone.play("causal-loop")
        assertThat(alone.p1.archives).containsExactly("causal-loop")
        assertThat(alone.p1.discard).isEmpty()
    }

    // cyber-clone

    private fun clone() = scenario {
        player1 { house(House.LOGOS); hand("cyber-clone"); inPlay("groupthink-tank"); inPlay("reckless-rizzo") }
        player2 { inPlay("duskwitch"); inPlay("xenos-bloodshadow") }
    }

    @Test
    fun `cyber-clone alone is a 1-power mutant`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("cyber-clone") }
            player2 { }
        }
        s.play("cyber-clone")
        val clone = s.p1.creature("cyber-clone")
        assertThat(clone.power).isEqualTo(1)
        assertThat(clone.armor).isZero()
        assertThat(clone.traits).containsExactly("mutant")
    }

    @Test
    fun `cyber-clone purges a creature and takes its printed values`() {
        val tank = clone()
        tank.picks("groupthink-tank")
        tank.play("cyber-clone")
        assertThat(tank.p1.purged).containsExactly("groupthink-tank")
        val copy = tank.p1.creature("cyber-clone")
        assertThat(copy.power).isEqualTo(4)
        assertThat(copy.armor).isEqualTo(3)
        assertThat(copy.traits).containsExactlyInAnyOrder("mutant", "robot", "experiment")

        val witch = clone()
        witch.picks("duskwitch")
        witch.play("cyber-clone")
        assertThat(witch.p1.creature("cyber-clone").power).isEqualTo(1)
        assertThat(witch.p1.creature("cyber-clone").traits).containsExactlyInAnyOrder("mutant", "human", "witch")
        assertThat(witch.p1.creature("cyber-clone").keywords.keys).doesNotContain("omega")
        assertThat(witch.game.endPhaseRightNow).isFalse()

        val shadow = clone()
        shadow.picks("xenos-bloodshadow")
        shadow.play("cyber-clone")
        val blood = shadow.p1.creature("cyber-clone")
        assertThat(blood.power).isEqualTo(4)
        assertThat(listOf(Keyword.ELUSIVE, Keyword.SKIRMISH, Keyword.HAZARDOUS, Keyword.POISON).count { blood.keywordValue(it) > 0 })
            .isGreaterThanOrEqualTo(3)
    }

    @Test
    fun `cyber-clone takes the values even if a ward stops the purge`() {
        val s = clone()
        s.p1.creature("groupthink-tank").ward = true
        s.picks("groupthink-tank")
        s.play("cyber-clone")
        assertThat(s.p1.board()).contains("groupthink-tank")
        assertThat(s.p1.creature("groupthink-tank").ward).isFalse()
        assertThat(s.p1.creature("cyber-clone").power).isEqualTo(4)
        assertThat(s.p1.creature("cyber-clone").armor).isEqualTo(3)
    }

    // diametric-charge

    @Test
    fun `diametric charge deals 1 with 2 splash`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("diametric-charge") }
            player2 { inPlay("troll"); inPlay("urchin"); inPlay("lamindra") }
        }
        s.picks("urchin")
        s.play("diametric-charge")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.board()).containsExactly("troll")
    }

    // dino-bot, dmo-bot and the other "cycle on reap" bots

    @Test
    fun `dino-bot may exalt for 3 damage`() {
        fun setup() = scenario {
            player1 { house(House.LOGOS); hand("dino-bot") }
            player2 { inPlay("troll") }
        }
        val yes = setup()
        yes.confirms(true)
        yes.picks("troll")
        yes.play("dino-bot")
        assertThat(yes.p1.creature("dino-bot").capturedAmber).isEqualTo(1)
        assertThat(yes.p2.creature("troll").damage).isEqualTo(3)

        val no = setup()
        no.confirms(false)
        no.play("dino-bot")
        assertThat(no.p1.creature("dino-bot").capturedAmber).isZero()
    }

    @Test
    fun `the bots discard then draw on reap, and draw nothing with an empty hand`() {
        listOf("dino-bot", "dmo-bot", "lyco-bot", "sacro-bot", "umbra-bot", "xeno-bot").forEach { bot ->
            val s = scenario {
                player1 { house(House.LOGOS); inPlay(bot); hand("soulkeeper"); deck(*filler) }
                player2 { }
            }
            s.reap(bot)
            assertThat(s.p1.discard).describedAs(bot).containsExactly("soulkeeper")
            assertThat(s.p1.hand).describedAs(bot).hasSize(1)

            val empty = scenario {
                player1 { house(House.LOGOS); inPlay(bot); deck(*filler) }
                player2 { }
            }
            empty.reap(bot)
            assertThat(empty.p1.hand).describedAs(bot).isEmpty()
        }
    }

    @Test
    fun `dmo-bot steals for its controller when destroyed`() {
        val s = scenario {
            player1 { house(House.BROBNAR); amber(1); inPlay("troll") }
            player2 { inPlay("dmo-bot") }
        }
        s.fight("troll", "dmo-bot")
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // eclectic-inquiry

    @Test
    fun `eclectic inquiry archives up to the top two cards`() {
        fun setup(vararg top: String) = scenario {
            player1 { house(House.LOGOS); hand("eclectic-inquiry"); deck(*top) }
            player2 { }
        }.also { it.play("eclectic-inquiry") }
        assertThat(setup().p1.archives).isEmpty()
        assertThat(setup("gub").p1.archives).containsExactly("gub")
        assertThat(setup("dextre", "gub", "troll").p1.archives).containsExactly("dextre", "gub")
    }

    // even-ivan, odd-clawde

    @Test
    fun `even ivan and odd clawde steal by the parity of the opponent's amber`() {
        fun setup(card: String, theirs: Int) = scenario {
            player1 { house(House.LOGOS); amber(2); inPlay(card) }
            player2 { amber(theirs) }
        }.also { it.action(card) }
        assertThat(setup("even-ivan", 1).p2.amber).isEqualTo(1)
        assertThat(setup("even-ivan", 2).p2.amber).isEqualTo(1)
        assertThat(setup("odd-clawde", 1).p2.amber).isZero()
        assertThat(setup("odd-clawde", 2).p2.amber).isEqualTo(2)
    }

    // forge-compiler

    @Test
    fun `forge compiler is destroyed and wards your creatures when the opponent forges`() {
        val s = scenario {
            player1 { house(House.DIS); artifact("forge-compiler"); inPlay("stealer-of-souls"); deck(*filler) }
            player2 { amber(6); inPlay("batdrone") }
        }
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p1.discard).containsExactly("forge-compiler")
        assertThat(s.p1.creature("stealer-of-souls").ward).isTrue()
        assertThat(s.p2.creature("batdrone").ward).isFalse()
    }

    // krrrzzzaaap

    @Test
    fun `krrrzzzaaap destroys non-mutants and gives a chain`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("krrrzzzaaap"); inPlay("keyfrog"); inPlay("dextre"); inPlay("professor-terato") }
            player2 { inPlay("troll") }
        }
        s.play("krrrzzzaaap")
        assertThat(s.p1.library.first()).isEqualTo("dextre")
        assertThat(s.p1.board()).containsExactly("professor-terato")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.chains).isEqualTo(1)
    }

    // lethologica

    @Test
    fun `lethologica discards until a logos card`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("lethologica"); deck("troll", "urchin", "q-mechs", "dextre") }
            player2 { }
        }
        s.play("lethologica")
        assertThat(s.p1.hand).containsExactly("q-mechs")
        assertThat(s.p1.discard).contains("troll", "urchin")
        assertThat(s.p1.library).containsExactly("dextre")
    }

    // library-card

    @Test
    fun `library card is purged and draws after each later play`() {
        val s = scenario {
            player1 {
                house(House.LOGOS); hand("krrrzzzaaap", "dextre"); inPlay("professor-terato"); artifact("library-card")
                deck(*filler)
            }
            player2 { inPlay("troll") }
        }
        s.action("library-card")
        assertThat(s.p1.purged).containsExactly("library-card")
        s.play("dextre")
        assertThat(s.p1.hand).hasSize(2)
        s.play("krrrzzzaaap")
        assertThat(s.p1.hand).hasSize(2)
    }

    // mind-over-matter

    @Test
    fun `mind over matter archives every creature to its owner`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("mind-over-matter"); inPlay("troll"); inPlay("urchin") }
            player2 { inPlay("nexus"); inPlay("dodger"); inPlay("lamindra") }
        }
        s.play("mind-over-matter")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("troll", "urchin")
        assertThat(s.p2.archives).containsExactlyInAnyOrder("nexus", "dodger", "lamindra")
    }

    // munchling

    @Test
    fun `munchling discards a logos card from hand or archives for 1 amber`() {
        fun setup() = scenario {
            player1 { house(House.LOGOS); hand("eyegor"); inPlay("munchling") }
            player2 { inPlay("helper-bot") }
        }.also {
            it.chooseHouse(House.LOGOS)
            it.p1.archives.addAll(listOf("snufflegator", "archimedes"))
        }
        val hand = setup()
        val offered = hand.chooses("eyegor")
        hand.fight("munchling", "helper-bot")
        assertThat(offered.single()).containsExactlyInAnyOrder("eyegor", "archimedes")
        assertThat(hand.p1.discard).containsExactly("eyegor")
        assertThat(hand.p1.amber).isEqualTo(1)

        val archive = setup()
        archive.chooses("archimedes")
        archive.fight("munchling", "helper-bot")
        assertThat(archive.p1.discard).containsExactly("archimedes")
        assertThat(archive.p1.amber).isEqualTo(1)

        val no = setup()
        no.confirms(false)
        no.fight("munchling", "helper-bot")
        assertThat(no.p1.discard).isEmpty()
        assertThat(no.p1.amber).isZero()
    }

    // mutagenic-serum

    @Test
    fun `mutagenic serum lets friendly mutants be used and is destroyed`() {
        val s = scenario {
            player1 {
                house(House.LOGOS); artifact("mutagenic-serum"); inPlay("ardent-hero"); inPlay("dextre")
                inPlay("scrivener-favian"); inPlay("bull-wark")
            }
            player2 { inPlay("dust-imp") }
        }
        s.omni("mutagenic-serum")
        assertThat(s.p1.discard).containsExactly("mutagenic-serum")
        assertThat(s.canReap(s.p1.creature("dextre"))).isTrue()
        assertThat(s.canReap(s.p1.creature("scrivener-favian"))).isTrue()
        assertThat(s.canFight(s.p1.creature("bull-wark"))).isTrue()
        assertThat(s.canReap(s.p1.creature("ardent-hero"))).isFalse()
    }

    // novu-dynamo

    /** The scenario starts player 1's turn, so the Dynamo eats once during setup; the zones are set afterwards. */
    private fun dynamo() = scenario {
        player1 { house(House.LOGOS); hand("dextre"); inPlay("novu-dynamo"); deck(*filler) }
        player2 { deck(*filler) }
    }.also {
        it.p1.amber = 0
        it.p1.discard.clear()
        it.endTurn()
        it.p1.hand.clear()
    }

    @Test
    fun `novu dynamo eats a logos card at the start of your turn, before the forge step`() {
        val s = dynamo()
        s.p1.hand.addAll(listOf("eyegor", "anger"))
        s.p1.archives.addAll(listOf("snufflegator", "library-access"))
        val offered = s.chooses("eyegor")
        s.endTurn()
        assertThat(offered.single()).containsExactlyInAnyOrder("eyegor", "library-access")
        assertThat(s.p1.discard).containsExactly("eyegor")
        assertThat(s.p1.board()).containsExactly("novu-dynamo")
        assertThat(s.p1.amber).isEqualTo(1)

        val rich = dynamo()
        rich.p1.hand.add("eyegor")
        rich.p1.amber = 5
        rich.endTurn()
        assertThat(rich.p1.keys).isEqualTo(1)
    }

    @Test
    fun `novu dynamo is destroyed without a logos card, unless warded`() {
        val s = dynamo()
        s.endTurn()
        assertThat(s.p1.discard).contains("novu-dynamo")
        assertThat(s.p1.amber).isZero()

        val warded = dynamo()
        warded.p1.creature("novu-dynamo").ward = true
        warded.endTurn()
        assertThat(warded.p1.board()).containsExactly("novu-dynamo")
        assertThat(warded.p1.amber).isZero()
    }

    // opposition-research

    @Test
    fun `opposition research stops enemy reaping for one turn`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("batdrone"); hand("opposition-research"); deck(*filler) }
            player2 { inPlay("ember-imp"); deck(*filler) }
        }
        s.play("opposition-research")
        assertThat(s.canReap(s.p1.creature("batdrone"))).isTrue()
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.canReap(s.p2.creature("ember-imp"))).isFalse()
        assertThat(s.canFight(s.p2.creature("ember-imp"))).isTrue()
        s.endTurn()
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.canReap(s.p2.creature("ember-imp"))).isTrue()
    }

    // professor-terato

    @Test
    fun `professor terato gives every mutant a reap draw, enemies too`() {
        fun setup() = scenario {
            player1 { house(House.LOGOS); inPlay("dextre"); inPlay("professor-terato"); deck(*filler) }
            player2 { inPlay("research-smoko"); deck(*filler) }
        }
        val s = setup()
        s.reap("dextre")
        assertThat(s.p1.hand).isEmpty()
        s.reap("professor-terato")
        assertThat(s.p1.hand).hasSize(1)

        val enemy = setup()
        enemy.endTurn()
        val before = enemy.p2.hand.size
        enemy.reap("research-smoko")
        assertThat(enemy.p2.hand).hasSize(before + 1)
    }

    // q-mechs

    @Test
    fun `q-mechs draws on play and is archived when destroyed`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("q-mechs"); deck(*filler) }
            player2 { }
        }
        s.play("q-mechs")
        assertThat(s.p1.hand).containsExactly("dust-pixie")

        val dies = scenario {
            player1 { house(House.LOGOS); inPlay("q-mechs") }
            player2 { inPlay("troll") }
        }
        dies.fight("q-mechs", "troll")
        assertThat(dies.p1.archives).containsExactly("q-mechs")
        assertThat(dies.p1.discard).isEmpty()
    }

    // titan-engineer

    @Test
    fun `titan engineer raises every key while off the flank`() {
        fun setup() = scenario {
            player1 { house(House.LOGOS); inPlay("cephaloist"); inPlay("the-shadowsmith"); hand("titan-engineer", "dextre") }
            player2 { inPlay("bull-wark") }
        }
        val flank = setup()
        flank.play("titan-engineer")
        assertThat(flank.keyCost(0)).isEqualTo(6)
        assertThat(flank.keyCost(1)).isEqualTo(6)

        val inside = setup()
        inside.play("titan-engineer")
        inside.play("dextre")
        assertThat(inside.keyCost(0)).isEqualTo(7)
        assertThat(inside.keyCost(1)).isEqualTo(7)
    }

    // xeno-bot

    @Test
    fun `xeno-bot looks at the top three on fight`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("xeno-bot"); deck("archimedes", "titan-mechanic", "eyegor", "troll") }
            player2 { inPlay("lamindra") }
        }
        s.chooses("archimedes", "eyegor")
        s.fight("xeno-bot", "lamindra")
        assertThat(s.p1.hand).containsExactly("archimedes")
        assertThat(s.p1.library).containsExactly("titan-mechanic", "troll", "eyegor")
    }

    // edge cases of the specs above

    @Test
    fun `auto-vac used by remote access may archive instead`() {
        val s = vac()
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.p1.amber = 6
        s.confirms(false)
        s.chooses("drumble")
        s.play("remote-access")
        s.endTurn()
        assertThat(s.p2.archives).contains("drumble")
        assertThat(s.p1.keys).isEqualTo(2)
    }

    @Test
    fun `cyber-clone that copies a mimic gel has no power and dies`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("groupthink-tank"); hand("mimic-gel", "cyber-clone") }
            player2 { }
        }
        s.picks("groupthink-tank", "mimic-gel")
        s.play("mimic-gel")
        assertThat(s.p1.creatures).hasSize(2)
        s.play("cyber-clone")
        assertThat(s.p1.purged).containsExactly("mimic-gel")
        assertThat(s.p1.discard).containsExactly("cyber-clone")
    }

    @Test
    fun `cyber-clone copies printed keywords, not ones an upgrade removed`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("reckless-rizzo"); hand("academy-training", "cyber-clone") }
            player2 { }
        }
        s.attach("academy-training", "reckless-rizzo", House.LOGOS)
        s.picks("reckless-rizzo")
        s.play("cyber-clone")
        assertThat(s.p1.purged).containsExactly("reckless-rizzo")
        val clone = s.p1.creature("cyber-clone")
        assertThat(clone.power).isEqualTo(1)
        assertThat(clone.traits).containsExactlyInAnyOrder("mutant", "elf", "thief")
        assertThat(clone.keywordValue(Keyword.ELUSIVE)).isEqualTo(1)
    }

    @Test
    fun `novu dynamo's discard allows an alpha card, and only a discard from hand frees it from earthbind`() {
        val alpha = dynamo()
        alpha.p1.hand.addAll(listOf("eyegor", "eureka"))
        alpha.chooses("eyegor")
        alpha.endTurn()
        alpha.chooseHouse(House.LOGOS)
        assertThat(alpha.playableCards()).contains("eureka")

        fun bound(fromHand: Boolean) = dynamo().also { s ->
            if (fromHand) s.p1.hand.add("eyegor") else s.p1.archives.add("library-access")
            s.p2.hand.add("earthbind")
            s.attach("earthbind", "novu-dynamo", House.UNTAMED)
            s.endTurn()
            s.chooseHouse(House.LOGOS)
        }
        fun usable(s: Scenario) = s.canReap(s.p1.creature("novu-dynamo"))
        assertThat(usable(bound(true))).isTrue()
        assertThat(usable(bound(false))).isFalse()
    }

    @Test
    fun `novu dynamo may be destroyed by choice and survives when invulnerable`() {
        val s = dynamo()
        s.p1.hand.add("eyegor")
        s.confirms(false)
        s.endTurn()
        assertThat(s.p1.discard).containsExactly("novu-dynamo")
        assertThat(s.p1.hand).contains("eyegor")
        assertThat(s.p1.amber).isZero()

        val ghost = dynamo()
        ghost.p2.hand.add("ghostform")
        ghost.attach("ghostform", "novu-dynamo", House.LOGOS)
        ghost.endTurn()
        assertThat(ghost.p1.board()).containsExactly("novu-dynamo")
        assertThat(ghost.p1.amber).isZero()
    }

    @Test
    fun `the looking bots do nothing with an empty deck`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("xeno-bot") }
            player2 { inPlay("lamindra") }
        }
        s.fight("xeno-bot", "lamindra")
        assertThat(s.p1.hand).isEmpty()
    }
}
