package com.stepcalc.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stepcalc.app.engine.Engine
import com.stepcalc.app.engine.Fmt
import com.stepcalc.app.engine.MathError
import com.stepcalc.app.engine.Raise
import com.stepcalc.app.engine.Solution
import com.stepcalc.app.engine.Step
import com.stepcalc.app.engine.Tx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Orange = Color(0xFFFF7A33)
private val Bg = Color(0xFF0B0B0F)
private val Panel = Color(0xFF17171F)
private val KeyBg = Color(0xFF22222C)
private val KeyFn = Color(0xFF1B1B24)
private val Dim = Color(0xFF9A9AA8)
private val TextC = Color(0xFFEDEDF2)
private val ErrC = Color(0xFFFF6B6B)
private val VarC = Color(0xFF63D2FF)
private val VarBg = Color(0xFF123142)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("stepcalc", Context.MODE_PRIVATE)
        setContent { StepCalcTheme { StepCalcApp(prefs) } }
    }
}

@Composable
private fun StepCalcTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Orange,
            onPrimary = Color.Black,
            background = Bg,
            onBackground = TextC,
            surface = Panel,
            onSurface = TextC
        ),
        content = content
    )
}

// ------------------------------------------------------------------ model

private sealed class Outcome {
    class Ok(val sol: Solution) : Outcome()
    class Err(val msg: String) : Outcome()
}

private fun compute(mode: Int, input: String, deg: Boolean, italian: Boolean): Outcome {
    Fmt.italian = italian
    return try {
        val sol = when (mode) {
            0 -> Engine.calc(input, deg)
            1 -> Engine.simplify(input)
            2 -> Engine.expand(input)
            3 -> Engine.factor(input)
            4 -> Engine.derive(input)
            else -> Engine.solve(input)
        }
        Outcome.Ok(sol)
    } catch (e: MathError) {
        Outcome.Err(Tx.title(e.key, e.args.toList()))
    } catch (e: Throwable) {
        Outcome.Err(Tx.title("err.syntax"))
    }
}

private class HistItem(val mode: Int, val text: String, val result: String)

private fun loadHistory(p: SharedPreferences): List<HistItem> {
    val raw = p.getString("hist", "") ?: ""
    if (raw.isEmpty()) return emptyList()
    return raw.split("\n").mapNotNull { line ->
        val f = line.split("\t")
        if (f.size >= 3) HistItem(f[0].toIntOrNull() ?: 0, f[1], f[2]) else null
    }
}

private fun addHistory(p: SharedPreferences, cur: List<HistItem>, mode: Int, text: String, res: String): List<HistItem> {
    val item = HistItem(mode, text.replace('\n', ' ').replace('\t', ' '), res.replace('\n', ' ').replace('\t', ' '))
    val list = (listOf(item) + cur.filter { !(it.mode == mode && it.text == item.text) }).take(40)
    p.edit().putString("hist", list.joinToString("\n") { it.mode.toString() + "\t" + it.text + "\t" + it.result }).apply()
    return list
}

private val MODES_IT = listOf("Calcola", "Semplifica", "Espandi", "Scomponi", "Deriva", "Risolvi")
private val MODES_EN = listOf("Calculate", "Simplify", "Expand", "Factor", "Differentiate", "Solve")

private val HINT_IT = listOf(
    "Scrivi un'espressione: il risultato appare subito.",
    "Scrivi un'espressione (anche con x) e premi = per semplificarla passo dopo passo.",
    "Scrivi un prodotto o una potenza e premi = per svilupparla.",
    "Scrivi un polinomio e premi = per scomporlo (anche con la regola di Ruffini).",
    "Scrivi una funzione di x e premi = per derivarla con tutti i passaggi.",
    "Scrivi un'equazione (senza = vale = 0) e premi = per risolverla con i passaggi."
)
private val HINT_EN = listOf(
    "Type an expression: the result shows up right away.",
    "Type an expression (x allowed) and press = to simplify it step by step.",
    "Type a product or a power and press = to expand it.",
    "Type a polynomial and press = to factor it (Ruffini's rule included).",
    "Type a function of x and press = to differentiate it with every step.",
    "Type an equation (without = it means = 0) and press = to solve it with the steps."
)
private val EXAMPLES = listOf(
    listOf("400/64", "sqrt(2)*5", "sin(30)"),
    listOf("(x+1)^2-(x-1)^2", "(x^2-1)/(x-1)", "3(x-2)+4-(2x+7)"),
    listOf("(x+1)^3", "(2x-3)(x+4)", "(x-2)^2(x+1)"),
    listOf("x^3-6x^2+11x-6", "6x^2+5x-4", "x^4-1"),
    listOf("3x^4-2sin(x)", "(x^2+1)/(x-1)", "x^2*e^x"),
    listOf("x^2-5x+6=0", "2(x-3)+4=x+1", "x^4-5x^2+4=0", "1/x+1/(x-1)=2")
)

