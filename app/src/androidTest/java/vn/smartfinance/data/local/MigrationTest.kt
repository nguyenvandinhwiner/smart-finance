package vn.smartfinance.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Kiểm tra Migration Room trên thiết bị thật/máy ảo (CLAUDE.md §3). Chạy:
 * `gradlew installDebug installDebugAndroidTest` rồi
 * `adb shell am instrument -w vn.smartfinance.test/androidx.test.runner.AndroidJUnitRunner`
 * (KHÔNG dùng connectedAndroidTest: lệnh đó gỡ app và xoá dữ liệu trên máy).
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun migrate1To2_keepsDataAndAddsInvestments() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO profiles (id, name, currency, purpose, createdAt) VALUES (1, 'Test', 'VND', 'PERSONAL', 0)")
        }
        helper.runMigrationsAndValidate(DB, 2, true).use { db ->
            db.query("SELECT COUNT(*) FROM profiles").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.execSQL(
                "INSERT INTO investments (profileId, assetClass, name, quantityMicros, unitPrice, costBasis, interestRateBps, " +
                    "startAt, termMonths, note, updatedAt) VALUES (1, 'GOLD', 'SJC', 2000000, 8000000, 15000000, 0, 0, 0, NULL, 0)",
            )
            db.query("SELECT COUNT(*) FROM investments WHERE profileId = 1").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        }
    }

    private companion object {
        const val DB = "migration-test"
    }
}
