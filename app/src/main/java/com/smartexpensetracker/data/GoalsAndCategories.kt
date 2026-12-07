package com.smartexpensetracker.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

/**
 * A spending goal: a limit for one category that resets daily, weekly or monthly. Stored in the
 * database since version 6 (before, in SharedPreferences "pennywise_analytics_goals").
 */
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: String,
    val category: String,
    val amount: Double,
    val cadence: String
)

/** A category the user added, with its icon (a key from the icon choices) and colour (ARGB). */
@Entity(tableName = "custom_categories")
data class CustomCategoryEntity(
    @PrimaryKey val name: String,
    val icon: String,
    val color: Long
)

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY category, cadence")
    fun observe(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals")
    suspend fun getAll(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(goal: GoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(goals: List<GoalEntity>)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM goals")
    suspend fun deleteAll()
}

@Dao
interface CustomCategoryDao {
    @Query("SELECT * FROM custom_categories ORDER BY name COLLATE NOCASE")
    fun observe(): Flow<List<CustomCategoryEntity>>

    @Query("SELECT * FROM custom_categories")
    suspend fun getAll(): List<CustomCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: CustomCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CustomCategoryEntity>)

    @Query("DELETE FROM custom_categories WHERE name = :name")
    suspend fun delete(name: String)

    @Query("DELETE FROM custom_categories")
    suspend fun deleteAll()
}

/** Reads goals saved by versions before 6 (a JSON array in SharedPreferences). Bad entries are skipped. */
object LegacyGoals {
    const val PREFS = "pennywise_analytics_goals"
    const val KEY = "goals_json"

    fun parse(raw: String?): List<GoalEntity> = try {
        val array = JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val amount = o.optDouble("amount", 0.0)
            if (amount.isNaN() || amount <= 0.0) null else GoalEntity(
                id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                category = o.optString("category", "Other"),
                amount = amount,
                cadence = o.optString("cadence", "Monthly")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}
