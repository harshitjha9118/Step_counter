package com.example.domain

/**
 * Snapshot of the persisted sensor tracking state used to accurately compute daily steps
 * across midnight rollovers and device reboots using Android's cumulative TYPE_STEP_COUNTER.
 */
data class SensorTrackingState(
    val activeDate: String = "",
    val lastRawSensorValue: Long = -1L,
    val accumulatedStepsToday: Long = 0L,
    val walkingDurationMsToday: Long = 0L,
    val lastStepEventTimestampMs: Long = 0L,
    val rebootPending: Boolean = false,
    val goalNotifiedDate: String = ""
)

data class ArchivedDayRecord(
    val date: String,
    val steps: Long,
    val durationSeconds: Long
)

data class StepUpdateResult(
    val newState: SensorTrackingState,
    val archivedPreviousDay: ArchivedDayRecord? = null,
    val stepDelta: Long = 0L
)

/**
 * Pure, deterministic state machine for Android TYPE_STEP_COUNTER hardware readings.
 *
 * Handles:
 * 1. First-launch baseline calibration (ignores pre-install cumulative boot steps).
 * 2. Normal monotonic increments from hardware sensor hub.
 * 3. Device reboot recovery (both explicit BOOT_COMPLETED and implicit rawValue < lastRawSensorValue).
 * 4. Automatic midnight day rollover while archiving the previous day's exact totals.
 */
object StepCalculationEngine {

    private const val MIDNIGHT_BRIDGE_WINDOW_MS = 60_000L

    fun onDeviceRebooted(currentState: SensorTrackingState, todayDate: String): StepUpdateResult {
        if (currentState.activeDate.isBlank()) {
            return StepUpdateResult(
                newState = currentState.copy(
                    activeDate = todayDate,
                    lastRawSensorValue = 0L,
                    rebootPending = true
                )
            )
        }

        return if (currentState.activeDate != todayDate) {
            val archived = ArchivedDayRecord(
                date = currentState.activeDate,
                steps = currentState.accumulatedStepsToday,
                durationSeconds = currentState.walkingDurationMsToday / 1000L
            )
            StepUpdateResult(
                newState = SensorTrackingState(
                    activeDate = todayDate,
                    lastRawSensorValue = 0L,
                    accumulatedStepsToday = 0L,
                    walkingDurationMsToday = 0L,
                    lastStepEventTimestampMs = 0L,
                    rebootPending = true,
                    goalNotifiedDate = currentState.goalNotifiedDate
                ),
                archivedPreviousDay = archived
            )
        } else {
            // Same day after reboot: keep today's accumulated steps, reset raw baseline to 0
            StepUpdateResult(
                newState = currentState.copy(
                    lastRawSensorValue = 0L,
                    rebootPending = true
                )
            )
        }
    }

    /**
     * Handles an explicit calendar rollover (e.g., ACTION_DATE_CHANGED at 00:00 or app opening on a new day).
     */
    fun onDateRolloverCheck(
        currentState: SensorTrackingState,
        todayDate: String
    ): StepUpdateResult {
        if (currentState.activeDate.isBlank()) {
            return StepUpdateResult(
                newState = currentState.copy(activeDate = todayDate)
            )
        }
        if (currentState.activeDate == todayDate) {
            return StepUpdateResult(newState = currentState)
        }

        val archived = ArchivedDayRecord(
            date = currentState.activeDate,
            steps = currentState.accumulatedStepsToday,
            durationSeconds = currentState.walkingDurationMsToday / 1000L
        )
        return StepUpdateResult(
            newState = currentState.copy(
                activeDate = todayDate,
                accumulatedStepsToday = 0L,
                walkingDurationMsToday = 0L,
                lastStepEventTimestampMs = 0L
            ),
            archivedPreviousDay = archived
        )
    }

