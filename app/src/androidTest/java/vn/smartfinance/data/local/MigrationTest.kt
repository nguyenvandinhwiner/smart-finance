package vn.smartfinance.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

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

    @Test
    fun migrate2To3_addsPriceColumnsWithNulls() {
        helper.createDatabase(DB, 2).use { db ->
            db.execSQL("INSERT INTO profiles (id, name, currency, purpose, createdAt) VALUES (1, 'Test', 'VND', 'PERSONAL', 0)")
            db.execSQL(
                "INSERT INTO investments (profileId, assetClass, name, quantityMicros, unitPrice, costBasis, interestRateBps, " +
                    "startAt, termMonths, note, updatedAt) VALUES (1, 'STOCK', 'FPT', 1000000, 95000, 90000, 0, 0, 0, NULL, 0)",
            )
        }
        helper.runMigrationsAndValidate(DB, 3, true).use { db ->
            db.query("SELECT name, unitPrice, symbol, priceAt FROM investments").use { c ->
                c.moveToFirst()
                assertEquals("FPT", c.getString(0))
                assertEquals(95000L, c.getLong(1))
                assertEquals(true, c.isNull(2) && c.isNull(3))
            }
        }
    }

    @Test
    fun migrate4To5_addsInvestmentSnapshots() {
        helper.createDatabase(DB, 4).use { db ->
            db.execSQL("INSERT INTO profiles (id, name, currency, purpose, createdAt) VALUES (1, 'Test', 'VND', 'PERSONAL', 0)")
        }
        helper.runMigrationsAndValidate(DB, 5, true).use { db ->
            db.execSQL("INSERT INTO investment_snapshots (profileId, month, value, costBasis, capturedAt) VALUES (1, 202612, 70690000, 92850000, 0)")
            db.execSQL("INSERT OR REPLACE INTO investment_snapshots (profileId, month, value, costBasis, capturedAt) VALUES (1, 202612, 71000000, 92850000, 1)")
            db.query("SELECT COUNT(*), MAX(value) FROM investment_snapshots").use { c ->
                c.moveToFirst(); assertEquals(1, c.getInt(0)); assertEquals(71000000L, c.getLong(1))
            }
        }
    }

    @Test
    fun migrate5To6_addsSheetSyncQueueIgnoringDuplicateIds() {
        helper.createDatabase(DB, 5).close()
        helper.runMigrationsAndValidate(DB, 6, true).use { db ->
            val insert = "INSERT OR IGNORE INTO sheet_sync_queue (id, profileId, timestamp, formattedTime, bankCode, direction, " +
                "amount, description, category, rawText, syncStatus, retryCount) VALUES ('h1', 1, 0, '', 'MBB', 'Chi', 50000, '', '', '', 'PENDING', 0)"
            db.execSQL(insert)
            db.execSQL(insert)
            db.query("SELECT COUNT(*) FROM sheet_sync_queue").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        }
    }

    @Test
    fun migrate3To4_addsAttachmentsAndMovesInvestmentSavingsToAccounts() {
        val start = LocalDate.of(2026, 1, 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        helper.createDatabase(DB, 3).use { db ->
            db.execSQL("INSERT INTO profiles (id, name, currency, purpose, createdAt) VALUES (1, 'Test', 'VND', 'PERSONAL', 0)")
            db.execSQL(
                "INSERT INTO accounts (id, profileId, name, type, initialBalance, currency, archived, sortOrder) " +
                    "VALUES (1, 1, 'Sổ VCB', 'SAVING', 0, 'VND', 0, 0)",
            )
            db.execSQL(
                "INSERT INTO investments (profileId, assetClass, name, quantityMicros, unitPrice, costBasis, interestRateBps, " +
                    "startAt, termMonths, note, updatedAt) VALUES (1, 'SAVING', 'Sổ VCB', 0, 0, 100000000, 600, $start, 12, NULL, 0)",
            )
            db.execSQL(
                "INSERT INTO investments (profileId, assetClass, name, quantityMicros, unitPrice, costBasis, interestRateBps, " +
                    "startAt, termMonths, note, updatedAt) VALUES (1, 'STOCK', 'FPT', 1000000, 95000, 90000, 0, 0, 0, NULL, 0)",
            )
        }
        val today = LocalDate.of(2027, 1, 1)
        helper.runMigrationsAndValidate(DB, 4, true, Migration3To4 { today }).use { db ->
            db.query("SELECT assetClass FROM investments").use { c -> c.moveToFirst(); assertEquals(1, c.count); assertEquals("STOCK", c.getString(0)) }
            db.query("SELECT name, initialBalance, interestRateBps, termMonths FROM accounts WHERE id <> 1").use { c ->
                c.moveToFirst()
                assertEquals("Sổ VCB (2)", c.getString(0))
                assertEquals(106_000_000L, c.getLong(1))
                assertEquals(600, c.getInt(2))
                assertEquals(12, c.getInt(3))
            }
            db.query("SELECT COUNT(*) FROM transaction_attachments").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        }
    }

    private companion object {
        const val DB = "migration-test"
    }
}
