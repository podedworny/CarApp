package com.example.carapp.notifications

import android.app.job.JobParameters
import android.app.job.JobService
import com.example.carapp.CarApplication
import kotlinx.coroutines.*

class ReminderJob : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = CoroutineScope(Dispatchers.Main).launch {
            try {
                withContext(Dispatchers.IO) { (application as CarApplication).notifications.reconcile() }
                jobFinished(params, false)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { jobFinished(params, true) }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }
}
