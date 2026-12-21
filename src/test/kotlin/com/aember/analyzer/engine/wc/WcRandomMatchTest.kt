package com.aember.analyzer.engine.wc

import org.junit.jupiter.api.Test

/** Pool-wide smoke test lives in the ladder run (`POOL=wc tools/rerun-ladder.sh`: 0 failures expected). */
class WcRandomMatchTest {
    @Test
    fun `a reaction that adds creatures during a reap does not break the event walk`() {
        val s = com.aember.analyzer.engine.support.scenario {
            player1 { house(com.aember.analyzer.domain.model.House.UNTAMED); inPlay("dew-faerie"); inPlay("harmonia"); inPlay("kangaphant") }
            player2 { }
        }
        s.reap("dew-faerie")
    }
}
