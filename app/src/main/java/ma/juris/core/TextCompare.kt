package ma.juris.core

/**
 * مقارنة نصين قانونيين على مستوى «الوحدات» (سطر أو بند أو جملة) ثم على مستوى الكلمات داخل الوحدة المعدّلة.
 * دالة نقية بلا أي اعتماد على أندرويد ليسهل اختبارها.
 *
 * التطبيع (للمقارنة فقط، والنص الأصلي يبقى للعرض): حذف التشكيل والتطويل، توحيد الألف والياء والتاء المربوطة،
 * حذف علامات الترقيم، توحيد الأرقام، وفصل ترقيم البنود («1.» «1-» «-» «أ.») عن النص: فرق الترقيم وحده
 * ليس تغييراً ويُحصى في عدّاد منفصل.
 */
object TextCompare {
    enum class Status { UNCHANGED, MODIFIED, ADDED, REMOVED }
    enum class SegKind { EQUAL, INSERT, DELETE }

    /** قطعة بنص الأصل. في EQUAL يحمل [text] نص الجديد و[oldText] نص السابق (قد يختلفان في الترقيم فقط). */
    class Seg(val kind: SegKind, val text: String, val oldText: String = text)

    class CompareUnit(
        /** ترتيب الوحدة في النتيجة (بترتيب النص الجديد، والمحذوفة بعد أقرب جار مطابق). */
        val index: Int,
        val status: Status,
        val oldText: String,
        val newText: String,
        val oldMarker: String,
        val newMarker: String,
        /** ترتيب الوحدة في النص السابق/الجديد (من 0)، أو -1 إن لم توجد. */
        val oldIndex: Int,
        val newIndex: Int,
        val segments: List<Seg>,
        /** اختلف ترقيم البند (أو وُجد في طرف دون آخر). */
        val markerChanged: Boolean,
        /** نُقلت الوحدة من موضعها (مطابقة خارج الترتيب). */
        val moved: Boolean,
        /** اختلفت كلمات الوحدة بنسبة تفوق 60% فتُعرض استبدالاً كاملاً. */
        val fullReplace: Boolean,
    ) {
        /** وحدة لم يتغير نصها وإنما ترقيمها فقط. */
        val markerOnly: Boolean get() = status == Status.UNCHANGED && markerChanged

        /** مقاطع الجهة القديمة: المشترك والمحذوف. */
        val oldSegments: List<Seg>
            get() = segments.filter { it.kind != SegKind.INSERT }
                .map { if (it.kind == SegKind.EQUAL) Seg(SegKind.EQUAL, it.oldText) else it }

        /** مقاطع الجهة الجديدة: المشترك والمضاف. */
        val newSegments: List<Seg> get() = segments.filter { it.kind != SegKind.DELETE }
    }

    class Summary(
        val added: Int,
        val modified: Int,
        val removed: Int,
        /** يشمل ما تغيّر ترقيمه فقط. */
        val unchanged: Int,
        /** من بين «بدون تغيير»: ما تغيّر ترقيمه فقط. */
        val markerOnly: Int,
    ) {
        val identicalInMeaning: Boolean get() = added == 0 && modified == 0 && removed == 0
    }

    class Result(val units: List<CompareUnit>, val summary: Summary)

    // ───────────────────────────── التطبيع ─────────────────────────────

    private fun isIgnorable(c: Char): Boolean =
        c in '\u064B'..'\u065F' || c == '\u0670' || c == '\u0640' ||
            c in '\u06D6'..'\u06ED' || c == '\u200E' || c == '\u200F' ||
            c == '\u200C' || c == '\u200D' || c == '\u061C'

    private fun mapChar(c: Char): Char = when (c) {
        'أ', 'إ', 'آ', '\u0671' -> 'ا'
        'ى', 'ئ', '\u06CC' -> 'ي'
        'ؤ' -> 'و'
        'ة' -> 'ه'
        '\u06A9' -> 'ك'
        in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
        in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
        else -> c
    }

    /** تطبيع كلمة واحدة: بلا تشكيل ولا تطويل ولا ترقيم، بحروف موحّدة. */
    fun normalizeWord(w: String): String {
        val sb = StringBuilder(w.length)
        for (ch in w) {
            if (isIgnorable(ch)) continue
            val c = mapChar(ch)
            if (c.isLetterOrDigit()) sb.append(c.lowercaseChar())
        }
        return sb.toString()
    }

