package com.aistudio.drinkyourwater.hydra.health

import android.content.Context
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Volume
import java.time.Instant
import java.time.ZoneId

/**
 * Optional, write-only logging of confirmed water to Health Connect (Android's counterpart to
 * Apple Health). The app never reads health data. Health Connect needs Android 8 or later.
 */
object WaterHealthConnect {
    /** The only Health Connect permission the app asks for. */
    val WRITE_HYDRATION: String = HealthPermission.getWritePermission(HydrationRecord::class)
    val PERMISSIONS: Set<String> = setOf(WRITE_HYDRATION)

    fun isAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    suspend fun hasPermission(context: Context): Boolean {
        if (!isAvailable(context)) return false
        return runCatching {
            HealthConnectClient.getOrCreate(context).permissionController
                .getGrantedPermissions().contains(WRITE_HYDRATION)
        }.getOrDefault(false)
    }

    /**
     * Saves [ml] of water ending at [completedAt]. [logId] makes the entry idempotent: saving
     * the same check-in twice replaces it instead of adding a duplicate.
     */
    suspend fun saveWater(context: Context, ml: Int, completedAt: Long, logId: Long) {
        if (ml <= 0 || !hasPermission(context)) return
        val end = Instant.ofEpochMilli(completedAt)
        val start = end.minusSeconds(60) // Hydration is an interval record; start must precede end.
        val zone = ZoneId.systemDefault().rules
        val record = HydrationRecord(
            startTime = start,
            startZoneOffset = zone.getOffset(start),
            endTime = end,
            endZoneOffset = zone.getOffset(end),
            volume = Volume.milliliters(ml.toDouble()),
            metadata = Metadata.manualEntry(clientRecordId = "dyw-checkin-$logId", clientRecordVersion = 1L)
        )
        runCatching { HealthConnectClient.getOrCreate(context).insertRecords(listOf(record)) }
    }
}
