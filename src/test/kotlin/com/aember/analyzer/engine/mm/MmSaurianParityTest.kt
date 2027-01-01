package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of 04-MM, Saurian. */
class MmSaurianParityTest {

    private fun Scenario.keyCost(player: Int): Int {
        val library = CoreCardLibrary.create()
        EffectRegistry.recalculate(library, game)
        return ForgeRules.keyCost(library, game, game.players[player]) + game.players[player].keyCostNextTurnBonus
    }

    private fun amber(vararg creatures: InPlayCard) = creatures.map { it.capturedAmber }

    // beware-the-ides

    @Test
    fun `beware the ides only reaches the center of a battleline`() {
        val none = scenario {
            player1 { house(House.SAURIAN); hand("beware-the-ides") }
            player2 { inPlay("troll"); inPlay("lamindra") }
        }
        none.play("beware-the-ides")
        assertThat(none.p2.creatures).allSatisfy { assertThat(it.damage).isZero() }

        val s = scenario {
            player1 { house(House.SAURIAN); hand("beware-the-ides"); inPlay("galeatops") }
            player2 { inPlay("troll") }
        }
        val offered = s.picks("troll")
        s.play("beware-the-ides")
        assertThat(offered.single()).containsExactlyInAnyOrder("galeatops", "troll")
        assertThat(s.p2.discard).containsExactly("troll")
    }

    // blast-from-the-past

    @Test
    fun `blast from the past exalts, archives a saurian and deals its power to an enemy`() {
        val s = scenario {
            player1 {
                house(House.SAURIAN); hand("blast-from-the-past"); discard("bad-penny", "citizen-shrix")
                inPlay("bulwark"); inPlay("bull-wark")
            }
            player2 { inPlay("troll") }
        }
        s.picks("bulwark", "troll")
        s.play("blast-from-the-past")
        assertThat(s.p1.creature("bulwark").capturedAmber).isEqualTo(1)
        assertThat(s.p1.archives).containsExactly("citizen-shrix")
        assertThat(s.p2.creature("troll").damage).isEqualTo(3)
    }

    // charybdis

    @Test
    fun `charybdis makes enemy creatures lose 1 before they fight`() {
        fun setup() = scenario {
            player1 { house(House.SAURIAN); amber(2); inPlay("charybdis"); inPlay("galeatops"); deck(*filler) }
            player2 { amber(3); inPlay("troll"); inPlay("alaka") }
        }
        val own = setup()
        own.fight("galeatops", "troll")
        assertThat(own.p1.amber).isEqualTo(2)

        val theirs = setup()
        theirs.endTurn()
        theirs.fight("troll", "galeatops")
        theirs.fight("alaka", "charybdis")
        assertThat(theirs.p2.amber).isEqualTo(1)
    }

    // citizen-shrix, consul-primus, cornicen-octavia

