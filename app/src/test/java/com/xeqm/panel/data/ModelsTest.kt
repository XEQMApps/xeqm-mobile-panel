package com.xeqm.panel.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** summary.json is a real answer from the panel's /api/app/summary (test data, no real server). */
class ModelsTest {
    private val summary = Summary.parse(JSONObject(javaClass.getResource("/summary.json")!!.readText()))
    private fun node(n: Int) = summary.nodes.first { it.n == n }

    @Test fun parsesServerAndMaster() {
        assertEquals("Test Server", summary.serverName)
        assertEquals(12, summary.nodes.size)
        assertEquals(1_234_570L, summary.master?.height)
        assertTrue(summary.master!!.synced)
        assertEquals(12.96, summary.rewards?.perNodeDay!!, 0.001)
    }

    @Test fun activeNodeShowsDowntime() {
        assertEquals(Health.OK, node(1).health())
        assertEquals("2,880", node(1).shortStatus())
    }

    @Test fun lowDowntimeIsAmber() {
        assertEquals(410, node(5).downtimeBlocks)
        assertEquals(Health.WARN, node(5).health())
    }

    @Test fun syncingNodeIsAmber() {
        assertEquals(Health.WARN, node(10).health())
        assertTrue(node(10).shortStatus().startsWith("Syncing"))
    }

    @Test fun stoppedNodeWithKeysIsRed() {
        assertEquals(Health.BAD, node(11).health())
        assertEquals("Exited", node(11).shortStatus())
    }

    @Test fun emptySlotIsGrey() {
        assertEquals(Health.IDLE, node(12).health())
        assertEquals("Free", node(12).shortStatus())
        assertNull(node(12).downtimeBlocks)
    }

    @Test fun problemsListPanelAlertsAndBadNodes() {
        val p = summary.problems()
        assertTrue(p.any { it.startsWith("sn11 is DECOMMISSIONED") })
        assertTrue(p.contains("sn11: Exited"))
        assertEquals(2, p.size)
    }

    @Test fun blocksToTimeReadable() {
        assertEquals("2.0 days", blocksToTime(2880))
        assertEquals("5 h 0 min", blocksToTime(300))
    }
}
