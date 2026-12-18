@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package ma.juris.ui

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import ma.juris.core.TextCompare
import ma.juris.core.TextCompare.CompareUnit
import ma.juris.core.TextCompare.SegKind
import ma.juris.core.TextCompare.Status
import ma.juris.data.ArticleEntity

/** مصدر أحد النصين: مادة من التطبيق (قانون + رقم)، أو نص حرّ يلصقه المستخدم (مثلاً نسخة قديمة من المادة). */
private class CompareSlot {
    var mode by mutableIntStateOf(0)
    var lawId by mutableStateOf("")
    var number by mutableStateOf("")
    var free by mutableStateOf("")
    var article by mutableStateOf<ArticleEntity?>(null)

    val text: String get() = if (mode == 1) free else article?.text.orEmpty()

    fun swapWith(o: CompareSlot) {
        val m = mode; mode = o.mode; o.mode = m
        val l = lawId; lawId = o.lawId; o.lawId = l
        val n = number; number = o.number; o.number = n
        val f = free; free = o.free; o.free = f
        val a = article; article = o.article; o.article = a
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SlotCard(title: String, slot: CompareSlot, laws: List<ma.juris.data.LawEntity>, app: ma.juris.JurisApp) {
    val cs = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }

    // تحليل الرقم المكتوب إلى مادة (بعد توقف قصير عن الكتابة)
    LaunchedEffect(slot.mode, slot.lawId, slot.number) {
        if (slot.mode != 0) return@LaunchedEffect
        if (slot.lawId.isEmpty() || slot.number.isBlank()) { slot.article = null; return@LaunchedEffect }
        if (slot.article?.number == slot.number && slot.article?.lawId == slot.lawId) return@LaunchedEffect
        delay(250)
        slot.article = app.repo.searchNumber(slot.lawId, slot.number).firstOrNull()
    }

    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = cs.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = slot.mode == 0, onClick = { slot.mode = 0 }, label = { Text("مادة من التطبيق") })
                FilterChip(selected = slot.mode == 1, onClick = { slot.mode = 1 }, label = { Text("نص ملصوق") })
            }
            if (slot.mode == 0) {
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            laws.firstOrNull { it.id == slot.lawId }?.title ?: "اختر القانون…",
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = menu, onDismissRequest = { menu = false },
                        modifier = Modifier.heightIn(max = 320.dp), shape = RoundedCornerShape(20.dp),
                    ) {
                        laws.forEach { l ->
                            DropdownMenuItem(
                                text = { Text(l.title, fontWeight = if (l.id == slot.lawId) FontWeight.Bold else FontWeight.Normal) },
                                onClick = { slot.lawId = l.id; menu = false },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = slot.number, onValueChange = { slot.number = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                    label = { Text("رقم المادة أو الفصل (مثال: 12 أو 12 مكرر)") },
                )
                val art = slot.article
                val law = laws.firstOrNull { it.id == slot.lawId }
                if (art != null && law != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArticleBadge(articleTitle(law.articleLabel, art.number))
                        Text(
                            art.text.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f),
                        )
                    }
                } else if (slot.lawId.isNotEmpty() && slot.number.isNotBlank()) {
                    Text("لا توجد مادة بهذا الرقم في هذا القانون.", style = MaterialTheme.typography.bodySmall, color = cs.error)
                }
            } else {
                OutlinedTextField(
                    value = slot.free, onValueChange = { slot.free = it },
                    modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 10, shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("الصق النص هنا (مثلاً نسخة قديمة من المادة)…") },
                )
            }
        }
    }
}

// ───────────────────────────── الشاشة ─────────────────────────────