private val MINUS1 = Regex("(?<=\\s)-(?=\\s)")
private val MINUS2 = Regex("(^|(?<=[=(\\s]))-(?=\\S)")

private fun pretty(s: String): String {
    if (s.isNotEmpty() && s.trim().all { it == '-' }) return s
    return s.replace(MINUS1, "−").replace(MINUS2, "−")
}

/** Text with exponents raised, so no caret is ever shown. cursor = index in the stored text (or -1 for none). */
private fun rich(s: String, size: Float, cursor: Int = -1): AnnotatedString {
    val ps = Raise.pieces(pretty(s), cursor)
    return buildAnnotatedString {
        for (p in ps) {
            if (p.cursor) {
                if (p.raised) withStyle(SpanStyle(color = Orange, baselineShift = BaselineShift.Superscript, fontSize = (size * 0.62f).sp)) { append("|") }
                else withStyle(SpanStyle(color = Orange)) { append("|") }
            } else if (p.raised) {
                withStyle(SpanStyle(color = if (p.ghost) Dim else Color.Unspecified, baselineShift = BaselineShift.Superscript, fontSize = (size * 0.62f).sp)) { append(p.text) }
            } else {
                append(p.text)
            }
        }
    }
}

private val TOKENS = listOf(
    "arcsen(", "arcsin(", "arccos(", "arctan(", "arctg(", "senh(", "sinh(", "cosh(", "tanh(",
    "sen(", "sin(", "cos(", "tan(", "tg(", "abs(", "ln(", "lg(", "√(", "∛(", "e^("
).sortedByDescending { it.length }

private fun tokenLen(before: String): Int {
    for (t in TOKENS) if (before.endsWith(t)) return t.length
    return 1
}

private class Key(val label: String, val insert: String?, val action: String?, val kind: Int)

private fun dk(l: String, kind: Int = 0) = Key(l, l, null, kind)
private fun fk(l: String, ins: String) = Key(l, ins, null, 2)
private fun ak(l: String, act: String, kind: Int = 1) = Key(l, null, act, kind)

private fun buildPages(): List<List<List<Key>>> {
    val sin = Fmt.fnName("sin")
    val cos = Fmt.fnName("cos")
    val tan = Fmt.fnName("tan")
    val asin = Fmt.fnName("asin")
    val acos = Fmt.fnName("acos")
    val atan = Fmt.fnName("atan")
    val p1 = listOf(
        listOf(dk("("), dk(")"), fk("√", "√("), fk("%", "%"), ak("⌫", "back")),
        listOf(dk("7"), dk("8"), dk("9"), dk("÷", 1), ak("AC", "clear")),
        listOf(dk("4"), dk("5"), dk("6"), dk("×", 1), ak("◀", "left")),
        listOf(dk("1"), dk("2"), dk("3"), dk("−", 1), ak("▶", "right")),
        listOf(dk("0"), dk("."), dk("π"), dk("+", 1), ak("=", "run", 3))
    )
    val p2 = listOf(
        listOf(fk(sin, "$sin("), fk(cos, "$cos("), fk(tan, "$tan("), fk("√", "√("), ak("⌫", "back")),
        listOf(fk(asin, "$asin("), fk(acos, "$acos("), fk(atan, "$atan("), fk("∛", "∛("), ak("AC", "clear")),
        listOf(fk("ln", "ln("), fk("lg", "lg("), fk("eˣ", "e^("), fk("|x|", "abs("), ak("◀", "left")),
        listOf(dk("e"), dk("π"), dk("("), dk(")"), ak("▶", "right")),
        listOf(fk("n!", "!"), fk("%", "%"), fk(";", ";"), fk("x⁻¹", "^(-1)"), ak("=", "run", 3))
    )
    return listOf(p1, p2)
}

