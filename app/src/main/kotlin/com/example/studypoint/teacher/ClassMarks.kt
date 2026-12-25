package com.example.studypoint.teacher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Whole-class marks list, stored only on this device. */
object ClassMarksStore {
    val SUBJECTS = listOf("English", "Urdu", "Mathematics", "Physics", "Chemistry",
        "Biology", "Islamiyat", "Pakistan Studies", "Computer Science")
    const val SUBJECT_TOTAL = 100

    data class Rec(var roll: String, var name: String, var father: String,
                   val marks: MutableMap<String, Int> = mutableMapOf(),
                   var attendance: String = "", var remarks: String = "") {
        fun obtained() = SUBJECTS.sumOf { marks[it] ?: 0 }
        fun total() = SUBJECTS.size * SUBJECT_TOTAL
        fun pct() = if (total() > 0) obtained() * 100.0 / total() else 0.0
    }

    fun grade(pct: Double) = when {
        pct >= 80 -> "A+"; pct >= 70 -> "A"; pct >= 60 -> "B"
        pct >= 50 -> "C"; pct >= 40 -> "D"; else -> "F"
    }

    fun load(ctx: Context): MutableList<Rec> {
        val raw = ctx.getSharedPreferences("result_card", Context.MODE_PRIVATE)
            .getString("class_marks", "[]") ?: "[]"
        val out = mutableListOf<Rec>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val r = Rec(o.optString("roll"), o.optString("name"), o.optString("father"),
                    attendance = o.optString("attendance"), remarks = o.optString("remarks"))
                val m = o.optJSONObject("marks")
                if (m != null) SUBJECTS.forEach { if (m.has(it)) r.marks[it] = m.optInt(it) }
                out.add(r)
            }
        } catch (e: Exception) { /* corrupted local data -> empty list */ }
        return out.sortedBy { it.roll.toIntOrNull() ?: Int.MAX_VALUE }.toMutableList()
    }

    fun save(ctx: Context, list: List<Rec>) {
        val arr = JSONArray()
        list.forEach { r ->
            val m = JSONObject(); r.marks.forEach { (k, v) -> m.put(k, v) }
            arr.put(JSONObject().put("roll", r.roll).put("name", r.name).put("father", r.father)
                .put("attendance", r.attendance).put("remarks", r.remarks).put("marks", m))
        }
        ctx.getSharedPreferences("result_card", Context.MODE_PRIVATE)
            .edit().putString("class_marks", arr.toString()).apply()
    }

    /** 1-based position by obtained marks (ties share position). */
    fun positionOf(list: List<Rec>, rec: Rec): Int =
        1 + list.count { it.obtained() > rec.obtained() }

    fun positionLabel(n: Int): String {
        val suffix = when {
            n % 100 in 11..13 -> "th"
            n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th"
        }
        return "$n$suffix"
    }
}

/** Minimal real .xlsx (Office Open XML) writer — no extra library needed. */
object XlsxWriter {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;")
    private fun colName(i: Int): String {
        var n = i + 1; var s = ""
        while (n > 0) { val r = (n - 1) % 26; s = ('A' + r) + s; n = (n - 1) / 26 }
        return s
    }

    fun write(file: File, rows: List<List<Any>>) {
        val sheet = StringBuilder()
        sheet.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sheet.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006\"><sheetData>")
        rows.forEachIndexed { ri, row ->
            sheet.append("<row r=\"${ri + 1}\">")
            row.forEachIndexed { ci, v ->
                val ref = "${colName(ci)}${ri + 1}"
                if (v is Number) sheet.append("<c r=\"$ref\"><v>$v</v></c>")
                else sheet.append("<c r=\"$ref\" t=\"inlineStr\"><is><t>${esc(v.toString())}</t></is></c>")
            }
            sheet.append("</row>")
        }
        sheet.append("</sheetData></worksheet>")
        val parts = linkedMapOf(
            "[Content_Types].xml" to ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>"),
            "_rels/.rels" to ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"),
            "xl/workbook.xml" to ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006\" " +
                "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
                "<sheets><sheet name=\"Marks Sheet\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"),
            "xl/_rels/workbook.xml.rels" to ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>"),
            "xl/worksheets/sheet1.xml" to sheet.toString()
        )
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            parts.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
        }
    }
}