private fun readViewPref(ctx: Context): Int = ctx.getSharedPreferences("compare_prefs", Context.MODE_PRIVATE).getInt("view", -1)
private fun saveViewPref(ctx: Context, v: Int) { ctx.getSharedPreferences("compare_prefs", Context.MODE_PRIVATE).edit().putInt("view", v).apply() }
private fun readPlainPref(ctx: Context): Boolean = ctx.getSharedPreferences("compare_prefs", Context.MODE_PRIVATE).getBoolean("plain", false)
private fun savePlainPref(ctx: Context, v: Boolean) { ctx.getSharedPreferences("compare_prefs", Context.MODE_PRIVATE).edit().putBoolean("plain", v).apply() }

/**
 * «مقارنة نصين» (ميزة اختيارية تُفعَّل من الإعدادات): نصان من مواد التطبيق أو نص ملصوق.
 * تُقسَّم النصوص إلى بنود وتُطابَق بترتيبها، فيُعرض ملخص بالمضاف والمعدّل والمحذوف وما لم يتغيّر،
 * ثم البنود في عرض «موحّد» أو «جنباً إلى جنب».
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CompareScreen(nav: NavHostController, lawId: String, ordinal: Int) {
    val app = rememberApp()
    val ctx = LocalContext.current
    val s by app.settingsState.collectAsState()
    val laws by app.lawsState.collectAsState()
    val a = remember { CompareSlot() }
    val b = remember { CompareSlot() }

    // اختيار المستخدم محفوظ؛ وإن لم يختر فجنباً إلى جنب على الشاشات العريضة (600dp فأكثر)
    var viewPref by remember { mutableIntStateOf(readViewPref(ctx)) }
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val sideBySide = if (viewPref >= 0) viewPref == 1 else wide
    // داخل «موحّد»: عرض النصين كما هما بلا ألوان ولا تحليل (مفيد لمقارنة نصين من قانونين مختلفين)
    var plain by remember { mutableStateOf(readPlainPref(ctx)) }
    var hideUnchanged by rememberSaveable { mutableStateOf(false) }
    var showMarkerOnly by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(lawId, ordinal) {
        if (lawId.isNotEmpty() && ordinal >= 0) {
            app.repo.articleAt(lawId, ordinal)?.let { art -> a.lawId = lawId; a.number = art.number; a.article = art }
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("مقارنة نصين", onBack = { nav.popBackStack() })
        if (!s.compareEnabled) {
            EmptyState("ميزة المقارنة معطّلة. فعّلها من الإعدادات ← ميزات إضافية.", icon = Icons.Filled.SwapVert)
            return@Column
        }
        val ta = a.text
        val tb = b.text
        // الحساب خارج الخيط الرئيسي مع تأخير 300ms بعد آخر تغيير (يُلغى الحساب السابق تلقائياً)
        val result by produceState<TextCompare.Result?>(null, ta, tb) {
            if (ta.isBlank() || tb.isBlank()) { value = null; return@produceState }
            delay(300)
            value = withContext(Dispatchers.Default) { TextCompare.compare(ta, tb) }
        }
        val colors = rememberDiffColors()
        val r = result

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SlotCard("النص السابق", a, laws, app) }
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { a.swapWith(b) }) {
                        Icon(Icons.Filled.SwapVert, contentDescription = null)
                        Text("  تبديل النصين")
                    }
                }
            }
            item { SlotCard("النص الجديد", b, laws, app) }

            when {
                ta.isBlank() || tb.isBlank() -> item { EmptyState("اختر النصين لتظهر الاختلافات بينهما.", icon = Icons.Filled.SwapVert) }
                plain && !sideBySide -> {
                    item {
                        ControlsCard(
                            null, sideBySide, plain, hideUnchanged, showMarkerOnly,
                            onView = { viewPref = if (it) 1 else 0; saveViewPref(ctx, viewPref) },
                            onPlain = { plain = it; savePlainPref(ctx, it) },
                            onHide = { hideUnchanged = it }, onMarker = { showMarkerOnly = it },
                        )
                    }
                    item { PlainTexts(ta, tb) }
                }
                r == null -> item { Text("جارٍ المقارنة…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else -> resultItems(
                    r, colors, sideBySide, plain, hideUnchanged, showMarkerOnly,
                    onView = { viewPref = if (it) 1 else 0; saveViewPref(ctx, viewPref) },
                    onPlain = { plain = it; savePlainPref(ctx, it) },
                    onHide = { hideUnchanged = it },
                    onMarker = { showMarkerOnly = it },
                )
            }
        }
    }
}

private fun LazyListScope.resultItems(
    r: TextCompare.Result,
    c: DiffColors,
    sideBySide: Boolean,
    plain: Boolean,
    hideUnchanged: Boolean,
    showMarkerOnly: Boolean,
    onView: (Boolean) -> Unit,
    onPlain: (Boolean) -> Unit,
    onHide: (Boolean) -> Unit,
    onMarker: (Boolean) -> Unit,
) {
    val sum = r.summary
    item { SummaryCard(sum, c) }
    item { ControlsCard(sum, sideBySide, plain, hideUnchanged, showMarkerOnly, onView, onPlain, onHide, onMarker) }

    // ما لم يتغيّر يُخفى عند الطلب؛ وما تغيّر ترقيمه فقط يعود بمفتاح «إظهار»
    val visible = r.units.filter { u ->
        u.status != Status.UNCHANGED || !hideUnchanged || (u.markerOnly && showMarkerOnly)
    }
    if (sideBySide) stickyHeader { SbsHeader() }
    if (visible.isEmpty()) {
        item { Text("لا توجد بنود للعرض.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    items(visible, key = { it.index }) { u ->
        if (sideBySide) SbsRow(u, c) else UnifiedCard(u, c)
    }
}

// ───────────────────────────── ألوان وتسميات ─────────────────────────────

private class DiffColors(
    val addBg: Color, val addFg: Color, val addBar: Color,
    val modBg: Color, val modFg: Color, val modBar: Color,
    val delBg: Color, val delFg: Color, val delBar: Color,
)

@Composable
private fun rememberDiffColors(): DiffColors {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) {
        DiffColors(
            Color(0xFF1B4D2A), Color(0xFFA5D6A7), Color(0xFF4CAF50),
            Color(0xFF5A3300), Color(0xFFFFCC80), Color(0xFFFF9800),
            Color(0xFF5A1D1D), Color(0xFFEF9A9A), Color(0xFFEF5350),
        )
    } else {
        DiffColors(
            Color(0xFFC8E6C9), Color(0xFF1B5E20), Color(0xFF43A047),
            Color(0xFFFFE0B2), Color(0xFF8A4B00), Color(0xFFFB8C00),
            Color(0xFFFFCDD2), Color(0xFFB71C1C), Color(0xFFE53935),
        )
    }
}

private fun statusName(st: Status) = when (st) {
    Status.MODIFIED -> "معدّل"
    Status.ADDED -> "مضاف"
    Status.REMOVED -> "محذوف"
    Status.UNCHANGED -> "بدون تغيير"
}

/** «البند 2» إن كان للبند رقم، وإلا «الفقرة N» بترتيبه. */
private fun unitLabel(u: CompareUnit): String {
    val raw = (if (u.newIndex >= 0 && u.newMarker.isNotEmpty()) u.newMarker else u.oldMarker.ifEmpty { u.newMarker })
        .trim { !it.isLetterOrDigit() }
    if (raw.isNotEmpty()) return "البند $raw"
    return "الفقرة ${(if (u.newIndex >= 0) u.newIndex else u.oldIndex) + 1}"
}

