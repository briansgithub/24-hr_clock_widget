package com.example.a24_hr_clock.logic

import kotlinx.serialization.Serializable

@Serializable
data class ClockSettings(
    val showNumbers: Boolean = false,
    val showSleep: Boolean = false,
    val showEnergy: Boolean = false,
    val showSleepStages: Boolean = false,
    val showSunMoon: Boolean = true,
    val showHorizonBloom: Boolean = true,
    val showSleepDebtText: Boolean = false,
    val smallTopRight: Boolean = false,
    val showLifeCalendar: Boolean = false,
    val showCalendar: Boolean = true,
    val showTasks: Boolean = true,
    val showTotalBedtime: Boolean = true,
    val showAwakeMoments: Boolean = true,
    val showEnergyPct: Boolean = false,
    val normalizeEnergy: Boolean = false,
    val showManualWake: Boolean = true,
    val showBathyphase: Boolean = true,
    val showAcrophase: Boolean = true,
    val showWakeSunriseInfo: Boolean = false,
    val showTimezoneMap: Boolean = false,
    val showGrogginess: Boolean = false,
    val showWindDown: Boolean = false,
    val showBedtimeCountdown: Boolean = false
) {
    /** How many of the four sleep-group toggles (sleep, wind-down, grogginess, sleep stages) are on. */
    val sleepGroupOnCount: Int
        get() = listOf(showSleep, showWindDown, showGrogginess, showSleepStages).count { it }

    /** The group switch is on only when all four are on; a mix reads as off with a "n of 4" note. */
    val sleepGroupAllOn: Boolean get() = sleepGroupOnCount == 4

    val sleepGroupMixed: Boolean get() = sleepGroupOnCount in 1..3

    /** Master switch: sets all four sleep-group toggles at once. */
    fun withSleepGroup(on: Boolean): ClockSettings =
        copy(showSleep = on, showWindDown = on, showGrogginess = on, showSleepStages = on)
}

@Serializable
data class CalendarSettings(
    val enabledIds: Set<Long> = emptySet(),
    val initialized: Boolean = false
)

@Serializable
data class ModelSettings(
    val bedtimeGoal: Double = 9.75,
    val tauWake: Double = 23.0,
    val tauSleep: Double = 4.0,
    val tauInertia: Double = 1.5,
    val debtFactor: Double = 1.0,
    val circadianOffset: Double = 12.0,
    val useBathyphase: Boolean = true,
    val includeNaps: Boolean = true,
    val manualWakeTime: String = "09:00",
    val excludedDates: List<String> = emptyList(),
    val explicitDates: List<String> = emptyList(),
    val lastTodayDate: String = "",
    val userAge: Int = 31,
    val restingHR: Double = 55.0,
    val maxHR: Double = 189.0, // 220 - 31
    val isMale: Boolean = true,
    val hrvPeakPotential: Double = 71.0,
    val hrvMedicatedBase: Double = 30.0,
    val googleDriveUrl: String = DEFAULT_GOOGLE_DRIVE_WEB_APP_URL,
    val localBackupUri: String = "",
    val lastEmpiricalSync: Long = 0L,
    /** When true, use the generated production adaptive model instead of population defaults. */
    val usePersonalModel: Boolean = true,
    val personalModelId: String = EnergyCalculator.PRODUCTION_MODEL_ID,
    val baselineIntercept: Double = 37.30320553378204,
    val baselineSleepCoef: Double = 0.042489107249623334,
    val baselineDebtCoef: Double = 0.4463493452453248,
    val baselineEfficiencyCoef: Double = -0.8018439800808569,
    val circAmp: Double = 20.0,
    val circAmp2: Double = 3.2914687807723015,
    val circOffset: Double = 4.929056621498718
) {
    companion object {
        const val DEFAULT_GOOGLE_DRIVE_WEB_APP_URL =
            "https://script.google.com/macros/s/AKfycby_x-wS3XfqWZSLgmS69OUZDr30xp5KdcNuM3uH78A6hHMs4URCUm22tz48PXdp_bsi/exec"
    }
}
