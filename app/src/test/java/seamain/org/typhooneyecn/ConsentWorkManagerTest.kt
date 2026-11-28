package seamain.org.typhooneyecn

import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock
import seamain.org.typhooneyecn.live.AndroidWorkScheduler
import seamain.org.typhooneyecn.live.ConsentWorkManager
import seamain.org.typhooneyecn.live.TyphoonLiveUpdateWorker
import seamain.org.typhooneyecn.live.WorkScheduler

class ConsentWorkManagerTest {

    @Test
    fun `before consent WorkManager is not initialized and scheduling is refused`() {
        assertFalse(WorkManager.isInitialized())
        val scheduler = RecordingScheduler()
        val work = ConsentWorkManager(scheduler)

        work.onProcessStart(storedConsentVersion = 0, requiredVersion = 2)

        val error = assertThrows(IllegalStateException::class.java) { work.schedule() }
        assertTrue(error.message!!.contains("privacy policy"))
        assertFalse(scheduler.isInitialized)
        assertEquals(0, scheduler.initializes)
        assertEquals(0, scheduler.enqueues)
        assertFalse(WorkManager.isInitialized())
    }

    @Test
    fun `cancelling before consent does not create a WorkManager instance`() {
        val scheduler = RecordingScheduler()
        val work = ConsentWorkManager(scheduler)

        work.cancelScheduledWork()
        work.onConsentWithdrawn()

        assertEquals(0, scheduler.initializes)
        assertEquals(0, scheduler.cancels)
        assertFalse(scheduler.isInitialized)
        assertFalse(WorkManager.isInitialized())
    }

    @Test
    fun `after consent periodic work can be scheduled`() {
        val scheduler = RecordingScheduler()
        val work = ConsentWorkManager(scheduler)

        work.onConsentGranted()
        work.schedule()

        assertTrue(scheduler.isInitialized)
        assertEquals(1, scheduler.initializes)
        assertEquals(1, scheduler.enqueues)
        assertEquals(0, scheduler.cancels)
        assertEquals(60L, TyphoonLiveUpdateWorker.PERIOD_MINUTES)
        assertEquals("typhoon_live_update", TyphoonLiveUpdateWorker.UNIQUE_WORK)
    }

    @Test
    fun `a later cold start with current consent initializes and can schedule`() {
        val scheduler = RecordingScheduler()
        val work = ConsentWorkManager(scheduler)

        work.onProcessStart(storedConsentVersion = 2, requiredVersion = 2)
        work.schedule()

        assertEquals(1, scheduler.initializes)
        assertEquals(1, scheduler.enqueues)
    }

    @Test
    fun `stale consent only initializes WorkManager to cancel queued work`() {
        val scheduler = RecordingScheduler()
        val work = ConsentWorkManager(scheduler)

        work.onProcessStart(storedConsentVersion = 1, requiredVersion = 2)

        assertEquals(1, scheduler.initializes)
        assertEquals(1, scheduler.cancels)
        assertThrows(IllegalStateException::class.java) { work.schedule() }
        assertEquals(0, scheduler.enqueues)
    }

    @Test
    fun `withdrawing consent cancels work and blocks further scheduling`() {
        val scheduler = RecordingScheduler()
        val work = ConsentWorkManager(scheduler)

        work.onConsentGranted()
        work.schedule()
        work.onConsentWithdrawn()

        assertEquals(1, scheduler.cancels)
        assertThrows(IllegalStateException::class.java) { work.schedule() }
        assertEquals(1, scheduler.enqueues)
        assertEquals(1, scheduler.initializes)
    }

    @Test
    fun `turning notifications off cancels work but consent still allows scheduling`() {
        val scheduler = RecordingScheduler()
        val work = ConsentWorkManager(scheduler)

        work.onConsentGranted()
        work.schedule()
        work.cancelScheduledWork()
        work.schedule()

        assertEquals(1, scheduler.cancels)
        assertEquals(2, scheduler.enqueues)
    }

    @Test
    fun `android scheduler does not initialize WorkManager by being constructed`() {
        assertFalse(WorkManager.isInitialized())
        val scheduler = AndroidWorkScheduler(mock())
        assertFalse(scheduler.isInitialized)
        assertFalse(WorkManager.isInitialized())
    }

    private class RecordingScheduler : WorkScheduler {
        var initializes = 0
        var enqueues = 0
        var cancels = 0
        private var ready = false

        override val isInitialized: Boolean
            get() = ready

        override fun initialize() {
            initializes++
            ready = true
        }

        override fun enqueuePeriodic() {
            enqueues++
        }

        override fun cancel() {
            cancels++
        }
    }
}
