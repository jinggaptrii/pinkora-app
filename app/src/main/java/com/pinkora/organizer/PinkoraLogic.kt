package com.pinkora.organizer

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.*
import com.google.gson.Gson
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.OutputStreamWriter
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max

object Formatters {
    private val idLocale = Locale.Builder().setLanguage("id").setRegion("ID").build()
    private val symbols = DecimalFormatSymbols(idLocale).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val rupiahFormatter = DecimalFormat("#,###", symbols)

    fun formatCurrency(amount: Long, currencyCode: String = "IDR"): String {
        val prefix = when (currencyCode) {
            "USD" -> "$"
            "SGD" -> "S$"
            else -> "Rp"
        }
        val absText = rupiahFormatter.format(abs(amount))
        return if (amount < 0) "-$prefix$absText" else "$prefix$absText"
    }

    fun formatFullDateIndonesian(millis: Long): String {
        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        return date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", idLocale))
    }

    fun formatShortDateIndonesian(millis: Long): String {
        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        return date.format(DateTimeFormatter.ofPattern("d MMM yyyy", idLocale))
    }

    fun getGreetingByTime(hour: Int = LocalTime.now().hour): String = when (hour) {
        in 4..10 -> "Selamat Pagi ✨"
        in 11..14 -> "Selamat Siang 🌸"
        in 15..18 -> "Selamat Sore 🎀"
        else -> "Selamat Malam 🌙"
    }

    fun startOfDayMillis(date: LocalDate = LocalDate.now()): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

enum class BudgetStatus { SAFE, WARNING, OVER_BUDGET }

data class FinancialSummary(
    val currentBalance: Long,
    val monthlyIncome: Long,
    val monthlyExpense: Long,
    val monthlyBudget: Long,
    val remainingMonthlyBudget: Long,
    val budgetUsedPercent: Float,
    val remainingDaysInMonth: Int,
    val todayDailyLimit: Long,
    val todayExpense: Long,
    val todayRemainingLimit: Long,
    val carryOverSavingsHint: Long,
    val dailyStatus: BudgetStatus,
    val monthlyStatus: BudgetStatus,
    val recommendation: String
)

data class PurchaseSimulationResult(
    val purchaseAmount: Long,
    val isBudgetSafe: Boolean,
    val remainingBudgetAfter: Long,
    val affectsDailyLimit: Boolean,
    val remainingDailyAfter: Long,
    val recommendation: String
)

object FinanceCalculator {
    fun computeSummary(
        transactions: List<TransactionEntity>,
        monthlyBudget: Long,
        now: LocalDate = LocalDate.now()
    ): FinancialSummary {
        val zone = ZoneId.systemDefault()
        val startOfMonth = now.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfMonth = now.withDayOfMonth(now.lengthOfMonth()).atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli()
        val startOfToday = now.atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfToday = now.atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli()

        var totalIn = 0L; var totalOut = 0L
        var monthIn = 0L; var monthOut = 0L; var todayOut = 0L

        for (tx in transactions) {
            if (tx.type == "INCOME") {
                totalIn += tx.amount
                if (tx.dateMillis in startOfMonth..endOfMonth) monthIn += tx.amount
            } else {
                totalOut += tx.amount
                if (tx.dateMillis in startOfMonth..endOfMonth) monthOut += tx.amount
                if (tx.dateMillis in startOfToday..endOfToday) todayOut += tx.amount
            }
        }

        val currentBalance = totalIn - totalOut
        val remainingMonthlyBudget = monthlyBudget - monthOut
        val budgetUsedPercent = if (monthlyBudget > 0) (monthOut.toFloat() / monthlyBudget.toFloat()).coerceAtLeast(0f) else 0f
        val remainingDaysInMonth = (now.lengthOfMonth() - now.dayOfMonth + 1).coerceAtLeast(1)

        val remainingBeforeToday = monthlyBudget - (monthOut - todayOut)
        val todayDailyLimit = max(0L, remainingBeforeToday / remainingDaysInMonth)
        val idealBaseDaily = monthlyBudget / now.lengthOfMonth().coerceAtLeast(1)
        val carryOverHint = max(0L, todayDailyLimit - idealBaseDaily)
        val todayRemainingLimit = todayDailyLimit - todayOut

        val dailyStatus = when {
            todayOut > todayDailyLimit -> BudgetStatus.OVER_BUDGET
            todayDailyLimit > 0 && todayOut >= (todayDailyLimit * 0.8) -> BudgetStatus.WARNING
            else -> BudgetStatus.SAFE
        }
        val monthlyStatus = when {
            monthOut > monthlyBudget -> BudgetStatus.OVER_BUDGET
            monthlyBudget > 0 && monthOut >= (monthlyBudget * 0.85) -> BudgetStatus.WARNING
            else -> BudgetStatus.SAFE
        }

        val recommendation = when (dailyStatus) {
            BudgetStatus.OVER_BUDGET -> "Pengeluaran hari ini melewati batas. Tahan belanja non-esensial sampai besok ya 🎀"
            BudgetStatus.WARNING -> "Mendekati batas harian! Prioritaskan kebutuhan pokok agar sisa uang terakumulasi ke besok 🌸"
            BudgetStatus.SAFE -> "Keuanganmu hari ini aman terkendali. Sisa batas hari ini otomatis menambah jatah besok ✨"
        }

        return FinancialSummary(
            currentBalance, monthIn, monthOut, monthlyBudget, remainingMonthlyBudget,
            budgetUsedPercent, remainingDaysInMonth, todayDailyLimit, todayOut,
            todayRemainingLimit, carryOverHint, dailyStatus, monthlyStatus, recommendation
        )
    }

