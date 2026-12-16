package com.omchik.omedge

import android.content.*
import android.media.RingtoneManager
import android.os.*
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.MathContext
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

val Accent = Color(0xFFB7C5FF)
val Tile = Color(0xFF2B303A)
private var lastPage = "Home"

@Composable
fun EdgePanel(onClose: () -> Unit) {
    var page by remember { mutableStateOf(lastPage) }
    fun go(p: String) { page = p; lastPage = p }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent)) {
        AnimatedVisibility(shown, enter = slideInHorizontally { it }) {
            Surface(Modifier.fillMaxSize(), color = Color(0xF5171A20), shape = RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp)) {
                Column(Modifier.systemBarsPadding().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (page != "Home") TextButton({ go("Home") }) { Text("‹", fontSize = 26.sp) }
                        Text(if (page == "Home") "OM EDGE" else page, Modifier.weight(1f), fontSize = 20.sp)
                        TextButton(onClose) { Text("×", fontSize = 26.sp) }
                    }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (page) {
                            "Calendar" -> CalendarPage()
                            "Calculator" -> CalculatorPage()
                            "Notes" -> NotesPage()
                            "Clipboard" -> ClipboardPage()
                            "Clock" -> ClockPage()
                            "Timer" -> TimerPage()
                            else -> listOf("Calendar" to "📅", "Calculator" to "🧮", "Notes" to "📝", "Clipboard" to "📋", "Clock" to "🕒", "Timer" to "⏳")
                                .chunked(2).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        row.forEach { (name, icon) -> Key("$icon\n$name", Modifier.weight(1f).height(96.dp)) { go(name) } }
                                    }
                                }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Key(label: String, modifier: Modifier, hot: Boolean = false, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(if (hot) Accent else Tile).clickable(onClick = onClick), Alignment.Center) {
        Text(label, color = if (hot) Color(0xFF171A20) else Color.White, fontSize = 17.sp, textAlign = TextAlign.Center)
    }
}

private var expr = mutableStateOf("")
private var history = mutableStateOf(listOf<String>())

@Composable
private fun CalculatorPage() {
    var e by expr
    Text(e.ifEmpty { "0" }, Modifier.fillMaxWidth(), fontSize = 32.sp, textAlign = TextAlign.End)
    Text(evaluate(e)?.let { "= $it" } ?: " ", Modifier.fillMaxWidth(), color = Color.Gray, textAlign = TextAlign.End)
    listOf("C ⌫ % ÷", "7 8 9 ×", "4 5 6 −", "1 2 3 +", "± 0 . =").forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.split(" ").forEach { k ->
                Key(k, Modifier.weight(1f).height(52.dp), k in "÷×−+=") {
                    val last = e.takeLastWhile { it.isDigit() || it == '.' }
                    when (k) {
                        "C" -> e = ""
                        "⌫" -> e = e.dropLast(1)
                        "=" -> evaluate(e)?.let { history.value = (listOf("$e = $it") + history.value).take(5); e = it }
                        "." -> if ('.' !in last) e += if (last.isEmpty()) "0." else "."
                        "±" -> if (last.isNotEmpty()) {
                            val head = e.dropLast(last.length)
                            e = if (head.endsWith("(−")) head.dropLast(2) + last else if (head == "−") last else "$head(−$last"
                        }
                        "%" -> if (e.lastOrNull()?.isDigit() == true) e += k
                        "÷", "×", "−", "+" -> if (e.isNotEmpty()) e = e.trimEnd('÷', '×', '−', '+', '.') + k
                        else -> if (!e.endsWith("%")) e += k
                    }
                }
            }
        }
    }
    history.value.forEach { Text(it, color = Color.Gray, fontSize = 12.sp) }
}

/** Precedence-aware, exact decimals. 100+10% = 110. Returns null if incomplete or invalid. */
fun evaluate(input: String): String? = runCatching {
    val t = Regex("\\d+\\.?\\d*(E\\+?-?\\d+)?|\\S").findAll(input.replace("(−", "~")).map { it.value }.toList()
    var i = 0
    var total = BigDecimal.ZERO
    var sign = "+"
    while (true) {
        fun factor(): Pair<BigDecimal, Boolean> {
            val neg = t[i] == "~" || t[i] == "−" || t[i] == "-"
            if (neg) i++
            var v = BigDecimal(t[i++])
            val pct = t.getOrNull(i) == "%"
            if (pct) { i++; v = v.movePointLeft(2) }
            return (if (neg) v.negate() else v) to pct
        }
        var (term, pct) = factor()
        while (t.getOrNull(i) == "×" || t.getOrNull(i) == "÷") {
            val op = t[i++]
            val n = factor().first
            term = if (op == "×") term.multiply(n, MathContext.DECIMAL64) else term.divide(n, MathContext.DECIMAL64)
            pct = false
        }
        if (pct && i > 2) term = total.multiply(term, MathContext.DECIMAL64)
        total = if (sign == "+") total.add(term, MathContext.DECIMAL64) else total.subtract(term, MathContext.DECIMAL64)
        if (i >= t.size) break
        sign = t[i++]
        require(sign == "+" || sign == "−")
    }
    total.stripTrailingZeros().toPlainString().replace("-", "−")
}.getOrNull()

