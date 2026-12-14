package com.example.sokrovishchnitsa

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF11100E)
private val Panel = Color(0xFF211D18)
private val Gold = Color(0xFFD6A442)
private val Muted = Color(0xFFB7A98F)
private val Cream = Color(0xFFF2E8D5)

data class Reward(val id: Long, val name: String, val description: String, val price: Int)
data class Entry(val date: String, val minutes: Int, val coins: Int, val type: String, val title: String = "")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = TreasuryStore(this)
        setContent { TreasuryApp(store) }
    }
}

class TreasuryStore(context: Context) {
    private val prefs = context.getSharedPreferences("treasury", Context.MODE_PRIVATE)
    var balance by mutableIntStateOf(prefs.getInt("balance", 0)); private set
    var totalMinutes by mutableIntStateOf(prefs.getInt("totalMinutes", 0)); private set
    var todayMinutes by mutableIntStateOf(prefs.getInt(todayKey(), 0)); private set
    var todayCoins by mutableIntStateOf(prefs.getInt(todayCoinsKey(), 0)); private set
    var rewards by mutableStateOf(loadRewards()); private set
    var history by mutableStateOf(loadHistory()); private set

    private fun todayKey() = "minutes_" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    private fun todayCoinsKey() = "coins_" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    private fun loadRewards(): List<Reward> {
        val arr = try { JSONArray(prefs.getString("rewards", "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Reward(o.optLong("id"), o.optString("name"), o.optString("description"), o.optInt("price"))
        }
    }
    private fun loadHistory(): List<Entry> {
        val arr = try { JSONArray(prefs.getString("history", "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Entry(o.optString("date"), o.optInt("minutes"), o.optInt("coins"), o.optString("type"), o.optString("title"))
        }
    }
    private fun save() {
        prefs.edit().putInt("balance", balance).putInt("totalMinutes", totalMinutes)
            .putInt(todayKey(), todayMinutes).putInt(todayCoinsKey(), todayCoins)
            .putString("rewards", JSONArray().apply { rewards.forEach { put(JSONObject().put("id",it.id).put("name",it.name).put("description",it.description).put("price",it.price)) } }.toString())
            .putString("history", JSONArray().apply { history.forEach { put(JSONObject().put("date",it.date).put("minutes",it.minutes).put("coins",it.coins).put("type",it.type).put("title",it.title)) } }.toString())
            .apply()
    }
    private fun stamp() = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
    private var lastWorkSubmissionAt = 0L

    @Synchronized
    fun addWork(minutes: Int): Int {
        if (minutes <= 0) return 0
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastWorkSubmissionAt < 800L) return -1
        lastWorkSubmissionAt = now
        val before = minOf(4, todayMinutes / 30)
        todayMinutes += minutes
        totalMinutes += minutes
        val after = minOf(4, todayMinutes / 30)
        val earned = (after - before).coerceAtLeast(0)
        todayCoins += earned
        balance += earned
        history = listOf(Entry(stamp(), minutes, earned, "work")) + history
        save()
        return earned
    }
    fun addReward(name: String, description: String, price: Int) {
        rewards = rewards + Reward(System.currentTimeMillis(), name, description, price)
        save()
    }
    fun updateReward(r: Reward, name: String, description: String, price: Int) {
        rewards = rewards.map { if (it.id == r.id) r.copy(name=name, description=description, price=price) else it }
        save()
    }
    fun deleteReward(r: Reward) { rewards = rewards.filterNot { it.id == r.id }; save() }
    fun buy(r: Reward): Boolean {
        if (balance < r.price || r.price <= 0) return false
        balance -= r.price
        history = listOf(Entry(stamp(), 0, -r.price, "buy", r.name)) + history
        save()
        return true
    }
    fun unlocked() = listOf(5,15,30,50).count { totalMinutes >= it * 60 }
}

@Composable
fun TreasuryApp(store: TreasuryStore) {
    var tab by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Panel, contentColor = Gold) {
                val labels = listOf("Главная", "Монеты", "Магазин", "История", "Звания")
                val icons = listOf(Icons.Default.Home, Icons.Default.MonetizationOn, Icons.Default.ShoppingBag, Icons.Default.History, Icons.Default.EmojiEvents)
                labels.forEachIndexed { i, label ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icons[i], null) }, label = { Text(label, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Gold, selectedTextColor = Gold,
                            unselectedIconColor = Muted, unselectedTextColor = Muted, indicatorColor = Color(0xFF40321D)))
                }
            }
        },
        snackbarHost = { SnackbarHost(remember { SnackbarHostState() }) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> HomeScreen(store) { tab = it }
                1 -> EarnScreen(store) { message = it }
                2 -> ShopScreen(store) { message = it }
                3 -> HistoryScreen(store)
                4 -> AchievementsScreen(store)
            }
            message?.let {
                AlertDialog(onDismissRequest = { message = null }, confirmButton = { TextButton(onClick = { message = null }) { Text("Понятно", color=Gold) } },
                    title = { Text("Сокровищница", color=Gold) }, text = { Text(it, color= Cream) }, containerColor = Panel)
            }
        }
    }
}