class ClassMarksActivity : AppCompatActivity() {
    private val plum = Color.rgb(64, 55, 99); private val yellow = Color.rgb(242, 208, 107)
    private lateinit var listBox: LinearLayout
    private lateinit var formBox: LinearLayout
    private var editingRoll: String? = null
    private val markFields = mutableMapOf<String, EditText>()
    private lateinit var fRoll: EditText; private lateinit var fName: EditText; private lateinit var fFather: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("result_card", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(44, 56, 44, 44)
            setBackgroundColor(Color.rgb(247, 245, 252))
        }
        root.addView(TextView(this).apply { text = "Class Marks List"; textSize = 23f; setTextColor(plum); typeface = Typeface.DEFAULT_BOLD })
        root.addView(TextView(this).apply {
            text = "${prefs.getString("class", "Class")}  ·  ${prefs.getString("exam", "Exam")}  ·  tap a student to edit"
            textSize = 13f; setTextColor(Color.DKGRAY); setPadding(0, 8, 0, 24)
        })
        fun actionBtn(label: String, bg: Int, fg: Int, action: () -> Unit) = Button(this).apply {
            text = label; textSize = 15f; setTextColor(fg); backgroundTintList = null
            background = android.graphics.drawable.GradientDrawable().apply { setColor(bg); cornerRadius = 44f }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18 }
            setPadding(0, 24, 0, 24); setOnClickListener { action() }
        }
        root.addView(actionBtn("+ Add Student", yellow, plum) { showForm(null) })
        formBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = android.view.View.GONE }
        root.addView(formBox); buildForm()
        root.addView(TextView(this).apply { text = "Download Marks Sheet"; textSize = 16f; setTextColor(plum); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 20, 0, 12) })
        val dlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val excelBtn = actionBtn("Excel (.xlsx)", plum, Color.WHITE) { downloadExcel() }
        val pdfBtn = actionBtn("PDF", Color.rgb(15, 169, 104), Color.WHITE) { downloadPdf() }
        excelBtn.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = 12 }
        pdfBtn.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        dlRow.addView(excelBtn); dlRow.addView(pdfBtn); root.addView(dlRow)
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 16, 0, 0) }
        root.addView(listBox); refreshList()
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun field(parent: LinearLayout, label: String, numeric: Boolean = false): EditText {
        parent.addView(TextView(this).apply { text = label; textSize = 13f; setTextColor(plum); setPadding(0, 16, 0, 6) })
        val e = EditText(this).apply {
            textSize = 15f; setSingleLine(true)
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE); cornerRadius = 24f; setStroke(2, Color.rgb(200, 195, 220))
            }
            setPadding(28, 18, 28, 18); layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        parent.addView(e); return e
    }

    private fun buildForm() {
        fRoll = field(formBox, "Roll No.", numeric = true)
        fName = field(formBox, "Student Name")
        fFather = field(formBox, "Father Name")
        formBox.addView(TextView(this).apply { text = "Marks (out of ${ClassMarksStore.SUBJECT_TOTAL} each)"; textSize = 15f; setTextColor(plum); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 24, 0, 6) })
        ClassMarksStore.SUBJECTS.forEach { markFields[it] = field(formBox, it, numeric = true) }
        val save = Button(this).apply {
            text = "Save Student"; setTextColor(Color.WHITE); backgroundTintList = null
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.rgb(15, 169, 104)); cornerRadius = 44f }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 28; bottomMargin = 14 }
            setPadding(0, 24, 0, 24); setOnClickListener { saveStudent() }
        }
        formBox.addView(save)
        val del = Button(this).apply {
            text = "Delete Student"; setTextColor(Color.WHITE); backgroundTintList = null
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.rgb(190, 60, 60)); cornerRadius = 44f }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14 }
            setPadding(0, 24, 0, 24)
            setOnClickListener {
                val list = ClassMarksStore.load(this@ClassMarksActivity)
                list.removeAll { it.roll == editingRoll }
                ClassMarksStore.save(this@ClassMarksActivity, list)
                formBox.visibility = android.view.View.GONE; refreshList()
                Toast.makeText(this@ClassMarksActivity, "Student deleted", Toast.LENGTH_SHORT).show()
            }
        }
        formBox.addView(del)
    }

    private fun showForm(rec: ClassMarksStore.Rec?) {
        editingRoll = rec?.roll
        fRoll.setText(rec?.roll ?: ""); fName.setText(rec?.name ?: ""); fFather.setText(rec?.father ?: "")
        ClassMarksStore.SUBJECTS.forEach { s -> markFields[s]?.setText(rec?.marks?.get(s)?.toString() ?: "") }
        formBox.visibility = android.view.View.VISIBLE
    }

    private fun saveStudent() {
        val roll = fRoll.text.toString().trim(); val name = fName.text.toString().trim()
        if (roll.isBlank() || name.isBlank()) {
            Toast.makeText(this, "Roll No. and Student Name are required", Toast.LENGTH_SHORT).show(); return
        }
        val list = ClassMarksStore.load(this)
        if (list.any { it.roll == roll && it.roll != editingRoll }) {
            Toast.makeText(this, "Roll No. $roll already exists", Toast.LENGTH_LONG).show(); return
        }
        val rec = ClassMarksStore.Rec(roll, name, fFather.text.toString().trim())
        ClassMarksStore.SUBJECTS.forEach { s ->
            markFields[s]?.text?.toString()?.toIntOrNull()?.let { rec.marks[s] = it.coerceIn(0, ClassMarksStore.SUBJECT_TOTAL) }
        }
        list.removeAll { it.roll == editingRoll || it.roll == roll }; list.add(rec)
        ClassMarksStore.save(this, list)
        formBox.visibility = android.view.View.GONE; refreshList()
        Toast.makeText(this, "Saved: $name (Roll $roll)", Toast.LENGTH_SHORT).show()
    }

    private fun refreshList() {
        listBox.removeAllViews()
        val list = ClassMarksStore.load(this)
        if (list.isEmpty()) {
            listBox.addView(TextView(this).apply { text = "No students yet. Tap + Add Student."; textSize = 14f; setTextColor(Color.DKGRAY) })
            return
        }
        list.forEach { r ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(36, 28, 36, 28)
                background = android.graphics.drawable.GradientDrawable().apply { setColor(plum); cornerRadius = 32f }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18 }
                setOnClickListener { showForm(r) }
            }
            card.addView(TextView(this).apply {
                text = "Roll ${r.roll}  ·  ${r.name}"; textSize = 16f; setTextColor(yellow); typeface = Typeface.DEFAULT_BOLD
            })
            card.addView(TextView(this).apply {
                text = "Total ${r.obtained()}/${r.total()}  ·  ${String.format(Locale.US, "%.1f", r.pct())}%  ·  Grade ${ClassMarksStore.grade(r.pct())}  ·  Position ${ClassMarksStore.positionLabel(ClassMarksStore.positionOf(list, r))}"
                textSize = 13f; setTextColor(Color.WHITE); setPadding(0, 6, 0, 0)
            })
            listBox.addView(card)
        }
    }

    private fun headerRows(): Pair<String, String> {
        val prefs = getSharedPreferences("result_card", MODE_PRIVATE)
        return (prefs.getString("school", "AL SAMAD ACADEMY BWP") ?: "") to
            "${prefs.getString("class", "")}  ·  ${prefs.getString("exam", "")}"
    }

    private fun downloadExcel() {
        val list = ClassMarksStore.load(this)
        if (list.isEmpty()) { Toast.makeText(this, "Add students first", Toast.LENGTH_SHORT).show(); return }
        val (school, sub) = headerRows()
        val rows = mutableListOf<List<Any>>()
        rows.add(listOf(school)); rows.add(listOf("Marks Sheet", sub)); rows.add(emptyList())
        rows.add(listOf("Roll No.", "Student Name", "Father Name") + ClassMarksStore.SUBJECTS +
            listOf("Total Marks", "Obtained", "Percentage", "Grade", "Position"))
        list.forEach { r ->
            rows.add(listOf<Any>(r.roll.toIntOrNull() ?: r.roll, r.name, r.father) +
                ClassMarksStore.SUBJECTS.map { (r.marks[it] ?: 0) as Any } +
                listOf<Any>(r.total(), r.obtained(), String.format(Locale.US, "%.1f", r.pct()),
                    ClassMarksStore.grade(r.pct()), ClassMarksStore.positionLabel(ClassMarksStore.positionOf(list, r))))
        }
        try {
            val dir = File(getExternalFilesDir(null), "result-cards").apply { mkdirs() }
            val f = File(dir, "MarksSheet.xlsx"); XlsxWriter.write(f, rows)
            share(f, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Share Marks Sheet (Excel)")
        } catch (e: Exception) { Toast.makeText(this, "Could not create Excel file", Toast.LENGTH_LONG).show() }
    }

    private fun downloadPdf() {
        val list = ClassMarksStore.load(this)
        if (list.isEmpty()) { Toast.makeText(this, "Add students first", Toast.LENGTH_SHORT).show(); return }
        val (school, sub) = headerRows()
        val abbr = listOf("Eng", "Urdu", "Math", "Phy", "Chem", "Bio", "Isl", "Pak St", "Comp")
        val doc = PdfDocument()
        val perPage = 22
        list.chunked(perPage).forEachIndexed { pi, chunk ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(842, 595, pi + 1).create())
            val c = page.canvas; val p = Paint(Paint.ANTI_ALIAS_FLAG)
            fun text(s: String, x: Float, y: Float, size: Float, bold: Boolean = false,
                     color: Int = Color.DKGRAY, align: Paint.Align = Paint.Align.LEFT) {
                p.textSize = size; p.color = color; p.textAlign = align
                p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                c.drawText(s, x, y, p)
            }
            p.color = plum; c.drawRect(30f, 26f, 812f, 84f, p)
            text(school, 421f, 52f, 19f, true, yellow, Paint.Align.CENTER)
            text("MARKS SHEET  ·  $sub", 421f, 74f, 12f, false, Color.WHITE, Paint.Align.CENTER)
            val cols = floatArrayOf(38f, 82f, 238f) + FloatArray(9) { 330f + it * 42f } +
                floatArrayOf(716f, 756f, 792f)
            var y = 112f
            p.color = plum; c.drawRect(30f, y - 16f, 812f, y + 7f, p)
            val heads = listOf("Roll", "Student Name", "Father") + abbr + listOf("Obt", "%", "Pos")
            heads.forEachIndexed { i, h -> text(h, cols[i], y, 10f, true, Color.WHITE) }
            y += 26f
            chunk.forEach { r ->
                val vals = listOf(r.roll, r.name.take(22), r.father.take(14)) +
                    ClassMarksStore.SUBJECTS.map { "${r.marks[it] ?: 0}" } +
                    listOf("${r.obtained()}", String.format(Locale.US, "%.1f", r.pct()),
                        ClassMarksStore.positionLabel(ClassMarksStore.positionOf(list, r)))
                vals.forEachIndexed { i, v -> text(v, cols[i], y, 10f, i == 1) }
                p.color = Color.LTGRAY; c.drawLine(30f, y + 6f, 812f, y + 6f, p); y += 21f
            }
            text("Class Teacher __________________", 38f, 562f, 11f)
            text("Principal __________________", 620f, 562f, 11f)
            doc.finishPage(page)
        }
        try {
            val dir = File(getExternalFilesDir(null), "result-cards").apply { mkdirs() }
            val f = File(dir, "MarksSheet.pdf")
            FileOutputStream(f).use { doc.writeTo(it) }; doc.close()
            share(f, "application/pdf", "Share Marks Sheet (PDF)")
        } catch (e: Exception) { Toast.makeText(this, "Could not create PDF", Toast.LENGTH_LONG).show() }
    }

    private fun share(f: File, type: String, title: String) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            this.type = type; putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, title))
    }
}
