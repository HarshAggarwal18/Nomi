package io.github.harshaggarwal18.nomi.panel

import io.github.harshaggarwal18.nomi.ui.Sfx
import io.github.harshaggarwal18.nomi.ui.Sounds
import io.github.harshaggarwal18.nomi.core.Repeats
import io.github.harshaggarwal18.nomi.core.RepeatEvery
import io.github.harshaggarwal18.nomi.core.MoneyRepeat
import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.Amount
import io.github.harshaggarwal18.nomi.core.Ledger
import io.github.harshaggarwal18.nomi.core.MoneyEntry
import io.github.harshaggarwal18.nomi.core.MoneyWay
import io.github.harshaggarwal18.nomi.core.PersonBalance
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Nunito
import io.github.harshaggarwal18.nomi.ui.Pill
import io.github.harshaggarwal18.nomi.ui.Segmented
import io.github.harshaggarwal18.nomi.ui.SoftIconButton
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale

/** Money is shown in the phone's own currency (₹ in India). */
object MoneyFormat {
    val locale: Locale get() = Locale.getDefault()
    val currency: Currency
        get() = runCatching { Currency.getInstance(locale) }.getOrNull() ?: Currency.getInstance("INR")
    val digits: Int get() = currency.defaultFractionDigits.coerceAtLeast(0)

    fun amount(minor: Long): String = Amount.format(minor, currency, locale)
    fun symbol(): String = currency.getSymbol(locale)

    /** [day] for the middle of a sentence: "from tomorrow", "from 20 Dec". */
    fun dayInSentence(date: LocalDate): String = day(date).let { if (it == "Today" || it == "Tomorrow" || it == "Yesterday") it.lowercase() else it }

    fun day(date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val days = ChronoUnit.DAYS.between(date, today)
        return when {
            days == 0L -> "Today"
            days == 1L -> "Yesterday"
            days == -1L -> "Tomorrow"
            date.year == today.year -> date.format(DateTimeFormatter.ofPattern("d MMM", locale))
            else -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
        }
    }
}

private val GotBg = Nomi.SuccessBg

/** Marks money that repeats by itself. */
private const val REPEAT_MARK = "\u21BB"

/** Everyone with money, plus anyone whose repeat hasn't added anything yet. */
private fun people(entries: List<MoneyEntry>, repeats: List<MoneyRepeat>): List<PersonBalance> {
    val withMoney = Ledger.people(entries)
    val known = withMoney.map { Ledger.key(it.name) }.toHashSet()
    val waiting = repeats.filter { known.add(Ledger.key(it.person)) }.map { PersonBalance(it.person, 0, emptyList()) }
    return waiting + withMoney
}