@Composable
fun ScreenColumn(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, color=Gold, fontSize=26.sp, fontWeight=FontWeight.Bold)
        content()
    }
}
@Composable
fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp), content=content)
}
@Composable
fun GoldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick=onClick, modifier=modifier.fillMaxWidth(), colors=ButtonDefaults.buttonColors(containerColor=Gold, contentColor=Bg),
        shape=RoundedCornerShape(12.dp)) { Text(text, fontWeight=FontWeight.Bold) }
}
@Composable
fun HomeScreen(s: TreasuryStore, navigate: (Int)->Unit) {
    ScreenColumn("Сокровищница") {
        PanelCard {
            Text("ТВОИ СОКРОВИЩА", color=Muted, fontSize=12.sp)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("🪙", fontSize=38.sp)
                Text("${s.balance}", color=Gold, fontSize=42.sp, fontWeight=FontWeight.Bold)
                Text(" монет", color=Cream)
            }
            Text("Каждая монета — ещё один шаг к свободе от старых долгов.", color=Muted, fontSize=13.sp)
        }
        PanelCard {
            Text("Общее время работы", color=Muted)
            Text(formatMinutes(s.totalMinutes), color=Cream, fontSize=28.sp, fontWeight=FontWeight.SemiBold)
            val next = listOf(5,15,30,50).firstOrNull { s.totalMinutes < it*60 } ?: 50
            val progress = (s.totalMinutes.toFloat() / (next*60)).coerceIn(0f,1f)
            LinearProgressIndicator(progress={progress}, modifier=Modifier.fillMaxWidth(), color=Gold, trackColor=Color(0xFF514632))
            Text("Следующее достижение: $next ч", color=Muted, fontSize=12.sp)
        }
        PanelCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                Column { Text("Заработано всего", color=Muted); Text("${s.history.filter{it.type=="work"}.sumOf{it.coins.coerceAtLeast(0)}}", color=Gold, fontSize=22.sp) }
                Column { Text("Достижения", color=Muted); Text("${s.unlocked()} / 4", color=Gold, fontSize=22.sp) }
            }
        }
        GoldButton("Заработать монеты", { navigate(1) })
        OutlinedButton(onClick={navigate(2)}, modifier=Modifier.fillMaxWidth(), colors=ButtonDefaults.outlinedButtonColors(contentColor=Gold)) { Text("Открыть магазин") }
    }
}
fun formatMinutes(m: Int): String = "${m/60} ч ${m%60} мин"

@Composable
fun EarnScreen(s: TreasuryStore, showMessage: (String)->Unit) {
    var hours by remember { mutableStateOf("0") }
    var mins by remember { mutableStateOf("30") }
    val total = (hours.toIntOrNull() ?: 0).coerceAtLeast(0)*60 + (mins.toIntOrNull() ?: 0).coerceAtLeast(0)
    val todayBefore = s.todayMinutes
    val currentCoins = minOf(4, todayBefore/30)
    val afterCoins = minOf(4, (todayBefore+total)/30)
    val preview = (afterCoins-currentCoins).coerceAtLeast(0)
    ScreenColumn("Заработать монеты") {
        Text("Введи время, которое ты потратил на старые задания. Таймер не нужен.", color=Muted)
        PanelCard {
            Text("Потраченное время", color=Gold, fontWeight=FontWeight.SemiBold)
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(hours, { hours=it.filter(Char::isDigit).take(4) }, label={Text("Часы")}, modifier=Modifier.weight(1f), keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number), singleLine=true)
                OutlinedTextField(mins, { mins=it.filter(Char::isDigit).take(4) }, label={Text("Минуты")}, modifier=Modifier.weight(1f), keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number), singleLine=true)
            }
            Text("Можно вводить, например, 1 час и 90 минут — время будет учтено полностью.", color=Muted, fontSize=11.sp)
        }
        PanelCard {
            Text("Предварительный расчёт", color=Muted)
            Text("+$preview 🪙", color=Gold, fontSize=34.sp, fontWeight=FontWeight.Bold)
            Text("Сегодня учтено: ${formatMinutes(todayBefore)}", color=Cream)
            Text("Дневной лимит: $currentCoins / 4 монет", color=Muted)
            if (total > 0 && preview == 0) Text("Дневной лимит уже достигнут либо пока не набрано 30 минут.", color=Gold, fontSize=12.sp)
        }
        GoldButton("Подтвердить начисление", {
            if (total <= 0) showMessage("Введи время больше нуля.")
            else {
                val earned = s.addWork(total)
                if (earned < 0) showMessage("Это начисление уже обрабатывается. Подожди немного.")
                else showMessage("Время сохранено: ${formatMinutes(total)}. Начислено монет: $earned.")
                hours="0"; mins="0"
            }
        })
    }
}

