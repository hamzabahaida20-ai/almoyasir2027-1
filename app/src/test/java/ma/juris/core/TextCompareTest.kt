package ma.juris.core

import ma.juris.core.TextCompare.SegKind
import ma.juris.core.TextCompare.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextCompareTest {
    private val oldText = """المسطرة تكون شفوية في القضايا التالية:
القضايا التي تختص المحاكم الابتدائية فيها ابتدائياً وانتهائياً.
قضايا النفقة والطلاق والتطبيق.
القضايا الاجتماعية.
قضايا استيفاء ومراجعة وجيبة الكراء.
قضايا الحالة المدنية."""

    private val newText = """تطبق مسطرة المناقشة الشفوية في القضايا التالية:
1- القضايا التي تختص المحاكم الابتدائية فيها ابتدائياً بالنظر وانتهائياً طبقاً للمادة 30 أعلاه؛
2- قضايا الزواج والنفقة وإعداد بيت الزوجية والرجوع لبيت الزوجية والتطليق والاتفاقي وأجرة الحضانة وزيارة المحضون؛
3- القضايا المتعلقة بالحالة المدنية؛
4- القضايا الاجتماعية؛
5- قضايا استيفاء ومراجعة وجيبة الكراء؛
6- القضايا الأخرى التي ينص عليها القانون."""

    @Test fun acceptance_legal_example() {
        val r = TextCompare.compare(oldText, newText)
        val s = r.summary
        assertEquals(1, s.added)
        assertEquals(4, s.modified) // الافتتاحية والبنود 1 و2 و3
        assertEquals(2, s.unchanged) // البندان 4 و5
        assertEquals(0, s.removed)
        assertEquals(2, s.markerOnly) // البندان 4 و5 تغيّر ترقيمهما فقط
        assertFalse(s.identicalInMeaning)
        assertEquals(
            listOf(Status.MODIFIED, Status.MODIFIED, Status.MODIFIED, Status.MODIFIED, Status.UNCHANGED, Status.UNCHANGED, Status.ADDED),
            r.units.map { it.status },
        )
        // لا يظهر أي رقم أو شرطة كإضافة
        for (u in r.units) for (seg in u.segments) {
            if (seg.kind == SegKind.INSERT) {
                val n = TextCompare.normalize(seg.text)
                assertTrue("إضافة ترقيم: ${seg.text}", n.isNotEmpty() && !n.all { it.isDigit() || it == ' ' })
            }
        }
        // الترقيم يظهر في العدّاد المنفصل فقط
        assertTrue(r.units[4].markerOnly && r.units[5].markerOnly)
    }

    @Test fun normalization_ignores_diacritics_punctuation_and_letter_variants() {
        assertEquals("يسقط الحق بالتقادم", TextCompare.normalize("يَسْقُطُ الحَقُّ بِالتَّقَادُمِ."))
        assertEquals(TextCompare.normalize("إنشاء المؤسّسة؛"), TextCompare.normalize("انشاء المؤسسه"))
        assertEquals(TextCompare.normalize("المادة 30"), TextCompare.normalize("المادّة ٣٠"))
        assertEquals(TextCompare.normalizeWord("ـــالحياة"), TextCompare.normalizeWord("الحياه"))
    }

    @Test fun numbering_only_difference_is_not_a_change() {
        val r = TextCompare.compare("1. أول بند\n2. ثاني بند", "- أول بند\n- ثاني بند")
        assertEquals(2, r.summary.unchanged)
        assertTrue(r.summary.identicalInMeaning) // لا إضافة ولا حذف ولا تعديل
        assertEquals(2, r.summary.markerOnly) // الترقيم وحده تغيّر ويُحصى منفصلاً
    }

    @Test fun same_marker_with_different_punctuation_is_unchanged() {
        val r = TextCompare.compare("1. أول بند\n2. ثاني بند", "1- أول بند\n2- ثاني بند")
        assertEquals(2, r.summary.unchanged)
        assertEquals(0, r.summary.markerOnly)
    }

    @Test fun identical_texts() {
        val r = TextCompare.compare(oldText, oldText)
        assertTrue(r.summary.identicalInMeaning)
        assertEquals(6, r.summary.unchanged)
        assertEquals(0, r.summary.markerOnly)
        val d = TextCompare.compare("يسقط الحق بِالتَّقَادُمِ.", "يسقط الحق بالتقادم")
        assertTrue(d.summary.identicalInMeaning)
    }

    @Test fun empty_inputs() {
        assertTrue(TextCompare.compare("", "").units.isEmpty())
        assertTrue(TextCompare.compare("", "").summary.identicalInMeaning)
        val a = TextCompare.compare("", "بند أول\nبند ثان")
        assertEquals(2, a.summary.added)
        val b = TextCompare.compare("بند أول\nبند ثان", "  \n ")
        assertEquals(2, b.summary.removed)
    }

    @Test fun totally_different_texts() {
        val r = TextCompare.compare("يسقط الحق بالتقادم", "تؤدى الضريبة سنويا")
        assertEquals(1, r.summary.added)
        assertEquals(1, r.summary.removed)
        assertEquals(0, r.summary.modified)
    }

    @Test fun full_replacement_when_most_words_change() {
        // كل كلمة تغيّرت صيغتها («ال» والواو) فالمعنى واحد لكن النص يُعرض استبدالاً كاملاً
        val r = TextCompare.compare("القضايا الاجتماعية والمدنية والتجارية", "قضايا اجتماعية ومدنية وتجارية")
        val u = r.units.single()
        assertEquals(Status.MODIFIED, u.status)
        assertTrue(u.fullReplace)
        assertEquals(listOf(SegKind.DELETE, SegKind.INSERT), u.segments.map { it.kind })
    }

    @Test fun small_gaps_between_changes_are_merged() {
        val r = TextCompare.compare(
            "يسقط الحق في المطالبة بالتقادم بعد مضي خمس سنوات كاملة على الاستحقاق",
            "يسقط الحق في الدعوى بالتقادم بعد مضي عشر سنوات كاملة على الاستحقاق",
        )
        val u = r.units.single()
        assertFalse(u.fullReplace)
        val kinds = u.segments.map { it.kind }
        assertTrue(SegKind.DELETE in kinds && SegKind.INSERT in kinds)
        // «خمس»→«عشر» و«المطالبة»→«الدعوى» تفصلهما أكثر من كلمتين فتبقيان تغييرين منفصلين
        assertEquals(2, kinds.count { it == SegKind.INSERT })
        // تغييران تفصلهما كلمة واحدة («سنوات») فيُدمجان في عبارة واحدة
        val r2 = TextCompare.compare(
            "تسقط الدعوى بمرور خمس سنوات كاملة على الاستحقاق وتبقى الحقوق",
            "تسقط الدعوى بمرور عشر سنوات تامة على الاستحقاق وتبقى الحقوق",
        )
        val s2 = r2.units.single().segments
        assertEquals(1, s2.count { it.kind == SegKind.INSERT })
        assertEquals("عشر سنوات تامة", s2.first { it.kind == SegKind.INSERT }.text)
        assertEquals("خمس سنوات كاملة", s2.first { it.kind == SegKind.DELETE }.text)
    }

    @Test fun legal_numbers_are_not_split_on_dots() {
        val blob = "صدر الظهير الشريف رقم 1.58.376 بتاريخ 3 جمادى الأولى 1378 المتعلق بتنظيم حق تأسيس الجمعيات ويطبق على جميع الجمعيات " +
            "المؤسسة داخل التراب الوطني طبقاً للمادة 30 من هذا القانون. ويجب التصريح بها لدى السلطة المحلية."
        val r = TextCompare.compare(blob, blob)
        assertEquals(2, r.units.size) // جملتان فقط
        assertTrue(r.units[0].newText.contains("1.58.376"))
        assertTrue(r.units[0].newText.contains("30"))
    }

    @Test fun opening_sentence_ending_with_colon_is_its_own_unit() {
        val blob = "تطبق المسطرة الشفوية في القضايا التالية الواردة في هذا الفصل على سبيل الحصر دون غيرها: " +
            "1- قضايا النفقة؛ 2- قضايا الكراء؛ 3- قضايا الحالة المدنية."
        val r = TextCompare.compare(blob, blob)
        assertEquals(4, r.units.size)
        assertTrue(r.units[0].newText.endsWith(":"))
    }

    @Test fun summary_labels_handle_singular_dual_plural() {
        fun labels(a: Int, m: Int, rm: Int, u: Int) =
            TextCompare.summaryLabels(TextCompare.Summary(a, m, rm, u, 0)).map { it.text }
        assertEquals(listOf("1 بند مضاف", "3 بنود معدّلة", "2 بدون تغيير"), labels(1, 3, 0, 2))
        assertEquals(listOf("بندان مضافان", "بندان معدّلان", "بندان محذوفان"), labels(2, 2, 2, 0))
        assertEquals(listOf("11 بنداً مضافاً"), labels(11, 0, 0, 0))
        assertEquals("تغيّر الترقيم فقط في بند واحد", TextCompare.markerOnlyLine(1))
        assertEquals("تغيّر الترقيم فقط في بندين", TextCompare.markerOnlyLine(2))
        assertEquals("تغيّر الترقيم فقط في 5 بنود", TextCompare.markerOnlyLine(5))
    }

    @Test fun five_hundred_units_do_not_freeze() {
        val words = listOf("المحكمة", "الحق", "العقد", "الدعوى", "الضريبة", "الكراء", "الشركة", "الأجل", "الدين", "الملكية")
        fun line(i: Int) = "البند ${i} ${words[i % 10]} ${words[(i * 3 + 1) % 10]} رقم ${i * 7} من القانون ${i % 13}"
        val a = (0 until 500).joinToString("\n") { line(it) }
        val b = (0 until 500).joinToString("\n") { if (it % 25 == 0) line(it) + " المعدل" else line(it) }
        val t0 = System.nanoTime()
        val r = TextCompare.compare(a, b)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("استغرق $ms ms", ms < 8000)
        assertEquals(500, r.units.size)
        assertEquals(20, r.summary.modified)
    }
}