    private val wsRe = Regex("\\s+")

    /** تطبيع نص كامل: كلمات مطبَّعة مفصولة بمسافة (للمقارنة فقط). */
    fun normalize(text: String): String =
        text.trim().split(wsRe).map { normalizeWord(it) }.filter { it.isNotEmpty() }.joinToString(" ")

    // ───────────────────────────── التقسيم إلى وحدات ─────────────────────────────

    // ترقيم البند في أول السطر: «(1)» «(أ)» «1.» «1-» «1)» «أ.» «أ-» «-» «•». لا يُؤخذ «1.58» لأن بعد النقطة رقماً.
    private val markerRe = Regex(
        "^\\s*(?:\\(\\s*(?:[0-9٠-٩]{1,3}|[أ-ي])\\s*\\)|[0-9٠-٩]{1,3}\\s*[.\\-–—)ـ](?![0-9٠-٩])|[أ-ي]\\s*[.\\-–—)ـ](?=\\s)|[-–—•*·](?=\\s))\\s*",
    )

    private class RawUnit(val marker: String, val text: String)

    private fun wordCount(s: String) = s.trim().split(wsRe).count { it.isNotEmpty() }

    private fun isSentenceEnd(c: Char) = c == '.' || c == '؛' || c == ';' || c == '!' || c == '؟' || c == '?' || c == '…' || c == ':'