    /**
     * Processes a genuine hardware TYPE_STEP_COUNTER reading (cumulative steps since device boot).
     */
    fun onHardwareSensorReading(
        currentState: SensorTrackingState,
        rawCumulativeSteps: Long,
        nowMs: Long,
        todayDate: String
    ): StepUpdateResult {
        val safeRaw = rawCumulativeSteps.coerceAtLeast(0L)

        // 1. First-ever reading (fresh install or after user cleared data)
        if (currentState.activeDate.isBlank() || currentState.lastRawSensorValue < 0L) {
            return StepUpdateResult(
                newState = currentState.copy(
                    activeDate = todayDate,
                    lastRawSensorValue = safeRaw,
                    accumulatedStepsToday = currentState.accumulatedStepsToday.coerceAtLeast(0L),
                    rebootPending = false
                ),
                stepDelta = 0L
            )
        }

        // 2. Date changed since last event -> archive previous day and roll over cleanly
        if (currentState.activeDate != todayDate) {
            val archived = ArchivedDayRecord(
                date = currentState.activeDate,
                steps = currentState.accumulatedStepsToday,
                durationSeconds = currentState.walkingDurationMsToday / 1000L
            )

            val isImmediateMidnightBridge =
                currentState.lastStepEventTimestampMs > 0L &&
                    (nowMs - currentState.lastStepEventTimestampMs) in 1..MIDNIGHT_BRIDGE_WINDOW_MS

            val bridgedDelta = when {
                currentState.rebootPending -> safeRaw
                safeRaw < currentState.lastRawSensorValue -> safeRaw
                isImmediateMidnightBridge -> (safeRaw - currentState.lastRawSensorValue).coerceAtLeast(0L)
                else -> 0L
            }

            val durationAddMs = if (bridgedDelta > 0L) {
                FitnessCalculator.calculateDurationIncrementMs(
                    stepDelta = bridgedDelta,
                    lastEventTimestampMs = if (isImmediateMidnightBridge) currentState.lastStepEventTimestampMs else 0L,
                    nowMs = nowMs
                )
            } else {
                0L
            }

            return StepUpdateResult(
                newState = SensorTrackingState(
                    activeDate = todayDate,
                    lastRawSensorValue = safeRaw,
                    accumulatedStepsToday = bridgedDelta,
                    walkingDurationMsToday = durationAddMs,
                    lastStepEventTimestampMs = if (bridgedDelta > 0L) nowMs else 0L,
                    rebootPending = false,
                    goalNotifiedDate = currentState.goalNotifiedDate
                ),
                archivedPreviousDay = archived,
                stepDelta = bridgedDelta
            )
        }

        // 3. Same day: compute delta while gracefully handling device reboots
        val delta = when {
            currentState.rebootPending -> safeRaw
            safeRaw < currentState.lastRawSensorValue -> {
                // Hardware counter dropped below previous value -> phone restarted without boot hook
                safeRaw
            }
            else -> safeRaw - currentState.lastRawSensorValue
        }

        if (delta <= 0L) {
            return StepUpdateResult(
                newState = currentState.copy(
                    lastRawSensorValue = safeRaw,
                    rebootPending = false
                ),
                stepDelta = 0L
            )
        }

        val durationAddMs = FitnessCalculator.calculateDurationIncrementMs(
            stepDelta = delta,
            lastEventTimestampMs = currentState.lastStepEventTimestampMs,
            nowMs = nowMs
        )

        return StepUpdateResult(
            newState = currentState.copy(
                lastRawSensorValue = safeRaw,
                accumulatedStepsToday = currentState.accumulatedStepsToday + delta,
                walkingDurationMsToday = currentState.walkingDurationMsToday + durationAddMs,
                lastStepEventTimestampMs = nowMs,
                rebootPending = false
            ),
            stepDelta = delta
        )
    }

    /**
     * Processes direct step increments from TYPE_STEP_DETECTOR or Accelerometer fallback
     * strictly when TYPE_STEP_COUNTER is unavailable on the device.
     */
    fun onDirectStepDelta(
        currentState: SensorTrackingState,
        stepDelta: Long,
        nowMs: Long,
        todayDate: String
    ): StepUpdateResult {
        if (stepDelta <= 0L) {
            return StepUpdateResult(newState = currentState, stepDelta = 0L)
        }

        if (currentState.activeDate.isBlank()) {
            val durationAddMs = FitnessCalculator.calculateDurationIncrementMs(
                stepDelta = stepDelta,
                lastEventTimestampMs = 0L,
                nowMs = nowMs
            )
            return StepUpdateResult(
                newState = currentState.copy(
                    activeDate = todayDate,
                    accumulatedStepsToday = stepDelta,
                    walkingDurationMsToday = durationAddMs,
                    lastStepEventTimestampMs = nowMs
                ),
                stepDelta = stepDelta
            )
        }

        if (currentState.activeDate != todayDate) {
            val archived = ArchivedDayRecord(
                date = currentState.activeDate,
                steps = currentState.accumulatedStepsToday,
                durationSeconds = currentState.walkingDurationMsToday / 1000L
            )
            val durationAddMs = FitnessCalculator.calculateDurationIncrementMs(
                stepDelta = stepDelta,
                lastEventTimestampMs = 0L,
                nowMs = nowMs
            )
            return StepUpdateResult(
                newState = SensorTrackingState(
                    activeDate = todayDate,
                    lastRawSensorValue = currentState.lastRawSensorValue,
                    accumulatedStepsToday = stepDelta,
                    walkingDurationMsToday = durationAddMs,
                    lastStepEventTimestampMs = nowMs,
                    rebootPending = false,
                    goalNotifiedDate = currentState.goalNotifiedDate
                ),
                archivedPreviousDay = archived,
                stepDelta = stepDelta
            )
        }

        val durationAddMs = FitnessCalculator.calculateDurationIncrementMs(
            stepDelta = stepDelta,
            lastEventTimestampMs = currentState.lastStepEventTimestampMs,
            nowMs = nowMs
        )

        return StepUpdateResult(
            newState = currentState.copy(
                accumulatedStepsToday = currentState.accumulatedStepsToday + stepDelta,
                walkingDurationMsToday = currentState.walkingDurationMsToday + durationAddMs,
                lastStepEventTimestampMs = nowMs
            ),
            stepDelta = stepDelta
        )
    }
}
