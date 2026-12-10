package com.pinkora.organizer

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*

val PinkBg = Color(0xFFFFF5F7)
val PinkPrimary = Color(0xFFE8A8B8)
val PinkSecondary = Color(0xFFF7DDE5)
val PinkAccent = Color(0xFFD98FA5)
val PinkCard = Color(0xFFFFFFFF)
val PinkText = Color(0xFF51434A)
val PinkMuted = Color(0xFF8C7A82)
val StatusSafe = Color(0xFF6BBF8E)
val StatusWarning = Color(0xFFE8A85B)
val StatusOver = Color(0xFFE06D7E)

@Composable
fun PinkoraTheme(softRoseAccent: Boolean = false, content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = if (softRoseAccent) PinkAccent else PinkPrimary,
        onPrimary = Color.White,
        primaryContainer = PinkSecondary,
        onPrimaryContainer = PinkText,
        secondary = PinkAccent,
        background = if (softRoseAccent) Color(0xFFFCECEF) else PinkBg,
        onBackground = PinkText,
        surface = PinkCard,
        onSurface = PinkText,
        surfaceVariant = PinkSecondary
    )
    val typo = Typography(
        headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = PinkText),
        titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = PinkText),
        bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, color = PinkText),
        labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, color = PinkMuted)
    )
    MaterialTheme(colorScheme = scheme, typography = typo, content = content)
}

@Composable
fun PinkoraCard(modifier: Modifier = Modifier, containerColor: Color = PinkCard, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, PinkSecondary),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) { Column(modifier = Modifier.padding(16.dp), content = content) }
}

@Composable
fun PinkoraHeader(title: String, icon: String = "🌸", trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("$icon $title", style = MaterialTheme.typography.titleMedium)
        trailing?.invoke()
    }
}

sealed class PinkoraRoute(val route: String, val label: String, val icon: ImageVector) {
    data object Home : PinkoraRoute("home", "Home", Icons.Rounded.Home)
    data object Finance : PinkoraRoute("finance", "Finance", Icons.Rounded.AccountBalanceWallet)
    data object Schedule : PinkoraRoute("schedule", "Schedule", Icons.Rounded.CalendarMonth)
    data object Savings : PinkoraRoute("savings", "Savings", Icons.Rounded.Savings)
    data object Profile : PinkoraRoute("profile", "Profile", Icons.Rounded.Person)
    data object Reports : PinkoraRoute("reports", "Reports", Icons.Rounded.BarChart)
}

@Composable
fun PinkoraRootScaffold(vm: PinkoraViewModel, state: PinkoraUiState) {
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    val items = listOf(PinkoraRoute.Home, PinkoraRoute.Finance, PinkoraRoute.Schedule, PinkoraRoute.Savings, PinkoraRoute.Profile)

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { snack.showSnackbar(it); vm.clearMessage() }
    }
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route

    Scaffold(
        containerColor = PinkBg,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                items.forEach { item ->
                    NavigationBarItem(
                        selected = current == item.route,
                        onClick = {
                            nav.navigate(item.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true; restoreState = true
                            }
                        },
                        icon = { Icon(item.icon, item.label) },
                        label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = PinkAccent, selectedTextColor = PinkAccent, indicatorColor = PinkSecondary)
                    )
                }
            }
        }
    ) { pad ->
        NavHost(
            navController = nav,
            startDestination = PinkoraRoute.Home.route,
            modifier = Modifier.padding(pad),
            enterTransition = { fadeIn(tween(220)) },
            exitTransition = { fadeOut(tween(180)) }
        ) {
            composable(PinkoraRoute.Home.route) {
                HomeScreen(state, { nav.navigate(PinkoraRoute.Reports.route) }, vm::toggleBillPaid)
            }
            composable(PinkoraRoute.Finance.route) {
                FinanceScreen(state, vm::saveTransaction, vm::deleteTransaction, { vm.updateProfile(state.profile.copy(monthlyBudget = it)) }, vm::saveCategoryBudget, { nav.navigate(PinkoraRoute.Reports.route) })
            }
            composable(PinkoraRoute.Schedule.route) {
                ScheduleScreen(state, vm::saveSchedule, vm::toggleSchedule, vm::deleteSchedule, vm::saveTodo, vm::toggleTodo, vm::deleteTodo)
            }
            composable(PinkoraRoute.Savings.route) {
                SavingsScreen(state, vm::createSavingsGoal, vm::updateSavingsAmount)
            }
            composable(PinkoraRoute.Profile.route) {
                ProfileScreen(state, vm::updateProfile, vm::saveBill, vm::backupData, vm::restoreData, vm::exportPdf, vm::exportExcel)
            }
            composable(PinkoraRoute.Reports.route) {
                ReportScreen(state, { nav.popBackStack() }, vm::exportPdf, vm::exportExcel)
            }
        }
    }
}

