package com.example.studypoint.teacher

import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.example.studypoint.practicetest.PaperGeneratorActivity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

/** Teacher Tools selection + Result Card setup/PDF. Data stays on device. */
class TeacherToolsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val plum = Color.rgb(64, 55, 99); val yellow = Color.rgb(242, 208, 107)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 64, 48, 48)
            setBackgroundColor(Color.rgb(247, 245, 252))
        }
        root.addView(TextView(this).apply { text = "Teacher Tools"; textSize = 24f; setTextColor(plum); typeface = Typeface.DEFAULT_BOLD })
        root.addView(TextView(this).apply { text = "For teachers only — separate from student section"; textSize = 13f; setTextColor(Color.DKGRAY); setPadding(0, 8, 0, 32) })
        fun card(title: String, sub: String, badge: String, action: () -> Unit) {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(40, 36, 40, 36)
                background = android.graphics.drawable.GradientDrawable().apply { setColor(plum); cornerRadius = 36f }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 28 }
                setOnClickListener { action() }
            }
            c.addView(TextView(this).apply { text = "$title   ·   $badge"; textSize = 18f; setTextColor(yellow); typeface = Typeface.DEFAULT_BOLD })
            c.addView(TextView(this).apply { text = sub; textSize = 13f; setTextColor(Color.WHITE); setPadding(0, 8, 0, 0) })
            root.addView(c)
        }
        card("Paper Generator", "Create test papers", "Ready") { startActivity(Intent(this, PaperGeneratorActivity::class.java)) }
        card("Result Card", "Enter marks, generate result card PDF", "New") { startActivity(Intent(this, ResultCardActivity::class.java)) }
        card("Student Card", "Student ID card with QR code", "Coming") { Toast.makeText(this, "Coming soon", Toast.LENGTH_SHORT).show() }
        card("Marks Sheet", "Whole class list — Excel / PDF download", "New") { startActivity(Intent(this, ClassMarksActivity::class.java)) }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}

