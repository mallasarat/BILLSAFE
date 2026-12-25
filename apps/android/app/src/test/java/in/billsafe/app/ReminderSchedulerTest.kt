package `in`.billsafe.app

import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.LifecycleRecord
import `in`.billsafe.app.notifications.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.concurrent.TimeUnit

class ReminderSchedulerTest {

    @Test
    fun usesIstDateAcrossUtcMidnightBoundary() {
        // 2026-12-25T18:35:00Z == 2026-12-26 00:05 IST (next calendar day in India)
        val afterIstMidnight = Instant.parse("2026-12-25T18:35:00Z")
        // 2026-12-25T18:20:00Z == 2026-12-25 23:50 IST (still Dec 25 in India)
        val beforeIstMidnight = Instant.parse("2026-12-25T18:20:00Z")

        assertEquals("2026-12-25", ReminderScheduler.todayIst(beforeIstMidnight))
        assertEquals("2026-12-26", ReminderScheduler.todayIst(afterIstMidnight))
    }

    @Test
    fun alignsInitialDelayToNext9AmIst() {
        // 08:00 IST == 02:30 UTC -> 1 hour until 09:00 IST same day
        val eightAmIst = Instant.parse("2026-12-25T02:30:00Z")
        assertEquals(TimeUnit.HOURS.toMillis(1), ReminderScheduler.computeInitialDelayToIstMs(eightAmIst))

        // 09:30 IST == 04:00 UTC -> 23.5 hours until 09:00 IST next day
        val nineThirtyAmIst = Instant.parse("2026-12-25T04:00:00Z")
        assertEquals(
            TimeUnit.HOURS.toMillis(23) + TimeUnit.MINUTES.toMillis(30),
            ReminderScheduler.computeInitialDelayToIstMs(nineThirtyAmIst)
        )
    }

    @Test
    fun deduplicatesAlertsAndRespectsOverdueGraceWindow() {
        val lc30 = LifecycleRecord(
            id = "lc-30",
            assetId = "asset-1",
            kind = LifecycleKind.WARRANTY,
            title = "AC warranty ends",
            dueDate = "2027-01-24", // 30 days after 2026-12-25
            remindDays = listOf(30, 7)
        )
        val lcDone = lc30.copy(id = "lc-done", doneAtIso = "2026-12-20T00:00:00Z")
        val lcTooOld = lc30.copy(id = "lc-old", dueDate = "2026-12-10") // -15d > 7d grace
        val lcOverdueInGrace = lc30.copy(id = "lc-grace", dueDate = "2026-12-23") // -2d within grace

        val firstRun = ReminderScheduler.planDueLifecycles(
            uid = "uid-1",
            lifecycles = listOf(lc30, lcDone, lcTooOld, lcOverdueInGrace),
            sentDedupeKeys = emptySet(),
            todayIst = "2026-12-25"
        )
        assertEquals(listOf("lc-grace", "lc-30"), firstRun.map { it.lifecycle.id })
        // Dedupe key format matches packages/core/src/reminders.ts
        assertEquals(
            "uid-1:lc-30:warranty:local_push:2026-12-25:30",
            firstRun.first { it.lifecycle.id == "lc-30" }.dedupeKey
        )

        // Second run with persisted dedupe keys produces zero duplicates even if lastNotifiedDate was reverted
        val secondRun = ReminderScheduler.planDueLifecycles(
            uid = "uid-1",
            lifecycles = listOf(lc30, lcOverdueInGrace),
            sentDedupeKeys = firstRun.map { it.dedupeKey }.toSet(),
            todayIst = "2026-12-25"
        )
        assertTrue(secondRun.isEmpty())
    }

    @Test
    fun trimsDedupeLedgerToCapMostRecentEntries() {
        val existing = (1..400).map { "k-$it" }
        val trimmed = ReminderScheduler.trimDedupeKeys(existing, listOf("k-401", "k-400"))
        assertEquals(400, trimmed.size)
        assertEquals("k-2", trimmed.first())
        assertEquals("k-401", trimmed.last())
    }
}
