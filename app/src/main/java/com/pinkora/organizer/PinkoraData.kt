package com.pinkora.organizer

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val amount: Long,
    val dateMillis: Long,
    val category: String,
    val sourceOrMethod: String,
    val note: String
)

@Entity(tableName = "category_budgets")
data class CategoryBudgetEntity(
    @PrimaryKey val category: String,
    val monthlyLimit: Long
)

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val dateMillis: Long,
    val startHourMinute: String,
    val endHourMinute: String,
    val category: String,
    val reminderEnabled: Boolean = true,
    val isCompleted: Boolean = false
)

@Entity(tableName = "todos")
data class TodoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val deadlineMillis: Long,
    val priority: String,
    val category: String,
    val isCompleted: Boolean = false,
    val createdDateMillis: Long
)

@Entity(tableName = "bill_reminders")
data class BillReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Long,
    val dueDayOfMonth: Int,
    val isPaidThisMonth: Boolean = false
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Long,
    val currentAmount: Long,
    val deadlineMillis: Long
)

@Entity(tableName = "savings_history")
data class SavingsHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val amountChange: Long,
    val dateMillis: Long,
    val note: String
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "Cantik",
    val photoUri: String? = null,
    val currencyCode: String = "IDR",
    val monthlyBudget: Long = 1_000_000L,
    val use24HourFormat: Boolean = true,
    val softAccentTheme: Boolean = false,
    val notifySchedule: Boolean = true,
    val notifyTodo: Boolean = true,
    val notifyBills: Boolean = true,
    val notifyDailyLimit: Boolean = true,
    val notifyBudgetAlert: Boolean = true,
    val notifySavings: Boolean = true
)

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM transactions")
    suspend fun getAllOnce(): List<TransactionEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tx: TransactionEntity)
    @Delete
    suspend fun delete(tx: TransactionEntity)
    @Query("DELETE FROM transactions")
    suspend fun clearAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM category_budgets")
    fun observeCategoryBudgets(): Flow<List<CategoryBudgetEntity>>
    @Query("SELECT * FROM category_budgets")
    suspend fun getAllOnce(): List<CategoryBudgetEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategoryBudget(item: CategoryBudgetEntity)
    @Query("DELETE FROM category_budgets")
    suspend fun clearAll()
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules ORDER BY dateMillis ASC, startHourMinute ASC")
    fun observeAll(): Flow<List<ScheduleEntity>>
    @Query("SELECT * FROM schedules")
    suspend fun getAllOnce(): List<ScheduleEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ScheduleEntity)
    @Delete
    suspend fun delete(item: ScheduleEntity)
    @Query("DELETE FROM schedules")
    suspend fun clearAll()
}

@Dao
interface TodoDao {
    @Query("SELECT * FROM todos ORDER BY isCompleted ASC, deadlineMillis ASC")
    fun observeAll(): Flow<List<TodoEntity>>
    @Query("SELECT * FROM todos")
    suspend fun getAllOnce(): List<TodoEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TodoEntity)
    @Delete
    suspend fun delete(item: TodoEntity)
    @Query("DELETE FROM todos")
    suspend fun clearAll()
}

@Dao
interface BillDao {
    @Query("SELECT * FROM bill_reminders ORDER BY dueDayOfMonth ASC")
    fun observeAll(): Flow<List<BillReminderEntity>>
    @Query("SELECT * FROM bill_reminders")
    suspend fun getAllOnce(): List<BillReminderEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: BillReminderEntity)
    @Delete
    suspend fun delete(item: BillReminderEntity)
    @Query("DELETE FROM bill_reminders")
    suspend fun clearAll()
}

@Dao
interface SavingsDao {
    @Query("SELECT * FROM savings_goals ORDER BY deadlineMillis ASC")
    fun observeGoals(): Flow<List<SavingsGoalEntity>>
    @Query("SELECT * FROM savings_history ORDER BY dateMillis DESC")
    fun observeHistory(): Flow<List<SavingsHistoryEntity>>
    @Query("SELECT * FROM savings_goals")
    suspend fun getGoalsOnce(): List<SavingsGoalEntity>
    @Query("SELECT * FROM savings_history")
    suspend fun getHistoryOnce(): List<SavingsHistoryEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(goal: SavingsGoalEntity): Long
    @Delete
    suspend fun deleteGoal(goal: SavingsGoalEntity)
    @Insert
    suspend fun insertHistory(history: SavingsHistoryEntity)
    @Query("DELETE FROM savings_goals")
    suspend fun clearGoals()
    @Query("DELETE FROM savings_history")
    suspend fun clearHistory()
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>
    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfileOnce(): UserProfileEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)
}

@Database(
    entities = [
        TransactionEntity::class,
        CategoryBudgetEntity::class,
        ScheduleEntity::class,
        TodoEntity::class,
        BillReminderEntity::class,
        SavingsGoalEntity::class,
        SavingsHistoryEntity::class,
        UserProfileEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PinkoraDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun todoDao(): TodoDao
    abstract fun billDao(): BillDao
    abstract fun savingsDao(): SavingsDao
    abstract fun profileDao(): ProfileDao

    companion object {
        @Volatile private var INSTANCE: PinkoraDatabase? = null
        fun getInstance(context: Context): PinkoraDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    PinkoraDatabase::class.java,
                    "pinkora_database.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