    fun simulatePurchase(summary: FinancialSummary, amount: Long): PurchaseSimulationResult {
        val remainingBudgetAfter = summary.remainingMonthlyBudget - amount
        val isBudgetSafe = remainingBudgetAfter >= 0
        val remainingDailyAfter = summary.todayRemainingLimit - amount
        val affectsDailyLimit = remainingDailyAfter < 0
        val rec = when {
            amount <= 0L -> "Masukkan nominal barang yang valid."
            !isBudgetSafe -> "Sebaiknya TUNDA pembelian ini. Anggaran bulanan akan minus."
            affectsDailyLimit -> "Melewati batas pengeluaran harian hari ini. Menunda akan menjaga jatah harianmu tetap aman."
            summary.monthlyBudget > 0 && remainingBudgetAfter < (summary.monthlyBudget * 0.15) ->
                "Aman secara teknis, tapi sisa anggaran bulananmu akan tinggal sedikit (<15%)."
            else -> "Aman dibeli! Anggaran bulanan dan batas harian tetap dalam status SAFE 🌸"
        }
        return PurchaseSimulationResult(amount, isBudgetSafe, remainingBudgetAfter, affectsDailyLimit, remainingDailyAfter, rec)
    }
}

object ReportExporter {
    fun exportToPdf(context: Context, uri: Uri, transactions: List<TransactionEntity>, currency: String): Result<Unit> = runCatching {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        var page = pdf.startPage(pageInfo)
        var canvas = page.canvas
        val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true }
        val bodyPaint = Paint().apply { textSize = 11f }
        var y = 50f
        canvas.drawText("PINKORA - Laporan Keuangan Pribadi", 40f, y, titlePaint)
        y += 28f
        transactions.forEachIndexed { idx, tx ->
            if (y > 790f) {
                pdf.finishPage(page)
                page = pdf.startPage(pageInfo)
                canvas = page.canvas
                y = 50f
            }
            val sign = if (tx.type == "INCOME") "+" else "-"
            val line = "${idx + 1}. ${Formatters.formatShortDateIndonesian(tx.dateMillis)} | ${tx.category} | $sign${Formatters.formatCurrency(tx.amount, currency)} | ${tx.note}"
            canvas.drawText(line.take(82), 40f, y, bodyPaint)
            y += 18f
        }
        pdf.finishPage(page)
        context.contentResolver.openOutputStream(uri)?.use { pdf.writeTo(it) }
        pdf.close()
    }