/** A repeat on someone's page: what it adds, when next, and Stop. */
@Composable
private fun RepeatCard(r: MoneyRepeat, onStop: () -> Unit) {
    val gave = r.way == MoneyWay.GAVE
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Nomi.Mist)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Nomi.White), contentAlignment = Alignment.Center) {
            Text(REPEAT_MARK, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (gave) Nomi.Success else Nomi.Overdue)
        }
        Column(Modifier.weight(1f)) {
            Text(
                "Adds ${MoneyFormat.amount(r.amountMinor)} ${Repeats.label(r.every)}",
                style = MaterialTheme.typography.labelLarge,
                color = if (gave) Nomi.Success else Nomi.Overdue,
            )
            val next = Repeats.next(r)
            Text(
                listOfNotNull(
                    if (gave) "to what they owe you" else "to what you owe",
                    next?.let { "next " + MoneyFormat.dayInSentence(it) },
                    r.times?.let { "${r.added} of $it added" },
                    r.note.takeIf { it.isNotBlank() },
                ).joinToString(" \u00B7 "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            "Stop",
            style = MaterialTheme.typography.labelLarge,
            color = Nomi.Caramel,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = "Stop repeating", onClick = onStop)
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

/**
 * Money: who owes whom. People with what is still open, totals for what you'll get and what you
 * owe, each person's history, and a form to add to it. Can be locked like private thoughts.
 */
@Composable
fun MoneyRoot(
    env: PanelEnv,
    screen: PanelScreen,
    locked: Boolean,
    dragHandle: Modifier,
    onNavigate: (PanelScreen) -> Unit,
    onNotice: (Notice) -> Unit,
    onClose: () -> Unit,
) {
    val graph = LocalContext.current.graph
    val entries by graph.money.entries.collectAsState(initial = null)
    val repeats by graph.money.repeats.collectAsState(initial = emptyList())
    // Repeating amounts due by today are added when Money opens.
    LaunchedEffect(Unit) { runCatching { graph.money.catchUp() } }
    if (locked) {
        MoneyLocked(env, dragHandle, onBack = { onNavigate(PanelScreen.List()) })
        return
    }
    val list = entries ?: return
    when (screen) {
        is PanelScreen.MoneyPerson -> {
            val person = people(list, repeats).firstOrNull { Ledger.key(it.name) == Ledger.key(screen.name) }
            if (person == null) {
                LaunchedEffect(Unit) { onNavigate(PanelScreen.Money) }
                return
            }
            MoneyPersonPanel(env, person, repeats.filter { Ledger.key(it.person) == Ledger.key(person.name) }, dragHandle, onNavigate, onNotice, onClose)
        }
        is PanelScreen.MoneyEdit -> MoneyEditPanel(env, screen, list, dragHandle, onNavigate, onNotice)
        else -> MoneyHome(env, list, repeats, dragHandle, onNavigate, onClose)
    }
}

@Composable
private fun MoneyLocked(env: PanelEnv, dragHandle: Modifier, onBack: () -> Unit) {
    // Ask once straight away; the button asks again.
    LaunchedEffect(Unit) { env.private.unlock {} }
    Column(Modifier.fillMaxSize()) {
        SheetTop(dragHandle, grabBar = false) { Spacer(Modifier.height(58.dp)) }
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            // Nomi keeping a secret: a finger to its lips.
            NomiPicture(NomiArt.faceShh, 88.dp)
            Text("Money is locked", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text("Use your fingerprint, face or screen lock to see it.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            ClayButton("Unlock", onClick = { env.private.unlock {} })
            Text(
                "Back to my thoughts",
                style = MaterialTheme.typography.labelLarge,
                color = Nomi.Caramel,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onBack).padding(12.dp),
            )
        }
    }
}

/** Lock Money behind the fingerprint, or take the lock off (you're already unlocked here). */
@Composable
private fun MoneyLockPill(env: PanelEnv) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.state.collectAsState()
    val on = settings.moneyLocked
    if (!env.private.available && !on) return // no screen lock: nothing to lock with
    Row(
        Modifier
            .padding(top = 6.dp)
            .clip(CircleShape)
            .background(if (on) Nomi.Mist else Nomi.White)
            // Locking takes effect the next time the panel opens; you're already in.
            .clickable(role = Role.Switch) { graph.settings.update { it.copy(moneyLocked = !on) } }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { stateDescription = if (on) "On" else "Off" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        androidx.compose.material3.Icon(Icons.Lock, contentDescription = null, tint = Nomi.Caramel, modifier = Modifier.size(14.dp))
        Text(
            if (on) "Locked with fingerprint · Turn off" else "Lock with fingerprint",
            style = MaterialTheme.typography.labelMedium,
            color = Nomi.Caramel,
        )
    }
}

@Composable
private fun MoneyHome(env: PanelEnv, entries: List<MoneyEntry>, repeats: List<MoneyRepeat>, dragHandle: Modifier, onNavigate: (PanelScreen) -> Unit, onClose: () -> Unit) {
    val people = people(entries, repeats)
    val totals = Ledger.totals(entries)
    Column(Modifier.fillMaxSize()) {
        SheetTop(dragHandle, grabBar = false) {
            Spacer(Modifier.height(56.dp))
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Money", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text("Who owes whom", style = MaterialTheme.typography.labelMedium, color = Nomi.Muted)
                MoneyLockPill(env)
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Total("You'll get", totals.youGet, Nomi.Success, GotBg)
            Total("You owe", totals.youOwe, Nomi.Overdue, Nomi.OverdueBg)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (people.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    NomiPicture(NomiArt.flavour(io.github.harshaggarwal18.nomi.core.Flavour.MONEY), 84.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("Nothing owed yet", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Lent someone money, or borrowed some? Add it below and Nomi keeps the sum.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = Nomi.CocoaBody,
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp)) {
                    items(people, key = { Ledger.key(it.name) }) { p ->
                        PersonRow(p, repeats.firstOrNull { Ledger.key(it.person) == Ledger.key(p.name) }) { onNavigate(PanelScreen.MoneyPerson(p.name)) }
                        HorizontalDivider(color = Nomi.Line)
                    }
                }
            }
        }
        MoneyBar(env.hand, onBack = { onNavigate(PanelScreen.List()) }, onClose = onClose) {
            ClayButton("Add money", onClick = { onNavigate(PanelScreen.MoneyEdit()) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun RowScope.Total(label: String, minor: Long, ink: Color, background: Color) {
    Column(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = ink)
        Text(
            MoneyFormat.amount(minor),
            fontFamily = Nunito,
            fontWeight = FontWeight.Black,
            fontSize = 24.sp,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PersonRow(p: PersonBalance, repeat: MoneyRepeat?, onClick: () -> Unit) {
    val last = p.entries.firstOrNull()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Open", onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(p.name)
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    repeat != null -> "$REPEAT_MARK " + MoneyFormat.amount(repeat.amountMinor) + " " + Repeats.label(repeat.every)
                    last != null -> MoneyFormat.day(last.date) + if (last.note.isNotBlank()) " \u00B7 " + last.note else ""
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            when {
                last == null && repeat != null -> Text("Starts " + MoneyFormat.dayInSentence(repeat.start), style = MaterialTheme.typography.labelMedium, color = Nomi.Muted)
                p.owesYou -> {
                    Text(MoneyFormat.amount(p.balanceMinor), style = MaterialTheme.typography.labelLarge, color = Nomi.Success)
                    Text("owes you", style = MaterialTheme.typography.labelSmall, color = Nomi.Success)
                }
                p.youOwe -> {
                    Text(MoneyFormat.amount(-p.balanceMinor), style = MaterialTheme.typography.labelLarge, color = Nomi.Overdue)
                    Text("you owe", style = MaterialTheme.typography.labelSmall, color = Nomi.Overdue)
                }
                else -> Text("Settled", style = MaterialTheme.typography.labelMedium, color = Nomi.Muted)
            }
        }
    }
}

@Composable
private fun Avatar(name: String, size: Int = 42) {
    val palette = listOf(Nomi.Sky, Nomi.TodayBg, GotBg, Nomi.OverdueBg, Nomi.Dough, Nomi.Segment)
    val color = palette[Math.floorMod(Ledger.key(name).hashCode(), palette.size)]
    Box(Modifier.size(size.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            fontFamily = Nunito,
            fontWeight = FontWeight.Black,
            fontSize = (size * 0.45f).sp,
            color = Nomi.Cocoa,
        )
    }
}

/** Back, the main action and close: at the bottom, mirrored for left hands. */
@Composable
private fun MoneyBar(hand: Hand, onBack: () -> Unit, onClose: () -> Unit, main: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Nomi.White)) {
        HorizontalDivider(color = Nomi.Line)
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (hand == Hand.LEFT) {
                SoftIconButton(Icons.Down, "Close", onClose)
                main()
                SoftIconButton(Icons.Back, "Back", onBack)
            } else {
                SoftIconButton(Icons.Back, "Back", onBack)
                main()
                SoftIconButton(Icons.Down, "Close", onClose)
            }
        }
    }
}

@Composable
private fun MoneyPersonPanel(
    env: PanelEnv,
    p: PersonBalance,
    repeats: List<MoneyRepeat>,
    dragHandle: Modifier,
    onNavigate: (PanelScreen) -> Unit,
    onNotice: (Notice) -> Unit,
    onClose: () -> Unit,
) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxSize()) {
        SheetTop(dragHandle, grabBar = false) {
            Spacer(Modifier.height(56.dp))
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(p.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                val (line, ink) = when {
                    p.owesYou -> "Owes you " + MoneyFormat.amount(p.balanceMinor) to Nomi.Success
                    p.youOwe -> "You owe " + MoneyFormat.amount(-p.balanceMinor) to Nomi.Overdue
                    else -> "All settled" to Nomi.Muted
                }
                Text(line, style = MaterialTheme.typography.labelLarge, color = ink)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
            items(repeats, key = { "repeat-" + it.id }) { r ->
                RepeatCard(r) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    scope.launch {
                        graph.money.stopRepeat(r.id)
                        onNotice(Notice("Stopped. What it added stays.") { graph.money.stopRepeat(r.id, stopped = false) })
                    }
                }
            }
            items(p.entries, key = { it.id }) { e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = "Edit") { onNavigate(PanelScreen.MoneyEdit(id = e.id, back = PanelScreen.MoneyPerson(p.name))) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val gave = e.way == MoneyWay.GAVE
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(if (gave) GotBg else Nomi.OverdueBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (gave) "\u2191" else "\u2193", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (gave) Nomi.Success else Nomi.Overdue)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (gave) "You gave" else "You got", style = MaterialTheme.typography.labelLarge)
                        Text(
                            MoneyFormat.day(e.date) + (if (e.auto) " \u00B7 $REPEAT_MARK repeat" else "") + if (e.note.isNotBlank()) " \u00B7 " + e.note else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        MoneyFormat.amount(e.amountMinor),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (gave) Nomi.Success else Nomi.Overdue,
                    )
                }
                HorizontalDivider(color = Nomi.Line)
            }
        }
        val settle = Ledger.settleUp(p)
        if (settle != null) {
            Row(Modifier.fillMaxWidth().background(Nomi.White).padding(start = 12.dp, end = 12.dp, top = 6.dp)) {
                Text(
                    if (p.owesYou) "${p.name} paid you back? Settle up" else "Paid ${p.name} back? Settle up",
                    style = MaterialTheme.typography.labelLarge,
                    color = Nomi.Caramel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Nomi.TodayBg)
                        .clickable(role = Role.Button) {
                            val (way, amount) = settle
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            Sounds.play(Sfx.COIN)
                            scope.launch {
                                val id = graph.money.add(p.name, amount, way, LocalDate.now(), "Settled up")
                                onNotice(Notice("Settled with ${p.name}", cheer = Moment.COIN) { graph.money.delete(id) })
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
        MoneyBar(env.hand, onBack = { onNavigate(PanelScreen.Money) }, onClose = onClose) {
            ClayButton("Add", onClick = { onNavigate(PanelScreen.MoneyEdit(person = p.name, back = PanelScreen.MoneyPerson(p.name))) }, modifier = Modifier.weight(1f))
        }
    }
}

/** Add or change one entry: who, how much, which way, when, and what for. */
@Composable
private fun MoneyEditPanel(
    env: PanelEnv,
    screen: PanelScreen.MoneyEdit,
    entries: List<MoneyEntry>,
    dragHandle: Modifier,
    onNavigate: (PanelScreen) -> Unit,
    onNotice: (Notice) -> Unit,
) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val editing = screen.id?.let { id -> entries.firstOrNull { it.id == id } }
    var person by remember(screen) { mutableStateOf(editing?.person ?: screen.person.orEmpty()) }
    var amount by remember(screen) { mutableStateOf(editing?.let { Amount.plain(it.amountMinor, MoneyFormat.digits) }.orEmpty()) }
    var way by remember(screen) { mutableStateOf(editing?.way ?: MoneyWay.GAVE) }
    var date by remember(screen) { mutableStateOf(editing?.date ?: LocalDate.now()) }
    var note by remember(screen) { mutableStateOf(editing?.note.orEmpty()) }
    // Only new money can repeat: null is once.
    var every by remember(screen) { mutableStateOf<RepeatEvery?>(null) }
    var times by remember(screen) { mutableStateOf("") }
    // Repeating: what is added each day/week/month. [amount] is then the starting amount, added once.
    var eachTime by remember(screen) { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    val parsed = Amount.parse(amount, MoneyFormat.digits)
    val eachParsed = Amount.parse(eachTime, MoneyFormat.digits)
    // While repeating, the starting amount may be left empty (nothing added up front).
    val startMinor: Long? = if (every != null && amount.isBlank()) 0L else parsed
    val nameOk = person.isNotBlank()
    val timesParsed = times.trim().toIntOrNull()
    val timesOk = times.isBlank() || (timesParsed != null && timesParsed in 1..Repeats.MOST_TIMES)

    fun save() {
        tried = true
        val minor = startMinor ?: return
        if (every != null && eachParsed == null) return
        if (!nameOk || !timesOk) return
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        Sounds.play(Sfx.COIN)
        val repeatEvery = every
        scope.launch {
            when {
                editing != null -> graph.money.edit(editing.id, person, minor, way, date, note)
                repeatEvery != null -> {
                    val each = eachParsed ?: return@launch
                    // The starting amount goes in once (never on a future day), then the repeat adds [each].
                    val startId = if (minor > 0) graph.money.add(person, minor, way, minOf(date, LocalDate.now()), note) else null
                    val id = graph.money.repeat(person, each, way, repeatEvery, date, timesParsed, note)
                    val start = if (startId != null) MoneyFormat.amount(minor) + " now, then " else ""
                    onNotice(Notice("Adds $start${MoneyFormat.amount(each)} ${Repeats.label(repeatEvery)}. Stop it on ${person.trim()}'s page.") {
                        graph.money.undoRepeat(id)
                        if (startId != null) graph.money.delete(startId)
                    })
                }
                else -> graph.money.add(person, minor, way, date, note)
            }
            onNavigate(PanelScreen.MoneyPerson(person.trim()))
        }
    }

    Column(Modifier.fillMaxWidth()) {
        SheetTop(dragHandle) {
            Row(Modifier.padding(start = 16.dp, end = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (editing != null) "Change this" else "Add money", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).semantics { heading() })
                SoftIconButton(Icons.Close, "Cancel", onClick = { onNavigate(screen.back) })
            }
        }
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Segmented(
                options = listOf(MoneyWay.GAVE, MoneyWay.GOT),
                selected = way,
                label = { if (it == MoneyWay.GAVE) "I gave" else "I got" },
                onSelect = { way = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (way == MoneyWay.GAVE) "You lent it or paid for them: they owe you more." else "They lent it, paid for you, or paid you back: you owe them more.",
                style = MaterialTheme.typography.bodySmall,
            )
            Field(
                value = person,
                onChange = { person = it },
                label = "Who",
                placeholder = "Name",
                error = if (tried && !nameOk) "Add a name" else null,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
            val names = Ledger.names(entries).filter { it.startsWith(person.trim(), ignoreCase = true) && !it.equals(person.trim(), ignoreCase = true) }.take(6)
            if (names.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    names.forEach { n -> Pill(n, Nomi.Mist, Nomi.CocoaBody, onClick = { person = n }) }
                }
            }
            Field(
                value = amount,
                onChange = { amount = it },
                label = if (every != null) "Starting amount (added once)" else "How much",
                placeholder = if (every != null) "0 (optional)" else "0",
                prefix = MoneyFormat.symbol(),
                error = if (tried && startMinor == null) "Type an amount, like 250 or 99.50" else null,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                big = true,
            )
            if (editing == null) {
                Text("Repeat", style = MaterialTheme.typography.labelLarge)
                Segmented(
                    options = listOf(null, RepeatEvery.DAY, RepeatEvery.WEEK, RepeatEvery.MONTH),
                    selected = every,
                    label = {
                        when (it) {
                            null -> "Once"
                            RepeatEvery.DAY -> "Daily"
                            RepeatEvery.WEEK -> "Weekly"
                            RepeatEvery.MONTH -> "Monthly"
                        }
                    },
                    onSelect = {
                        every = it
                        // Money added once can't be in the future.
                        if (it == null && date.isAfter(LocalDate.now())) date = LocalDate.now()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val repeating = every
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (repeating != null) "Starts" else "When", style = MaterialTheme.typography.labelLarge)
                Pill(
                    MoneyFormat.day(date),
                    Nomi.LaterBg,
                    Nomi.LaterInk,
                    onClick = {
                        DatePickerDialog(context, { _, y, m, d -> date = LocalDate.of(y, m + 1, d) }, date.year, date.monthValue - 1, date.dayOfMonth).apply {
                            if (repeating == null) datePicker.maxDate = System.currentTimeMillis()
                        }.show()
                    },
                )
                if (date != LocalDate.now()) Pill("Today", Nomi.Mist, Nomi.CocoaBody, onClick = { date = LocalDate.now() })
                if (repeating != null && date != LocalDate.now().plusDays(1)) Pill("Tomorrow", Nomi.Mist, Nomi.CocoaBody, onClick = { date = LocalDate.now().plusDays(1) })
            }
            if (repeating != null) {
                Field(
                    value = eachTime,
                    onChange = { eachTime = it },
                    label = "Add each time",
                    placeholder = "100",
                    prefix = MoneyFormat.symbol(),
                    error = if (tried && eachParsed == null) "How much to add each time, like 100" else null,
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    big = true,
                )
                Field(
                    value = times,
                    onChange = { times = it.filter(Char::isDigit).take(4) },
                    label = "How many times",
                    placeholder = "Until you stop it",
                    error = if (tried && !timesOk) "A number from 1 to ${Repeats.MOST_TIMES}, or leave it empty" else null,
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                )
                val each = eachParsed?.let { MoneyFormat.amount(it) } ?: "the amount"
                val start = startMinor?.takeIf { it > 0 }?.let { MoneyFormat.amount(it) + " now, then " }.orEmpty()
                val toWhat = if (way == MoneyWay.GAVE) "what they owe you" else "what you owe them"
                val first = when {
                    date.isAfter(LocalDate.now()) -> "from " + MoneyFormat.dayInSentence(date)
                    date == LocalDate.now() -> "from today, starting now"
                    else -> "from " + MoneyFormat.dayInSentence(date) + " (the days since then are added now)"
                }
                Text(
                    "Adds $start$each to $toWhat ${Repeats.label(repeating)}, $first" +
                        (timesParsed?.takeIf { timesOk }?.let { ", $it ${if (it == 1) "time" else "times"}" } ?: ", until you stop it") + ".",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Field(
                value = note,
                onChange = { note = it.take(140) },
                label = "What for",
                placeholder = "Movie tickets, lunch\u2026 (optional)",
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (editing != null) {
                SoftIconButton(Icons.Trash, "Delete", onClick = {
                    scope.launch {
                        Sounds.play(Sfx.DELETE)
                        val row = graph.money.delete(editing.id)
                        if (row != null) onNotice(Notice("Deleted") { graph.money.putBack(row) })
                        onNavigate(screen.back)
                    }
                })
            }
            ClayButton(if (editing != null) "Save changes" else "Save", onClick = ::save, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ColumnScope.Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboard: KeyboardOptions,
    error: String? = null,
    prefix: String? = null,
    big: Boolean = false,
) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge,
        cursorBrush = SolidColor(Nomi.Caramel),
        keyboardOptions = keyboard,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Nomi.Mist)
                    .then(if (error != null) Modifier.border(1.5.dp, Nomi.Overdue, RoundedCornerShape(18.dp)) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (prefix != null) {
                    Text(prefix, style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge, color = Nomi.Muted)
                    Spacer(Modifier.width(6.dp))
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge, color = Nomi.Faded)
                    }
                    inner()
                }
            }
        },
    )
    if (error != null) Text(error, style = MaterialTheme.typography.labelSmall, color = Nomi.Overdue)
}