private fun prefs(c: Context) = c.getSharedPreferences("edge", Context.MODE_PRIVATE)

@Composable
private fun NotesPage() {
    val c = LocalContext.current
    var text by remember { mutableStateOf(prefs(c).getString("note", "")!!) }
    OutlinedTextField(text, { text = it; prefs(c).edit().putString("note", it).apply() },
        Modifier.fillMaxWidth().heightIn(min = 260.dp), label = { Text("Autosaves as you type") })
}

@Composable
private fun ClipboardPage() {
    val c = LocalContext.current
    val cm = c.getSystemService(ClipboardManager::class.java)
    var current by remember { mutableStateOf("") }
    var pins by remember { mutableStateOf(prefs(c).getStringSet("pins", emptySet())!!.toList()) }
    // Android only lets the focused window read the clipboard, so wait for focus.
    LaunchedEffect(Unit) { delay(250); current = cm.primaryClip?.getItemAt(0)?.coerceToText(c)?.toString().orEmpty() }
    fun save(list: List<String>) { pins = list; prefs(c).edit().putStringSet("pins", list.toSet()).apply() }
    fun copy(s: String) { cm.setPrimaryClip(ClipData.newPlainText("OM Edge", s)); current = s }
    Text("Current (tap Pin to keep)", color = Color.Gray)
    Text(current.ifEmpty { "Nothing copied" }, maxLines = 4)
    Button({ if (current.isNotEmpty()) save((pins + current).distinct()) }) { Text("Pin") }
    pins.forEach { p ->
        Row {
            Key(p.take(60), Modifier.weight(1f).height(56.dp)) { copy(p) }
            TextButton({ save(pins - p) }) { Text("×") }
        }
    }
}

@Composable
private fun ClockPage() {
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { tick = System.currentTimeMillis(); delay(1000) } }
    listOf("India" to "Asia/Kolkata", "London" to "Europe/London", "Zurich" to "Europe/Zurich",
        "Singapore" to "Asia/Singapore", "New York" to "America/New_York").forEach { (city, zone) ->
        val now = remember(tick) { ZonedDateTime.now(ZoneId.of(zone)) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(city)
            Text(now.format(DateTimeFormatter.ofPattern("EEE HH:mm:ss")), fontSize = 20.sp, color = Accent)
        }
    }
}

/** Lives outside the UI so the countdown survives closing the panel. */
private object CountDown {
    var endsAt by mutableStateOf(0L)
    private val handler = Handler(Looper.getMainLooper())
    private var lock: PowerManager.WakeLock? = null
    private var ring: Runnable? = null
    fun cancel() {
        ring?.let { handler.removeCallbacks(it) }
        lock?.let { if (it.isHeld) it.release() }
        endsAt = 0
    }
    fun start(c: Context, minutes: Int) {
        cancel()
        val app = c.applicationContext
        val ms = minutes * 60_000L
        lock = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "omedge:timer")
            .apply { acquire(ms + 10_000) }
        endsAt = SystemClock.elapsedRealtime() + ms
        ring = Runnable {
            val tone = RingtoneManager.getRingtone(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            tone?.play()
            cancel()
        }.also { handler.postDelayed(it, ms) }
    }
}

@Composable
private fun TimerPage() {
    val c = LocalContext.current
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(250) } }
    val left = ((CountDown.endsAt - now + 999) / 1000).coerceAtLeast(0)
    Text("%02d:%02d".format(left / 60, left % 60), Modifier.fillMaxWidth(), fontSize = 56.sp, textAlign = TextAlign.Center)
    listOf(1, 3, 5, 10, 25, 50).chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { m -> Key("$m min", Modifier.weight(1f).height(52.dp)) { CountDown.start(c, m) } }
        }
    }
    OutlinedButton({ CountDown.cancel() }, Modifier.fillMaxWidth()) { Text("Cancel") }
}