private fun badgeText(u: CompareUnit): String = buildString {
    append(statusName(u.status)).append(" · ").append(unitLabel(u))
    if (u.markerOnly) append(" · الترقيم فقط")
    if (u.moved) append(" · منقول")
}

private fun barColor(st: Status, c: DiffColors, neutral: Color) = when (st) {
    Status.MODIFIED -> c.modBar
    Status.ADDED -> c.addBar
    Status.REMOVED -> c.delBar
    Status.UNCHANGED -> neutral
}

private fun bgFg(st: Status, c: DiffColors, neutralBg: Color, neutralFg: Color): Pair<Color, Color> = when (st) {
    Status.MODIFIED -> c.modBg to c.modFg
    Status.ADDED -> c.addBg to c.addFg
    Status.REMOVED -> c.delBg to c.delFg
    Status.UNCHANGED -> neutralBg to neutralFg
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** الإضافة بخلفية خضراء، والحذف بخلفية حمراء مع شطب (فلا يعتمد المعنى على اللون وحده). */
private fun annotate(segs: List<TextCompare.Seg>, c: DiffColors): AnnotatedString = buildAnnotatedString {
    segs.forEachIndexed { i, sg ->
        if (i > 0) append(" ")
        when (sg.kind) {
            SegKind.INSERT -> withStyle(SpanStyle(background = c.addBg, color = c.addFg, fontWeight = FontWeight.Bold)) { append(sg.text) }
            SegKind.DELETE -> withStyle(SpanStyle(background = c.delBg, color = c.delFg, textDecoration = TextDecoration.LineThrough)) { append(sg.text) }
            SegKind.EQUAL -> append(sg.text)
        }
    }
}

// ───────────────────────────── الملخص والتحكم ─────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(sum: TextCompare.Summary, c: DiffColors) {
    val cs = MaterialTheme.colorScheme
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sum.identicalInMeaning) {
                Text("النصان متطابقان في المعنى", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (l in TextCompare.summaryLabels(sum)) {
                        val (bg, fg) = bgFg(l.status, c, cs.surfaceVariant, cs.onSurfaceVariant)
                        Pill(l.text, bg, fg)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControlsCard(
    sum: TextCompare.Summary?,
    sideBySide: Boolean,
    plain: Boolean,
    hideUnchanged: Boolean,
    showMarkerOnly: Boolean,
    onView: (Boolean) -> Unit,
    onPlain: (Boolean) -> Unit,
    onHide: (Boolean) -> Unit,
    onMarker: (Boolean) -> Unit,
) {
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = !sideBySide, onClick = { onView(false) }, label = { Text("موحّد") })
                FilterChip(selected = sideBySide, onClick = { onView(true) }, label = { Text("جنباً إلى جنب") })
            }
            if (!sideBySide) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("عرض النصين كما هما (بلا ألوان)", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = plain, onCheckedChange = onPlain)
                }
            }
            if (sum != null && sum.unchanged > 0) {
                OutlinedButton(onClick = { onHide(!hideUnchanged) }) {
                    Text(if (hideUnchanged) "إظهار ما لم يتغيّر" else "إخفاء ما لم يتغيّر")
                }
            }
            if (sum != null && sum.markerOnly > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        TextCompare.markerOnlyLine(sum.markerOnly), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("إظهار", style = MaterialTheme.typography.labelMedium)
                    Switch(checked = showMarkerOnly, onCheckedChange = onMarker)
                }
            }
        }
    }
}

