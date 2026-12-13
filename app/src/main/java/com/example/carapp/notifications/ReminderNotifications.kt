package com.example.carapp.notifications

import android.app.*
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.*
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.carapp.AppContainer
import com.example.carapp.MainActivity
import com.example.carapp.R
import com.example.carapp.domain.model.*
import com.example.carapp.domain.validation.ServiceDates
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ReminderNotifications(private val context: Context, private val container: AppContainer) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val delivered = context.getSharedPreferences("delivered-reminders", Context.MODE_PRIVATE)
    private val garage = context.getSharedPreferences("garage", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "cars" || key?.startsWith("reminders:") == true) refresh()
    }

    fun start() {
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Terminy pojazdów", NotificationManager.IMPORTANCE_DEFAULT))
        }
        garage.registerOnSharedPreferenceChangeListener(changes)
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB_ID) == null) {
            scheduler.schedule(JobInfo.Builder(JOB_ID, ComponentName(context, ReminderJob::class.java))
                .setPeriodic(6 * 60 * 60 * 1000L).setPersisted(true).build())
        }
        refresh()
    }

    fun refresh() { scope.launch { runCatching { reconcile() }.onFailure { android.util.Log.w("ReminderNotifications", "Refresh failed", it) } } }

    fun enabled() = manager.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 26 ||
        manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)

    private fun post(tag: String, title: String, text: String) {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(tag, 1, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_calendar).setContentTitle(title)
            .setContentText(text).setContentIntent(open).setAutoCancel(true).build())
    }

    fun sendTest() {
        if (enabled()) post("test", "CarApp · Test powiadomień", "Tutaj pojawią się przypomnienia o Twoim aucie.")
    }

    suspend fun reconcile() = mutex.withLock {
        val today = ServiceDates.todayMillis()
        val previous = delivered.all
        val current = mutableSetOf<String>()
        val editor = delivered.edit()
        for (car in container.carRepository.getCars()) {
            for (reminder in container.reminderRepository.getReminders(car.id)) {
                if (reminder.completedDateMillis != null) continue
                val date = reminder.dueDateMillis?.let { (it - today) / 86400000L }
                val km = reminder.dueMileage?.minus(car.mileage)
                val due = date != null && date <= 0 || km != null && km <= 0
                val soon = date != null && date <= 7
                if (!due && !soon) continue
                val tag = "${car.id}/${reminder.id}"
                val phase = when {
                    due -> "due"
                    date == 1L -> "tomorrow"
                    else -> "soon"
                }
                current.add(tag)
                if (previous[tag] == phase || !enabled()) continue
                val detail = when {
                    date == 0L -> "Termin przypada dzisiaj."
                    date != null && date < 0 -> "Termin minął."
                    km != null && km <= 0 -> "Zapisany przebieg osiągnął próg ${reminder.dueMileage} km."
                    date == 1L -> "Termin przypada jutro."
                    else -> "Termin za $date dni."
                }
                post(tag, reminder.title, "${car.brand} ${car.model} · $detail")
                editor.putString(tag, phase)
            }
        }
        for (tag in previous.keys - current) {
            manager.cancel(tag, 1)
            editor.remove(tag)
        }
        editor.apply()
    }

    companion object {
        const val CHANNEL = "vehicle_dates"
        private const val JOB_ID = 9871
    }
}