class ResultCardActivity : AppCompatActivity() {
    private data class Row(val subject: EditText, val total: EditText, val obtained: EditText, val holder: LinearLayout)
    private val rows = mutableListOf<Row>()
    private lateinit var subjectsBox: LinearLayout
    private lateinit var summary: TextView
    private val plum = Color.rgb(64, 55, 99); private val yellow = Color.rgb(242, 208, 107)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("result_card", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(44, 56, 44, 44)
            setBackgroundColor(Color.rgb(247, 245, 252))
        }
        root.addView(TextView(this).apply { text = "Result Card Setup"; textSize = 23f; setTextColor(plum); typeface = Typeface.DEFAULT_BOLD })
        root.addView(TextView(this).apply { text = "Search Result Card by Roll No."; textSize = 16f; setTextColor(plum); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 28, 0, 10) })
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val searchRoll = EditText(this).apply {
            hint = "Enter Roll No."; textSize = 15f; setSingleLine(true); inputType = InputType.TYPE_CLASS_NUMBER
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 24f; setStroke(2, Color.rgb(200, 195, 220)) }
            setPadding(28, 20, 28, 20); layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = 14 }
        }
        val searchBtn = Button(this).apply {
            text = "Search"; setTextColor(Color.WHITE); backgroundTintList = null
            background = android.graphics.drawable.GradientDrawable().apply { setColor(plum); cornerRadius = 40f }
            setPadding(44, 20, 44, 20)
        }
        searchRow.addView(searchRoll); searchRow.addView(searchBtn); root.addView(searchRow)
        fun field(label: String, value: String = "", numeric: Boolean = false): EditText {
            root.addView(TextView(this).apply { text = label; textSize = 13f; setTextColor(plum); setPadding(0, 22, 0, 6) })
            val e = EditText(this).apply {
                setText(value); textSize = 15f; setSingleLine(true)
                if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.WHITE); cornerRadius = 24f; setStroke(2, Color.rgb(200, 195, 220))
                }
                setPadding(28, 20, 28, 20)
                layoutParams = LinearLayout.LayoutParams(-1, -2)
            }
            root.addView(e); return e
        }
        val school = field("School Name", prefs.getString("school", "AL SAMAD ACADEMY BWP") ?: "")
        val klass = field("Class / Section", prefs.getString("class", "") ?: "")
        val exam = field("Exam", prefs.getString("exam", "Monthly Test") ?: "")
        val student = field("Student Name")
        val father = field("Father Name")
        val roll = field("Roll No.", numeric = true)
        root.addView(TextView(this).apply { text = "Subjects & Marks"; textSize = 16f; setTextColor(plum); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 36, 0, 10) })
        subjectsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(subjectsBox)
        listOf("English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology", "Islamiyat", "Pakistan Studies", "Computer Science")
            .forEach { addRow(it, "100", "") }
        val addBtn = Button(this).apply {
            text = "+ Add Subject"; setTextColor(plum); backgroundTintList = null
            background = android.graphics.drawable.GradientDrawable().apply { setColor(yellow); cornerRadius = 40f }
            setOnClickListener { addRow("", "100", "") }
        }
        root.addView(addBtn)
        val attendance = field("Attendance %", numeric = true)
        val position = field("Position (optional)")
        val remarks = field("Teacher Remarks")
        searchBtn.setOnClickListener {
            val q = searchRoll.text.toString().trim()
            val list = ClassMarksStore.load(this)
            val rec = list.firstOrNull { it.roll == q }
            if (rec == null) {
                Toast.makeText(this, "No student found with Roll No. $q", Toast.LENGTH_LONG).show()
            } else {
                student.setText(rec.name); father.setText(rec.father); roll.setText(rec.roll)
                attendance.setText(rec.attendance); remarks.setText(rec.remarks)
                position.setText(ClassMarksStore.positionLabel(ClassMarksStore.positionOf(list, rec)))
                rows.forEach { r -> rec.marks[r.subject.text.toString()]?.let { r.obtained.setText(it.toString()) } }
                updateSummary()
                Toast.makeText(this, "Found: ${rec.name} (Roll ${rec.roll})", Toast.LENGTH_SHORT).show()
            }
        }
        summary = TextView(this).apply { textSize = 15f; setTextColor(plum); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 30, 0, 10) }
        root.addView(summary); updateSummary()
        val gen = Button(this).apply {
            text = "Generate Card"; textSize = 16f; setTextColor(Color.WHITE); backgroundTintList = null
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.rgb(15, 169, 104)); cornerRadius = 44f }
            setPadding(0, 28, 0, 28)
            setOnClickListener {
                if (student.text.isBlank()) { Toast.makeText(this@ResultCardActivity, "Student name is required", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                prefs.edit().putString("school", school.text.toString()).putString("class", klass.text.toString())
                    .putString("exam", exam.text.toString()).apply()
                try {
                    val f = makePdf(school.text.toString(), klass.text.toString(), exam.text.toString(),
                        student.text.toString(), father.text.toString(), roll.text.toString(),
                        attendance.text.toString(), position.text.toString(), remarks.text.toString())
                    share(f)
                } catch (e: Exception) { Toast.makeText(this@ResultCardActivity, "Could not generate card", Toast.LENGTH_LONG).show() }
            }
        }
        root.addView(gen)
        val saveList = Button(this).apply {
            text = "Save Student to Class List"; textSize = 15f; setTextColor(plum); backgroundTintList = null
            background = android.graphics.drawable.GradientDrawable().apply { setColor(yellow); cornerRadius = 44f }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 20 }
            setPadding(0, 26, 0, 26)
            setOnClickListener {
                if (roll.text.isBlank() || student.text.isBlank()) {
                    Toast.makeText(this@ResultCardActivity, "Roll No. and Student Name are required", Toast.LENGTH_SHORT).show(); return@setOnClickListener
                }
                val list = ClassMarksStore.load(this@ResultCardActivity)
                val rec = ClassMarksStore.Rec(roll.text.toString().trim(), student.text.toString().trim(),
                    father.text.toString().trim(), attendance = attendance.text.toString(), remarks = remarks.text.toString())
                rows.forEach { r -> r.obtained.text.toString().toIntOrNull()?.let { rec.marks[r.subject.text.toString()] = it } }
                list.removeAll { it.roll == rec.roll }; list.add(rec)
                ClassMarksStore.save(this@ResultCardActivity, list)
                Toast.makeText(this@ResultCardActivity, "Saved to class list (Roll ${rec.roll})", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(saveList)
        val marksBtn = Button(this).apply {
            text = "Class Marks Sheet — Excel / PDF"; textSize = 15f; setTextColor(Color.WHITE); backgroundTintList = null
            background = android.graphics.drawable.GradientDrawable().apply { setColor(plum); cornerRadius = 44f }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 20 }
            setPadding(0, 26, 0, 26)
            setOnClickListener { startActivity(Intent(this@ResultCardActivity, ClassMarksActivity::class.java)) }
        }
        root.addView(marksBtn)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun addRow(subject: String, total: String, obtained: String) {
        val holder = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun box(value: String, weight: Float, numeric: Boolean): EditText = EditText(this).apply {
            setText(value); textSize = 14f; setSingleLine(true)
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
            layoutParams = LinearLayout.LayoutParams(0, -2, weight).apply { rightMargin = 10 }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) = updateSummary()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        val s = box(subject, 2.2f, false); val t = box(total, 1f, true); val o = box(obtained, 1f, true)
        val del = Button(this).apply {
            text = "×"; backgroundTintList = null; setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(plum); cornerRadius = 30f }
            layoutParams = LinearLayout.LayoutParams(90, 90)
        }
        val row = Row(s, t, o, holder)
        del.setOnClickListener { subjectsBox.removeView(holder); rows.remove(row); updateSummary() }
        holder.addView(s); holder.addView(t); holder.addView(o); holder.addView(del)
        subjectsBox.addView(holder); rows.add(row)
    }

    private fun totals(): Pair<Int, Int> {
        var total = 0; var obt = 0
        rows.forEach { total += it.total.text.toString().toIntOrNull() ?: 0; obt += it.obtained.text.toString().toIntOrNull() ?: 0 }
        return total to obt
    }
    private fun grade(pct: Double) = when { pct >= 80 -> "A+"; pct >= 70 -> "A"; pct >= 60 -> "B"; pct >= 50 -> "C"; pct >= 40 -> "D"; else -> "F" }
    private fun updateSummary() {
        if (!::summary.isInitialized) return
        val (total, obt) = totals(); val pct = if (total > 0) obt * 100.0 / total else 0.0
        summary.text = "Total: $total    Obtained: $obt    ${String.format(Locale.US, "%.1f", pct)}%    Grade: ${grade(pct)}"
    }

    private fun makePdf(school: String, klass: String, exam: String, student: String, father: String,
                        roll: String, attendance: String, position: String, remarks: String): File {
        val doc = PdfDocument(); val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas; val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun text(s: String, x: Float, y: Float, size: Float, bold: Boolean = false, color: Int = Color.DKGRAY, align: Paint.Align = Paint.Align.LEFT) {
            p.textSize = size; p.color = color; p.textAlign = align
            p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            c.drawText(s, x, y, p)
        }
        p.color = plum; c.drawRect(36f, 36f, 559f, 118f, p)
        text(school.ifBlank { "School" }, 297f, 72f, 22f, true, yellow, Paint.Align.CENTER)
        text("RESULT CARD  ·  $exam", 297f, 100f, 13f, false, Color.WHITE, Paint.Align.CENTER)
        var y = 152f
        text("Student: $student", 48f, y, 14f, true); text("Roll No: $roll", 400f, y, 14f, true); y += 26f
        text("Father: $father", 48f, y, 13f); text("Class: $klass", 400f, y, 13f); y += 22f
        text("Date: " + SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date()), 48f, y, 12f); y += 34f
        // table header
        p.color = plum; c.drawRect(48f, y - 20f, 547f, y + 8f, p)
        text("Subject", 58f, y, 13f, true, Color.WHITE); text("Total", 350f, y, 13f, true, Color.WHITE)
        text("Obtained", 420f, y, 13f, true, Color.WHITE); text("Grade", 500f, y, 13f, true, Color.WHITE); y += 34f
        rows.filter { it.subject.text.isNotBlank() }.forEach { r ->
            val t = r.total.text.toString().toIntOrNull() ?: 0; val o = r.obtained.text.toString().toIntOrNull() ?: 0
            text(r.subject.text.toString(), 58f, y, 13f); text("$t", 350f, y, 13f); text("$o", 420f, y, 13f)
            text(if (t > 0) grade(o * 100.0 / t) else "-", 500f, y, 13f)
            p.color = Color.LTGRAY; c.drawLine(48f, y + 8f, 547f, y + 8f, p); y += 30f
        }
        val (total, obt) = totals(); val pct = if (total > 0) obt * 100.0 / total else 0.0
        y += 14f; p.color = Color.rgb(242, 208, 107); c.drawRect(48f, y - 24f, 547f, y + 34f, p)
        text("TOTAL  $obt / $total     ${String.format(Locale.US, "%.1f", pct)}%     Grade ${grade(pct)}",
            297f, y, 15f, true, plum, Paint.Align.CENTER)
        val extra = listOfNotNull(
            if (position.isNotBlank()) "Position $position" else null,
            if (attendance.isNotBlank()) "Attendance $attendance%" else null).joinToString("     ")
        if (extra.isNotBlank()) text(extra, 297f, y + 24f, 13f, true, plum, Paint.Align.CENTER)
        y += 72f
        if (remarks.isNotBlank()) { text("Remarks: $remarks", 48f, y, 13f); y += 40f }
        text("Class Teacher __________________", 48f, 760f, 13f)
        text("Principal __________________", 360f, 760f, 13f)
        doc.finishPage(page)
        val dir = File(getExternalFilesDir(null), "result-cards").apply { mkdirs() }
        val f = File(dir, "ResultCard_${student.replace(Regex("[^A-Za-z0-9]"), "_")}.pdf")
        FileOutputStream(f).use { doc.writeTo(it) }; doc.close(); return f
    }

    private fun share(f: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Share Result Card"))
    }
}