    @Test
    fun `citizen shrix exalts and steals on play and on reap`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("citizen-shrix"); deck(*filler) }
            player2 { amber(4); deck(*filler) }
        }
        s.play("citizen-shrix")
        assertThat(s.p1.creature("citizen-shrix").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(3)
        s.endTurn()
        s.endTurn()
        s.reap("citizen-shrix")
        assertThat(s.p1.creature("citizen-shrix").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `consul primus moves 1 amber from a creature to another`() {
        fun setup() = scenario {
            player1 {
                house(House.SAURIAN); amber(1); inPlay("archimedes", capturedAmber = 9); inPlay("dextre")
                inPlay("consul-primus")
            }
            player2 { amber(4); inPlay("gub"); inPlay("shooler", capturedAmber = 1) }
        }
        val friendly = setup()
        val offered = friendly.picks("archimedes", "dextre")
        friendly.reap("consul-primus")
        assertThat(offered[0]).containsExactlyInAnyOrder("archimedes", "dextre", "consul-primus", "gub", "shooler")
        assertThat(offered[1]).containsExactlyInAnyOrder("dextre", "gub", "shooler", "consul-primus")
        assertThat(amber(friendly.p1.creature("archimedes"), friendly.p1.creature("dextre"))).containsExactly(8, 1)

        val enemy = setup()
        enemy.picks("shooler", "gub")
        enemy.reap("consul-primus")
        assertThat(amber(enemy.p2.creature("shooler"), enemy.p2.creature("gub"))).containsExactly(0, 1)

        val alone = scenario {
            player1 { house(House.SAURIAN); inPlay("consul-primus", capturedAmber = 9) }
            player2 { }
        }
        alone.reap("consul-primus")
        assertThat(alone.p1.creature("consul-primus").capturedAmber).isEqualTo(9)
    }

    @Test
    fun `cornicen octavia captures 2 as an action`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("cornicen-octavia") }
            player2 { amber(4) }
        }
        s.action("cornicen-octavia")
        assertThat(s.p1.creature("cornicen-octavia").capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // crystal-surge, curse-of-vanity

    @Test
    fun `crystal surge exalts each mutant`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("citizen-shrix"); inPlay("senator-shrix"); hand("crystal-surge") }
            player2 { inPlay("chronus"); inPlay("dysania"); inPlay("redlock") }
        }
        s.play("crystal-surge")
        assertThat(amber(s.p1.creature("citizen-shrix"), s.p1.creature("senator-shrix"))).containsExactly(1, 0)
        assertThat(amber(s.p2.creature("chronus"), s.p2.creature("dysania"), s.p2.creature("redlock")))
            .containsExactly(1, 1, 0)
    }

    @Test
    fun `curse of vanity exalts one friend and one enemy`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("senator-shrix"); inPlay("gub"); hand("curse-of-vanity") }
            player2 { inPlay("desire"); inPlay("troll") }
        }
        val offered = s.picks("gub", "troll")
        s.play("curse-of-vanity")
        assertThat(offered[0]).containsExactlyInAnyOrder("senator-shrix", "gub")
        assertThat(offered[1]).containsExactlyInAnyOrder("desire", "troll")
        assertThat(s.p1.creature("gub").capturedAmber).isEqualTo(1)
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(1)
    }

    // dark-centurion

    @Test
    fun `dark centurion removes an amber and wards that creature`() {
        fun setup(umbra: Int, troll: Int) = scenario {
            player1 { house(House.SAURIAN); inPlay("umbra", capturedAmber = umbra); inPlay("dark-centurion") }
            player2 { amber(1); inPlay("troll", capturedAmber = troll) }
        }
        val none = setup(0, 0)
        none.action("dark-centurion")
        assertThat((none.p1.creatures + none.p2.creatures).none { it.ward }).isTrue()

        val own = setup(1, 0)
        own.action("dark-centurion")
        assertThat(own.p1.creature("umbra").capturedAmber).isZero()
        assertThat(own.p1.creature("umbra").ward).isTrue()

        val enemy = setup(1, 1)
        enemy.picks("troll")
        enemy.action("dark-centurion")
        assertThat(enemy.p2.creature("troll").capturedAmber).isZero()
        assertThat(enemy.p2.creature("troll").ward).isTrue()
        assertThat(enemy.p1.creature("umbra").capturedAmber).isEqualTo(1)
    }

    // defense-initiative

    @Test
    fun `defense initiative wards a creature and, if exalted, its neighbors`() {
        fun setup() = scenario {
            player1 {
                house(House.SAURIAN); inPlay("legatus-raptor"); inPlay("senator-shrix"); inPlay("draco-praeco")
                hand("defense-initiative")
            }
            player2 { amber(3); inPlay("gub") }
        }
        val no = setup()
        no.picks("senator-shrix")
        no.confirms(false)
        no.play("defense-initiative")
        assertThat(no.p1.creature("senator-shrix").ward).isTrue()
        assertThat(no.p1.creature("senator-shrix").capturedAmber).isZero()
        assertThat(no.p1.creature("legatus-raptor").ward).isFalse()

        val yes = setup()
        yes.picks("senator-shrix")
        yes.confirms(true)
        yes.play("defense-initiative")
        assertThat(yes.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        assertThat(yes.p1.creatures.all { it.ward }).isTrue()

        val enemy = setup()
        enemy.picks("gub")
        enemy.confirms(true)
        enemy.play("defense-initiative")
        assertThat(enemy.p2.creature("gub").ward).isTrue()
        assertThat(enemy.p2.creature("gub").capturedAmber).isEqualTo(1)
    }

    // the "you may exalt to deal 3D" dinosaurs

    @Test
    fun `the exalting dinosaurs deal 3 damage only if exalted`() {
        listOf("dmo-saurus", "lyco-saurus", "sacro-saurus", "techno-saurus", "umbra-saurus", "xeno-saurus").forEach { id ->
            fun setup() = scenario {
                player1 { house(House.SAURIAN); inPlay("old-yurk"); hand(id) }
                player2 { inPlay("troll"); inPlay("dodger") }
            }
            val no = setup()
            no.confirms(false)
            no.play(id)
            assertThat(no.p1.creature(id).capturedAmber).describedAs(id).isZero()
            assertThat(no.p2.creature("troll").damage).describedAs(id).isZero()

            val yes = setup()
            yes.confirms(true)
            val offered = yes.picks("troll")
            yes.play(id)
            assertThat(offered.single()).describedAs(id).containsExactlyInAnyOrder(id, "old-yurk", "troll", "dodger")
            assertThat(yes.p1.creature(id).capturedAmber).describedAs(id).isEqualTo(1)
            assertThat(yes.p2.creature("troll").damage).describedAs(id).isEqualTo(3)
        }
    }

    @Test
    fun `dmo-saurus steals when destroyed`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("dmo-saurus") }
            player2 { amber(1); inPlay("troll") }
        }
        s.fight("dmo-saurus", "troll")
        assertThat(s.p1.discard).containsExactly("dmo-saurus")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `techno-saurus cycles on reap and xeno-saurus looks at three on fight`() {
        val techno = scenario {
            player1 { house(House.SAURIAN); inPlay("techno-saurus"); hand("troll"); deck(*filler) }
            player2 { }
        }
        techno.reap("techno-saurus")
        assertThat(techno.p1.discard).containsExactly("troll")
        assertThat(techno.p1.hand).containsExactly("dust-pixie")

        val xeno = scenario {
            player1 { house(House.SAURIAN); inPlay("xeno-saurus"); deck("archimedes", "titan-mechanic", "eyegor", "troll") }
            player2 { inPlay("lamindra") }
        }
        xeno.chooses("archimedes", "eyegor")
        xeno.fight("xeno-saurus", "lamindra")
        assertThat(xeno.p1.hand).containsExactly("archimedes")
        assertThat(xeno.p1.library).containsExactly("titan-mechanic", "troll", "eyegor")
    }

    // dreadbone-decimus

    @Test
    fun `dreadbone decimus may exalt to destroy a weaker creature`() {
        fun setup() = scenario {
            player1 { house(House.SAURIAN); hand("dreadbone-decimus"); inPlay("snag") }
            player2 { inPlay("troll"); inPlay("bad-penny") }
        }
        val yes = setup()
        yes.confirms(true)
        val offered = yes.picks("bad-penny")
        yes.play("dreadbone-decimus")
        assertThat(offered.single()).contains("bad-penny").doesNotContain("troll")
        assertThat(yes.p1.creature("dreadbone-decimus").capturedAmber).isEqualTo(1)
        assertThat(yes.p2.board()).containsExactly("troll")

        val no = setup()
        no.confirms(false)
        no.play("dreadbone-decimus")
        assertThat(no.p2.creatures).hasSize(2)
    }

    // exchange-officer

    @Test
    fun `exchange officer uses a friendly star alliance card on play, fight and reap`() {
        val play = scenario {
            player1 { house(House.LOGOS); hand("exchange-officer"); inPlay("hayden-oswin") }
            player2 { amber(3) }
        }
        play.play("exchange-officer")
        assertThat(play.p1.amber).isEqualTo(1)
        assertThat(play.p1.creature("hayden-oswin").exhausted).isTrue()

        val reap = scenario {
            player1 { house(House.LOGOS); inPlay("exchange-officer"); inPlay("hayden-oswin") }
            player2 { inPlay("urchin") }
        }
        reap.reap("exchange-officer")
        assertThat(reap.p1.amber).isEqualTo(2)
        assertThat(reap.p1.creature("hayden-oswin").exhausted).isTrue()

        val fight = scenario {
            player1 { house(House.LOGOS); inPlay("exchange-officer"); inPlay("hayden-oswin") }
            player2 { inPlay("urchin") }
        }
        fight.fight("exchange-officer", "urchin")
        assertThat(fight.p1.amber).isEqualTo(1)
        assertThat(fight.p1.creature("hayden-oswin").exhausted).isTrue()
    }

    // faust-the-great

    @Test
    fun `faust the great raises the opponent's key cost by the friendly creatures with amber`() {
        fun setup() = scenario {
            player1 { house(House.SAURIAN); inPlay("mother"); inPlay("bad-penny"); hand("faust-the-great") }
            player2 { inPlay("urchin") }
        }
        val yes = setup()
        yes.confirms(true)
        val offered = yes.picks("mother")
        yes.play("faust-the-great")
        assertThat(offered.single()).containsExactlyInAnyOrder("mother", "bad-penny", "faust-the-great")
        assertThat(yes.keyCost(1)).isEqualTo(7)
        assertThat(yes.keyCost(0)).isEqualTo(6)

        val no = setup()
        no.confirms(false)
        no.play("faust-the-great")
        assertThat(no.keyCost(1)).isEqualTo(6)
    }

    // forum-of-giants

    @Test
    fun `forum of giants pays the controller of the most powerful creature`() {
        fun setup(vararg extra: String) = scenario {
            player1 { house(House.SAURIAN); artifact("forum-of-giants"); inPlay("stealer-of-souls"); deck(*filler) }
            player2 { amber(4); inPlay("batdrone"); extra.forEach { inPlay(it) }; deck(*filler) }
        }.also {
            it.p1.amber = 0
            it.endTurn()
            it.p2.amber = 4
        }
        val mine = setup()
        mine.endTurn()
        assertThat(mine.p1.amber).isEqualTo(1)
        assertThat(mine.p2.amber).isEqualTo(4)

        val theirs = setup("troll")
        theirs.endTurn()
        assertThat(theirs.p1.amber).isZero()
        assertThat(theirs.p2.amber).isEqualTo(5)

        val tie = setup("culf-the-quiet")
        val offered = tie.picks("culf-the-quiet")
        tie.endTurn()
        if (offered.isNotEmpty() && offered.single().size > 1) assertThat(tie.p2.amber).isEqualTo(5)

        val empty = setup()
        empty.p1.creatures.clear()
        empty.p2.creatures.clear()
        empty.endTurn()
        assertThat(empty.p1.amber).isZero()
        assertThat(empty.p2.amber).isEqualTo(4)
    }

    // galeatops

    @Test
    fun `galeatops only deals 4 damage in a fight, either way`() {
        fun setup() = scenario {
            player1 { house(House.SAURIAN); inPlay("galeatops"); deck(*filler) }
            player2 { inPlay("troll") }
        }
        val attacking = setup()
        attacking.fight("galeatops", "troll")
        assertThat(attacking.p2.creature("troll").damage).isEqualTo(4)
        assertThat(attacking.p1.creature("galeatops").damage).isEqualTo(8)

        val attacked = setup()
        attacked.endTurn()
        attacked.fight("troll", "galeatops")
        assertThat(attacked.p2.creature("troll").damage).isEqualTo(4)
        assertThat(attacked.p1.creature("galeatops").damage).isEqualTo(8)
    }

    // gladiodontus

    @Test
    fun `gladiodontus is readied and enraged after its first use`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("gladiodontus") }
            player2 { amber(2); inPlay("snufflegator") }
        }
        s.reap("gladiodontus")
        val dino = s.p1.creature("gladiodontus")
        assertThat(dino.exhausted).isFalse()
        assertThat(dino.enraged).isTrue()
        assertThat(s.canReap(dino)).isFalse()
    }

    // hedonistic-intent

    @Test
    fun `hedonistic intent exalts each flank creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("hedonistic-intent"); inPlay("troll"); inPlay("urchin"); inPlay("lamindra") }
            player2 { inPlay("nexus"); inPlay("umbra"); inPlay("dodger") }
        }
        s.play("hedonistic-intent")
        assertThat(s.p1.creatures.map { it.capturedAmber }).containsExactly(1, 0, 1)
        assertThat(s.p2.creatures.map { it.capturedAmber }).containsExactly(1, 0, 1)
    }

    // high-priest-torvus

    private fun torvus() = scenario {
        player1 {
            house(House.SAURIAN); inPlay("high-priest-torvus"); inPlay("senator-shrix")
            hand("galeatops", "imperium", "triumph", "city-gates", "wild-wormhole"); deck("decadence", *filler)
        }
        player2 { inPlay("troll"); inPlay("flaxia"); amber(2) }
    }

    @Test
    fun `an action returns to hand only after torvus was exalted`() {
        val before = torvus()
        before.play("triumph")
        assertThat(before.p1.discard).containsExactly("triumph")

        val declined = torvus()
        declined.confirms(false)
        declined.reap("high-priest-torvus")
        declined.play("triumph")
        assertThat(declined.p1.discard).containsExactly("triumph")

        val s = torvus()
        s.confirms(true)
        s.reap("high-priest-torvus")
        assertThat(s.p1.creature("high-priest-torvus").capturedAmber).isEqualTo(1)
        s.play("triumph")
        assertThat(s.p1.hand).contains("triumph")
        s.play("imperium")
        assertThat(s.p1.discard).containsExactly("imperium")
        s.play("triumph")
        assertThat(s.p1.discard).containsExactlyInAnyOrder("imperium", "triumph")
    }

    @Test
    fun `torvus returns only actions`() {
        val s = torvus()
        s.confirms(true)
        s.reap("high-priest-torvus")
        s.play("galeatops")
        s.play("city-gates")
        assertThat(s.p1.board()).contains("galeatops")
        assertThat(s.p1.artifacts.map { it.cardId }).contains("city-gates")
    }

    // humble

    @Test
    fun `humble exhausts a creature and removes up to 3 amber from it`() {
        fun setup(held: Int) = scenario {
            player1 { house(House.SAURIAN); inPlay("consul-primus", exhausted = true, capturedAmber = 10); hand("humble") }
            player2 { amber(4); inPlay("senator-shrix", capturedAmber = held) }
        }
        listOf(10 to 7, 2 to 0, 0 to 0).forEach { (held, left) ->
            val s = setup(held)
            s.picks("senator-shrix")
            s.play("humble")
            assertThat(s.p2.creature("senator-shrix").exhausted).isTrue()
            assertThat(s.p2.creature("senator-shrix").capturedAmber).isEqualTo(left)
            assertThat(s.p1.creature("consul-primus").capturedAmber).isEqualTo(10)
            assertThat(s.p2.amber).isEqualTo(4)
        }
    }

    // legion-s-march

    @Test
    fun `legion's march damages non-dinosaurs after a dinosaur is used`() {
        fun setup(vararg enemies: String) = scenario {
            player1 {
                house(House.SAURIAN); hand("legion-s-march")
                inPlay("brend-the-fanatic"); inPlay("mack-the-knife"); inPlay("consul-primus"); inPlay("praefectus-ludo")
            }
            player2 { enemies.forEach { inPlay(it) } }
        }.also {
            it.play("legion-s-march")
            it.reap("praefectus-ludo")
        }
        val s = setup("mindwarper", "blypyp")
        assertThat(s.p1.creature("praefectus-ludo").damage).isZero()
        assertThat(s.p1.creature("consul-primus").damage).isZero()
        assertThat(s.p1.creature("brend-the-fanatic").damage).isEqualTo(1)
        assertThat(s.p1.creature("mack-the-knife").damage).isEqualTo(1)
        assertThat(s.p2.creature("mindwarper").damage).isEqualTo(1)

        // Kangaphant destroys the reaper; the march still goes off
        val jumped = setup("mindwarper", "kangaphant")
        assertThat(jumped.p1.discard).contains("praefectus-ludo")
        assertThat(jumped.p2.creature("mindwarper").damage).isEqualTo(1)
    }

    // the monuments

    @Test
    fun `monument to faust raises the opponent's next key, more with faust in the discard`() {
        fun setup(vararg discarded: String) = scenario {
            player1 { house(House.SAURIAN); artifact("monument-to-faust"); discard(*discarded); deck(*filler) }
            player2 { amber(4); deck(*filler) }
        }.also { it.action("monument-to-faust") }
        val plain = setup()
        assertThat(plain.p1.keyCostNextTurnBonus).isZero()
        plain.endTurn()
        assertThat(plain.keyCost(1)).isEqualTo(7)
        plain.endTurn()
        assertThat(plain.keyCost(1)).isEqualTo(6)

        val faust = setup("faust-the-great")
        faust.endTurn()
        assertThat(faust.keyCost(1)).isEqualTo(8)
    }

    @Test
    fun `monument to ludo removes 1 amber, 2 with ludo in the discard`() {
        fun setup(vararg discarded: String) = scenario {
            player1 {
                house(House.SAURIAN); artifact("monument-to-ludo"); inPlay("bad-penny", capturedAmber = 5)
                discard(*discarded)
            }
            player2 { amber(4); inPlay("troll") }
        }.also { it.action("monument-to-ludo") }
        assertThat(setup().p1.creature("bad-penny").capturedAmber).isEqualTo(4)
        assertThat(setup("praefectus-ludo").p1.creature("bad-penny").capturedAmber).isEqualTo(3)
    }

    @Test
    fun `monument to octavia makes a friendly creature capture`() {
        fun setup(vararg discarded: String) = scenario {
            player1 {
                house(House.SAURIAN); amber(2); artifact("monument-to-octavia"); inPlay("bad-penny")
                inPlay("cornicen-octavia"); discard(*discarded)
            }
            player2 { amber(4); inPlay("troll") }
        }
        val one = setup()
        val offered = one.picks("bad-penny")
        one.action("monument-to-octavia")
        assertThat(offered.single()).containsExactlyInAnyOrder("bad-penny", "cornicen-octavia")
        assertThat(one.p1.creature("bad-penny").capturedAmber).isEqualTo(1)
        assertThat(one.p2.amber).isEqualTo(3)

        val two = setup("cornicen-octavia")
        two.picks("bad-penny")
        two.action("monument-to-octavia")
        assertThat(two.p1.creature("bad-penny").capturedAmber).isEqualTo(2)
        assertThat(two.p2.amber).isEqualTo(2)
    }

    @Test
    fun `monument to primus moves amber between friendly creatures, or any with consul primus discarded`() {
        fun setup(vararg discarded: String) = scenario {
            player1 {
                house(House.SAURIAN); artifact("monument-to-primus"); inPlay("archimedes", capturedAmber = 9)
                inPlay("dextre"); discard(*discarded)
            }
            player2 { inPlay("gub"); inPlay("shooler", capturedAmber = 1) }
        }
        val own = setup()
        val offered = own.picks("archimedes", "dextre")
        own.action("monument-to-primus")
        assertThat(offered[0]).containsExactly("archimedes", "dextre")
        assertThat(offered[1]).containsExactly("dextre")
        assertThat(amber(own.p1.creature("archimedes"), own.p1.creature("dextre"))).containsExactly(8, 1)

        val any = setup("consul-primus")
        any.picks("shooler", "gub")
        any.action("monument-to-primus")
        assertThat(amber(any.p2.creature("shooler"), any.p2.creature("gub"))).containsExactly(0, 1)

        val alone = scenario {
            player1 { house(House.SAURIAN); artifact("monument-to-primus"); inPlay("senator-shrix", capturedAmber = 2) }
            player2 { inPlay("gub") }
        }
        alone.action("monument-to-primus")
        assertThat(alone.p1.creature("senator-shrix").capturedAmber).isEqualTo(2)
    }

    @Test
    fun `monument to shrix collects amber from a pool`() {
        fun setup(vararg discarded: String) = scenario {
            player1 { house(House.SAURIAN); artifact("monument-to-shrix"); inPlay("galeatops"); discard(*discarded) }
            player2 { amber(4); inPlay("troll") }
        }
        val broke = setup()
        broke.action("monument-to-shrix")
        assertThat(broke.p1.artifact("monument-to-shrix").capturedAmber).isZero()

        val own = setup()
        own.reap("galeatops")
        own.action("monument-to-shrix")
        assertThat(own.p1.amber).isZero()
        assertThat(own.p1.artifact("monument-to-shrix").capturedAmber).isEqualTo(1)

        val theirs = setup("citizen-shrix")
        theirs.reap("galeatops")
        theirs.chooses("opponent")
        theirs.action("monument-to-shrix")
        assertThat(theirs.p1.amber).isEqualTo(1)
        assertThat(theirs.p2.amber).isEqualTo(3)
        assertThat(theirs.p1.artifact("monument-to-shrix").capturedAmber).isEqualTo(1)

        val mine = setup("citizen-shrix")
        mine.chooses("mine")
        mine.action("monument-to-shrix")
        assertThat(mine.p2.amber).isEqualTo(4)
    }

    @Test
    fun `amber on monument to shrix can pay for a key`() {
        val s = scenario {
            player1 { house(House.SAURIAN); deck(*filler) }
            player2 { amber(4); artifact("monument-to-shrix"); deck(*filler) }
        }
        s.p2.artifact("monument-to-shrix").capturedAmber = 3
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // nerotaurus

    @Test
    fun `nerotaurus stops enemy fighting after a reap and reaping after a fight, for one turn`() {
        fun setup() = scenario {
            player1 { house(House.SAURIAN); inPlay("nerotaurus"); inPlay("galeatops"); deck(*filler) }
            player2 { inPlay("guji-dinosaur-hunter"); inPlay("brammo"); deck(*filler) }
        }
        val reaped = setup()
        reaped.reap("nerotaurus")
        reaped.endTurn()
        reaped.chooseHouse(House.BROBNAR)
        val hunter = reaped.p2.creature("guji-dinosaur-hunter")
        assertThat(reaped.canReap(hunter)).isTrue()
        assertThat(reaped.canFight(hunter)).isFalse()
        reaped.endTurn()
        reaped.endTurn()
        reaped.chooseHouse(House.BROBNAR)
        assertThat(reaped.canFight(reaped.p2.creature("guji-dinosaur-hunter"))).isTrue()

        val fought = setup()
        fought.fight("nerotaurus", "brammo")
        fought.endTurn()
        fought.chooseHouse(House.BROBNAR)
        assertThat(fought.canReap(fought.p2.creature("guji-dinosaur-hunter"))).isFalse()
        assertThat(fought.canFight(fought.p2.creature("guji-dinosaur-hunter"))).isTrue()
    }

    // optio-gorkus

    private fun gorkus() = scenario {
        player1 {
            house(House.SAURIAN)
            inPlay("optio-gorkus"); inPlay("citizen-shrix", capturedAmber = 3); inPlay("orator-hissaro", capturedAmber = 4)
            inPlay("questor-jarta"); inPlay("optio-gorkus"); inPlay("rhetor-gallim", capturedAmber = 5)
            inPlay("optio-gorkus", capturedAmber = 1); inPlay("senator-shrix")
        }
        player2 { amber(4); inPlay("troll") }
    }

    private fun Scenario.gorkusAmber() = p1.creatures.filter { it.cardId == "optio-gorkus" }.map { it.capturedAmber }

    @Test
    fun `optio gorkus keeps the amber of a destroyed neighbor`() {
        val one = gorkus()
        one.fight("citizen-shrix", "troll")
        assertThat(one.gorkusAmber()).containsExactly(3, 0, 1)
        assertThat(one.p2.amber).isEqualTo(4)

        val far = gorkus()
        far.fight("orator-hissaro", "troll")
        assertThat(far.gorkusAmber()).containsExactly(0, 0, 1)
        assertThat(far.p2.amber).isEqualTo(8)

        val between = gorkus()
        between.fight("rhetor-gallim", "troll")
        assertThat(between.gorkusAmber().sum()).isEqualTo(6)
        assertThat(between.p2.amber).isEqualTo(4)
    }

    // patronage

    @Test
    fun `patronage splits a creature's amber, rounding up to you`() {
        fun setup(held: Int) = scenario {
            player1 { house(House.SAURIAN); inPlay("senator-shrix"); hand("patronage") }
            player2 { amber(3); inPlay("redlock", capturedAmber = held) }
        }.also { it.play("patronage") }
        assertThat(setup(0).p1.amber).isZero()
        val one = setup(1)
        assertThat(one.p1.amber).isEqualTo(1)
        assertThat(one.p2.amber).isEqualTo(3)
        val seven = setup(7)
        assertThat(seven.p1.amber).isEqualTo(4)
        assertThat(seven.p2.amber).isEqualTo(6)
        assertThat(seven.p2.creature("redlock").capturedAmber).isZero()
    }

    // sagittarii-s-gaze, scylla, senator-quintina, siren-horn

    @Test
    fun `sagittarii's gaze exalts a damaged creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("dark-centurion", damage = 1); hand("sagittarii-s-gaze") }
            player2 { amber(1); inPlay("troll", damage = 1); inPlay("lamindra") }
        }
        val offered = s.picks("troll")
        s.play("sagittarii-s-gaze")
        assertThat(offered.single()).containsExactlyInAnyOrder("dark-centurion", "troll")
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `scylla hurts enemy creatures that reap, not those that fight`() {
        fun setup() = scenario {
            player1 { house(House.SAURIAN); amber(2); inPlay("scylla"); inPlay("galeatops"); inPlay("lamindra"); deck(*filler) }
            player2 { amber(3); inPlay("brammo"); inPlay("alaka") }
        }
        val own = setup()
        own.reap("galeatops")
        own.reap("scylla")
        assertThat(own.p1.amber).isEqualTo(4)
        assertThat(own.p1.creatures).allSatisfy { assertThat(it.damage).isZero() }

        val reap = setup()
        reap.endTurn()
        reap.reap("brammo")
        assertThat(reap.p2.amber).isEqualTo(4)
        assertThat(reap.p2.creature("brammo").damage).isEqualTo(4 - reap.p2.creature("brammo").armor)

        val fight = setup()
        fight.endTurn()
        fight.fight("brammo", "lamindra")
        assertThat(fight.p2.creature("brammo").damage).isZero()
    }

    @Test
    fun `senator quintina exalts whatever reaps`() {
        val s = scenario {
            player1 { house(House.SAURIAN); amber(2); inPlay("senator-quintina"); inPlay("citizen-shrix"); deck(*filler) }
            player2 { inPlay("troll"); hand("bulwark") }
        }
        s.reap("citizen-shrix")
        assertThat(s.p1.creature("citizen-shrix").capturedAmber).isEqualTo(2)
        s.reap("senator-quintina")
        assertThat(s.p1.creature("senator-quintina").capturedAmber).isEqualTo(1)
        s.endTurn()
        s.reap("troll")
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `siren horn moves an amber to the creature fought`() {
        fun setup(held: Int) = scenario {
            player1 { house(House.SAURIAN); hand("siren-horn"); inPlay("senator-shrix", capturedAmber = held) }
            player2 { inPlay("little-rapscal") }
        }.also {
            it.attach("siren-horn", "senator-shrix", House.SAURIAN)
            it.fight("senator-shrix", "little-rapscal")
        }
        val held = setup(2)
        assertThat(held.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        assertThat(held.p2.creature("little-rapscal").capturedAmber).isEqualTo(1)
        assertThat(setup(0).p2.creature("little-rapscal").capturedAmber).isZero()
    }

    // spoils-of-battle

    private fun spoils(held: Int = 0, mother: Int = 0, nexus: Int = 0, all: Int = 0) = scenario {
        player1 {
            house(House.SAURIAN); hand("spoils-of-battle")
            inPlay("urchin", capturedAmber = all); inPlay("nexus", capturedAmber = maxOf(nexus, all))
            inPlay("dextre", capturedAmber = all); inPlay("dodger", capturedAmber = all)
        }
        player2 {
            inPlay("batdrone", capturedAmber = all); inPlay("mother", capturedAmber = maxOf(mother, all))
            inPlay("zorg", capturedAmber = all)
        }
    }.also {
        it.p1.amber = held
    }

    @Test
    fun `spoils of battle captures once, then once more on every creature with amber`() {
        val plain = spoils(held = 4)
        plain.p2.amber = 6
        val offered = plain.picks("urchin")
        plain.play("spoils-of-battle")
        assertThat(offered.single()).containsExactlyInAnyOrder("urchin", "nexus", "dextre", "dodger")
        assertThat(plain.p1.creature("urchin").capturedAmber).isEqualTo(2)
        assertThat(plain.p2.amber).isEqualTo(4)

        val others = spoils(held = 4, mother = 1, nexus = 1)
        others.p2.amber = 6
        others.picks("urchin")
        others.play("spoils-of-battle")
        assertThat(others.p1.creature("urchin").capturedAmber).isEqualTo(2)
        assertThat(others.p1.creature("nexus").capturedAmber).isEqualTo(2)
        assertThat(others.p2.creature("mother").capturedAmber).isEqualTo(2)
    }

    @Test
    fun `spoils of battle lets you choose who captures when amber runs short`() {
        val s = spoils(held = 1, all = 1)
        s.p2.amber = 3
        val offered = s.picks("urchin", "dodger", "dextre", "mother", "batdrone")
        s.play("spoils-of-battle")
        assertThat(offered[1]).containsExactlyInAnyOrder("urchin", "nexus", "dextre", "dodger")
        assertThat(s.p1.creature("urchin").capturedAmber).isEqualTo(2)
        assertThat(s.p1.creature("dodger").capturedAmber).isEqualTo(2)
        assertThat(s.p1.creature("dextre").capturedAmber).isEqualTo(2)
        assertThat(s.p2.creature("mother").capturedAmber).isEqualTo(2)
        assertThat(s.p2.creature("batdrone").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isZero()
    }

    // edge cases of the specs above

    @Test
    fun `consul primus covers every from and to, and a creature without amber moves nothing`() {
        fun run(from: String, to: String): Scenario {
            val s = scenario {
                player1 { house(House.SAURIAN); inPlay("archimedes", capturedAmber = 9); inPlay("consul-primus") }
                player2 { inPlay("gub"); inPlay("shooler", capturedAmber = 1) }
            }
            s.picks(from, to)
            s.reap("consul-primus")
            return s
        }
        assertThat(run("archimedes", "gub").p2.creature("gub").capturedAmber).isEqualTo(1)
        assertThat(run("shooler", "archimedes").p1.creature("archimedes").capturedAmber).isEqualTo(10)
        val empty = run("gub", "archimedes")
        assertThat(empty.p1.creature("archimedes").capturedAmber).isEqualTo(9)
        assertThat(empty.p2.creature("shooler").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `dark centurion, patronage and humble may pick a creature where nothing happens`() {
        val centurion = scenario {
            player1 { house(House.SAURIAN); inPlay("umbra", capturedAmber = 1); inPlay("dark-centurion") }
            player2 { inPlay("troll") }
        }
        centurion.picks("troll")
        centurion.action("dark-centurion")
        assertThat(centurion.p2.creature("troll").ward).isFalse()
        assertThat(centurion.p1.creature("umbra").capturedAmber).isEqualTo(1)

        val patronage = scenario {
            player1 { house(House.SAURIAN); inPlay("senator-shrix", capturedAmber = 2); hand("patronage") }
            player2 { inPlay("redlock") }
        }
        patronage.picks("redlock")
        patronage.play("patronage")
        assertThat(patronage.p1.creature("senator-shrix").capturedAmber).isEqualTo(2)

        val humble = scenario {
            player1 { house(House.SAURIAN); inPlay("consul-primus", exhausted = true, capturedAmber = 10); hand("humble") }
            player2 { inPlay("senator-shrix") }
        }
        humble.picks("consul-primus")
        humble.play("humble")
        assertThat(humble.p1.creature("consul-primus").capturedAmber).isEqualTo(10)
        assertThat(humble.p2.creature("senator-shrix").exhausted).isFalse()
    }

    @Test
    fun `blast from the past deals the power of a gigantic bottom half and nothing for its top half`() {
        fun setup(half: String) = scenario {
            player1 { house(House.SAURIAN); hand("blast-from-the-past"); discard(half); inPlay("bulwark") }
            player2 { inPlay("troll") }
        }.also { it.play("blast-from-the-past") }
        val bottom = setup("deusillus")
        assertThat(bottom.p1.archives).containsExactly("deusillus")
        assertThat(bottom.p2.discard).containsExactly("troll")
        val top = setup("deusillus2")
        assertThat(top.p1.archives).containsExactly("deusillus2")
        assertThat(top.p2.creature("troll").damage).isZero()
    }

    @Test
    fun `faust the great follows its controller`() {
        val s = scenario {
            // hypnobeam takes the most powerful creature: faust
            player1 { house(House.SAURIAN); inPlay("bad-penny"); hand("faust-the-great"); deck(*filler) }
            player2 { inPlay("urchin"); inPlay("zorg"); hand("hypnobeam", "yxili-marauder"); deck(*filler) }
        }
        s.picks("bad-penny")
        s.confirms(true)
        s.play("faust-the-great")
        assertThat(s.keyCost(1)).isEqualTo(7)
        s.endTurn()
        s.picks("faust-the-great")
        s.play("hypnobeam", house = House.MARS)
        s.p1.amber = 3
        s.play("yxili-marauder")
        assertThat(s.p2.board()).contains("faust-the-great")
        assertThat(s.keyCost(0)).isEqualTo(7)
        assertThat(s.keyCost(1)).isEqualTo(6)
    }

    @Test
    fun `forum of giants lets you choose among tied creatures of either side`() {
        fun setup(chosen: String) = scenario {
            player1 { house(House.SAURIAN); artifact("forum-of-giants"); inPlay("stealer-of-souls"); deck(*filler) }
            player2 { inPlay("culf-the-quiet"); deck(*filler) }
        }.also {
            it.endTurn()
            it.p1.amber = 0
            it.p2.amber = 4
            it.picks(chosen)
            it.endTurn()
        }
        assertThat(setup("stealer-of-souls").p1.amber).isEqualTo(1)
        val theirs = setup("culf-the-quiet")
        assertThat(theirs.p1.amber).isZero()
        assertThat(theirs.p2.amber).isEqualTo(5)
    }

    @Test
    fun `optio gorkus between two of them picks who keeps the amber`() {
        listOf(false, true).forEach { attacked ->
            val s = gorkus()
            val target = s.p1.creatures.filter { it.cardId == "optio-gorkus" }.last()
            s.game.creaturePicker = { _, purpose, options ->
                if (purpose == "optio-gorkus") options.firstOrNull { it === target } else null
            }
            if (attacked) {
                s.endTurn()
                s.fight("troll", "rhetor-gallim")
            } else s.fight("rhetor-gallim", "troll")
            assertThat(s.gorkusAmber()).containsExactly(0, 0, 6)
        }
    }

    @Test
    fun `the monuments read the discard pile of whoever uses them through poltergeist`() {
        fun setup(monument: String, pile: String, vararg mine: String) = scenario {
            player1 { house(House.SAURIAN); artifact(monument); discard(pile); mine.forEach { inPlay(it, capturedAmber = 3) } }
            player2 { house(House.DIS); inPlay("bad-penny", capturedAmber = 5); hand("poltergeist") }
        }.also {
            it.endTurn()
            it.p1.amber = 4
            it.p2.amber = 4
            it.play("poltergeist", house = House.DIS)
        }
        val ludo = setup("monument-to-ludo", "praefectus-ludo")
        assertThat(ludo.p2.creature("bad-penny").capturedAmber).isEqualTo(4)
        assertThat(ludo.p1.discard).contains("monument-to-ludo")

        val octavia = setup("monument-to-octavia", "cornicen-octavia")
        assertThat(octavia.p2.creature("bad-penny").capturedAmber).isEqualTo(6)

        val faust = setup("monument-to-faust", "faust-the-great")
        faust.endTurn()
        assertThat(faust.keyCost(0)).isEqualTo(7)

        val primus = setup("monument-to-primus", "consul-primus", "senator-shrix")
        assertThat(primus.p1.creature("senator-shrix").capturedAmber).isEqualTo(3)

        val shrix = setup("monument-to-shrix", "citizen-shrix")
        assertThat(shrix.p1.amber).isEqualTo(4)
        assertThat(shrix.p2.amber).isEqualTo(4) // one spent on the monument, one from poltergeist's icon
    }

    @Test
    fun `the looking and exalting dinosaurs do nothing extra with an empty deck`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("xeno-saurus") }
            player2 { inPlay("lamindra") }
        }
        s.fight("xeno-saurus", "lamindra")
        assertThat(s.p1.hand).isEmpty()
    }
}