    fun exportToExcel(context: Context, uri: Uri, transactions: List<TransactionEntity>): Result<Unit> = runCatching {
        val xml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
            append("""<Worksheet ss:Name="Laporan PINKORA"><Table>""")
            append("<Row><Cell><Data ss:Type=\"String\">Tanggal</Data></Cell><Cell><Data ss:Type=\"String\">Tipe</Data></Cell><Cell><Data ss:Type=\"String\">Kategori</Data></Cell><Cell><Data ss:Type=\"String\">Nominal</Data></Cell><Cell><Data ss:Type=\"String\">Sumber/Metode</Data></Cell><Cell><Data ss:Type=\"String\">Catatan</Data></Cell></Row>")
            transactions.forEach { tx ->
                append("<Row>")
                append("<Cell><Data ss:Type=\"String\">${Formatters.formatShortDateIndonesian(tx.dateMillis)}</Data></Cell>")
                append("<Cell><Data ss:Type=\"String\">${tx.type}</Data></Cell>")
                append("<Cell><Data ss:Type=\"String\">${esc(tx.category)}</Data></Cell>")
                append("<Cell><Data ss:Type=\"Number\">${tx.amount}</Data></Cell>")
                append("<Cell><Data ss:Type=\"String\">${esc(tx.sourceOrMethod)}</Data></Cell>")
                append("<Cell><Data ss:Type=\"String\">${esc(tx.note)}</Data></Cell>")
                append("</Row>")
            }
            append("</Table></Worksheet></Workbook>")
        }
        context.contentResolver.openOutputStream(uri)?.use { OutputStreamWriter(it, Charsets.UTF_8).use { w -> w.write(xml) } }
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

data class PinkoraBackupPayload(
    val transactions: List<TransactionEntity>,
    val categoryBudgets: List<CategoryBudgetEntity>,
    val schedules: List<ScheduleEntity>,
    val todos: List<TodoEntity>,
    val bills: List<BillReminderEntity>,
    val savingsGoals: List<SavingsGoalEntity>,
    val savingsHistory: List<SavingsHistoryEntity>,
    val profile: UserProfileEntity?
)

object BackupManager {
    private val gson = Gson()
    suspend fun exportBackup(context: Context, uri: Uri, db: PinkoraDatabase): Result<Unit> = runCatching {
        val payload = PinkoraBackupPayload(
            db.transactionDao().getAllOnce(),
            db.budgetDao().getAllOnce(),
            db.scheduleDao().getAllOnce(),
            db.todoDao().getAllOnce(),
            db.billDao().getAllOnce(),
            db.savingsDao().getGoalsOnce(),
            db.savingsDao().getHistoryOnce(),
            db.profileDao().getProfileOnce()
        )
        context.contentResolver.openOutputStream(uri)?.use { it.write(gson.toJson(payload).toByteArray(Charsets.UTF_8)) }
    }

