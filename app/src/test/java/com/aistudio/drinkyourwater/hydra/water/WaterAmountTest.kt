package com.aistudio.drinkyourwater.hydra.water

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aistudio.drinkyourwater.hydra.data.db.AppDatabase
import com.aistudio.drinkyourwater.hydra.data.model.CompletionLog
import com.aistudio.drinkyourwater.hydra.data.model.UserProfile
import com.aistudio.drinkyourwater.hydra.data.repository.WaterRepository
import com.aistudio.drinkyourwater.hydra.data.stats.HabitStats
import java.io.File
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WaterAmountTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val migrationDbName = "migration-2-3-test.db"
    private var openDb: AppDatabase? = null

    @After
    fun tearDown() {
        openDb?.close()
        context.deleteDatabase(migrationDbName)
    }

    private fun inMemoryDb(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
            .also { openDb = it }

    // Units

    @Test fun `formatting`() {
        assertEquals("8 oz", VolumeUnit.OUNCES.format(VolumeUnit.ml(8)))
        assertEquals("48 oz", VolumeUnit.OUNCES.format(VolumeUnit.ml(8) * 6))
        assertEquals("250 ml", VolumeUnit.MILLILITERS.format(250))
        assertEquals("2 L", VolumeUnit.MILLILITERS.format(2000))
        assertEquals("1.5 L", VolumeUnit.MILLILITERS.format(1500))
    }

    @Test fun `same defaults as the iPhone app`() {
        assertEquals(237, VolumeUnit.OUNCES.defaultGlassMl)
        assertEquals(1893, VolumeUnit.OUNCES.defaultGoalMl)
        assertEquals(250, VolumeUnit.MILLILITERS.defaultGlassMl)
        assertEquals(2000, VolumeUnit.MILLILITERS.defaultGoalMl)
        assertEquals(VolumeUnit.OUNCES, VolumeUnit.localeDefault(Locale.US))
        assertEquals(VolumeUnit.MILLILITERS, VolumeUnit.localeDefault(Locale.UK))
    }

    @Test fun `unset water settings fall back to the unit's defaults`() {
        val profile = UserProfile(volumeUnit = "ml")
        assertEquals(VolumeUnit.MILLILITERS, profile.unit)
        assertEquals(250, profile.glassMl)
        assertEquals(2000, profile.goalMl)
        assertEquals(330, UserProfile(volumeUnit = "ml", glassSizeMl = 330).glassMl)
    }

    @Test fun `switching units snaps to tidy values`() {
        assertEquals(250, VolumeUnit.MILLILITERS.nearest(237, VolumeUnit.MILLILITERS.glassChoicesMl))
        assertEquals(2000, VolumeUnit.MILLILITERS.nearest(1893, VolumeUnit.MILLILITERS.goalChoicesMl))
        assertEquals("8 oz", VolumeUnit.OUNCES.format(VolumeUnit.OUNCES.nearest(250, VolumeUnit.OUNCES.glassChoicesMl)))
    }

    @Test fun `today's water total ignores other days and habit check-ins`() {
        val now = System.currentTimeMillis()
        val today = HabitStats.startOfDay(now)
        val logs = listOf(
            CompletionLog(reminderId = 1, reminderText = "a", completedAt = now, amountMl = 250),
            CompletionLog(reminderId = 1, reminderText = "b", completedAt = now, amountMl = 500),
            CompletionLog(reminderId = 9, reminderText = "vitamins", completedAt = now, amountMl = null),
            CompletionLog(reminderId = 1, reminderText = "c", completedAt = today - 1, amountMl = 330)
        )
        assertEquals(750, HabitStats.waterMlOn(today, logs))
    }

    // Confirming

    @Test fun `water check-in records the glass size, habits record nothing`() {
        val db = inMemoryDb()
        val repository = WaterRepository(db)
        runBlocking {
            repository.ensureInitialDataSeeded()
            repository.updateProfile(repository.getProfileOnce().copy(volumeUnit = "oz", glassSizeMl = 355))
            val habitId = repository.createFrameworkWithReminders("Vitamins", listOf("09:00 AM" to "Vitamins"), "cool-mint", "affirmations", "")
            val vitamins = repository.getRemindersForFrameworkOnce(habitId).first()

            assertTrue(CheckIns.confirm(context, repository, 1))
            assertTrue(CheckIns.confirm(context, repository, 2, amountMl = 473))
            assertTrue(CheckIns.confirm(context, repository, vitamins.id, amountMl = 250))
        }
        val logs = runBlocking { db.completionLogDao().getAllLogsOnce() }.associateBy { it.reminderId }
        assertEquals(355, logs.getValue(1).amountMl)
        assertEquals(473, logs.getValue(2).amountMl)
        assertNull(logs.values.first { it.reminderText == "Vitamins" }.amountMl)
    }

    @Test fun `a stale notification button can't confirm the same firing twice`() {
        val db = inMemoryDb()
        val repository = WaterRepository(db)
        val firedAt = System.currentTimeMillis() - 60_000L
        runBlocking {
            repository.ensureInitialDataSeeded()
            assertTrue(CheckIns.confirm(context, repository, 1, firingAt = firedAt))
            assertFalse(CheckIns.confirm(context, repository, 1, firingAt = firedAt))
        }
        assertEquals(1, runBlocking { db.completionLogDao().getAllLogsOnce() }.size)
    }

    // Upgrading from 1.0 (database version 2)

    @Test fun `migration 2 to 3 keeps history and adds empty water settings`() {
        val schema = JSONObject(
            File("schemas/com.aistudio.drinkyourwater.hydra.data.db.AppDatabase/2.json").readText()
        ).getJSONObject("database")
        val file = context.getDatabasePath(migrationDbName).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.insert("completion_logs", null, ContentValues().apply {
                put("id", 1); put("reminderId", 1); put("reminderText", "Morning")
                put("wasScheduledAt", 1000L); put("completedAt", 2000L); put("snoozeCount", 0)
            })
            old.insert("user_profiles", null, ContentValues().apply {
                put("id", 1); put("onboardingComplete", 1); put("motivationalStyle", "scripture")
                put("overlayTheme", "ice-teal"); put("notificationSound", "tone3"); put("isPremium", 0)
                put("streakCount", 0); put("bestStreak", 0); put("totalCompletions", 0)
            })
            old.version = 2
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, migrationDbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
            .also { openDb = it }

        val profile = runBlocking { db.userProfileDao().getUserProfileDirect() }!!
        assertTrue(profile.onboardingComplete)
        assertEquals("scripture", profile.motivationalStyle)
        assertEquals("tone3", profile.notificationSound)
        assertNull(profile.volumeUnit)
        assertNull(profile.glassSizeMl)
        assertFalse(profile.saveToHealth)
        val logs = runBlocking { db.completionLogDao().getAllLogsOnce() }
        assertEquals(1, logs.size)
        assertEquals("Morning", logs[0].reminderText)
        assertNull(logs[0].amountMl)
    }
}