    /** تقسيم على الجمل؛ «:» تنهي الجملة الافتتاحية، ولا تُقسَّم الأرقام القانونية مثل «1.58.376» لأن بعد نقطتها ما ليس فراغاً. */
    private fun splitSentences(s: String): List<String> {
        val out = ArrayList<String>()
        var start = 0
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val atEnd = i == s.length - 1
            if (isSentenceEnd(c) && (atEnd || s[i + 1].isWhitespace())) {
                val piece = s.substring(start, i + 1)
                val t = piece.trim()
                // قطعة قصيرة بلا فراغ («1.» «أ-») هي ترقيم بند لا جملة مستقلة
                val isBareMarker = t.length <= 5 && t.none { it.isWhitespace() }
                if (!isBareMarker) {
                    out.add(piece.trim())
                    start = i + 1
                }
            }
            i++
        }
        if (start < s.length) out.add(s.substring(start).trim())
        return out.filter { it.isNotEmpty() }
    }

    private fun splitUnits(text: String): List<RawUnit> {
        val lines = text.replace("\r", "").split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val pieces = if (lines.size == 1 && wordCount(lines[0]) > 15) splitSentences(lines[0]) else lines
        val out = ArrayList<RawUnit>(pieces.size)
        for (p in pieces) {
            val m = markerRe.find(p)
            val marker = m?.value?.trim().orEmpty()
            val body = (if (m != null) p.substring(m.range.last + 1) else p).trim()
            // سطر ليس فيه إلا الترقيم يُهمل
            if (body.isEmpty() || normalize(body).isEmpty()) continue
            out.add(RawUnit(marker, body))
        }
        return out
    }

    // ───────────────────────────── الكلمات ─────────────────────────────

    private class W(var raw: String, val norm: String)

    /** كلمات النص بنصها الأصلي؛ ورموز الترقيم المنفردة تُلحَق بالكلمة المجاورة. */
    private fun tokens(text: String): List<W> {
        val out = ArrayList<W>()
        var pending = ""
        for (t in text.trim().split(wsRe)) {
            if (t.isEmpty()) continue
            val n = normalizeWord(t)
            if (n.isEmpty()) {
                if (out.isEmpty()) pending = if (pending.isEmpty()) t else "$pending $t"
                else out[out.size - 1].raw += " $t"
            } else {
                out.add(W(if (pending.isEmpty()) t else "$pending $t", n))
                pending = ""
            }
        }
        if (pending.isNotEmpty()) out.add(W(pending, ""))
        return out
    }

    // ───────────────────────────── تشابه الوحدات ─────────────────────────────

    private val stopWords = setOf(
        "في", "من", "علي", "الي", "عن", "او", "ان", "ما", "لا", "هذا", "هذه", "التي", "الذي", "الذين",
        "كما", "قد", "ذلك", "تلك", "هو", "هي", "مع", "بين", "كل", "اذا", "ثم", "و",
    )

    /** تجريد خفيف من «ال» وسوابقها («وال» «بال» «فال» «كال» «لل») لتقدير التشابه فقط. */
    private fun stem(w: String): String {
        var s = w
        if (s.length > 4 && s[0] in "وفبك" && s.startsWith("ال", 1)) s = s.substring(1)
        if (s.length > 4 && s.startsWith("لل")) s = s.substring(2)
        if (s.length > 3 && s.startsWith("ال")) s = s.substring(2)
        return s
    }

    private fun contentKeys(words: List<W>): Set<String> {
        val keys = words.map { it.norm }.filter { it.isNotEmpty() && it !in stopWords }.map { stem(it) }.toSet()
        return if (keys.isNotEmpty()) keys else words.map { it.norm }.filter { it.isNotEmpty() }.toSet()
    }

    private const val THRESHOLD = 0.35f

    private fun similarity(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        var common = 0
        val (small, big) = if (a.size <= b.size) a to b else b to a
        for (x in small) if (x in big) common++
        if (common == 0) return 0f
        val dice = 2f * common / (a.size + b.size)
        val overlap = common.toFloat() / minOf(a.size, b.size)
        // أخذنا أكبر القيمتين؛ فالبند القديم القصير الذي توسّع في الجديد (مثل البند 2) يبقى مطابقاً له
        return maxOf(dice, 0.8f * overlap)
    }

    private class U(val marker: String, val text: String, val words: List<W>) {
        val full: String = words.joinToString(" ") { it.norm }
        val keys: Set<String> = contentKeys(words)
    }

    private fun toUnits(text: String): List<U> = splitUnits(text).map { U(it.marker, it.text, tokens(it.text)) }

    private fun sim(a: U, b: U): Float = if (a.full == b.full) 1f else similarity(a.keys, b.keys)

    // ───────────────────────────── مطابقة الوحدات ─────────────────────────────

    /** محاذاة تحفظ الترتيب وتعظّم مجموع التشابه (Needleman–Wunsch مبسّطة)؛ لكل وحدة قديمة: رقم الجديدة أو -1. */
    private fun align(a: List<U>, b: List<U>): IntArray {
        val n = a.size
        val m = b.size
        val res = IntArray(n) { -1 }
        if (n == 0 || m == 0 || n.toLong() * m > 40_000_000L) return res
        val w = m + 1
        val dir = ByteArray((n + 1) * w) // 0: تخطّي قديمة، 1: تخطّي جديدة، 2: مطابقة
        var next = FloatArray(w)
        var cur = FloatArray(w)
        for (i in n - 1 downTo 0) {
            cur[m] = 0f
            for (j in m - 1 downTo 0) {
                val skipOld = next[j]
                val skipNew = cur[j + 1]
                val s = sim(a[i], b[j])
                val match = if (s >= THRESHOLD) next[j + 1] + s else -1f
                val best = maxOf(skipOld, skipNew)
                if (match >= best && match >= 0f) { cur[j] = match; dir[i * w + j] = 2 }
                else if (skipOld >= skipNew) { cur[j] = skipOld; dir[i * w + j] = 0 }
                else { cur[j] = skipNew; dir[i * w + j] = 1 }
            }
            val t = next; next = cur; cur = t
        }
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when (dir[i * w + j].toInt()) {
                2 -> { res[i] = j; i++; j++ }
                0 -> i++
                else -> j++
            }
        }
        return res
    }

    // ───────────────────────────── فرق الكلمات داخل الوحدة ─────────────────────────────

    private class Run(val equal: Boolean, val a: MutableList<W>, val b: MutableList<W>)

    private fun joinRaw(ws: List<W>) = ws.joinToString(" ") { it.raw }

    private fun diffWords(a: List<W>, b: List<W>): Pair<List<Seg>, Boolean> {
        fun full(): Pair<List<Seg>, Boolean> {
            val segs = ArrayList<Seg>()
            if (a.isNotEmpty()) segs.add(Seg(SegKind.DELETE, joinRaw(a)))
            if (b.isNotEmpty()) segs.add(Seg(SegKind.INSERT, joinRaw(b)))
            return segs to true
        }
        var pre = 0
        while (pre < a.size && pre < b.size && a[pre].norm == b[pre].norm) pre++
        var suf = 0
        while (suf < a.size - pre && suf < b.size - pre && a[a.size - 1 - suf].norm == b[b.size - 1 - suf].norm) suf++
        val ma = a.size - pre - suf
        val mb = b.size - pre - suf
        if (ma.toLong() * mb > 4_000_000L) return full()

        // العمليات: E = مشترك، D = محذوف، I = مضاف
        val ops = ArrayList<Triple<Char, Int, Int>>()
        for (k in 0 until pre) ops.add(Triple('E', k, k))
        if (ma > 0 && mb > 0) {
            val w = mb + 1
            val dp = IntArray((ma + 1) * w)
            for (i in ma - 1 downTo 0) for (j in mb - 1 downTo 0) {
                dp[i * w + j] =
                    if (a[pre + i].norm == b[pre + j].norm) dp[(i + 1) * w + j + 1] + 1
                    else maxOf(dp[(i + 1) * w + j], dp[i * w + j + 1])
            }
            var i = 0
            var j = 0
            while (i < ma && j < mb) {
                if (a[pre + i].norm == b[pre + j].norm) { ops.add(Triple('E', pre + i, pre + j)); i++; j++ }
                else if (dp[(i + 1) * w + j] >= dp[i * w + j + 1]) { ops.add(Triple('D', pre + i, -1)); i++ }
                else { ops.add(Triple('I', -1, pre + j)); j++ }
            }
            while (i < ma) { ops.add(Triple('D', pre + i, -1)); i++ }
            while (j < mb) { ops.add(Triple('I', -1, pre + j)); j++ }
        } else {
            for (i in 0 until ma) ops.add(Triple('D', pre + i, -1))
            for (j in 0 until mb) ops.add(Triple('I', -1, pre + j))
        }
        for (k in 0 until suf) ops.add(Triple('E', a.size - suf + k, b.size - suf + k))

        val changed = ops.count { it.first != 'E' }
        if (a.size + b.size > 0 && changed > 0.6 * (a.size + b.size)) return full()

        // تجميع العمليات في مقاطع: مشترك / تغيير
        val runs = ArrayList<Run>()
        for ((t, i, j) in ops) {
            val equal = t == 'E'
            var last = runs.lastOrNull()
            if (last == null || last.equal != equal) {
                last = Run(equal, ArrayList(), ArrayList()); runs.add(last)
            }
            if (t == 'E') { last.a.add(a[i]); last.b.add(b[j]) }
            else if (t == 'D') last.a.add(a[i])
            else last.b.add(b[j])
        }
        // دمج التغييرات التي تفصلها كلمتان أو أقل
        val merged = ArrayList<Run>()
        var k = 0
        while (k < runs.size) {
            val r = runs[k]
            if (!r.equal && merged.isNotEmpty() && merged.size >= 2) {
                val gap = merged[merged.size - 1]
                val prev = merged[merged.size - 2]
                if (gap.equal && !prev.equal && gap.a.size <= 2) {
                    merged.removeAt(merged.size - 1)
                    prev.a.addAll(gap.a); prev.b.addAll(gap.b)
                    prev.a.addAll(r.a); prev.b.addAll(r.b)
                    k++
                    continue
                }
            }
            merged.add(r)
            k++
        }
        val segs = ArrayList<Seg>()
        for (r in merged) {
            if (r.equal) segs.add(Seg(SegKind.EQUAL, joinRaw(r.b), joinRaw(r.a)))
            else {
                if (r.a.isNotEmpty()) segs.add(Seg(SegKind.DELETE, joinRaw(r.a)))
                if (r.b.isNotEmpty()) segs.add(Seg(SegKind.INSERT, joinRaw(r.b)))
            }
        }
        return segs to false
    }

    // ───────────────────────────── المقارنة ─────────────────────────────

    fun compare(oldText: String, newText: String): Result {
        val a = toUnits(oldText)
        val b = toUnits(newText)
        val dpOld = align(a, b)
        val oldToNew = dpOld.copyOf()
        val newToOld = IntArray(b.size) { -1 }
        for (i in oldToNew.indices) if (oldToNew[i] >= 0) newToOld[oldToNew[i]] = i
        val moved = BooleanArray(b.size)

        // وحدات بقيت بلا مقابل بسبب اختلاف الترتيب: نقرنها بأعلى تشابه (نقل مع تعديل أو بدونه)
        val freeOld = a.indices.filter { oldToNew[it] < 0 }
        val freeNew = b.indices.filter { newToOld[it] < 0 }
        if (freeOld.isNotEmpty() && freeNew.isNotEmpty() && freeOld.size.toLong() * freeNew.size <= 4_000_000L) {
            val cands = ArrayList<Triple<Float, Int, Int>>()
            for (i in freeOld) for (j in freeNew) {
                val s = sim(a[i], b[j])
                if (s >= THRESHOLD) cands.add(Triple(s, i, j))
            }
            cands.sortByDescending { it.first }
            for ((_, i, j) in cands) {
                if (oldToNew[i] < 0 && newToOld[j] < 0) {
                    oldToNew[i] = j; newToOld[j] = i; moved[j] = true
                }
            }
        }

        // المحذوفة تُوضع بعد أقرب وحدة قديمة مطابقة بالترتيب
        val removedAfter = Array(b.size + 1) { ArrayList<Int>() }
        var anchor = -1
        for (i in a.indices) {
            if (dpOld[i] >= 0) anchor = dpOld[i]
            else if (oldToNew[i] < 0) removedAfter[anchor + 1].add(i)
        }

        val units = ArrayList<CompareUnit>()
        fun addRemoved(i: Int) {
            val u = a[i]
            units.add(
                CompareUnit(
                    units.size, Status.REMOVED, u.text, "", u.marker, "", i, -1,
                    listOf(Seg(SegKind.DELETE, u.text)), false, false, false,
                ),
            )
        }
        for (i in removedAfter[0]) addRemoved(i)
        for (j in b.indices) {
            val nu = b[j]
            val i = newToOld[j]
            if (i < 0) {
                units.add(
                    CompareUnit(
                        units.size, Status.ADDED, "", nu.text, "", nu.marker, -1, j,
                        listOf(Seg(SegKind.INSERT, nu.text)), false, false, false,
                    ),
                )
            } else {
                val ou = a[i]
                val markerChanged = normalizeWord(ou.marker) != normalizeWord(nu.marker)
                if (ou.full == nu.full) {
                    units.add(
                        CompareUnit(
                            units.size, Status.UNCHANGED, ou.text, nu.text, ou.marker, nu.marker, i, j,
                            listOf(Seg(SegKind.EQUAL, nu.text, ou.text)), markerChanged, moved[j], false,
                        ),
                    )
                } else {
                    val (segs, full) = diffWords(ou.words, nu.words)
                    units.add(
                        CompareUnit(
                            units.size, Status.MODIFIED, ou.text, nu.text, ou.marker, nu.marker, i, j,
                            segs, markerChanged, moved[j], full,
                        ),
                    )
                }
            }
            for (r in removedAfter[j + 1]) addRemoved(r)
        }

        val summary = Summary(
            added = units.count { it.status == Status.ADDED },
            modified = units.count { it.status == Status.MODIFIED },
            removed = units.count { it.status == Status.REMOVED },
            unchanged = units.count { it.status == Status.UNCHANGED },
            markerOnly = units.count { it.markerOnly },
        )
        return Result(units, summary)
    }

    // ───────────────────────────── نصوص الملخص بالعربية ─────────────────────────────

    class Label(val status: Status, val text: String)

    private fun items(n: Int, sing: String, dual: String, plural: String, acc: String): String = when {
        n == 1 -> "1 بند $sing"
        n == 2 -> "بندان $dual"
        n in 3..10 -> "$n بنود $plural"
        else -> "$n بنداً $acc"
    }

    /** شرائح الملخص بالعربية بمراعاة المفرد والمثنى والجمع؛ ما عدده صفر لا يظهر. */
    fun summaryLabels(s: Summary): List<Label> {
        val out = ArrayList<Label>()
        if (s.added > 0) out.add(Label(Status.ADDED, items(s.added, "مضاف", "مضافان", "مضافة", "مضافاً")))
        if (s.modified > 0) out.add(Label(Status.MODIFIED, items(s.modified, "معدّل", "معدّلان", "معدّلة", "معدّلاً")))
        if (s.removed > 0) out.add(Label(Status.REMOVED, items(s.removed, "محذوف", "محذوفان", "محذوفة", "محذوفاً")))
        if (s.unchanged > 0) out.add(Label(Status.UNCHANGED, "${s.unchanged} بدون تغيير"))
        return out
    }

    /** «تغيّر الترقيم فقط في N بند». */
    fun markerOnlyLine(n: Int): String = "تغيّر الترقيم فقط في " + when {
        n == 1 -> "بند واحد"
        n == 2 -> "بندين"
        n in 3..10 -> "$n بنود"
        else -> "$n بنداً"
    }
}
