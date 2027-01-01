package com.aember.analyzer.engine

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Fights a card starts (Scout, One Stood Against Many) follow keyteki's fight action. */
class GrantedFightTest {

    @Test
    fun `scout does not ready a creature`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("mighty-tiger", exhausted = true); hand("scout") }
            player2 { inPlay("troll") }
        }
        s.play("scout")
        assertThat(s.p2.creatures.single().damage).isZero()
        assertThat(s.p1.creatures.single().damage).isZero()
    }

    @Test
    fun `scout takes the stun off a stunned creature instead of fighting`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("mighty-tiger", stunned = true); hand("scout") }
            player2 { inPlay("troll") }
        }
        s.play("scout")
        assertThat(s.p1.creatures.single().stun).isFalse()
        assertThat(s.p2.creatures.single().damage).isZero()
    }

    @Test
    fun `scout cannot reach a creature behind taunt`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("mighty-tiger"); hand("scout") }
            player2 { inPlay("troll"); inPlay("champion-anaphiel") }
        }
        s.play("scout")
        val (troll, champion) = s.p2.creatures
        assertThat(troll.damage).isZero()
        assertThat(champion.damage).isGreaterThan(0)
    }

    @Test
    fun `one stood against many cannot reach a creature behind taunt`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("bulwark", exhausted = true); hand("one-stood-against-many") }
            player2 { inPlay("troll"); inPlay("champion-anaphiel") }
        }
        s.play("one-stood-against-many")
        val (troll, champion) = s.p2.creatures
        assertThat(troll.damage).isZero()
        assertThat(champion.damage).isGreaterThan(0)
    }
}
