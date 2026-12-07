package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.preferences.ReminderPreferencesRepository
import com.example.domain.CalendarDate
import com.example.domain.ComplianceDeadlineEngine
import com.example.domain.ContractExpiryEngine
import com.example.domain.DebtOverdueEngine
import com.example.domain.ReminderSettings
import java.util.Calendar
import java.util.concurrent.TimeUnit

class DeadlineReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = ReminderPreferencesRepository(applicationContext)
        val settings = prefsRepo.readSettingsOnce()
        if (!settings.notificationsEnabled) return Result.success()
        if (!ComplianceNotificationHelper.hasNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val today = CalendarDate.today()
        val todayIso = today.toIsoString()
        val alreadyNotified = prefsRepo.readNotifiedKeys()
        val newlySentKeys = mutableListOf<String>()

        // 1. Statutory Tax & BHXH Deadlines
        val allDeadlines = ComplianceDeadlineEngine.computeDeadlines(today, settings)
        val dueNow = ComplianceDeadlineEngine.selectDueForNotification(allDeadlines, settings.leadDaysBefore)

        dueNow.take(3).forEach { deadline ->
            val key = "${deadline.id}|$todayIso"
            if (key !in alreadyNotified) {
                val posted = ComplianceNotificationHelper.postDeadlineNotification(
                    context = applicationContext,
                    deadline = deadline,
                    isTestPreview = false
                )
                if (posted) {
                    newlySentKeys += key
                }
            }
        }

        // 2. Overdue & Due-Soon AR (131) / AP (331) Debt Alerts
        if (settings.remindOverdueReceivable || settings.remindOverduePayable) {
            val cachedDebtJson = prefsRepo.readCachedDebtScheduleJson()
            val debtAlerts = DebtOverdueEngine.decodeAndEvaluateCachedAlerts(
                json = cachedDebtJson,
                today = today,
                settings = settings
            )
            debtAlerts.take(3).forEach { alert ->
                val key = "${alert.id}|$todayIso"
                if (key !in alreadyNotified) {
                    val posted = ComplianceNotificationHelper.postDebtOverdueNotification(
                        context = applicationContext,
                        alert = alert,
                        isTestPreview = false
                    )
                    if (posted) {
                        newlySentKeys += key
                    }
                }
            }
        }

        // 3. Expiring Sales/Purchase & Fixed-Term Labor Contracts
        if (settings.remindContractExpiry) {
            val cachedContractsJson = prefsRepo.readCachedContractScheduleJson()
            val contractAlerts = ContractExpiryEngine.decodeAndEvaluateCachedAlerts(
                json = cachedContractsJson,
                today = today,
                defaultLeadDaysBefore = settings.contractLeadDaysBefore
            )
            contractAlerts.take(3).forEach { alert ->
                val key = "${alert.notificationKey}|$todayIso"
                if (key !in alreadyNotified) {
                    val posted = ComplianceNotificationHelper.postContractExpiryNotification(
                        context = applicationContext,
                        alert = alert,
                        isTestPreview = false
                    )
                    if (posted) {
                        newlySentKeys += key
                    }
                }
            }
        }

        if (newlySentKeys.isNotEmpty()) {
            prefsRepo.markNotifiedKeys(newlySentKeys)
        }
        return Result.success()
    }
}

object DeadlineReminderScheduler {

    private const val UNIQUE_PERIODIC_WORK_NAME = "vietnam_tax_bhxh_deadline_reminders"

    fun syncSchedule(context: Context, settings: ReminderSettings) {
        ComplianceNotificationHelper.ensureNotificationChannels(context)
        val workManager = WorkManager.getInstance(context)
        if (!settings.notificationsEnabled) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
            return
        }

        val initialDelayMinutes = computeDelayMinutesToHour(settings.reminderHour)
        val request = PeriodicWorkRequestBuilder<DeadlineReminderWorker>(12, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateCheck(context: Context) {
        ComplianceNotificationHelper.ensureNotificationChannels(context)
        val oneTime = OneTimeWorkRequestBuilder<DeadlineReminderWorker>().build()
        WorkManager.getInstance(context).enqueue(oneTime)
    }

    private fun computeDelayMinutesToHour(targetHour: Int): Long {
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, targetHour.coerceIn(6, 21))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val diffMs = (next.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
        return TimeUnit.MILLISECONDS.toMinutes(diffMs)
    }
}
