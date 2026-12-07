package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.ReminderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.complianceReminderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "compliance_reminders_prefs"
)

class ReminderPreferencesRepository(private val context: Context) {

    private object Keys {
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val REMIND_SOCIAL_INSURANCE = booleanPreferencesKey("remind_social_insurance")
        val REMIND_TAX_QUARTERLY = booleanPreferencesKey("remind_tax_quarterly")
        val REMIND_TAX_MONTHLY = booleanPreferencesKey("remind_tax_monthly")
        val REMIND_TAX_ANNUAL = booleanPreferencesKey("remind_tax_annual")
        val REMIND_LABOR_REPORT = booleanPreferencesKey("remind_labor_report")
        val REMIND_OVERDUE_RECEIVABLE = booleanPreferencesKey("remind_overdue_receivable")
        val REMIND_OVERDUE_PAYABLE = booleanPreferencesKey("remind_overdue_payable")
        val REMIND_CONTRACT_EXPIRY = booleanPreferencesKey("remind_contract_expiry")
        val CONTRACT_LEAD_DAYS_BEFORE = intPreferencesKey("contract_lead_days_before")
        val DEBT_LEAD_DAYS_BEFORE = intPreferencesKey("debt_lead_days_before")
        val LEAD_DAYS_BEFORE = intPreferencesKey("lead_days_before")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val COMPLETED_DEADLINE_IDS = stringSetPreferencesKey("completed_deadline_ids")
        val NOTIFIED_KEYS = stringSetPreferencesKey("notified_keys")
        val CACHED_DEBT_SCHEDULE_JSON = stringPreferencesKey("cached_debt_schedule_json")
        val CACHED_CONTRACT_SCHEDULE_JSON = stringPreferencesKey("cached_contract_schedule_json")
    }

    val settingsFlow: Flow<ReminderSettings> = context.complianceReminderDataStore.data.map { prefs ->
        mapToSettings(prefs)
    }

    suspend fun readSettingsOnce(): ReminderSettings {
        val prefs = context.complianceReminderDataStore.data.first()
        return mapToSettings(prefs)
    }

    suspend fun updateSettings(transform: (ReminderSettings) -> ReminderSettings): ReminderSettings {
        var updated = ReminderSettings()
        context.complianceReminderDataStore.edit { prefs ->
            val current = mapToSettings(prefs)
            updated = transform(current)
            prefs[Keys.NOTIFICATIONS_ENABLED] = updated.notificationsEnabled
            prefs[Keys.REMIND_SOCIAL_INSURANCE] = updated.remindSocialInsurance
            prefs[Keys.REMIND_TAX_QUARTERLY] = updated.remindTaxQuarterly
            prefs[Keys.REMIND_TAX_MONTHLY] = updated.remindTaxMonthly
            prefs[Keys.REMIND_TAX_ANNUAL] = updated.remindTaxAnnual
            prefs[Keys.REMIND_LABOR_REPORT] = updated.remindLaborReport
            prefs[Keys.REMIND_OVERDUE_RECEIVABLE] = updated.remindOverdueReceivable
            prefs[Keys.REMIND_OVERDUE_PAYABLE] = updated.remindOverduePayable
            prefs[Keys.REMIND_CONTRACT_EXPIRY] = updated.remindContractExpiry
            prefs[Keys.CONTRACT_LEAD_DAYS_BEFORE] = updated.contractLeadDaysBefore.coerceIn(1, 90)
            prefs[Keys.DEBT_LEAD_DAYS_BEFORE] = updated.debtLeadDaysBefore.coerceIn(1, 14)
            prefs[Keys.LEAD_DAYS_BEFORE] = updated.leadDaysBefore.coerceIn(1, 14)
            prefs[Keys.REMINDER_HOUR] = updated.reminderHour.coerceIn(6, 21)
            prefs[Keys.COMPLETED_DEADLINE_IDS] = updated.completedDeadlineIds
        }
        return updated
    }

    suspend fun toggleDeadlineCompleted(deadlineId: String): ReminderSettings =
        updateSettings { current ->
            val nextSet = if (deadlineId in current.completedDeadlineIds) {
                current.completedDeadlineIds - deadlineId
            } else {
                current.completedDeadlineIds + deadlineId
            }
            current.copy(completedDeadlineIds = nextSet)
        }

    suspend fun readNotifiedKeys(): Set<String> {
        val prefs = context.complianceReminderDataStore.data.first()
        return prefs[Keys.NOTIFIED_KEYS] ?: emptySet()
    }

    suspend fun markNotifiedKeys(newKeys: Collection<String>) {
        if (newKeys.isEmpty()) return
        context.complianceReminderDataStore.edit { prefs ->
            val existing = prefs[Keys.NOTIFIED_KEYS] ?: emptySet()
            val merged = (existing + newKeys).toList().takeLast(120).toSet()
            prefs[Keys.NOTIFIED_KEYS] = merged
        }
    }

    suspend fun saveCachedDebtScheduleJson(json: String) {
        context.complianceReminderDataStore.edit { prefs ->
            prefs[Keys.CACHED_DEBT_SCHEDULE_JSON] = json
        }
    }

    suspend fun readCachedDebtScheduleJson(): String {
        val prefs = context.complianceReminderDataStore.data.first()
        return prefs[Keys.CACHED_DEBT_SCHEDULE_JSON].orEmpty()
    }

    suspend fun saveCachedContractScheduleJson(json: String) {
        context.complianceReminderDataStore.edit { prefs ->
            prefs[Keys.CACHED_CONTRACT_SCHEDULE_JSON] = json
        }
    }

    suspend fun readCachedContractScheduleJson(): String {
        val prefs = context.complianceReminderDataStore.data.first()
        return prefs[Keys.CACHED_CONTRACT_SCHEDULE_JSON].orEmpty()
    }

    private fun mapToSettings(prefs: Preferences): ReminderSettings =
        ReminderSettings(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            remindSocialInsurance = prefs[Keys.REMIND_SOCIAL_INSURANCE] ?: true,
            remindTaxQuarterly = prefs[Keys.REMIND_TAX_QUARTERLY] ?: true,
            remindTaxMonthly = prefs[Keys.REMIND_TAX_MONTHLY] ?: false,
            remindTaxAnnual = prefs[Keys.REMIND_TAX_ANNUAL] ?: true,
            remindLaborReport = prefs[Keys.REMIND_LABOR_REPORT] ?: true,
            remindOverdueReceivable = prefs[Keys.REMIND_OVERDUE_RECEIVABLE] ?: true,
            remindOverduePayable = prefs[Keys.REMIND_OVERDUE_PAYABLE] ?: true,
            remindContractExpiry = prefs[Keys.REMIND_CONTRACT_EXPIRY] ?: true,
            contractLeadDaysBefore = (prefs[Keys.CONTRACT_LEAD_DAYS_BEFORE] ?: 30).coerceIn(1, 90),
            debtLeadDaysBefore = (prefs[Keys.DEBT_LEAD_DAYS_BEFORE] ?: 3).coerceIn(1, 14),
            leadDaysBefore = (prefs[Keys.LEAD_DAYS_BEFORE] ?: 5).coerceIn(1, 14),
            reminderHour = (prefs[Keys.REMINDER_HOUR] ?: 8).coerceIn(6, 21),
            completedDeadlineIds = prefs[Keys.COMPLETED_DEADLINE_IDS] ?: emptySet()
        )
}