// ───────────────────────────── النصان كما هما ─────────────────────────────

/** النصان كما أُدخلا بلا ألوان ولا تحليل ولا بطاقات، ليعاينهما المستخدم ويقارن بنفسه. */
@Composable
private fun PlainTexts(oldText: String, newText: String) {
    SelectionContainer {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("النص السابق", fontWeight = FontWeight.Bold)
                Text(oldText.trim(), style = MaterialTheme.typography.bodyLarge)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("النص الجديد", fontWeight = FontWeight.Bold)
                Text(newText.trim(), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

// ───────────────────────────── العرض الموحّد ─────────────────────────────

@Composable
private fun UnifiedCard(u: CompareUnit, c: DiffColors) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    var open by remember(u.index) { mutableStateOf(false) }
    val (bg, fg) = bgFg(u.status, c, cs.surfaceVariant, cs.onSurfaceVariant)
    val dim = u.status == Status.UNCHANGED
    val clickable = u.status == Status.MODIFIED

    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(shape)
            .background(cs.surface).border(1.dp, cs.outlineVariant, shape)
            .then(if (clickable) Modifier.clickable { open = !open } else Modifier),
    ) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(barColor(u.status, c, cs.outline.copy(alpha = 0.5f))))
        Column(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(badgeText(u), bg, fg)
            val text: AnnotatedString = when (u.status) {
                Status.ADDED -> AnnotatedString(u.newText)
                Status.REMOVED -> annotate(u.segments, c)
                Status.UNCHANGED -> AnnotatedString(u.newText)
                Status.MODIFIED -> annotate(u.segments, c)
            }
            Text(
                text, style = MaterialTheme.typography.bodyLarge,
                color = if (dim) cs.onSurface.copy(alpha = 0.6f) else cs.onSurface,
            )
            if (clickable) {
                if (open) {
                    ChangeBlock("كان:", u.oldText, cs.surfaceVariant, cs.onSurface)
                    ChangeBlock("صار:", u.newText, c.addBg, c.addFg)
                } else {
                    Text("اضغط لعرض «كان / صار»", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ChangeBlock(title: String, body: String, bg: Color, fg: Color) {
    Column(Modifier.fillMaxWidth().background(bg, RoundedCornerShape(12.dp)).padding(10.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Bold)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = fg)
    }
}

// ───────────────────────────── جنباً إلى جنب ─────────────────────────────

@Composable
private fun SbsHeader() {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(cs.background).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (t in listOf("النص السابق", "النص الجديد")) {
            Text(
                t, modifier = Modifier.weight(1f).background(cs.primaryContainer, RoundedCornerShape(12.dp)).padding(vertical = 8.dp),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun SbsRow(u: CompareUnit, c: DiffColors) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = bgFg(u.status, c, cs.surfaceVariant, cs.onSurfaceVariant)
    val edge = barColor(u.status, c, cs.outlineVariant)
    val dim = u.status == Status.UNCHANGED
    val textColor = if (dim) cs.onSurface.copy(alpha = 0.6f) else cs.onSurface
    val shape = RoundedCornerShape(12.dp)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill(badgeText(u), bg, fg)
        // في الاتجاه من اليمين إلى اليسار: أول عمود على اليمين (النص السابق)، والثاني على اليسار (النص الجديد)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (u.status == Status.ADDED) EmptyCell(Modifier.weight(1f).fillMaxHeight(), cs.outline)
            else Box(Modifier.weight(1f).fillMaxHeight().clip(shape).background(cs.surface).border(1.dp, edge, shape).padding(10.dp)) {
                Text(annotate(u.oldSegments, c), style = MaterialTheme.typography.bodyMedium, color = textColor)
            }
            if (u.status == Status.REMOVED) EmptyCell(Modifier.weight(1f).fillMaxHeight(), cs.outline)
            else Box(Modifier.weight(1f).fillMaxHeight().clip(shape).background(cs.surface).border(1.dp, edge, shape).padding(10.dp)) {
                val t = if (u.status == Status.ADDED || u.status == Status.UNCHANGED) AnnotatedString(u.newText) else annotate(u.newSegments, c)
                Text(t, style = MaterialTheme.typography.bodyMedium, color = textColor)
            }
        }
    }
}

/** خلية فارغة منقّطة للمضاف (لا مقابل في السابق) وللمحذوف (لا مقابل في الجديد). */
@Composable
private fun EmptyCell(modifier: Modifier, line: Color) {
    Box(
        modifier.drawBehind {
            drawRoundRect(
                color = line, cornerRadius = CornerRadius(12.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))),
            )
        }.padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("لا يوجد مقابل", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
