package app.rawline.mobile.group

import app.rawline.mobile.database.ProxyGroup
import app.rawline.mobile.database.SubscriptionOptions
import org.junit.Assert.*
import org.junit.Test

class SubscriptionSchedulerTest {
    private fun group(options: SubscriptionOptions = SubscriptionOptions(), serverHours: Int = 0) =
        ProxyGroup(url = "https://example.com/sub", subOptions = options).apply { subInfo.serverInterval = serverHours }

    private fun interval(group: ProxyGroup, global: Int, follow: Boolean = false) =
        SubscriptionScheduler.intervalOf(group, global, follow)

    @Test fun ownPeriodWinsAndWorksWithTheCommonUpdateOff() {
        val own = group(SubscriptionOptions(autoUpdateMinutes = 60), serverHours = 12)
        assertEquals(60, interval(own, global = 1440, follow = true))
        assertEquals(60, interval(own, global = -30))
    }

    @Test fun serverPeriodReplacesOnlyTheCommonOne() {
        assertEquals(12 * 60, interval(group(serverHours = 12), global = 30, follow = true))
        assertEquals(30, interval(group(serverHours = 12), global = 30))
        assertNull(interval(group(serverHours = 12), global = -30, follow = true))
        assertEquals(30, interval(group(SubscriptionOptions(respectServerInterval = false), 12), global = 30, follow = true))
        assertEquals(7 * 24 * 60, interval(group(serverHours = Int.MAX_VALUE), global = 30, follow = true))
    }

    @Test fun skippedAndPlainGroupsAreLeftAlone() {
        assertNull(interval(ProxyGroup(), global = 30))
        assertNull(interval(group().apply { skipAutoUpdate = true }, global = 30))
        assertNull(interval(group().apply { archive = true }, global = 30))
    }

    @Test fun failedAttemptWaitsHalfAnHour() {
        val hour = 3600L
        assertEquals(0, SubscriptionScheduler.dueAt(lastUpdate = 0, lastAttempt = 0, interval = 60))
        assertEquals(10 * hour + hour, SubscriptionScheduler.dueAt(10 * hour, 0, 60))
        // The attempt that led to the update.
        assertEquals(10 * hour + hour, SubscriptionScheduler.dueAt(10 * hour, 10 * hour - 5, 60))
        // Long overdue and failing: not asked again at every look, nor put off for the whole period.
        assertEquals(50 * hour + hour / 2, SubscriptionScheduler.dueAt(10 * hour, 50 * hour, 24 * 60))
        assertEquals(50 * hour + hour / 2, SubscriptionScheduler.dueAt(0, 50 * hour, 60))
    }

    @Test fun desktopPeriodBecomesTheOwnOne() {
        assertEquals(90, SubscriptionOptions.parse("{\"update_interval\":90}").autoUpdateMinutes)
        assertEquals(30, SubscriptionOptions.parse("{\"update_interval\":5}").autoUpdateMinutes)
        assertEquals(45, SubscriptionOptions.parse("{\"auto_update_minutes\":45,\"update_interval\":90}").autoUpdateMinutes)
        val options = SubscriptionOptions(autoUpdateMinutes = 45)
        assertEquals(options, SubscriptionOptions.parse(options.toJsonString()))
    }
}