@Composable
fun ShopScreen(s: TreasuryStore, showMessage:(String)->Unit) {
    var dialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Reward?>(null) }
    ScreenColumn("Магазин сокровищ") {
        Text("Баланс: ${s.balance} 🪙", color=Gold, fontSize=18.sp)
        GoldButton("＋ Создать награду", { editing=null; dialog=true })
        if (s.rewards.isEmpty()) {
            PanelCard { Text("Здесь пока пусто", color=Cream, fontWeight=FontWeight.Bold); Text("Создай первую награду, которую захочешь купить за монеты.", color=Muted) }
        } else {
            LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                items(s.rewards, key={it.id}) { r ->
                    PanelCard {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.name, color=Gold, fontWeight=FontWeight.Bold, fontSize=18.sp)
                                if (r.description.isNotBlank()) Text(r.description, color=Muted, fontSize=13.sp)
                                Text("${r.price} 🪙", color=Cream, fontWeight=FontWeight.Bold)
                            }
                            Column {
                                TextButton(onClick={editing=r;dialog=true}) { Text("Изменить", color=Muted) }
                                TextButton(onClick={ if (s.buy(r)) showMessage("Награда «${r.name}» куплена!") else showMessage("Недостаточно монет для покупки.") }) { Text("Купить", color=Gold) }
                                TextButton(onClick={s.deleteReward(r);showMessage("Награда удалена.")}) { Text("Удалить", color=Color(0xFFE18B79)) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (dialog) RewardDialog(editing, onDismiss={dialog=false}, onSave={name,desc,price ->
        if (editing==null) s.addReward(name,desc,price) else s.updateReward(editing!!,name,desc,price)
        dialog=false
    })
}
@Composable
fun RewardDialog(existing: Reward?, onDismiss:()->Unit, onSave:(String,String,Int)->Unit) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var desc by remember(existing) { mutableStateOf(existing?.description ?: "") }
    var price by remember(existing) { mutableStateOf(existing?.price?.toString() ?: "1") }
    AlertDialog(onDismissRequest=onDismiss, containerColor=Panel,
        title={Text(if(existing==null) "Новая награда" else "Изменить награду", color=Gold)},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name,{name=it},label={Text("Название")},singleLine=true)
                OutlinedTextField(desc,{desc=it},label={Text("Описание")})
                OutlinedTextField(price,{price=it.filter(Char::isDigit)},label={Text("Цена в монетах")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
            }
        },
        confirmButton={TextButton(onClick={val p=price.toIntOrNull() ?: 0;if(name.isNotBlank()&&p>0)onSave(name.trim(),desc.trim(),p)}){Text("Сохранить",color=Gold)}},
        dismissButton={TextButton(onClick=onDismiss){Text("Отмена",color=Muted)}})
}
@Composable
fun HistoryScreen(s: TreasuryStore) {
    ScreenColumn("История") {
        if (s.history.isEmpty()) PanelCard { Text("История пока пуста.", color=Muted) }
        else LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(s.history) { e ->
                PanelCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if(e.type=="work") "Работа над старыми заданиями" else "Покупка: ${e.title}", color=Cream, fontWeight=FontWeight.SemiBold)
                            Text(e.date, color=Muted, fontSize=11.sp)
                            if(e.type=="work") Text("Время: ${formatMinutes(e.minutes)}", color=Muted, fontSize=12.sp)
                        }
                        Text(if(e.type=="work") "+${e.coins}" else "${e.coins}", color=if(e.coins>=0) Gold else Color(0xFFE18B79), fontSize=20.sp, fontWeight=FontWeight.Bold)
                    }
                }
            }
        }
    }
}
@Composable
fun AchievementsScreen(s: TreasuryStore) {
    val milestones = listOf(5,15,30,50)
    val names = listOf("Первый сундук","Путь искателя","Хранитель сокровищ","Легенда сокровищницы")
    ScreenColumn("Достижения") {
        Text("Общее время: ${formatMinutes(s.totalMinutes)}", color=Muted)
        milestones.forEachIndexed { i, h ->
            val unlocked = s.totalMinutes >= h*60
            PanelCard {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(if(unlocked) "🏆" else "🔒", fontSize=30.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(names[i], color=if(unlocked) Gold else Muted, fontWeight=FontWeight.Bold)
                        Text("$h часов работы", color=Cream)
                        Text(if(unlocked) "Достижение открыто" else "Осталось: ${formatMinutes((h*60-s.totalMinutes).coerceAtLeast(0))}", color=Muted, fontSize=12.sp)
                    }
                    if(unlocked) Icon(Icons.Default.CheckCircle, null, tint=Gold)
                }
            }
        }
    }
}
