package uz.hamroh.agent

import android.app.job.JobParameters
import android.app.job.JobService

/** Ilova yopiq bo'lsa ham ishlaydi: tekshiruv, xulosa, rejalashtirilgan vazifalar. */
class HamrohJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val type = params.extras.getString("type") ?: return false
        Thread {
            try {
                when (type) {
                    "check" -> Proactive.check(applicationContext)
                    "brief" -> {
                        Brief.run(applicationContext, notify = true)
                        Scheduler.scheduleBrief(applicationContext) // ertangi kunga
                    }
                    "task" -> runTask(params.extras.getString("id") ?: "")
                }
            } catch (_: Exception) {
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    private fun runTask(id: String) {
        val c = applicationContext
        val t = Store.task(c, id) ?: return
        if (t.status != Store.SCHEDULED) return
        if (t.prompt.startsWith("ESLATMA:")) {
            val text = t.prompt.removePrefix("ESLATMA:")
            Notifier.show(c, "⏰ Eslatma", text, id = 7300 + (t.id.hashCode() and 0xff))
            Store.addChat(c, false, "⏰ Eslatma: $text")
            if (t.repeat == "daily") {
                Store.parseTime(Store.fmt(t.nextAt, "HH:mm"))?.let { next ->
                    Store.updateTask(c, t.id, nextAt = next)
                    Store.task(c, t.id)?.let { Scheduler.scheduleTask(c, it) }
                }
            } else Store.updateTask(c, t.id, status = Store.DONE, result = "Eslatildi")
            return
        }
        val answer = Agent.run(c, t.prompt, t.id) { }
        Store.addChat(c, false, "⏰ ${t.title}\n$answer")
        Notifier.show(c, "Hamroh: ${t.title}", answer, tab = "suhbat")
        if (t.repeat == "daily") {
            Store.parseTime(Store.fmt(t.nextAt, "HH:mm"))?.let { next ->
                Store.updateTask(c, t.id, status = Store.SCHEDULED, nextAt = next)
                Store.task(c, t.id)?.let { Scheduler.scheduleTask(c, it) }
            }
        }
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}
