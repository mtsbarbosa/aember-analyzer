package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Library Access and Dimension Door against their keyteki implementations. */
class SelfPurgeAndReapStealTest {

    @Test
    fun `Library Access purges itself and draws only for other cards`() {
        scenario {
            player1 {
                house(House.LOGOS)
                hand("library-access", "doc-bookton")
                deck("bad-penny", "bad-penny", "bad-penny")
            }
        }.run {
            play("library-access")
            assertThat(p1.purged).containsExactly("library-access")
            assertThat(p1.discard).isEmpty()
            assertThat(p1.hand).containsExactly("doc-bookton")

            play("doc-bookton")
            assertThat(p1.hand).containsExactly("bad-penny")
        }
    }

    @Test
    fun `two Library Accesses each draw`() {
        scenario {
            player1 {
                house(House.LOGOS)
                hand("library-access", "library-access", "doc-bookton")
                deck("bad-penny", "bad-penny", "bad-penny", "bad-penny")
            }
        }.run {
            play("library-access")
            play("library-access") // the first one draws 1
            assertThat(p1.hand).hasSize(2)
            play("doc-bookton") // both draw
            assertThat(p1.hand).hasSize(3)
        }
    }

    @Test
    fun `Mimicry copying Library Access purges the Mimicry`() {
        scenario {
            player1 {
                house(House.LOGOS)
                hand("mimicry")
                deck("bad-penny")
            }
            player2 {
                discard("library-access")
            }
        }.run {
            play("mimicry")
            assertThat(p1.purged).containsExactly("mimicry")
            assertThat(p1.discard).isEmpty()
            assertThat(p1.hand).isEmpty()
            assertThat(p2.discard).containsExactly("library-access")
        }
    }

    @Test
    fun `Dimension Door reap gets nothing from an opponent whose amber cannot be stolen`() {
        scenario {
            player1 {
                house(House.LOGOS)
                hand("dimension-door")
                inPlay("doc-bookton")
            }
            player2 {
                amber(5)
                inPlay("the-vaultkeeper")
            }
        }.run {
            play("dimension-door")
            reap("doc-bookton")
            assertThat(p1.amber).isEqualTo(0)
            assertThat(p2.amber).isEqualTo(5)
        }
    }
}