    suspend fun restoreBackup(context: Context, uri: Uri, db: PinkoraDatabase): Result<Unit> = runCatching {
        val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("File tidak ditemukan")
        val p = gson.fromJson(json, PinkoraBackupPayload::class.java)
        db.transactionDao().clearAll(); p.transactions.forEach { db.transactionDao().upsert(it) }
        db.budgetDao().clearAll(); p.categoryBudgets.forEach { db.budgetDao().upsertCategoryBudget(it) }
        db.scheduleDao().clearAll(); p.schedules.forEach { db.scheduleDao().upsert(it) }
        db.todoDao().clearAll(); p.todos.forEach { db.todoDao().upsert(it) }
        db.billDao().clearAll(); p.bills.forEach { db.billDao().upsert(it) }
        db.savingsDao().clearGoals(); db.savingsDao().clearHistory()
        p.savingsGoals.forEach { db.savingsDao().upsertGoal(it) }
        p.savingsHistory.forEach { db.savingsDao().insertHistory(it) }
        p.profile?.let { db.profileDao().upsert(it) }
    }
}

object NotificationHelper {
    const val CHANNEL_ID = "pinkora_reminders"
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "PINKORA Pengingat", NotificationManager.IMPORTANCE_DEFAULT)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }
    fun sendNotification(context: Context, id: Int, title: String, msg: String) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .setAutoCancel(true).build()
        NotificationManagerCompat.from(context).notify(id, n)
    }
    fun schedulePeriodicChecks(context: Context) {
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(4, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("pinkora_reminders", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val db = PinkoraDatabase.getInstance(applicationContext)
        val profile = db.profileDao().getProfileOnce() ?: return Result.success()
        val todayMillis = Formatters.startOfDayMillis()
        val todayDay = LocalDate.now().dayOfMonth

        if (profile.notifyDailyLimit || profile.notifyBudgetAlert) {
            val summary = FinanceCalculator.computeSummary(db.transactionDao().getAllOnce(), profile.monthlyBudget)
            if (profile.notifyDailyLimit && summary.dailyStatus != BudgetStatus.SAFE) {
                NotificationHelper.sendNotification(applicationContext, 101, "PINKORA Smart Limit 🎀",
                    "Status harian ${summary.dailyStatus.name}. Sisa batas: ${Formatters.formatCurrency(summary.todayRemainingLimit, profile.currencyCode)}")
            }
            if (profile.notifyBudgetAlert && summary.monthlyStatus != BudgetStatus.SAFE) {
                NotificationHelper.sendNotification(applicationContext, 102, "Peringatan Anggaran Bulanan 🌸",
                    "Sisa anggaran bulan ini: ${Formatters.formatCurrency(summary.remainingMonthlyBudget, profile.currencyCode)}")
            }
        }
        if (profile.notifyBills) {
            val due = db.billDao().getAllOnce().filter { !it.isPaidThisMonth && it.dueDayOfMonth in todayDay..(todayDay + 2) }
            if (due.isNotEmpty()) NotificationHelper.sendNotification(applicationContext, 103, "Pengingat Tagihan 💳", "Tagihan jatuh tempo: ${due.joinToString { it.title }}")
        }
        if (profile.notifyTodo) {
            val cnt = db.todoDao().getAllOnce().count { !it.isCompleted && it.deadlineMillis <= todayMillis + 86_400_000L }
            if (cnt > 0) NotificationHelper.sendNotification(applicationContext, 104, "Daftar Tugas ✨", "Ada $cnt tugas mendekati deadline.")
        }
        if (profile.notifySchedule) {
            val cnt = db.scheduleDao().getAllOnce().count { it.dateMillis == todayMillis && !it.isCompleted && it.reminderEnabled }
            if (cnt > 0) NotificationHelper.sendNotification(applicationContext, 105, "Jadwal Hari Ini 📅", "Ada $cnt agenda kegiatan menunggumu hari ini!")
        }
        if (profile.notifySavings) {
            val cnt = db.savingsDao().getGoalsOnce().count { it.currentAmount < it.targetAmount }
            if (cnt > 0) NotificationHelper.sendNotification(applicationContext, 106, "Semangat Menabung 🐷", "Jangan lupa sisihkan dana untuk $cnt target tabunganmu.")
        }
        return Result.success()
    }
}

data class PinkoraUiState(
    val profile: UserProfileEntity = UserProfileEntity(),
    val transactions: List<TransactionEntity> = emptyList(),
    val categoryBudgets: List<CategoryBudgetEntity> = emptyList(),
    val schedules: List<ScheduleEntity> = emptyList(),
    val todos: List<TodoEntity> = emptyList(),
    val bills: List<BillReminderEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val savingsHistory: List<SavingsHistoryEntity> = emptyList(),
    val summary: FinancialSummary = FinanceCalculator.computeSummary(emptyList(), 1_000_000L),
    val dailyQuote: String = "Langkah kecil setiap hari menciptakan kehidupan yang tenang dan tertata 🌸",
    val statusMessage: String? = null
)

class PinkoraViewModel(app: Application) : AndroidViewModel(app) {
    private val db = PinkoraDatabase.getInstance(app)
    private val quotes = listOf(
        "Langkah kecil setiap hari menciptakan kehidupan yang tenang dan tertata 🌸",
        "Hemat hari ini adalah hadiah untuk dirimu di masa depan 🎀",
        "Fokus pada progres, bukan kesempurnaan ✨",
        "Atur waktumu dengan lembut, jaga keuanganmu dengan bijak 💖"
    )
    private val statusMsg = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PinkoraUiState> = combine(
        db.profileDao().observeProfile(),
        db.transactionDao().observeAll(),
        db.budgetDao().observeCategoryBudgets(),
        db.scheduleDao().observeAll(),
        db.todoDao().observeAll(),
        db.billDao().observeAll(),
        db.savingsDao().observeGoals(),
        db.savingsDao().observeHistory(),
        statusMsg
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val profile = (arr[0] as UserProfileEntity?) ?: UserProfileEntity()
        @Suppress("UNCHECKED_CAST")
        val txs = arr[1] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val catBudgets = arr[2] as List<CategoryBudgetEntity>
        @Suppress("UNCHECKED_CAST")
        val schedules = arr[3] as List<ScheduleEntity>
        @Suppress("UNCHECKED_CAST")
        val todos = arr[4] as List<TodoEntity>
        @Suppress("UNCHECKED_CAST")
        val bills = arr[5] as List<BillReminderEntity>
        @Suppress("UNCHECKED_CAST")
        val goals = arr[6] as List<SavingsGoalEntity>
        @Suppress("UNCHECKED_CAST")
        val history = arr[7] as List<SavingsHistoryEntity>
        val msg = arr[8] as String?
        PinkoraUiState(
            profile, txs, catBudgets, schedules, todos, bills, goals, history,
            FinanceCalculator.computeSummary(txs, profile.monthlyBudget),
            quotes[LocalDate.now().dayOfYear % quotes.size], msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PinkoraUiState())

    init {
        viewModelScope.launch {
            if (db.profileDao().getProfileOnce() == null) db.profileDao().upsert(UserProfileEntity())
        }
    }

    fun clearMessage() { statusMsg.value = null }

    fun saveTransaction(tx: TransactionEntity) = viewModelScope.launch {
        if (tx.amount <= 0) { statusMsg.value = "Nominal harus lebih dari 0"; return@launch }
        db.transactionDao().upsert(tx); statusMsg.value = "Transaksi tersimpan ✨"
    }
    fun deleteTransact
