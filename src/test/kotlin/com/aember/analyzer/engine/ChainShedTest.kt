package com.aember.analyzer.engine

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki `DrawAction.getAmountAndShedChains`: a refill below the maximum hand sheds a chain even when nothing is drawn. */
class ChainShedTest {

    private fun refill(handSize: Int, chains: Int): Pair<Int, Int> {
        val s = scenario {
            player1 {
                house(House.BROBNAR); chains(chains)
                hand(*Array(handSize) { "troll" })
                deck("bumpsy", "bumpsy", "bumpsy", "bumpsy", "bumpsy", "bumpsy", "bumpsy")
            }
        }
        s.endTurn()
        return s.p1.hand.size to s.p1.chains
    }

    @Test
    fun `a hand of five with chains draws nothing and still sheds a chain`() {
        assertThat(refill(5, 3)).isEqualTo(5 to 2)
    }

    @Test
    fun `a smaller hand draws up to the chain limit and sheds one chain`() {
        assertThat(refill(2, 3)).isEqualTo(5 to 2)
    }

    @Test
    fun `a full hand sheds nothing`() {
        assertThat(refill(6, 3)).isEqualTo(6 to 3)
    }

    @Test
    fun `no chains refills to six`() {
        assertThat(refill(4, 0)).isEqualTo(6 to 0)
    }
}