@Composable
fun HomeScreen(state: PinkoraUiState, onOpenReports: () -> Unit, onToggleBill: (BillReminderEntity) -> Unit) {
    val cur = state.profile.currencyCode
    val todayMillis = Formatters.startOfDayMillis()
    val todaySched = state.schedules.filter { it.dateMillis == todayMillis }
    val pendingTodos = state.todos.filter { !it.isCompleted }
    val unpaidBills = state.bills.filter { !it.isPaidThisMonth }
    val totalSaved = state.savingsGoals.sumOf { it.currentAmount }
    val totalTarget = state.savingsGoals.sumOf { it.targetAmount }.coerceAtLeast(1L)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
        item {
            Text("${Formatters.getGreetingByTime()}, ${state.profile.name}!", style = MaterialTheme.typography.headlineSmall)
            Text(Formatters.formatFullDateIndonesian(System.currentTimeMillis()), style = MaterialTheme.typography.labelMedium)
        }
        item {
            PinkoraCard(containerColor = PinkSecondary) {
                Text("🎀 Daily Sparkle", style = MaterialTheme.typography.labelMedium, color = PinkAccent)
                Spacer(Modifier.height(4.dp))
                Text(state.dailyQuote, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            PinkoraCard {
                Text("My Balance ✨", style = MaterialTheme.typography.labelMedium)
                Text(Formatters.formatCurrency(state.summary.currentBalance, cur), style = MaterialTheme.typography.headlineSmall, color = PinkAccent)
                Text("Sisa Anggaran Bulanan: ${Formatters.formatCurrency(state.summary.remainingMonthlyBudget, cur)}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PinkoraCard(Modifier.weight(1f)) {
                    Text("Monthly Income", style = MaterialTheme.typography.labelMedium)
                    Text(Formatters.formatCurrency(state.summary.monthlyIncome, cur), style = MaterialTheme.typography.titleMedium, color = StatusSafe)
                }
                PinkoraCard(Modifier.weight(1f)) {
                    Text("Monthly Expense", style = MaterialTheme.typography.labelMedium)
                    Text(Formatters.formatCurrency(state.summary.monthlyExpense, cur), style = MaterialTheme.typography.titleMedium, color = StatusOver)
                }
            }
        }
        item {
            val statusColor = when (state.summary.dailyStatus) {
                BudgetStatus.SAFE -> StatusSafe
                BudgetStatus.WARNING -> StatusWarning
                BudgetStatus.OVER_BUDGET -> StatusOver
            }
            PinkoraCard {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Daily Spending Limit 🌸", style = MaterialTheme.typography.titleMedium)
                    AssistChip(onClick = {}, label = { Text(state.summary.dailyStatus.name, color = statusColor) })
                }
                Text("Batas Hari Ini: ${Formatters.formatCurrency(state.summary.todayDailyLimit, cur)}")
                Text("Terpakai Hari Ini: ${Formatters.formatCurrency(state.summary.todayExpense, cur)}", style = MaterialTheme.typography.labelMedium)
                Text("Sisa Hari Ini: ${Formatters.formatCurrency(state.summary.todayRemainingLimit, cur)}", style = MaterialTheme.typography.titleMedium, color = statusColor)
            }
        }
        item {
            PinkoraCard {
                PinkoraHeader("Grafik Keuangan Bulan Ini", "📊") { TextButton(onClick = onOpenReports) { Text("Detail", color = PinkAccent) } }
                val maxV = maxOf(state.summary.monthlyIncome, state.summary.monthlyExpense, 1L).toFloat()
                Canvas(Modifier.fillMaxWidth().height(54.dp)) {
                    drawRoundRect(StatusSafe, size = Size(size.width * (state.summary.monthlyIncome / maxV), 20.dp.toPx()), cornerRadius = CornerRadius(10f, 10f))
                    drawRoundRect(PinkAccent, Offset(0f, 28.dp.toPx()), Size(size.width * (state.summary.monthlyExpense / maxV), 20.dp.toPx()), CornerRadius(10f, 10f))
                }
            }
        }
        item {
            PinkoraCard {
                PinkoraHeader("Today's Schedule", "📅")
                if (todaySched.isEmpty()) Text("Belum ada jadwal hari ini.", style = MaterialTheme.typography.labelMedium)
                else todaySched.take(4).forEach { Text("• ${it.startHourMinute} - ${it.title} (${it.category})") }
            }
        }
        item {
            PinkoraCard {
                PinkoraHeader("Tugas Belum Selesai (${pendingTodos.size})", "✅")
                if (pendingTodos.isEmpty()) Text("Semua tugas selesai! 🎉", style = MaterialTheme.typography.labelMedium)
                else pendingTodos.take(3).forEach { Text("• [${it.priority}] ${it.title}") }
                Spacer(Modifier.height(8.dp))
                PinkoraHeader("Pengingat Tagihan (${unpaidBills.size})", "💳")
                unpaidBills.take(3).forEach { bill ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("${bill.title} (Tgl ${bill.dueDayOfMonth}) - ${Formatters.formatCurrency(bill.amount, cur)}")
                        TextButton(onClick = { onToggleBill(bill) }) { Text("Lunas", color = PinkAccent) }
                    }
                }
            }
        }
        item {
            PinkoraCard {
                PinkoraHeader("My Savings Progress", "🐷")
                val ratio = (totalSaved.toFloat() / totalTarget.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth().height(10.dp), color = PinkAccent, trackColor = PinkSecondary)
                Spacer(Modifier.height(6.dp))
                Text("${Formatters.formatCurrency(totalSaved, cur)} terkumpul (${(ratio * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
