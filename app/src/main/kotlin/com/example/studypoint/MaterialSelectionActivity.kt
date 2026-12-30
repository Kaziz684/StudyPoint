package com.example.studypoint

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.studypoint.practicetest.QuizActivity

class MaterialSelectionActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_grid_selection)

        val rawGrade = intent.getStringExtra("grade") ?: intent.getStringExtra("class") ?: "9"
        val gradeNum = rawGrade.filter { it.isDigit() }.ifBlank { "9" }
        val subject = intent.getStringExtra("subject") ?: ""
        val subjectLower = subject.lowercase()

        // Set Header
        findViewById<android.view.View>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.headerText).text = if (subject.isNotBlank()) "$subject" else "Study Material"

        // Build materials list based on subject type
        val materials = mutableListOf(
            GridItem("Textbook", "Textbook", R.drawable.ic_mat_textbook),
            GridItem("Notes", "Solved Notes", R.drawable.ic_mat_notes),
            GridItem("Past Papers", "Past Papers", R.drawable.ic_mat_past),
            GridItem("Guess Papers", "Guess Papers", R.drawable.ic_mat_guess),
            GridItem("MCQs", "MCQs Practice", R.drawable.ic_mat_mcqs),
        )

        // Class 11: separate Pairing Scheme option for every subject
        if (gradeNum == "11") {
            materials.add(GridItem("Pairing Scheme", "Pairing Scheme 2027", R.drawable.ic_mat_guess))
        }

        // English: add Grammar as a material
        if (subjectLower.contains("english")) {
            materials.add(GridItem("Grammar", "Grammar", R.drawable.ic_mat_notes))
        }

        // Urdu: replace the generic Notes card with Grammar (lessons live in the Asbaq section)
        if (subjectLower.contains("urdu")) {
            materials.removeAll { it.id == "Notes" }
            materials.add(1, GridItem("Grammar", "Grammar", R.drawable.ic_mat_notes))
            materials.add(GridItem("urdu_ghazal", "حصہ غزل", R.drawable.ic_mat_textbook))
            materials.add(GridItem("urdu_nazm", "حصہ نظم", R.drawable.ic_mat_textbook))
            materials.add(GridItem("urdu_asbaq", "اسباق", R.drawable.ic_mat_textbook))
            materials.add(GridItem("urdu_farhang", "فرہنگ", R.drawable.ic_mat_textbook))
        }

        val recyclerView = findViewById<RecyclerView>(R.id.recyclerView)
        val gridLayoutManager = GridLayoutManager(this, 2)
        gridLayoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int {
                val count = recyclerView.adapter?.itemCount ?: 0
                return if (count % 2 == 1 && position == count - 1) 2 else 1
            }
        }
        recyclerView.layoutManager = gridLayoutManager
        recyclerView.adapter = GenericGridAdapter(materials) { item ->
            when {
                item.id == "MCQs" -> {
                    val sheetName = "Class_${gradeNum}th"
                    val intent = Intent(this, QuizActivity::class.java).apply {
                        putExtra("sheetName", sheetName)
                        putExtra("subject", subject)
                        putExtra("chapter", "")
                    }
                    startActivity(intent)
                }
                item.id == "Notes" && SubjectStructure.hasChapterNotes(subject) -> {
                    // Sciences: Notes -> chapter list -> DIRECT to content (no materials again)
                    val intent = Intent(this, SectionsActivity::class.java).apply {
                        putExtra("grade", gradeNum)
                        putExtra("class", gradeNum)
                        putExtra("subject", subject)
                        putExtra("mode", "chapters")
                    }
                    startActivity(intent)
                }
                item.id == "Grammar" -> {
                    // Grammar -> topic list -> DIRECT to content
                    val intent = Intent(this, SectionsActivity::class.java).apply {
                        putExtra("grade", gradeNum)
                        putExtra("class", gradeNum)
                        putExtra("subject", subject)
                        putExtra("mode", "content")
                        putExtra("sectionId", if (subjectLower.contains("urdu")) "urdu_grammar" else "eng_grammar")
                        putExtra("sectionTitle", "Grammar")
                    }
                    startActivity(intent)
                }
                item.id.startsWith("urdu_") -> {
                    // Urdu sections -> content list -> DIRECT to content
                    val intent = Intent(this, SectionsActivity::class.java).apply {
                        putExtra("grade", gradeNum)
                        putExtra("class", gradeNum)
                        putExtra("subject", subject)
                        putExtra("mode", "content")
                        putExtra("sectionId", item.id)
                        putExtra("sectionTitle", item.title)
                    }
                    startActivity(intent)
                }
                else -> {
                    val intent = Intent(this, NotesActivity::class.java).apply {
                        putExtra("grade", gradeNum)
                        putExtra("class", gradeNum)
                        putExtra("subject", subject)
                        putExtra("material", item.id)
                    }
                    startActivity(intent)
                }
            }
        }
    }
}
