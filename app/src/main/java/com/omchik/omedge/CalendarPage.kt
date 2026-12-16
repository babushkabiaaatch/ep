package com.omchik.omedge

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.provider.CalendarContract.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter

private data class Ev(val title: String, val day: LocalDate, val time: String)

private fun load(c: Context, month: YearMonth): List<Ev> = runCatching {
    val zone = ZoneId.systemDefault()
    val from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val uri = Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, from); ContentUris.appendId(it, to) }.build()
    val out = mutableListOf<Ev>()
    c.contentResolver.query(uri, arrayOf(Instances.TITLE, Instances.BEGIN, Instances.ALL_DAY, Instances.END), null, null, Instances.BEGIN)?.use {
        while (it.moveToNext()) {
            val allDay = it.getInt(2) == 1
            val z = if (allDay) ZoneOffset.UTC else zone
            val start = Instant.ofEpochMilli(it.getLong(1)).atZone(z)
            var day = start.toLocalDate()
            val last = Instant.ofEpochMilli(maxOf(it.getLong(1), it.getLong(3) - 1)).atZone(z).toLocalDate()
            while (day <= last) {
                out += Ev(it.getString(0) ?: "(no title)", day, if (allDay) "All day" else start.format(DateTimeFormatter.ofPattern("HH:mm")))
                day = day.plusDays(1)
            }
        }
    }
    out
}.getOrDefault(emptyList())

private fun add(c: Context, title: String, day: LocalDate, time: String): Boolean = runCatching {
    val id = c.contentResolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID),
        "${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR} AND ${Calendars.VISIBLE} = 1",
        null, "${Calendars.IS_PRIMARY} DESC")!!.use { require(it.moveToFirst()); it.getLong(0) }
    val allDay = time.isBlank()
    val zone = if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()
    val at = if (allDay) LocalTime.MIDNIGHT else LocalTime.parse(time.trim(), DateTimeFormatter.ofPattern("H:mm"))
    val begin = day.atTime(at).atZone(zone).toInstant().toEpochMilli()
    c.contentResolver.insert(Events.CONTENT_URI, ContentValues().apply {
        put(Events.CALENDAR_ID, id)
        put(Events.TITLE, title)
        put(Events.DTSTART, begin)
        put(Events.DTEND, begin + if (allDay) 86_400_000L else 3_600_000L)
        put(Events.ALL_DAY, if (allDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, zone.id)
    }) != null
}.getOrDefault(false)

@Composable
fun CalendarPage() {
    val c = LocalContext.current
    var selected by remember { mutableStateOf(LocalDate.now()) }
    var version by remember { mutableStateOf(0) }
    val month = YearMonth.from(selected)
    val events = remember(month, version) { load(c, month) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton({ selected = selected.minusMonths(1) }) { Text("‹", fontSize = 22.sp) }
        TextButton({ selected = LocalDate.now() }, Modifier.weight(1f)) { Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy"))) }
        TextButton({ selected = selected.plusMonths(1) }) { Text("›", fontSize = 22.sp) }
    }
    Row { "MTWTFSS".forEach { Text("$it", Modifier.weight(1f), color = Color.Gray, textAlign = TextAlign.Center) } }
    val cells = List(month.atDay(1).dayOfWeek.value - 1) { 0 } + (1..month.lengthOfMonth())
    cells.chunked(7).forEach { week ->
        Row {
            (week + List(7 - week.size) { 0 }).forEach { d ->
                if (d == 0) Spacer(Modifier.weight(1f)) else {
                    val date = month.atDay(d)
                    val dot = if (events.any { it.day == date }) "\n•" else ""
                    Key("$d$dot", Modifier.weight(1f).padding(1.dp).height(44.dp), date == selected) { selected = date }
                }
            }
        }
    }
    Text(selected.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")))
    if (c.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
        Text("Open the OM Edge app once and allow Calendar access to see and add events.", color = Color.Gray)
        return
    }
    val today = events.filter { it.day == selected }
    if (today.isEmpty()) Text("No events", color = Color.Gray)
    today.forEach { Text("${it.time}  ${it.title}", color = Accent) }
    var title by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("New event") }, singleLine = true)
    OutlinedTextField(time, { time = it }, Modifier.fillMaxWidth(), label = { Text("Time, e.g. 14:30 (blank = all day)") }, singleLine = true)
    Button({
        failed = !add(c, title.trim(), selected, time)
        if (!failed) { title = ""; time = ""; version++ }
    }, enabled = title.isNotBlank()) { Text("Add") }
    if (failed) Text("Couldn't save. Check the time format and that a calendar account exists.", color = Color.Red)
}
