package uz.hamroh.agent

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle

/** Fon ishlari: har 3 soatda tekshiruv, ertalabki xulosa va rejalashtirilgan vazifalar. */
object Scheduler {
    private const val JOB_CHECK = 1
    private const val JOB_BRIEF = 2

    private fun js(c: Context) = c.getSystemService(JobScheduler::class.java)
    private fun comp(c: Context) = ComponentName(c, HamrohJobService::class.java)

    /** Ilova ochilganda va telefon yoqilganda chaqiriladi. */
    fun ensureAll(c: Context) {
        if (Prefs.proactive(c)) schedulePeriodic(c) else js(c).cancel(JOB_CHECK)
        if (Prefs.briefOn(c)) scheduleBrief(c) else js(c).cancel(JOB_BRIEF)
        Store.tasks(c).filter { it.status == Store.SCHEDULED }.forEach { t ->
            if (t.nextAt < System.currentTimeMillis() && t.repeat == "daily") {
                Store.parseTime(Store.fmt(t.nextAt, "HH:mm"))?.let { Store.updateTask(c, t.id, nextAt = it) }
            }
            Store.task(c, t.id)?.let { scheduleTask(c, it) }
        }
    }

    private fun schedulePeriodic(c: Context) {
        if (js(c).getPendingJob(JOB_CHECK) != null) return
        val extras = PersistableBundle().apply { putString("type", "check") }
        js(c).schedule(
            JobInfo.Builder(JOB_CHECK, comp(c))
                .setPeriodic(3 * 3600_000L, 30 * 60_000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setExtras(extras)
                .build()
        )
    }

    fun scheduleBrief(c: Context) {
        val at = Store.parseTime(Prefs.briefTime(c)) ?: return
        val extras = PersistableBundle().apply { putString("type", "brief") }
        js(c).schedule(
            JobInfo.Builder(JOB_BRIEF, comp(c))
                .setMinimumLatency((at - System.currentTimeMillis()).coerceAtLeast(0))
                .setOverrideDeadline((at - System.currentTimeMillis()).coerceAtLeast(0) + 20 * 60_000L)
                .setPersisted(true)
                .setExtras(extras)
                .build()
        )
    }

    fun scheduleTask(c: Context, t: Store.Task) {
        if (t.nextAt <= 0) return
        val delay = (t.nextAt - System.currentTimeMillis()).coerceAtLeast(0)
        val extras = PersistableBundle().apply { putString("type", "task"); putString("id", t.id) }
        js(c).schedule(
            JobInfo.Builder(jobId(t.id), comp(c))
                .setMinimumLatency(delay)
                .setOverrideDeadline(delay + 10 * 60_000L)
                .setPersisted(true)
                .setExtras(extras)
                .build()
        )
    }

    fun cancelTask(c: Context, id: String) = js(c).cancel(jobId(id))

    private fun jobId(id: String) = 1000 + (id.hashCode() and 0x3fffffff)
}
