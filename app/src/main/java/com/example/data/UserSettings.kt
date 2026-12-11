package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_settings")
data class UserSettings(
    @PrimaryKey
    val id: Int = 1,
    val dailyGoalGlasses: Int = 8,
    val glassSizeMl: Int = 250,
    val userName: String = "Setti",
    val reminderEnabled: Boolean = true,
    val reminderIntervalMinutes: Int = 120,
    val onboardingCompleted: Boolean = false,
    val quietHoursStart: Int = 21, // 9 PM
    val quietHoursEnd: Int = 9, // 9 AM
    val emergencyContactPhone: String = "" // Pour notifications SMS
) {
    val totalGoalMl: Int
        get() = dailyGoalGlasses * glassSizeMl

    val totalGoalLiters: Float
        get() = totalGoalMl / 1000f

    /**
     * Computes the hydration goal completion percentage (0 - 100).
     */
    fun getProgressPercentage(consumedMl: Int): Int {
        if (totalGoalMl <= 0) return 0
        return ((consumedMl.toFloat() / totalGoalMl) * 100).toInt().coerceIn(0, 100)
    }

    /**
     * Calculates remaining milliliters required to meet the daily goal.
     */
    fun getRemainingMl(consumedMl: Int): Int {
        return (totalGoalMl - consumedMl).coerceAtLeast(0)
    }

    /**
     * Calculates how many glasses (capped at [dailyGoalGlasses]) have been consumed.
     */
    fun getGlassesDrunkCount(consumedMl: Int): Int {
        if (glassSizeMl <= 0 || consumedMl <= 0 || dailyGoalGlasses <= 0) return 0
        return (consumedMl / glassSizeMl).coerceAtMost(dailyGoalGlasses)
    }

    /**
     * Determines whether the given hour of the day (0..23) falls within quiet hours.
     * Handles intervals that span across midnight (e.g. 21h to 9h) or within the same day.
     */
    fun isInQuietHours(hour: Int): Boolean {
        if (hour !in 0..23) return false
        if (quietHoursStart == quietHoursEnd) return false
        return if (quietHoursStart > quietHoursEnd) {
            // Span across midnight (e.g. 21h to 9h)
            hour >= quietHoursStart || hour < quietHoursEnd
        } else {
            // Same day range (e.g. 1h to 6h)
            hour in quietHoursStart until quietHoursEnd
        }
    }

    /**
     * Returns the number of whole hours remaining until quiet hours end,
     * or null if [currentHour] is outside quiet hours.
     */
    fun hoursUntilQuietHoursEnd(currentHour: Int): Int? {
        if (!isInQuietHours(currentHour)) return null
        return if (currentHour < quietHoursEnd) {
            quietHoursEnd - currentHour
        } else {
            (24 - currentHour) + quietHoursEnd
        }
    }

    /**
     * Returns a sanitized copy with all numeric bounds and text fields normalized.
     */
    fun sanitized(): UserSettings {
        return copy(
            dailyGoalGlasses = dailyGoalGlasses.coerceIn(1, 25),
            glassSizeMl = glassSizeMl.coerceIn(50, 1000),
            userName = userName.trim().ifBlank { "Setti" },
            reminderIntervalMinutes = reminderIntervalMinutes.coerceAtLeast(15),
            quietHoursStart = quietHoursStart.coerceIn(0, 23),
            quietHoursEnd = quietHoursEnd.coerceIn(0, 23),
            emergencyContactPhone = emergencyContactPhone.trim()
        )
    }

    /**
     * Extracts the subset of settings that govern background reminder and safety schedules.
     */
    fun toReminderScheduleConfig(): ReminderScheduleConfig {
        val clean = sanitized()
        return ReminderScheduleConfig(
            reminderEnabled = clean.reminderEnabled,
            reminderIntervalMinutes = clean.reminderIntervalMinutes,
            emergencyContactPhone = clean.emergencyContactPhone
        )
    }
}

/**
 * Comparable configuration snapshot used to avoid resetting active WorkManager timers
 * when unrelated profile or goal fields change.
 */
data class ReminderScheduleConfig(
    val reminderEnabled: Boolean,
    val reminderIntervalMinutes: Int,
    val emergencyContactPhone: String
)
