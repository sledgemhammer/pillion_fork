package app.pillion

import app.pillion.core.BikeWifiAttempts
import kotlin.test.*

class BikeWifiAttemptsTest {
    @Test fun firstPlusTwoRetries() {
        val attempts = BikeWifiAttempts()
        assertEquals(listOf(1,2,3,null,null), List(5) { attempts.next() })
    }
    @Test fun successOrStopEndsSeries() {
        val attempts = BikeWifiAttempts()
        assertEquals(1, attempts.next())
        attempts.finish()
        assertNull(attempts.next())
    }
}

class BikeLinkTest {
    @Test fun unstableLinkRestartsTimer() {
        val link = app.pillion.core.BikeLink()
        assertFalse(link.sample(true, 0))
        assertFalse(link.sample(false, 4900))
        assertFalse(link.sample(true, 5000))
        assertFalse(link.sample(true, 9999))
        assertTrue(link.sample(true, 10000))
        assertFalse(link.sample(true, 20000))
        assertFalse(link.sample(false, 21000))
        assertFalse(link.sample(true, 22000))
        assertTrue(link.sample(true, 27000))
    }
    @Test fun exactSsidOnly() {
        val name = "LB#3451449290"
        assertTrue(app.pillion.core.sameBikeSsid(name, name))
        for (other in listOf(null, "lb#3451449290", name + "-Guest", " $name", "LB#345")) {
            assertFalse(app.pillion.core.sameBikeSsid(name, other))
        }
        assertFalse(app.pillion.core.sameBikeSsid("", ""))
    }
}