/** Always visible on both pages: the variables x and y (big, coloured), the exponent keys and the equals sign. */
private fun buildVarRow(): List<Key> = listOf(
    Key("x", "x", null, 4), Key("y", "y", null, 4), Key("xⁿ", "^", null, 1), Key("x²", "^2", null, 1), Key("=", "=", null, 2)
)

// ------------------------------------------------------------------ main screen

@Composable
private fun StepCalcApp(prefs: SharedPreferences) {
    var lang by remember { mutableStateOf(prefs.getString("lang", "it") ?: "it") }
    var deg by remember { mutableStateOf(prefs.getBoolean("deg", true)) }
    var showExpl by remember { mutableStateOf(prefs.getBoolean("theory", false)) }
    val ita = lang == "it"
    Fmt.italian = ita

    var mode by rememberSaveable { mutableStateOf(0) }
    var text by rememberSaveable { mutableStateOf("") }
    var cursor by rememberSaveable { mutableStateOf(0) }
    var page by rememberSaveable { mutableStateOf(0) }
    var keypadOpen by rememberSaveable { mutableStateOf(true) }
    var activeText by rememberSaveable { mutableStateOf("") }
    var runKey by remember { mutableStateOf(0) }
    var submitted by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<Outcome?>(null) }
    var history by remember { mutableStateOf(loadHistory(prefs)) }
    var showHistory by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val pagesList = remember(lang) { buildPages() }
    val varRow = remember { buildVarRow() }

    val input = if (mode == 0) text else activeText
    LaunchedEffect(input, mode, lang, deg, runKey) {
        if (input.isBlank()) {
            outcome = null
        } else {
            val res = withContext(Dispatchers.Default) { compute(mode, input, deg, lang == "it") }
            outcome = res
        }
    }
    LaunchedEffect(text) {
        submitted = false
        if (mode != 0 && activeText != text) activeText = ""
    }

    fun insert(s: String) {
        val c = cursor.coerceIn(0, text.length)
        text = text.substring(0, c) + s + text.substring(c)
        cursor = c + s.length
    }

    fun backspace() {
        val c = cursor.coerceIn(0, text.length)
        if (c > 0) {
            val n = tokenLen(text.substring(0, c))
            text = text.substring(0, c - n) + text.substring(c)
            cursor = c - n
        }
    }

    fun runNow() {
        if (text.isBlank()) return
        if (mode == 0) {
            submitted = true
            val o = outcome
            if (o is Outcome.Ok) history = addHistory(prefs, history, mode, text, o.sol.answers.firstOrNull() ?: "")
        } else {
            activeText = text
            runKey++
            history = addHistory(prefs, history, mode, text, "")
        }
    }

    fun onKey(k: Key) {
        val a = k.action
        if (a == null) {
            val s = k.insert
            if (s != null) insert(s)
        } else if (a == "back") backspace()
        else if (a == "clear") { text = ""; cursor = 0 }
        else if (a == "left") { if (cursor > 0) cursor = cursor - 1 }
        else if (a == "right") { if (cursor < text.length) cursor = cursor + 1 }
        else if (a == "run") runNow()
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        // top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("StepCalc", color = Orange, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (mode == 0) Pill(if (deg) "DEG" else "RAD") { deg = !deg; prefs.edit().putBoolean("deg", deg).apply() }
            Pill(if (ita) "IT" else "EN") { lang = if (ita) "en" else "it"; prefs.edit().putString("lang", lang).apply() }
            Pill(if (ita) "Cronologia" else "History") { showHistory = true }
        }
        // modes
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp)) {
            val names = if (ita) MODES_IT else MODES_EN
            names.forEachIndexed { i, n ->
                Pill(n, selected = mode == i) {
                    mode = i
                    activeText = if (i != 0 && text.isNotBlank()) text else ""
                    submitted = false
                    runKey++
                }
            }
        }
        // expression display
        Box(
            Modifier.fillMaxWidth().background(Panel).clickable { draft = text; showEdit = true }
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val cur = cursor.coerceIn(0, text.length)
            val shown = if (text.isEmpty()) buildAnnotatedString {
                withStyle(SpanStyle(color = Dim)) { append(if (ita) "Scrivi qui…" else "Type here…") }
            } else rich(text, 30f, cur)
            ScrollLine(shown, 30, TextC, false, true, cur == text.length)
        }
        // result area
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val o = outcome
            if (input.isBlank() || o == null) {
                HintView(mode, ita) { ex ->
                    text = ex
                    cursor = ex.length
                    if (mode != 0) {
                        activeText = ex
                        runKey++
                    }
                }
            } else if (mode == 0) {
                CalcResult(o, submitted)
            } else if (o is Outcome.Err) {
                Text(o.msg, color = ErrC, fontSize = 16.sp, modifier = Modifier.padding(16.dp))
            } else if (o is Outcome.Ok) {
                StepsView(
                    o.sol, showExpl, ita,
                    { v -> showExpl = v; prefs.edit().putBoolean("theory", v).apply() },
                    { s -> clipboard.setText(AnnotatedString(s)) }
                )
            }
        }
        // keypad
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Pill("123", selected = page == 0) { page = 0; keypadOpen = true }
            Pill("f(x)", selected = page == 1) { page = 1; keypadOpen = true }
            Spacer(Modifier.weight(1f))
            Pill(if (keypadOpen) "▾" else "▴") { keypadOpen = !keypadOpen }
        }
        if (keypadOpen) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
                Row(Modifier.fillMaxWidth().height(50.dp)) {
                    varRow.forEach { k -> KeyButton(k, Modifier.weight(1f).fillMaxHeight()) { onKey(k) } }
                }
                pagesList[page].forEach { row ->
                    Row(Modifier.fillMaxWidth().height(46.dp)) {
                        row.forEach { k -> KeyButton(k, Modifier.weight(1f).fillMaxHeight()) { onKey(k) } }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }

    if (showEdit) {
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text(if (ita) "Scrivi l'espressione" else "Type the expression") },
            text = {
                val fr = remember { FocusRequester() }
                LaunchedEffect(Unit) { try { fr.requestFocus() } catch (e: Exception) { } }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(fr)
                )
            },
            confirmButton = {
                TextButton(onClick = { text = draft; cursor = draft.length; showEdit = false }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showEdit = false }) { Text(if (ita) "Annulla" else "Cancel") }
            }
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text(if (ita) "Cronologia" else "History") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (history.isEmpty()) Text(if (ita) "Vuota" else "Empty", color = Dim)
                    history.forEach { h ->
                        Column(
                            Modifier.fillMaxWidth().clickable {
                                mode = h.mode
                                text = h.text
                                cursor = h.text.length
                                activeText = if (h.mode != 0) h.text else ""
                                runKey++
                                showHistory = false
                            }.padding(vertical = 8.dp)
                        ) {
                            Text((if (ita) MODES_IT else MODES_EN)[h.mode], color = Orange, fontSize = 12.sp)
                            Text(rich(h.text, 16f), fontSize = 16.sp)
                            if (h.result.isNotEmpty()) Text(rich("= " + h.result, 14f), color = Dim, fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) { Text(if (ita) "Chiudi" else "Close") }
            },
            dismissButton = {
                TextButton(onClick = { history = emptyList(); prefs.edit().remove("hist").apply() }) {
                    Text(if (ita) "Cancella" else "Clear")
                }
            }
        )
    }
}

