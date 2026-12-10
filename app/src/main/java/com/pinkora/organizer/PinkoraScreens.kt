package com.pinkora.organizer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun FinanceScreen(
    state: PinkoraUiState,
    onSaveTx: (TransactionEntity) -> Unit,
    onDeleteTx: (TransactionEntity) -> Unit,
    onSaveMonthlyBudget: (Long) -> Unit,
    onSaveCategoryBudget: (String, Long) -> Unit,
    onOpenReports: () -> Unit
) {
    val cur = state.profile.currencyCode
    var subTab by remember { mutableIntStateOf(0) }
    var showTxDialog by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var search by remember { mutableStateOf("") }
    var period by remember { mutableStateOf("Bulanan") }
    val incomeCats = listOf("Gaji", "Uang bulanan", "Bisnis", "Freelance", "Hadiah", "Lainnya")
    val expenseCats = listOf("Makanan", "Transportasi", "Kebutuhan pribadi", "Skincare", "Pendidikan", "Kos", "Kesehatan", "Hiburan", "Tabungan", "Tagihan", "Lainnya")

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Finance & Budget 🎀", style = MaterialTheme.typography.headlineSmall)
            Row {
                IconButton(onClick = onOpenReports) { Icon(Icons.Rounded.BarChart, "Laporan", tint = PinkAccent) }
                FilledTonalButton(onClick = { editingTx = null; showTxDialog = true }) { Text("+ Catat") }
            }
        }
        PrimaryTabRow(selectedTabIndex = subTab, containerColor = PinkBg, contentColor = PinkAccent) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Transaksi") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Budget") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("Simulator") })
        }
        Spacer(Modifier.height(10.dp))

        when (subTab) {
            0 -> {
                OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Cari transaksi...") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Harian", "Mingguan", "Bulanan").forEach { p -> FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p) }) }
                }
                val now = System.currentTimeMillis()
                val cutoff = when (period) { "Harian" -> Formatters.startOfDayMillis(); "Mingguan" -> now - 7L * 86_400_000L; else -> now - 30L * 86_400_000L }
                val filtered = state.transactions.filter { it.dateMillis >= cutoff && (search.isBlank() || it.note.contains(search, true) || it.category.contains(search, true)) }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = 6.dp)) {
                    items(filtered, key = { it.id }) { tx ->
                        PinkoraCard {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${tx.category} • ${tx.sourceOrMethod}", style = MaterialTheme.typography.titleMedium)
                                    Text("${Formatters.formatShortDateIndonesian(tx.dateMillis)} — ${tx.note}", style = MaterialTheme.typography.labelMedium)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val prefix = if (tx.type == "INCOME") "+" else "-"
                                    Text("$prefix${Formatters.formatCurrency(tx.amount, cur)}", color = if (tx.type == "INCOME") StatusSafe else StatusOver, style = MaterialTheme.typography.titleMedium)
                                    Row {
                                        IconButton(onClick = { editingTx = tx; showTxDialog = true }) { Icon(Icons.Rounded.Edit, "Edit", tint = PinkAccent) }
                                        IconButton(onClick = { onDeleteTx(tx) }) { Icon(Icons.Rounded.Delete, "Hapus", tint = StatusOver) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                var budgetInp by remember(state.profile.monthlyBudget) { mutableStateOf(state.profile.monthlyBudget.toString()) }
                var selectedCat by remember { mutableStateOf(expenseCats.first()) }
                var catLimitInp by remember { mutableStateOf("") }
                var catMenu by remember { mutableStateOf(false) }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        PinkoraCard {
                            PinkoraHeader("Anggaran Bulanan & Smart Limit", "🌸")
                            OutlinedTextField(value = budgetInp, onValueChange = { budgetInp = it.filter(Char::isDigit) }, label = { Text("Anggaran Bulanan (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                            Button(onClick = { budgetInp.toLongOrNull()?.let(onSaveMonthlyBudget) }) { Text("Simpan Anggaran") }
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { state.summary.budgetUsedPercent.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(10.dp), color = PinkAccent, trackColor = PinkSecondary)
                            Text("Terpakai: ${(state.summary.budgetUsedPercent * 100).toInt()}% • Sisa: ${Formatters.formatCurrency(state.summary.remainingMonthlyBudget, cur)}")
                            Text("Sisa ${state.summary.remainingDaysInMonth} hari -> Batas Harian: ${Formatters.formatCurrency(state.summary.todayDailyLimit, cur)}", style = MaterialTheme.typography.titleMedium, color = PinkAccent)
                            Text(state.summary.recommendation, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    item {
                        PinkoraCard {
                            PinkoraHeader("Anggaran Per Kategori", "🎀")
                            Box {
                                OutlinedButton(onClick = { catMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Kategori: $selectedCat") }
                                DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                                    expenseCats.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { selectedCat = c; catMenu = false }) }
                                }
                            }
                            OutlinedTextField(value = catLimitInp, onValueChange = { catLimitInp = it.filter(Char::isDigit) }, label = { Text("Limit Kategori") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                            Button(onClick = { catLimitInp.toLongOrNull()?.let { onSaveCategoryBudget(selectedCat, it) } }) { Text("Simpan Limit") }
                            state.categoryBudgets.forEach { cb ->
                                val spent = state.transactions.filter { it.type == "EXPENSE" && it.category == cb.category }.sumOf { it.amount }
                                Text("${cb.category}: ${Formatters.formatCurrency(spent, cur)} / ${Formatters.formatCurrency(cb.monthlyLimit, cur)}")
                            }
                        }
                    }
                }
            }
            2 -> {
                var simTxt by remember { mutableStateOf("") }
                val simAmt = simTxt.toLongOrNull() ?: 0L
                val sim = remember(simAmt, state.summary) { FinanceCalculator.simulatePurchase(state.summary, simAmt) }
                PinkoraCard {
                    PinkoraHeader("Purchase Simulator ✨", "🛍️")
                    Text("Cek dampak pembelian sebelum membeli. Saldo tidak berkurang.", style = MaterialTheme.typography.labelMedium)
                    OutlinedTextField(value = simTxt, onValueChange = { simTxt = it.filter(Char::isDigit) }, label = { Text("Nominal Barang") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    if (simAmt > 0) {
                        Spacer(Modifier.height(10.dp))
                        Text("Aman secara anggaran? ${if (sim.isBudgetSafe) "YA ✅" else "TIDAK ❌"}", style = MaterialTheme.typography.titleMedium)
                        Text("Sisa anggaran setelah beli: ${Formatters.formatCurrency(sim.remainingBudgetAfter, cur)}")
                        Text("Pengaruh batas harian: ${if (sim.affectsDailyLimit) "Melewati batas hari ini" else "Tetap aman"}")
                        Text("Rekomendasi: ${sim.recommendation}", color = PinkAccent)
                    }
                }
            }
        }
    }

    if (showTxDialog) {
        var type by remember { mutableStateOf(editingTx?.type ?: "EXPENSE") }
        var amtTxt by remember { mutableStateOf(editingTx?.amount?.toString() ?: "") }
        var cat by remember { mutableStateOf(editingTx?.category ?: "Makanan") }
        var method by remember { mutableStateOf(editingTx?.sourceOrMethod ?: "QRIS / Cash") }
        var note by remember { mutableStateOf(editingTx?.note ?: "") }
        var catMenu by remember { mutableStateOf(false) }
        val cats = if (type == "INCOME") incomeCats else expenseCats
        AlertDialog(
            onDismissRequest = { showTxDialog = false },
            title = { Text(if (editingTx == null) "Catat Transaksi 🌸" else "Edit Transaksi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == "INCOME", onClick = { type = "INCOME"; cat = incomeCats.first() }, label = { Text("Uang Masuk") })
                        FilterChip(selected = type == "EXPENSE", onClick = { type = "EXPENSE"; cat = expenseCats.first() }, label = { Text("Uang Keluar") })
                    }
                    OutlinedTextField(value = amtTxt, onValueChange = { amtTxt = it.filter(Char::isDigit) }, label = { Text("Nominal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Box {
                        OutlinedButton(onClick = { catMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Kategori: $cat") }
                        DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                            cats.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { cat = c; catMenu = false }) }
                        }
                    }
                    OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text(if (type == "INCOME") "Sumber Pemasukan" else "Metode Pembayaran") })
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveTx(TransactionEntity(editingTx?.id ?: 0, type, amtTxt.toLongOrNull() ?: 0L, editingTx?.dateMillis ?: System.currentTimeMillis(), cat, method, note))
                    showTxDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showTxDialog = false }) { Text("Batal") } }
        )
    }
}

@Composable
fun ScheduleScreen(
    state: PinkoraUiState,
    onSaveSchedule: (ScheduleEntity) -> Unit,
    onToggleSchedule: (ScheduleEntity) -> Unit,
    onDeleteSchedule: (ScheduleEntity) -> Unit,
    onSaveTodo: (TodoEntity) -> Unit,
    onToggleTodo: (TodoEntity) -> Unit,
    onDeleteTodo: (TodoEntity) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var viewMode by remember { mutableStateOf("Daily") }
    var todoFilter by remember { mutableStateOf("Semua") }
    var showSchedDlg by remember { mutableStateOf(false) }
    var showTodoDlg by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Schedule & To-Do 📅", style = MaterialTheme.typography.headlineSmall)
            FilledTonalButton(onClick = { if (tab == 0) showSchedDlg = true else showTodoDlg = true }) { Text("+ Tambah") }
        }
        PrimaryTabRow(selectedTabIndex = tab, containerColor = PinkBg, contentColor = PinkAccent) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Jadwal") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("To-Do List") })
        }
        Spacer(Modifier.height(8.dp))

        if (tab == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Daily", "Weekly", "Monthly").forEach { m -> FilterChip(selected = viewMode == m, onClick = { viewMode = m }, label = { Text(m) }) }
            }
            val today = LocalDate.now()
            val start = Formatters.startOfDayMillis(today)
            val end = when (viewMode) { "Daily" -> start; "Weekly" -> Formatters.startOfDayMillis(today.plusDays(7)); else -> Formatters.startOfDayMillis(today.plusDays(30)) }
            val list = state.schedules.filter { it.dateMillis in start..end }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = 6.dp)) {
                items(list, key = { it.id }) { item ->
                    PinkoraCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = item.isCompleted, onCheckedChange = { onToggleSchedule(item) })
                            Column(Modifier.weight(1f)) {
                                Text("${item.startHourMinute} - ${item.endHourMinute} | ${item.title}", style = MaterialTheme.typography.titleMedium)
                                Text("${Formatters.formatShortDateIndonesian(item.dateMillis)} • ${item.category}", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(onClick = { onDeleteSchedule(item) }) { Icon(Icons.Rounded.Delete, "Hapus", tint = StatusOver) }
                        }
                    }
                }
            }
        } else {
            val total = state.todos.size.coerceAtLeast(1)
            val done = state.todos.count { it.isCompleted }
            val pct = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            PinkoraCard {
                Text("Progress Tugas: ${(pct * 100).toInt()}% ($done/${state.todos.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().height(8.dp), color = PinkAccent, trackColor = PinkSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Semua", "Belum", "Selesai").forEach { f -> FilterChip(selected = todoFilter == f, onClick = { todoFilter = f }, label = { Text(f) }) }
            }
            val list = state.todos.filter { when (todoFilter) { "Belum" -> !it.isCompleted; "Selesai" -> it.isCompleted; else -> true } }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.id }) { todo ->
                    PinkoraCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = todo.isCompleted, onCheckedChange = { onToggleTodo(todo) })
                            Column(Modifier.weight(1f)) {
                                Text(todo.title, style = MaterialTheme.typography.titleMedium)
                                Text("Prioritas: ${todo.priority} • ${todo.category}", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(onClick = { onDeleteTodo(todo) }) { Icon(Icons.Rounded.Delete, "Hapus", tint = StatusOver) }
                        }
                    }
                }
            }
        }
    }

    if (showSchedDlg) {
        var title by remember { mutableStateOf("") }; var start by remember { mutableStateOf("09:00") }
        var end by remember { mutableStateOf("10:00") }; var cat by remember { mutableStateOf("Kuliah") }
        AlertDialog(
            onDismissRequest = { showSchedDlg = false }, title = { Text("Tambah Kegiatan 📅") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Kegiatan") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = start, onValueChange = { start = it }, label = { Text("Mulai") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = end, onValueChange = { end = it }, label = { Text("Selesai") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = cat, onValueChange = { cat = it }, label = { Text("Kategori") })
                }
            },
            confirmButton = { Button(onClick = { onSaveSchedule(ScheduleEntity(title = title, description = "", dateMillis = Formatters.startOfDayMillis(), startHourMinute = start, endHourMinute = end, category = cat)); showSchedDlg = false }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { showSchedDlg = false }) { Text("Batal") } }
        )
    }
    if (showTodoDlg) {
        var title by remember { mutableStateOf("") }; var prio by remember { mutableStateOf("MEDIUM") }; var cat by remember { mutableStateOf("Pribadi") }
        AlertDialog(
            onDismissRequest = { showTodoDlg = false }, title = { Text("Tambah Tugas ✨") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Tugas") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("LOW", "MEDIUM", "HIGH").forEach { p -> FilterChip(selected = prio == p, onClick = { prio = p }, label = { Text(p) }) } }
                    OutlinedTextField(value = cat, onValueChange = { cat = it }, label = { Text("Kategori") })
                }
            },
            confirmButton = { Button(onClick = { onSaveTodo(TodoEntity(title = title, description = "", deadlineMillis = System.currentTimeMillis() + 86_400_000L, priority = prio, category = cat, createdDateMillis = Formatters.startOfDayMillis())); showTodoDlg = fa
