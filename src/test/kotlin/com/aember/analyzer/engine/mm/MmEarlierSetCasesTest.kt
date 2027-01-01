package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of earlier sets whose cases waited for a Mass Mutation card. */
class MmEarlierSetCasesTest {

    // hapsis with dark-minion

    @Test
    fun `hapsis draws and wards after a destroyed effect has damaged it`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("hapsis"); deck(*filler) }
            player2 { inPlay("dark-minion"); inPlay("zenzizenzizenzic") }
        }
        s.fight("hapsis", "dark-minion")
        assertThat(s.p2.discard).containsExactly("dark-minion")
        assertThat(s.p1.creature("hapsis").damage).isEqualTo(2)
        assertThat(s.p1.hand).hasSize(1)
        assertThat(s.p1.creature("hapsis").ward).isTrue()
    }

    // the-colosseum with gladiodontus

    private fun colosseum() = scenario {
        player1 { house(House.SANCTUM); hand("armageddon-cloak"); inPlay("bingle-bangbang"); inPlay("alaka"); deck(*filler) }
        player2 { artifact("the-colosseum"); inPlay("gladiodontus"); deck(*filler) }
    }.also {
        it.p1.creature("alaka").ward = true
        it.attach("armageddon-cloak", "bingle-bangbang", House.SANCTUM)
        it.endTurn()
        it.chooseHouse(House.SAURIAN)
    }

    @Test
    fun `the colosseum gets no glory from a ward or an armageddon cloak`() {
        fun glory(s: com.aember.analyzer.engine.support.Scenario) =
            s.p2.artifact("the-colosseum").counters["glory"] ?: 0
        val warded = colosseum()
        warded.fight("gladiodontus", "alaka")
        assertThat(glory(warded)).isZero()
        assertThat(warded.p1.creature("alaka").ward).isFalse()
        // gladiodontus readied itself for a second fight
        warded.fight("gladiodontus", "alaka")
        assertThat(warded.p1.discard).contains("alaka")
        assertThat(glory(warded)).isEqualTo(1)

        val cloaked = colosseum()
        cloaked.fight("gladiodontus", "bingle-bangbang")
        assertThat(cloaked.p1.board()).contains("bingle-bangbang")
        assertThat(glory(cloaked)).isZero()
    }

    // ghosthawk with bot-bookton

    @Test
    fun `ghosthawk reaps with bot bookton and then with the creature bookton played`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("bot-bookton"); hand("ghosthawk"); deck("silvertooth") }
            player2 { }
        }
        // the mirror image of the spec: a creature played by an effect goes to the left flank here
        s.picks("bot-bookton")
        s.play("ghosthawk", flank = 0)
        assertThat(s.p1.creature("bot-bookton").exhausted).isTrue()
        assertThat(s.p1.creature("silvertooth").exhausted).isTrue()
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // keyforgery with keyfrog and turnkey

    @Test
    fun `keyforgery also guards against a forge by keyfrog`() {
        val s = scenario {
            player1 { house(House.SHADOWS); artifact("keyforgery"); inPlay("gamgee"); hand("lamindra", "lamindra") }
            player2 { inPlay("troll"); inPlay("keyfrog") }
        }
        s.p2.amber = 6
        var asked = 0
        s.game.keyforgeryChooser = { _, _ -> asked++; House.SKYBORN }
        s.fight("gamgee", "keyfrog")
        assertThat(asked).isEqualTo(1)
        assertThat(s.p2.keys).isZero()
        assertThat(s.p2.amber).isEqualTo(6)
        assertThat(s.p1.discard).contains("keyforgery")
    }

    @Test
    fun `keyforgery guards against the opponent forging through turnkey only`() {
        val own = scenario {
            player1 { house(House.DIS); hand("turnkey", "gateway-to-dis") }
            player2 { artifact("keyforgery"); hand("ember-imp") }
        }
        var askedOwn = 0
        own.game.keyforgeryChooser = { _, _ -> askedOwn++; House.SKYBORN }
        own.p2.keys = 2
        own.play("turnkey")
        assertThat(own.p2.keys).isEqualTo(1)
        own.play("gateway-to-dis")
        assertThat(askedOwn).isZero()
        assertThat(own.p2.keys).isEqualTo(2)

        val theirs = scenario {
            player1 { house(House.DIS); deck(*filler) }
            player2 {
                house(House.DIS); artifact("keyforgery"); hand("turnkey", "gateway-to-dis", "ember-imp"); deck(*filler)
            }
        }
        theirs.p1.keys = 2
        theirs.endTurn()
        var asked = 0
        theirs.game.keyforgeryChooser = { _, _ -> asked++; House.SKYBORN }
        theirs.play("turnkey", house = House.DIS)
        theirs.play("gateway-to-dis")
        assertThat(asked).isEqualTo(1)
        assertThat(theirs.p1.keys).isEqualTo(1)
        assertThat(theirs.p2.discard).contains("keyforgery")
    }
}