// ------------------------------------------------------------------ pieces

@Composable
private fun Pill(label: String, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 3.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Orange else KeyBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(rich(label, 13f), color = if (selected) Color.Black else TextC, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun KeyButton(key: Key, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (key.kind == 3) Orange else if (key.kind == 4) VarBg else if (key.kind == 0) KeyBg else KeyFn
    val fg = if (key.kind == 3) Color.Black else if (key.kind == 4) VarC else if (key.kind == 1) Orange else if (key.kind == 2) Dim else TextC
    val size = if (key.kind == 4) 28.sp else if (key.kind == 2) (if (key.label.length > 3) 12.sp else 15.sp) else 22.sp
    Box(
        modifier.padding(3.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            rich(key.label, size.value),
            color = fg,
            fontSize = size,
            fontWeight = FontWeight.Medium,
            fontStyle = if (key.kind == 4) FontStyle.Italic else FontStyle.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun ScrollLine(text: AnnotatedString, size: Int, color: Color, mono: Boolean, end: Boolean, follow: Boolean) {
    val sc = rememberScrollState()
    LaunchedEffect(text, follow) { if (follow) sc.scrollTo(sc.maxValue) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(sc),
        horizontalArrangement = if (end) Arrangement.End else Arrangement.Start
    ) {
        Text(
            text,
            fontSize = size.sp,
            color = color,
            maxLines = 1,
            softWrap = false,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
        )
    }
}

@Composable
private fun CalcResult(o: Outcome, submitted: Boolean) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp), horizontalAlignment = Alignment.End) {
        if (o is Outcome.Ok) {
            val a = o.sol.answers
            if (a.isNotEmpty()) ScrollLine(rich(a[0], 44f), 44, TextC, false, true, true)
            for (i in 1 until a.size) ScrollLine(rich(a[i], 20f), 20, Dim, false, true, true)
        } else if (o is Outcome.Err && submitted) {
            Text(o.msg, color = ErrC, fontSize = 16.sp)
        }
    }
}

@Composable
private fun HintView(mode: Int, ita: Boolean, onExample: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(if (ita) HINT_IT[mode] else HINT_EN[mode], color = Dim, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        Text(if (ita) "Esempi" else "Examples", color = Dim, fontSize = 12.sp)
        EXAMPLES[mode].forEach { ex ->
            Spacer(Modifier.height(6.dp))
            Pill(ex) { onExample(ex) }
        }
    }
}

@Composable
private fun StepsView(sol: Solution, showExpl: Boolean, ita: Boolean, onToggleExpl: (Boolean) -> Unit, onCopy: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (ita) "Risultato" else "Result", color = Orange, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Pill(if (ita) "Copia" else "Copy") { onCopy(sol.answers.joinToString("\n")) }
            }
            Spacer(Modifier.height(6.dp))
            SelectionContainer {
                Column {
                    sol.answers.forEach { Text(rich(it, 20f), fontSize = 20.sp, color = TextC) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (sol.steps.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (ita) "Passaggi" else "Steps", fontWeight = FontWeight.Bold, color = TextC, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                Text(if (ita) "Teoria" else "Theory", color = Dim, fontSize = 13.sp)
                Spacer(Modifier.width(6.dp))
                Switch(checked = showExpl, onCheckedChange = onToggleExpl)
            }
            var n = 0
            sol.steps.forEach { st ->
                if (st.depth == 0) n++
                StepCard(if (st.depth == 0) "$n." else "•", st, showExpl)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StepCard(label: String, st: Step, showExpl: Boolean) {
    Column(
        Modifier.fillMaxWidth()
            .padding(start = (st.depth * 14).dp, top = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Panel)
            .padding(12.dp)
    ) {
        Text(
            rich(label + " " + st.title, 15f),
            fontWeight = FontWeight.SemiBold,
            color = if (st.depth == 0) Orange else TextC,
            fontSize = 15.sp
        )
        if (st.note.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(rich(st.note, 14f), color = TextC, fontSize = 14.sp)
        }
        for (m in st.math) {
            Spacer(Modifier.height(5.dp))
            val mono = m.contains('|') || m.startsWith(" ")
            ScrollLine(rich(m, 19f), 19, TextC, mono, false, false)
        }
        if (showExpl) {
            val ex = st.explanation
            if (ex.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(rich(ex, 13f), color = Dim, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}
