package com.aember.analyzer.ai.choices

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.choices.AmberMoves
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class AmberMovesTest {

    private val moves = AmberMoves(context())

    private fun Scenario.pick(purpose: String) =
        moves.choose(p1, purpose, p1.creatures + p2.creatures)?.let { it.controllerIndex to it.cardId }

    private fun at(me: PlayerSpec.() -> Unit = {}, opponent: PlayerSpec.() -> Unit = {}) = board(me = me, opponent = opponent)

    @Test
    fun `amber leaves our weakest creature that holds some`() {
        val s = at({ inPlay("troll", capturedAmber = 1); inPlay("dust-imp", capturedAmber = 1) }) { inPlay("bumpsy") }

        assertThat(s.pick("chant-of-hubris-from")).isEqualTo(0 to "dust-imp")
    }

    @Test
    fun `with none of ours to move, it leaves their strongest`() {
        val s = at { inPlay("dust-imp", capturedAmber = 1); inPlay("troll", capturedAmber = 1) }

        assertThat(s.pick("chant-of-hubris-from")).isEqualTo(1 to "troll")
    }

    @Test
    fun `a lone enemy creature keeps its amber, it has nowhere better to go`() {
        val s = at { inPlay("troll", capturedAmber = 1) }

        assertThat(s.pick("chant-of-hubris-from")).isNull()
    }

    @Test
    fun `amber goes to their weakest creature`() {
        val s = at({ inPlay("troll") }) { inPlay("bumpsy"); inPlay("dust-imp") }

        assertThat(s.pick("chant-of-hubris-to")).isEqualTo(1 to "dust-imp")
    }

    @Test
    fun `without an enemy it goes to our strongest`() {
        val s = at({ inPlay("dust-imp"); inPlay("troll") })

        assertThat(s.pick("chant-of-hubris-to")).isEqualTo(0 to "troll")
    }

    @Test
    fun `another purpose is not answered`() {
        assertThat(at({ inPlay("troll") }).pick("something-else")).isNull()
    }
}
