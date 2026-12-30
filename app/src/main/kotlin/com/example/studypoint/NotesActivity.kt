package com.example.studypoint

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.studypoint.practicetest.QuizActivity
import com.google.android.material.button.MaterialButton
import java.util.Locale

class NotesActivity : AppCompatActivity() {

    companion object {
        private const val KEY_NOTES_MEDIUM = "notes_medium"
        private const val MEDIUM_ENGLISH = "English"
        private const val MEDIUM_URDU = "Urdu"
    }

    // Notes medium chosen by the user ("English" default, "Urdu" shows
    // everything). Read once in onCreate from the app-wide "app_settings"
    // prefs file (same file AppSettings uses), so the choice survives
    // rotation and restarts.
    private var notesMedium: String = MEDIUM_ENGLISH

    private fun loadNotesMedium(): String {
        return getSharedPreferences("app_settings", MODE_PRIVATE)
            .getString(KEY_NOTES_MEDIUM, MEDIUM_ENGLISH) ?: MEDIUM_ENGLISH
    }

    private fun saveNotesMedium(medium: String) {
        getSharedPreferences("app_settings", MODE_PRIVATE)
            .edit().putString(KEY_NOTES_MEDIUM, medium).apply()
    }

    // An entry is Urdu-medium when its title carries the "(Urdu Medium)"
    // or "(Urdu)" label (case-insensitive). Bare "Urdu" elsewhere in a
    // title (e.g. "Translation (Urdu to English)", "Urdu (Handwritten)")
    // does NOT count.
    private fun isUrduMediumEntry(title: String): Boolean {
        val t = title.lowercase(Locale.ROOT)
        return t.contains("(urdu medium)") || t.contains("(urdu)")
    }

    private fun styleMediumButton(button: MaterialButton, selected: Boolean) {
        if (selected) {
            button.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.edu_navy)
            )
            button.setTextColor(ContextCompat.getColor(this, R.color.white))
        } else {
            button.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.white)
            )
            button.setTextColor(ContextCompat.getColor(this, R.color.edu_text_primary))
        }
    }

    // Shows the English/Urdu toggle row and wires it. A tap persists the
    // choice and recreates the activity, which rebuilds the list already
    // filtered — no separate re-render path to drift out of sync.
    private fun setupMediumToggle() {
        findViewById<View>(R.id.mediumToggleRow).visibility = View.VISIBLE
        val btnEnglish = findViewById<MaterialButton>(R.id.btnMediumEnglish)
        val btnUrdu = findViewById<MaterialButton>(R.id.btnMediumUrdu)
        styleMediumButton(btnEnglish, notesMedium == MEDIUM_ENGLISH)
        styleMediumButton(btnUrdu, notesMedium == MEDIUM_URDU)
        btnEnglish.setOnClickListener {
            if (notesMedium != MEDIUM_ENGLISH) {
                saveNotesMedium(MEDIUM_ENGLISH)
                recreate()
            }
        }
        btnUrdu.setOnClickListener {
            if (notesMedium != MEDIUM_URDU) {
                saveNotesMedium(MEDIUM_URDU)
                recreate()
            }
        }
    }

    private fun isPlaceholderUrl(url: String): Boolean {
        return url.isBlank() ||
                !url.startsWith("http") ||
                url.contains("COMING_SOON") ||
                url.contains("REPLACE_WITH") ||
                url.contains("PLACEHOLDER") ||
                url.contains("_BOOK") ||
                url.contains("_TEXTBOOK") ||
                url.contains("_NOTES") ||
                url.contains("_NOTE") ||
                url.contains("_KEYBOOK") ||
                url.contains("_PP") ||
                url.contains("_GP") ||
                url.contains("_MCQ")
    }

    // Google Drive URL converter: extracts clean file ID and converts to direct stream link
    private fun getDirectDriveLink(url: String): String {
        if (!url.contains("drive.google.com") && !url.contains("docs.google.com")) {
            return url
        }
        val fileId = when {
            url.contains("/file/d/") -> {
                url.substringAfter("/file/d/").substringBefore("/").substringBefore("?").substringBefore("&")
            }
            url.contains("id=") -> {
                url.substringAfter("id=").substringBefore("/").substringBefore("&").substringBefore("?")
            }
            else -> null
        }
        return if (!fileId.isNullOrBlank()) {
            "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
        } else {
            url
        }
    }

    private fun open(url: String, title: String, grade: String, subject: String): Boolean {
        Log.d("StudyPoint", "Opening PDF Raw URL: $url")
        if (isPlaceholderUrl(url)) {
            Toast.makeText(this, "PDF Coming Soon", Toast.LENGTH_LONG).show()
            return false
        }

        val formattedUrl = getDirectDriveLink(url)
        Log.d("StudyPoint", "Formatted Direct PDF URL: $formattedUrl")

        val intent = Intent(this, PdfViewActivity::class.java).apply {
            putExtra("pdfUrl", formattedUrl)
            putExtra("grade", grade)
            putExtra("subject", subject)
            putExtra("title", title)
        }
        startActivity(intent)
        return true
    }

    private fun normalizeSubject(rawSubject: String): String {
        val s = rawSubject.trim()
        return when {
            s.contains("Tarjuma", ignoreCase = true) || s.contains("Quran", ignoreCase = true) || s.contains("قرآن", ignoreCase = true) -> "Tarjuma-tul-Quran"
            s.contains("Islamiyat", ignoreCase = true) || s.contains("Islamiat", ignoreCase = true) || s.contains("اسلامیات", ignoreCase = true) -> "Islamiyat"
            s.contains("Pak Studies", ignoreCase = true) || s.contains("Pakistan Studies", ignoreCase = true) || s.contains("Pak Study", ignoreCase = true) || s.contains("Pak Science", ignoreCase = true) || s.contains("Pakistan Study", ignoreCase = true) || s.contains("مطالعہ پاکستان", ignoreCase = true) || s.contains("پاکستان اسٹڈیز", ignoreCase = true) || s.contains("پاکستان", ignoreCase = true) || s.contains("SST", ignoreCase = true) -> "Pak Studies"
            s.equals("Mathematics", ignoreCase = true) || s.equals("Maths", ignoreCase = true) || s.equals("Math", ignoreCase = true) || s.contains("ریاضی", ignoreCase = true) -> "Math"
            s.equals("Computer Science", ignoreCase = true) || s.equals("Computer", ignoreCase = true) || s.contains("کمپیوٹر", ignoreCase = true) -> "Computer"
            s.contains("Physics", ignoreCase = true) || s.contains("فزکس", ignoreCase = true) -> "Physics"
            s.contains("Chemistry", ignoreCase = true) || s.contains("کیمسٹری", ignoreCase = true) -> "Chemistry"
            s.contains("Biology", ignoreCase = true) || s.contains("بائیولوجی", ignoreCase = true) -> "Biology"
            s.contains("English", ignoreCase = true) || s.contains("انگریزی", ignoreCase = true) -> "English"
            s.contains("Urdu", ignoreCase = true) || s.contains("اردو", ignoreCase = true) -> "Urdu"
            else -> s
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notes)

        notesMedium = loadNotesMedium()

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        val rawGrade = intent.getStringExtra("grade") ?: intent.getStringExtra("class") ?: "9"
        val gradeKey = rawGrade.filter { it.isDigit() }.ifBlank { "9" }
        val rawSubject = intent.getStringExtra("subject") ?: ""
        var material = intent.getStringExtra("material") ?: ""

        val normalizedSubject = normalizeSubject(rawSubject)

        // Grammar topic PDFs (Class 10 English): open the topic's own PDF directly
        val chapterTitle = intent.getStringExtra("chapterTitle") ?: ""
        val grammarTopicPdf = if (gradeKey == "10" && normalizedSubject == "English") {
            when (chapterTitle) {
                "Pair of Words" -> "https://drive.google.com/uc?export=download&id=17ssLAMsGLsA0SwVRC4hVbH2us5As48Fq"
                "Correct Use of Verb" -> "https://drive.google.com/uc?export=download&id=1dSiq_tL9Q45b4OuLi8uREWF-MV_xyLv_"
                "Direct & Indirect Speech" -> "https://drive.google.com/uc?export=download&id=18QNDosWey5xOFL1JPnvuKRSk0hgRtN3R"
                "Essays" -> "https://drive.google.com/uc?export=download&id=1PCyGJOIiW50u_cJzPZFforcSOgTX0saG"
                "Translation (Urdu to English)" -> "https://drive.google.com/uc?export=download&id=16A3hQteRW5xZm_fW9XUGkfOYkiTdSYAI"
                else -> null
            }
        } else null
        if (grammarTopicPdf != null) {
            open(grammarTopicPdf, chapterTitle, rawGrade, normalizedSubject)
            finish()
            return
        }

        // Grammar topic PDFs (Class 9 English): open the topic's own PDF directly
        val grammar9Pdf = if (gradeKey == "9" && normalizedSubject == "English") {
            when (chapterTitle) {
                "Letters & Applications" -> "https://drive.google.com/uc?export=download&id=1XWxUOyeiHQrulh_5087OiKOiZtAvRMf5"
                "Stories" -> "https://drive.google.com/uc?export=download&id=1Fg1v_nyXwSep3OW1z6AO_paIG6tH0S-l"
                "Idioms & Phrases" -> "https://drive.google.com/uc?export=download&id=1Bg7s7K-5lWUkUSzLxzgQ2wBT1oB4zr4k"
                "Applications" -> "https://drive.google.com/uc?export=download&id=1M1AQT-KwCCbapm5H9b4y1PNBKm5D1HC9"
                else -> null
            }
        } else null
        if (grammar9Pdf != null) {
            open(grammar9Pdf, chapterTitle, rawGrade, normalizedSubject)
            finish()
            return
        }

        // Grammar topic PDFs (Class 10 Urdu): open the topic's own PDF directly
        val urduGrammarTopicPdf = if (gradeKey == "10" && normalizedSubject == "Urdu") {
            when (chapterTitle) {
                "مضامین" -> "https://drive.google.com/uc?export=download&id=19DdZGkJJkse7fkUxIS557vUmT7C0ImX-"
                "تفہیم عبارات" -> "https://drive.google.com/uc?export=download&id=1FvVtrRCmRWbeIpD7J8l0rc2En6v7gNqu"
                else -> null
            }
        } else null
        if (urduGrammarTopicPdf != null) {
            open(urduGrammarTopicPdf, chapterTitle, rawGrade, normalizedSubject)
            finish()
            return
        }

        // Grammar topic PDF (Class 9 Urdu): all 8 Qawaid topics open the same notes PDF
        val urduGrammar9Topics = setOf("اسم و کلمہ", "فعل", "حرف", "مرکب ناقص", "مرکب مفید و جملہ و کلام", "جملے کی اقسام", "علم بیان", "علم بدیع")
        if (gradeKey == "9" && normalizedSubject == "Urdu" && chapterTitle in urduGrammar9Topics) {
            open("https://drive.google.com/uc?export=download&id=1KfytQVv1cmYdnAgu96zHIvchXfpXvlvi", chapterTitle, rawGrade, normalizedSubject)
            finish()
            return
        }

        // Grammar topic PDFs (overnight 2026-12-25): syllabus-only topics, verified Drive PDFs
        val overnightGrammarPdf: String? = when {
            gradeKey == "9" && normalizedSubject == "English" && chapterTitle == "Dialogues" -> "https://drive.google.com/uc?export=download&id=1wC98pfKLCstCp4H46F_oOAQAR7buu9cC"
            gradeKey == "9" && normalizedSubject == "English" && chapterTitle == "Comprehension" -> "https://drive.google.com/uc?export=download&id=1AH5OXvxgEBvsGJlDRhph2Cy47L2bxwA0"
            gradeKey == "9" && normalizedSubject == "English" && chapterTitle == "Idioms & Phrases" -> "https://drive.google.com/uc?export=download&id=1Bg7s7K-5lWUkUSzLxzgQ2wBT1oB4zr4k"
            gradeKey == "10" && normalizedSubject == "English" && chapterTitle == "Paragraphs" -> "https://drive.google.com/uc?export=download&id=1l36yWmug4xvXtr0CpLckMRYdHy9gzCxF"
            gradeKey == "11" && normalizedSubject == "English" && chapterTitle == "Pair of Words" -> "https://drive.google.com/uc?export=download&id=12V9W2Eal4Pstszmory0A23kTNKP2Se37"
            gradeKey == "11" && normalizedSubject == "English" && chapterTitle == "Letter or Application" -> "https://drive.google.com/uc?export=download&id=1qdxh8UlcBOI1Zs0s-LeI406dwTpMKCSa"
            gradeKey == "11" && normalizedSubject == "English" && chapterTitle == "Stories" -> "https://drive.google.com/uc?export=download&id=1zI_bf-4iPSVEV0L6KBwZGLbk8Z_BVbKL"
            gradeKey == "11" && normalizedSubject == "English" && chapterTitle == "Punctuation" -> "https://drive.google.com/uc?export=download&id=1aqXzcCebnZxHobMReSgxAQYErT0bWIac"
            gradeKey == "12" && normalizedSubject == "English" && chapterTitle == "Idioms & Phrasal Verbs" -> "https://drive.google.com/uc?export=download&id=1irZaqo6WP29RU2kKdvwRTzycFbCvGZ4k"
            gradeKey == "12" && normalizedSubject == "English" && chapterTitle == "Translation (Urdu to English)" -> "https://drive.google.com/uc?export=download&id=1Pm7NfrIwHHJyezrhpB7o7ojnLNVDnMir"
            gradeKey == "12" && normalizedSubject == "English" && chapterTitle == "Essays" -> "https://drive.google.com/uc?export=download&id=1Q6NXt6-xNABE2jsLGOWhQoRIAqdjHuyx"
            gradeKey == "12" && normalizedSubject == "English" && chapterTitle == "Prepositions" -> "https://drive.google.com/uc?export=download&id=1nOGuacaIVWHQNkRSM4OVLnPmSy44XQZm"
            gradeKey == "12" && normalizedSubject == "English" && chapterTitle == "Correct Sentences" -> "https://drive.google.com/uc?export=download&id=1MmaJ7jiAzxgwgS2H_jIjcWD1M8RgxdkF"
            gradeKey == "11" && normalizedSubject == "Urdu" && chapterTitle == "مکالمہ" -> "https://drive.google.com/uc?export=download&id=1o6NA2WLjUWCUV6N0I50smFbWBcimlRGm"
            normalizedSubject == "Urdu" && chapterTitle == "خط و درخواست" -> "https://drive.google.com/uc?export=download&id=1jPP0e7ydih6VDxrUXTa_GvHQ9ndnR-he"
            normalizedSubject == "Urdu" && chapterTitle == "مکالمہ" -> "https://drive.google.com/uc?export=download&id=1qqIttCTt4SjS8aNV1ema-FPWa__X6QWH"
            normalizedSubject == "Urdu" && chapterTitle == "کہانی" -> "https://drive.google.com/uc?export=download&id=10zWFHaTUa8qcLRTMW2LNZ0lPgMWoE70b"
            normalizedSubject == "Urdu" && chapterTitle == "محاورے و ضرب الامثال" -> "https://drive.google.com/uc?export=download&id=1WnvBkcVrHoTadrbAKHmqrDAFauugoOSy"
            normalizedSubject == "Urdu" && chapterTitle == "واحد جمع، مترادف و متضاد" -> "https://drive.google.com/uc?export=download&id=1pOnhNIj_J38chTZjbb-ZiPNn-MeM4fGC"
            normalizedSubject == "Urdu" && chapterTitle == "تلخیص عبارت" -> "https://drive.google.com/uc?export=download&id=191OpX88TopUezj99pStpqFZpK2Q66xsN"
            normalizedSubject == "Urdu" && chapterTitle == "تذکیر و تانیث" -> "https://drive.google.com/uc?export=download&id=1kECN1OLhheFGDwgUsB6xtbBskrSbUgLF"
            normalizedSubject == "Urdu" && chapterTitle == "محاورات" -> "https://drive.google.com/uc?export=download&id=1FcqtKDLkdalftVBwKdx3_FPnbjmfkeFC"
            normalizedSubject == "Urdu" && chapterTitle == "علم بیان و علم بدیع" -> "https://drive.google.com/uc?export=download&id=1YFaeEay5SNdC-vx-YP7wV5TWLKJ5mTv0"
            normalizedSubject == "Urdu" && chapterTitle == "شعری اصطلاحات" -> "https://drive.google.com/uc?export=download&id=17LNos1FJkPMOAUpvXnw-WurTZLd_qmNU"
            normalizedSubject == "Urdu" && chapterTitle == "درخواستیں" -> "https://drive.google.com/uc?export=download&id=1BRyAjMth07yWw0PO9L7OKSljOSd-U4eZ"
            normalizedSubject == "Urdu" && chapterTitle == "رسیدیں" -> "https://drive.google.com/uc?export=download&id=1qoaprC82lm8itS-Fm4YcE95KLTIxTkQ5"
            normalizedSubject == "Urdu" && chapterTitle == "روداد" -> "https://drive.google.com/uc?export=download&id=1DXHM2GsETewkCj183BLKQXKR3PuC5_lM"
            normalizedSubject == "Urdu" && chapterTitle == "روزنامچہ" -> "https://drive.google.com/uc?export=download&id=1To6cOBOeg8kNuUAAYiScwsmhTUr-p-PI"
            normalizedSubject == "Urdu" && chapterTitle == "مطابقت و حروف کا درست استعمال" -> "https://drive.google.com/uc?export=download&id=1pLxO1ZdDmWDC-V_IzsxPoVvYpRRMZZhN"
            normalizedSubject == "Urdu" && chapterTitle == "رموزِ اوقاف" -> "https://drive.google.com/uc?export=download&id=1VFwQNUnXaI7Dbjvd2NIDfIyxUrzgYy_B"
            normalizedSubject == "Urdu" && chapterTitle == "امدادی افعال" -> "https://drive.google.com/uc?export=download&id=1Az9UNw5gmmd9POigB3geMPHPOq_km-P8"
            normalizedSubject == "Urdu" && chapterTitle == "خطوط" -> "https://drive.google.com/uc?export=download&id=1muZE4iJ6Iwcf2YK8mvLi5qaNFE5XPtNi"
            normalizedSubject == "Urdu" && chapterTitle == "آپ بیتی" -> "https://drive.google.com/uc?export=download&id=1MulTq_c6rbk_Ogb2mSuaWPw890uKrAFs"
            normalizedSubject == "Urdu" && chapterTitle == "مضامین" -> "https://drive.google.com/uc?export=download&id=1oRZwuC9X7Fi1wa3MprFptB5euvpNllCF"
            else -> null
        }
        if (overnightGrammarPdf != null) { open(overnightGrammarPdf, chapterTitle, rawGrade, normalizedSubject); finish(); return }

        // Chapter picked from the chapter list (SectionsActivity): open THAT chapter's
        // content directly below (once the pdf links are built) - never show the full
        // chapter list again inside a chapter.
        val chapterExtra = intent.getStringExtra("chapter") ?: ""
        val wantsChapterDirect = material.equals("Notes", ignoreCase = true) &&
            (chapterTitle.isNotBlank() || chapterExtra.isNotBlank())

        // Comprehensive pdfLinks Map with all PCTB Subjects according to curriculum rules:
        // - All Classes (9th, 10th, 11th, 12th): Must include "Tarjuma-tul-Quran" as a dedicated subject section.
        // - 9th & 11th Classes: Must include "Islamiyat" compulsory (Pak Studies omitted).
        // - 10th & 12th Classes: REMOVE "Islamiyat" completely and REPLACE/ADD "Pak Studies" as a dedicated subject section.
        // - Materials inside each Subject Section: Textbook, Notes, Past Papers, Guess Papers, MCQs.
        val basePdfLinks = mapOf(
            "9" to mapOf(
                "English" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1mWBO-wzXqv0Oq9oazcjM-Y16EqmPqBtj",
                    "Book" to "https://drive.google.com/uc?export=download&id=1mWBO-wzXqv0Oq9oazcjM-Y16EqmPqBtj",
                    "Notes" to mapOf(
                        "Chapter 1: The Saviour of Mankind" to "https://drive.google.com/uc?export=download&id=14rhPtsCewz_ajUSn6Rm6lT1TiB3upVGX",
                        "Chapter 2: Patriotism" to "https://drive.google.com/uc?export=download&id=1Vob7jkJyFEpmxAhOPnn9vGxa2QzYqNmx",
                        "Chapter 3: Daffodils" to "https://drive.google.com/uc?export=download&id=1eif3X0RP3L3FWsXlDthGcOQ8xbpoeBAX",
                        "Chapter 4: Hazrat Asma" to "https://drive.google.com/uc?export=download&id=1_b7DEP3XCT0WK7h7Gv3PF49vfboJoEGa",
                        "Chapter 5: Women Empowerment through Entrepreneurship" to "https://drive.google.com/uc?export=download&id=1x0TT1bGmQ3Y62ardnDPioOrKbznJnEBg",
                        "Chapter 6: The Value of Time" to "https://drive.google.com/uc?export=download&id=1UXgt_vk6Sw-sUXnUf3yo6eXGHyZsC26J",
                        "Chapter 7: If" to "https://drive.google.com/uc?export=download&id=13oCX70BdM8nKUBCfvcgEziW-SicVEUUr",
                        "Chapter 8: The Impact of Globalisation on Culture and Economy" to "https://drive.google.com/uc?export=download&id=1-UHzxOBNCT5gabAYt0Qz7vTMqyfHM_YD",
                        "Chapter 9: Quality Education: A Key to Success" to "https://drive.google.com/uc?export=download&id=1d6U5eApF-s8j_utSp8hWBDOeSJz1A0Xr",
                        "Chapter 10: The Silent Predator and the Majestic Prey – Snow Leopard and Markhor" to "https://drive.google.com/uc?export=download&id=14kJmMDhMlJy4SLnajmUCivyZBlKXfAM9"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_ENG_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_ENG_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_ENG_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_ENG_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=10cnwvhNefkLA1Y3oiY0mVoBnRl5hojcl"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1RiM3b2a08exibsOee_Njpw8OTB9ONlgF",
                        "2027" to "https://drive.google.com/uc?export=download&id=1I53HaoMujCvPnbQnGEx8TE5wYn9MAksQ",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_ENG_GP_2026"
                    )
                ),
                "Biology" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1E82PoD4JjzKcH-08RfgrCcCDEkC3lTkz",
                    "Book" to "https://drive.google.com/uc?export=download&id=1E82PoD4JjzKcH-08RfgrCcCDEkC3lTkz",
                    "Notes" to mapOf(
                        "Chapter 1: The Science of Biology" to "https://drive.google.com/uc?export=download&id=1SWtScvfaxJfeCUtEctlRBhdCo8uwKr8S",
                        "Chapter 2: Biodiversity" to "https://drive.google.com/uc?export=download&id=1miZBqZTb8HQ-b-K4rHqHG7QhnjrBGtoA",
                        "Chapter 3: The Cell" to "https://drive.google.com/uc?export=download&id=1A4ZIy3iC7zr2_Wl_1sOxeuu7IwvXwR-4",
                        "Chapter 4: Cell Cycle" to "https://drive.google.com/uc?export=download&id=1PD-yhDuqocbK0tTn3PiRDO9HzzkM-Dsq",
                        "Chapter 5: Tissues, Organs and Organ Systems" to "https://drive.google.com/uc?export=download&id=1T4FDdzrQwYvevnSedwZQ4Zi-OoO9yyiy",
                        "Chapter 6: Biomolecules" to "https://drive.google.com/uc?export=download&id=1fdnlbWwR7OXeY7a3oXpeRPLFtTfofkrF",
                        "Chapter 7: Enzymes" to "https://drive.google.com/uc?export=download&id=1OTmEUvZcHCccudlV0EeIG1Ah_9ZchWXb",
                        "Chapter 8: Bioenergetics" to "https://drive.google.com/uc?export=download&id=1d0keiAwcjOs2O7U_tq11ESnJfcpCoxWv",
                        "Chapter 9: Plant Physiology" to "https://drive.google.com/uc?export=download&id=1ZIOP8Kedi3MLEZyt803p8BHog1wdUwEd",
                        "Chapter 10: Reproduction in Plants" to "https://drive.google.com/uc?export=download&id=1pgyW3NqeN7KuusIO7ZYqccwoAQlLpZmg",
                        "Chapter 11: Biostatistics" to "https://drive.google.com/uc?export=download&id=1rEfUNmlBH45UAKTVIGNrkpaXbuW2DS_R"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_BIO_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_BIO_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_BIO_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_BIO_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=14YMWJAhNnbcf1bcZFO3Ncz9oGrQpTuQy"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1yf_-wCOwhbr4rE247U9cS-oCg0Xn5Pr7",
                        "2027" to "https://drive.google.com/uc?export=download&id=1SNZNDWe7aFvLPw31p4m-o1GoCVgy8U8Y",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_BIO_GP_2026"
                    )
                ),
                "Math" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1eATq2CheWHx-_Pp4WCL4dhgy7U66m3ND",
                    "Book" to "https://drive.google.com/uc?export=download&id=1eATq2CheWHx-_Pp4WCL4dhgy7U66m3ND",
                    "Notes" to mapOf(
                        "Unit 1: Real Numbers" to "https://drive.google.com/uc?export=download&id=1lCKo2fBuk06aVvSGpyuJZaY1Ao84zs94",
                        "Unit 2: Logarithms" to "https://drive.google.com/uc?export=download&id=19fzwDo0vF1jPAOmszVcTzpterzHpRmKw",
                        "Unit 3: Sets and Functions" to "https://drive.google.com/uc?export=download&id=13vozGgT9IVTtb1N_39sP2P0x41NIRWBm",
                        "Unit 4: Factorization and Algebraic Manipulation" to "https://drive.google.com/uc?export=download&id=1bDR-4vNVv_8HvFqgEQGMK5an6cnxTAno",
                        "Unit 5: Linear Equations and Inequalities" to "https://drive.google.com/uc?export=download&id=1Faat4AonE4QVYzBSfdwVfh2rCF1lwTsA",
                        "Unit 5: Ex 5.2 Corrected Answer Sheet" to "https://drive.google.com/uc?export=download&id=19PPd-oagGZPCbgz93kFNVM2wo0P5rUyj",
                        "Unit 6: Trigonometry" to "https://drive.google.com/uc?export=download&id=1Smc3ArdmbJIb0726xs_9duH9cSZZMde6",
                        "Unit 7: Coordinate Geometry" to "https://drive.google.com/uc?export=download&id=1slekXvAS-caz9JjZdir0eS550h-9X0RA",
                        "Unit 8: Logic" to "https://drive.google.com/uc?export=download&id=1celG-SWkcepm51qQxy253qjxGwo0iHM_",
                        "Unit 9: Similar Figures" to "https://drive.google.com/uc?export=download&id=1b3D3Txv_gvbYGf6VKX2iNz-RY9fsfZEd",
                        "Unit 10: Graphs of Functions" to "https://drive.google.com/uc?export=download&id=1WF1kY7qgi-cphFi9JhEo_fnQr5HuXmyL",
                        "Unit 11: Loci and Construction" to "https://drive.google.com/uc?export=download&id=1h0q0Gjk8Vh_h_W72QU2I7pRmBMIX5Fgr",
                        "Unit 12: Information Handling" to "https://drive.google.com/uc?export=download&id=1nVT2OhpARgR9vsMrQJfh7aqSt19r8t_l",
                        "Unit 13: Probability" to "https://drive.google.com/uc?export=download&id=1fuJOJE54dC0n4UzOqd3YxuXNiQGSQEQz",
                        "Complete Notes (All Units)" to "https://drive.google.com/uc?export=download&id=1RtZZ5jE8w-CmLO2tVKbPczp-TO1Fc9Gk"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_MATH_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_MATH_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_MATH_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_MATH_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=11BrnSZyq1rTazx5jIVML6KdjVIBpvAdR"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1mk8aCFLjZpLcRN2TiBgJutaZuTlhxi5W",
                        "2027" to "https://drive.google.com/uc?export=download&id=1BkoyOgRemoSepjbekueTQmnr36ixRq0C",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_MATH_GP_2026"
                    )
                ),
                "Physics" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1Z_WG6Y8wFuvqJu7qdy-xEQQm1KXX_e9r",
                    "Book" to "https://drive.google.com/uc?export=download&id=1Z_WG6Y8wFuvqJu7qdy-xEQQm1KXX_e9r",
                    "Notes" to mapOf(
                        "Chapter 1: Physical Quantities and Measurements" to "https://drive.google.com/uc?export=download&id=1oAzqcV0Pu8r483Gi8WDK1K4yS5aibfoU",
                        "Chapter 2: Kinematics" to "https://drive.google.com/uc?export=download&id=1yKr7FGhRZpBZJNcorikFRsswl3THIVNM",
                        "Chapter 3: Dynamics" to "https://drive.google.com/uc?export=download&id=18fRjSJk4FQm4JuGvyGKWTtoYsmKWBTyA",
                        "Chapter 4: Turning Effects of Force" to "https://drive.google.com/uc?export=download&id=1MxrwRuViHa0LidSotT-921hcfTQPsSAV",
                        "Chapter 5: Work, Energy and Power" to "https://drive.google.com/uc?export=download&id=1_uXAMl7Gfb0Cz2NCLbo4RRdl0knOBekl",
                        "Chapter 6: Mechanical Properties of Matter" to "https://drive.google.com/uc?export=download&id=1YHtXgTlsu4RCRi9H0N-yO8qIrTRuHH7n",
                        "Chapter 7: Thermal Properties of Matter" to "https://drive.google.com/uc?export=download&id=1qQRPE1J2_04hdgBZDKu-LNCZpJ1IGje3",
                        "Chapter 8: Magnetism" to "https://drive.google.com/uc?export=download&id=1exCg_ITCSTrzwI53_gf93xUz_eQhWI4F",
                        "Chapter 9: Nature of Science" to "https://drive.google.com/uc?export=download&id=1Yeen_OigSbK4q5W25_Rz9Rtl4PYtC3kl",
                        "Bibliography" to "COMING_SOON",
                        "Glossary" to "COMING_SOON",
                        "Index" to "COMING_SOON",
                        "Solved Numericals" to "https://drive.google.com/uc?export=download&id=16AniinbfCtgJXimAfI9l3Pa1mNCl8V63",
                        "Short Questions" to "https://drive.google.com/uc?export=download&id=1wM6JH4YcUITTZz4sP8JTuyypEKp2nAKO"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_PHY_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_PHY_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_PHY_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_PHY_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1bnn7SMktD_NeM0KUnDs0tHAVG9SSPlO5"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1o9r17G6q_S4zlDE7X-IC0gyOD3ZnHyal",
                        "2027" to "https://drive.google.com/uc?export=download&id=1oM-T-0i9iNhg0_nZa1j_TH7kPP_9-QjT",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_PHY_GP_2026"
                    )
                ),
                "Chemistry" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1X5QxTWBgKlwCubCY0OBcjFVlQdsu4kEw",
                    "Book" to "https://drive.google.com/uc?export=download&id=1X5QxTWBgKlwCubCY0OBcjFVlQdsu4kEw",
                    "Notes" to mapOf(
                        "Chapter 1: States of Matter and Phase Changes" to "https://drive.google.com/uc?export=download&id=1KzqSyrq2KXXPtulJRo7cNBJwHQHV8vCQ",
                        "Chapter 2: Atomic Structure" to "https://drive.google.com/uc?export=download&id=1WA1HLnN6bkSdjoqK3E0Sk73zBNeeRE2J",
                        "Chapter 3: Chemical Bonding" to "https://drive.google.com/uc?export=download&id=13k-SHQni1xNp98CJqeifVs-KhbqHHYps",
                        "Chapter 4: Stoichiometry" to "https://drive.google.com/uc?export=download&id=1l7y-ophmz7UBvZv413rWLUY3HvTb7fSb",
                        "Chapter 5: Energetics" to "https://drive.google.com/uc?export=download&id=1fB39A07lWAhm2W9T7njkOHY-HzRzShPd",
                        "Chapter 6: Equilibria" to "https://drive.google.com/uc?export=download&id=1bi48pUoqmf0CB3GgKdI_XhXDh7B2s8fj",
                        "Chapter 7: Acid Base Chemistry" to "https://drive.google.com/uc?export=download&id=1xD3t-Mxa-OB653ri3mx0oEbNcyhobDoB",
                        "Chapter 8: Periodic Table and Periodicity" to "https://drive.google.com/uc?export=download&id=1iO_qV3FXMCo2dIemAK2g4iRnRNgaicey",
                        "Chapter 9: Group Properties and Elements" to "https://drive.google.com/uc?export=download&id=1xZF8tLsPMAxaDMrRJR23JTBVB8OagN5o",
                        "Chapter 10: Environmental Chemistry" to "https://drive.google.com/uc?export=download&id=1k2OWDgvZKKAlhTarbOc9yw7jX5i8_9GS",
                        "Chapter 12: Empirical Data Collection and Analysis" to "COMING_SOON",
                        "Chapter 13: Laboratory and Practical Skills" to "https://drive.google.com/uc?export=download&id=1nnIBx98JCqA_JQMHNt_KRhOHuYyVTn0S"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_CHEM_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_CHEM_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_CHEM_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_CHEM_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1m0S2llTkQpvmzoF01ad_wc-mT6Di6zuk"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1nxjWacrAUENyRvUV4x7OSQ-8Ne428oHA",
                        "2027" to "https://drive.google.com/uc?export=download&id=1Np-7YcelHj3paYFmhiSlhIQE8F3bqnK9",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_CHEM_GP_2026"
                    )
                ),
                "Computer" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1HQXVN-QHl9D3TkplKVVlHtyokFBdawZu",
                    "Book" to "https://drive.google.com/uc?export=download&id=1HQXVN-QHl9D3TkplKVVlHtyokFBdawZu",
                    "Notes" to mapOf(
                        "Complete Notes (All Units)" to "https://drive.google.com/uc?export=download&id=1o7P0Z74uz5hkNJGcnh7nDkw9LFVYp21o",
                        "Chapter 1: Introduction to Systems" to "https://drive.google.com/uc?export=download&id=1VmnC5N-rBBE4TnlYK8HHPNbx9gaMLczr",
                        "Chapter 2: Number Systems" to "https://drive.google.com/uc?export=download&id=1VmnC5N-rBBE4TnlYK8HHPNbx9gaMLczr",
                        "Chapter 3: Digital Systems and Logic Design" to "https://drive.google.com/uc?export=download&id=1WoKg5hRxgGeNnz621ixIVyb0_MX9I7eC",
                        "Chapter 4: System Troubleshooting" to "https://drive.google.com/uc?export=download&id=1WoKg5hRxgGeNnz621ixIVyb0_MX9I7eC",
                        "Chapter 5: Software System" to "https://drive.google.com/uc?export=download&id=1VmnC5N-rBBE4TnlYK8HHPNbx9gaMLczr",
                        "Chapter 6: Introduction to Computer Networks" to "https://drive.google.com/uc?export=download&id=1t0mp-iUg6b27lRxgZ-wpw8OG3BQazqp9",
                        "Chapter 7: Computational Thinking" to "https://drive.google.com/uc?export=download&id=1bR6zIrociAR6ys4aU4Wf5m3KIZOWqWNT",
                        "Chapter 8: Web Development with HTML, CSS and Java-Script" to "https://drive.google.com/uc?export=download&id=1O10Ag7Y8a9DdeMNbUfZ2WW7MySqUY4cD",
                        "Chapter 9: Data Science and Data Gathering" to "https://drive.google.com/uc?export=download&id=13yJAWo8dI-WSCGkga2Tg66oWNa0udRW1",
                        "Chapter 10: Emerging Technologies in Computer Science" to "https://drive.google.com/uc?export=download&id=1lXprez6nATa-hedZ2PrSIkLQaDgSR3sN",
                        "Chapter 11: Ethical, Social and Legal Concerns in Computer Usage" to "https://drive.google.com/uc?export=download&id=1I11amI089DeOkEUZyqg0kNSEylbc4wAq",
                        "Chapter 12: Entrepreneurship in Digital Age" to "https://drive.google.com/uc?export=download&id=18rV3_KwVmXbbjDKuQvAtCaMol-ugxlYC",
                        "Chapter 13: Important Shortcut Keys" to "COMING_SOON"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_CS_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_CS_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_CS_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_CS_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_CS_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "2027" to "https://drive.google.com/uc?export=download&id=1L7_gM4fRSVSsNP7A-yYjCK2DUQLATC9M",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_CS_GP_2026"
                    )
                ),
                "Urdu" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1ymJXZaSTWprln5k8Z4u0zZ6EwULbgDBk",
                    "Book" to "https://drive.google.com/uc?export=download&id=1ymJXZaSTWprln5k8Z4u0zZ6EwULbgDBk",
                    "Notes" to mapOf(
                        "فقیرانہ آئے صدا کر چلے" to "https://drive.google.com/uc?export=download&id=1_18B3lfDvwyO4Nrd9KViIzGoUDgjWrfQ",
                        "سن تو سہی جہاں میں ہے تیرافسانہ کیا" to "https://drive.google.com/uc?export=download&id=1RY2sgb5r2A1NapUIFCJjl0uz9YiptXKK",
                        "غم ہے یا خوشی ہے تُو" to "https://drive.google.com/uc?export=download&id=1TV5AcwyI4pYt_d1f4hdaZC7FkWEjyE6R",
                        "کاش طوفاں میں سفینے کو اتارا ہوتا" to "https://drive.google.com/uc?export=download&id=1FhRFrHFAmOOpamG7b80VeBwaXCz7Ldqi",
                        "حمد" to "https://drive.google.com/uc?export=download&id=1Xa1d-W16jRWDit8TYiwXNd8axMYzZU2o",
                        "نعت" to "https://drive.google.com/uc?export=download&id=14OJb6syIBHc3r_sqFpTK-pxds0rJ1N7u",
                        "محنت کی برکت" to "https://drive.google.com/uc?export=download&id=1YO8c7pYpOoLqmHmv_AzhlYUyLEFsmiiS",
                        "جاوید کے نام" to "https://drive.google.com/uc?export=download&id=1jal2JQbN5yfKwoWv6uuqcnewJAZc8_MN",
                        "پیامِ لطیف" to "https://drive.google.com/uc?export=download&id=1bAA2hNKRxzkv6mswpMHrps0tdIyIeS2f",
                        "کرکٹ اور مشاعرہ" to "https://drive.google.com/uc?export=download&id=1p6nhyWbVKli7BBJC9OwrHelUaxvh8FKz",
                        "اخلاقِ حسنہ" to "https://drive.google.com/uc?export=download&id=1kWTL-RAxvmV2IVXl6ZUqAkf1kMK7SvgD",
                        "اپنی مدد آپ" to "https://drive.google.com/uc?export=download&id=14SE7JjZb4-V4L1eBABPldMAeVSHwuG5T",
                        "کلیئم اور مرزا ظاہر دار بیگ" to "https://drive.google.com/uc?export=download&id=1Ofc9TjKAWAQXNPMF9FPyZzX-o4q5PhW9",
                        "نام دیو مالی" to "https://drive.google.com/uc?export=download&id=1aGdH_1eer4wLXG24LFUWX2ZDGPp1zlFs",
                        "آرام و سکون" to "https://drive.google.com/uc?export=download&id=1-Dcby2qqf4dWfQygTHeoQ9ulQ7QifgpM",
                        "کتبہ" to "https://drive.google.com/uc?export=download&id=1pBVj6PPUYPiTg6TCNl1Qu7j2PY6Eia_4",
                        "ابتدائی حساب" to "https://drive.google.com/uc?export=download&id=1tKjlxjdaG_pSlLGm53SWXySlL0UFfhkg",
                        "لڑی میں پروئے ہوئے منتظر" to "https://drive.google.com/uc?export=download&id=1hDZje7iI4Chep7nuFYpRGN_aR5ijFZcy",
                        "بھیڑیا" to "https://drive.google.com/uc?export=download&id=1nT1CBjvbfLajWRv2RLS1PWBcVSbEQcLd"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_URDU_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_URDU_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_URDU_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_URDU_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1vyEHe3WE8daFAZ79UOFpvufuaQuF0WtU"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1sc2JKlbdQ-A0k45tBi59771lpzBKpL70",
                        "2027" to "https://drive.google.com/uc?export=download&id=1s7xSD7rRodSKcsfue5g1udKCjXxjFTNV",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_URDU_GP_2026"
                    )
                ),
                "Islamiyat" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1pC6LTikKN0WEhHIMKoF5uM4iabk_snKF",
                    "Book" to "https://drive.google.com/uc?export=download&id=1pC6LTikKN0WEhHIMKoF5uM4iabk_snKF",
                    "Notes" to mapOf(
                        "Complete Notes (All Babs)" to "https://drive.google.com/uc?export=download&id=1w9BBMkAFllJwaJFYEpz8-gZX2Myxe1Tt",
                        "Bab 1: قرآن مجید و حدیث نبوی ﷺ" to "https://drive.google.com/uc?export=download&id=1vvCq6sLK97OVVpY4xkKc15OJdm0lp-Xe",
                        "Bab 2: ایمانیات و عبادات" to "https://drive.google.com/uc?export=download&id=1Y9TOovy2aKIv9YMapk4Ni-bGheVOTOIr",
                        "Bab 3: سیرت نبوی ﷺ" to "https://drive.google.com/uc?export=download&id=18EsCawH0JyHoDRLRl4sktB4uPJs5FAh3",
                        "Bab 4: اخلاق و آداب" to "https://drive.google.com/uc?export=download&id=1LePsrDuGnGAmNrSqOrqqKFnzfKR4Jnw9",
                        "Bab 5: حسن معاملات و معاشرت" to "https://drive.google.com/uc?export=download&id=1pd2u_UwovZWvFNg4AhTs0Xfi-nAwaP4E",
                        "Bab 6: ہدایت کے سرچشمے اور مشاہیر اسلام" to "https://drive.google.com/uc?export=download&id=1sCXLt6DiJNPfdGn-OCaSw92II8qY8Wfp"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_ISL_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_ISL_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_ISL_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_ISL_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1VHWKC0rJZO_YU9eAvUe6Wwee0JV-Ki6q"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1zt1buP_aukfkxYDXhJ53i--4TkybaaKu",
                        "2027" to "https://drive.google.com/uc?export=download&id=1nIBN5Te1L-mq423xxHOkAN49bPFXMXs_",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_ISL_GP_2026"
                    )
                ),
                "Tarjuma-tul-Quran" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1U4TI5vqLsGlh49iYWdatb28wUko2Djxv",
                    "Book" to "https://drive.google.com/uc?export=download&id=1U4TI5vqLsGlh49iYWdatb28wUko2Djxv",
                    "Notes" to mapOf(
                        "Ch 1: Surah Maryam" to "https://drive.google.com/uc?export=download&id=1cqtTlYJ5-qC7lC4ah86X9cgldsUq4TwD",
                        "Ch 2: Surah Taha" to "https://drive.google.com/uc?export=download&id=1CrPTpjfw_VdCeqLjiR-M9dQ2Fe8LU80E",
                        "Ch 3: Surah Al-Anbiya" to "https://drive.google.com/uc?export=download&id=1y-xsYxxhyjrh32vq-SJaG-XnkYUc2Wpv",
                        "Ch 4: Surah Al-Hajj" to "https://drive.google.com/uc?export=download&id=1QjvNLTNO3jJBydXb0fCyXK0WOwdqlFBh",
                        "Ch 5: Surah Al-Furqan" to "https://drive.google.com/uc?export=download&id=1fmHuwdPhjanR45gEz2Sa0thdFMuc0JZw",
                        "Ch 6: Surah Ash-Shuara" to "https://drive.google.com/uc?export=download&id=1LcEmC2mkFF-VbugbDB99nBYet64p3_Xg",
                        "Ch 7: Surah An-Naml" to "https://drive.google.com/uc?export=download&id=1cnBpDUslSb6iTnT0UMYlAsTEbJ6mSMGc",
                        "Ch 8: Surah Al-Qasas" to "https://drive.google.com/uc?export=download&id=17UxD0eOxIH3ImoGoDePW4_BfwD87bZqB",
                        "Ch 9: Surah Al-Ankabut" to "https://drive.google.com/uc?export=download&id=1ZV-ga_RghAAZw3roDH2C9LWPznOAEjM5",
                        "Ch 10: Surah Ar-Rum" to "https://drive.google.com/uc?export=download&id=12JPYawSXxwyQD_dIKN0f8Wn8US3V9Zwn",
                        "Ch 11: Surah Luqman" to "https://drive.google.com/uc?export=download&id=1JVnR7cKDdMi9XnQBtbdnG9V6AjqsJHY4",
                        "Ch 12: Surah As-Sajdah" to "https://drive.google.com/uc?export=download&id=1zhxbEZGi1BfUN0C1n698Z2iA28w3SACm",
                        "Ch 13: Surah Saba" to "https://drive.google.com/uc?export=download&id=15Zf9924pwq2ZhmndqOi21LY5xRXtW3MY",
                        "Ch 14: Surah Fatir" to "https://drive.google.com/uc?export=download&id=1TqVcesVOXIOzIutp9PXP9xBfAeLMpYWO",
                        "Ch 15: Surah Ya-Sin" to "https://drive.google.com/uc?export=download&id=1ULEzz7E178vJo5D99RtSYLz7S9l7S11d",
                        "Ch 16: Surah As-Saffat" to "https://drive.google.com/uc?export=download&id=1O0IZtw4fjGxrIfV1_oZniToAkchwxPBj",
                        "Ch 17: Surah Sad" to "https://drive.google.com/uc?export=download&id=1QkWjW9ApqLPEY5XpXAzWg30g4Nl9fD0U",
                        "Ch 18: Surah Al-Ahqaf" to "https://drive.google.com/uc?export=download&id=11zxr15uBHjo6NM5lNA-coFmMxrQU9sfi"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=9_TQ_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=9_TQ_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=9_TQ_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=9_TQ_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1_1PzyUPrK0j9DKnyP7ce5qD0jaMlvxcu"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "2027" to "https://drive.google.com/uc?export=download&id=16CiNgf1XPkTcQs8CebfFh7NiLVSve-jf",
                        "2026" to "https://drive.google.com/uc?export=download&id=9_TQ_GP_2026"
                    )
                )
            ),
            "10" to mapOf(
                "English" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1rwPlvnVuSlaMwCvmq7WPEFqsLFg2xSgi",
                    "Book" to "https://drive.google.com/uc?export=download&id=1rwPlvnVuSlaMwCvmq7WPEFqsLFg2xSgi",
                    "Notes" to mapOf(
                        "Notes - Rizwan" to "https://drive.google.com/uc?export=download&id=1PmSzp3xmU88z597id2SQbEy0ftAbQ9K_",
                        "Essays" to "https://drive.google.com/uc?export=download&id=1Axp2RO7O8LFKdHCgdKgCu5p_FaPpZRmR"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_ENG_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_ENG_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_ENG_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1SWHb56OOsacTucwaaFlcr_0aCvZzOFJd",
                        "2026" to "https://drive.google.com/uc?export=download&id=19NznpHI7aOP2JcipQR-ohZAgeV7Gzxk9"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "2027" to "https://drive.google.com/uc?export=download&id=1o1IXwaCooFXBXTG51reeF4aA6a4d-ydN",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_ENG_GP_2026"
                    )
                ),
                "Computer" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=15e8iWFCs2hZqTqQQbBE0gj5Om50B42Vx",
                    "Book" to "https://drive.google.com/uc?export=download&id=15e8iWFCs2hZqTqQQbBE0gj5Om50B42Vx",
                    "Notes" to mapOf(
                        "Chapter 1: Operating Systems: Structure & Services" to "https://drive.google.com/uc?export=download&id=1I2K3E23CpTRYmEjmOKTQrDEzOpfaivPQ",
                        "Chapter 2: System Recovery & Advanced Maintenance" to "https://drive.google.com/uc?export=download&id=12faGLHryoe4Z_mcvb-jJ7MVNe0DLCrtQ",
                        "Chapter 3: Introduction to Python Programming" to "https://drive.google.com/uc?export=download&id=1eH_9gthG0gJq-weVu-Tlea792MNwqtKm",
                        "Chapter 4: Control Structures in Python" to "https://drive.google.com/uc?export=download&id=1Dt38b2f8Nv6PVKDHYDaQn4JvXd7R_y_E",
                        "Chapter 5: Introduction to Data Science" to "https://drive.google.com/uc?export=download&id=14bMnFujS3Pif_h63hG8Cf7FqPIDptqxI",
                        "Chapter 6: Introduction to Artificial Intelligence (AI) & Machine Learning (ML)" to "https://drive.google.com/uc?export=download&id=1HcGg59koH5JtqIkn3npEgUKFaRGmQtOv",
                        "Chapter 7: Application of AI" to "https://drive.google.com/uc?export=download&id=1zNqNoJlUlEcZeJXAtdHKuQDNCYqCzy2V",
                        "Chapter 8: Digital Entrepreneurship" to "https://drive.google.com/uc?export=download&id=18vnLKldICo7PYwxXFtmP4Oey3Zk5Jx0o",
                        "Solved Exercise - Wisdom" to "https://drive.google.com/uc?export=download&id=1eh1f6yf-G1cIW-zr_B1y9S7-XCa-cdjh",
                        "Solved Exercise (Urdu Medium) - Wisdom" to "https://drive.google.com/uc?export=download&id=1lkrw08N1eE-LhJMfS_Z-PDilh5jVolM6",
                        "Solved Notes (Urdu Medium) - Wisdom" to "https://drive.google.com/uc?export=download&id=19GXA8NDCyVn7WyORIs_zbt3V51c6eC3f"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_CS_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_CS_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_CS_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1cL7JN2q922jshWnvI2s48wrdaeSOPkDt",
                        "2026" to "https://drive.google.com/uc?export=download&id=1jPw-vW2L6WXK8ZBg1Z9aQ2dEYh4o2k2x"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "2027" to "https://drive.google.com/uc?export=download&id=1uIhmLIF6dLdJNXcg8Bk9cJRQiTIwx8E2",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_CS_GP_2026"
                    )
                ),
                "Biology" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1mPdYAMYe1iBGLC_2ZCJHVLhZoQxVxxGL",
                    "Book" to "https://drive.google.com/uc?export=download&id=1mPdYAMYe1iBGLC_2ZCJHVLhZoQxVxxGL",
                    "Notes" to mapOf(
                        "Chapter 1: Human Digestive System" to "https://drive.google.com/uc?export=download&id=1akb1GWw05hW9SMqi5vksbL0OVnDxjDPT",
                        "Chapter 2: Human Respiratory System" to "https://drive.google.com/uc?export=download&id=1Yt4cVxbQE65iAa_B8XltL3_xC4IDySiQ",
                        "Chapter 3: Human Blood Circulatory System" to "https://drive.google.com/uc?export=download&id=167MtIybLuyimrCG_1-8SQOHtRDJmrB5I",
                        "Chapter 4: Human Urinary System" to "https://drive.google.com/uc?export=download&id=11FRGcGs9tqCHmP77iny-E756PjLms45K",
                        "Chapter 5: Coordination" to "https://drive.google.com/uc?export=download&id=13rd_pgHlqQmMO4OfSUrw63pcAqYfgrce",
                        "Chapter 6: Reproduction" to "https://drive.google.com/uc?export=download&id=1slN3z4leLxbPJujT80pl0ojNdP-iC3Q4",
                        "Chapter 7: Inheritance" to "https://drive.google.com/uc?export=download&id=14YSKylhTBUhlJ8JaE5iwbTmNQQO3JSWr",
                        "Chapter 8: Biotechnology" to "https://drive.google.com/uc?export=download&id=1Y18NoI9-RHzbo8suJmfGT6n9b8Uca3Rx",
                        "Chapter 9: Diseases and Immunity" to "https://drive.google.com/uc?export=download&id=1Km3skwuXcUrUYe0Oee1ozhpwQdYDUW7Q",
                        "Chapter 10: Evolution" to "https://drive.google.com/uc?export=download&id=1F2hqH7ptmRQT08Xak7yLv2ZzJxXlKNcK",
                        "Solved Exercise - Al Haseeb" to "https://drive.google.com/uc?export=download&id=14Jjz1hsRb-YwGB7xHZdPQXLN-7Fhrjto"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_BIO_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_BIO_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_BIO_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1R2BEasa9dk3EO8HoFQ5QzdsvUzCl_eb4",
                        "2026" to "https://drive.google.com/uc?export=download&id=1ZWlRnx1-pe6z4vlGoMgGST5IRGpcZZD3"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "2027" to "https://drive.google.com/uc?export=download&id=1SeBendgLPk8-DkzR0l9-4cg39eZUcBhu",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_BIO_GP_2026",
                        "Test Series" to "https://drive.google.com/uc?export=download&id=1YecHCLRh64a42BhTjAYKoWUKzene6_Lw",
                        "Practicals" to "https://drive.google.com/uc?export=download&id=1OMFbi74qKSu12niZteuOZ66Xcc-OJRx5",
                        "Practicals (Urdu)" to "https://drive.google.com/uc?export=download&id=1rUmFDLq1vbGSQs6iUh0G2PDV6w6K0iE2"
                    )
                ),
                "Physics" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=137liQcICrTidgolg0HrVAvmNzadI7n4y",
                    "Book" to "https://drive.google.com/uc?export=download&id=137liQcICrTidgolg0HrVAvmNzadI7n4y",
                    "Notes" to mapOf(
                        "Solved Exercise (Urdu Medium) - Wisdom" to "https://drive.google.com/uc?export=download&id=1FAANlgd_w4zveyKCT02cthGq_AThjzBe",
                        "Solved Exercise (Urdu Medium) - Al Haseeb" to "https://drive.google.com/uc?export=download&id=1ITSA0EosqCKHJ4VqR8UNagYy6v-9Mfll",
                        "Chapter 10: Thermal Physics — Solved Exercise (English Medium)" to "https://drive.google.com/uc?export=download&id=1IkO8GmH5i2-dYM2fty7AWyyV_eKOnxSr"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_PHY_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_PHY_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_PHY_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1S5UlWOrBh5B51Fm2_DlqelEIebNhPNJK",
                        "2026" to "https://drive.google.com/uc?export=download&id=1TnaP8WJ1CgUUn-Cwcvi5qRrvV-njke4l"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "2027" to "https://drive.google.com/uc?export=download&id=17MrYJupGR49Ph0xudNO0daH7KCBFUsDx",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_PHY_GP_2026",
                        "Practicals" to "https://drive.google.com/uc?export=download&id=1HLLxJ6j9dP09eq4Vbkxg7ymlWuc0R6w7"
                    )
                ),
                "Chemistry" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1hL9-HeRrPnOQwXGUJCkcldyqTy2y3Kd0",
                    "Book" to "https://drive.google.com/uc?export=download&id=1hL9-HeRrPnOQwXGUJCkcldyqTy2y3Kd0",
                    "Notes" to mapOf(
                        "Chapter 14: States of Matter and Phase Changes" to "https://drive.google.com/uc?export=download&id=1GFFziQYeuCG47W82RuaJ2l2EJ2kxUxY1",
                        "Chapter 15: Stoichiometry" to "https://drive.google.com/uc?export=download&id=1SUhEFmeJQdyfDp5JrNNNn7yalEWkwLIj",
                        "Chapter 16: Electrochemistry" to "https://drive.google.com/uc?export=download&id=1aIJztg5Ef3GiK7yvrlycmh0XqeRUrdFk",
                        "Chapter 17: Reaction Kinetics" to "https://drive.google.com/uc?export=download&id=1rHnBQTQgQDh5ql0QXMRoxmYmQy0IVYPW",
                        "Chapter 18: Salts" to "https://drive.google.com/uc?export=download&id=1UmLnn8ifVXE3jK_ekaDJ68kZ2rXyAFEN",
                        "Chapter 19: Nitrogen and Sulphur" to "https://drive.google.com/uc?export=download&id=1ntgzEN04u6z_VvrUyIsFOkr0j17xxdrm",
                        "Chapter 20: Water" to "https://drive.google.com/uc?export=download&id=1vYKpwd0--j1YYbYU89_CuzL5GsrO5Dz1",
                        "Chapter 21: Organic Chemistry" to "https://drive.google.com/uc?export=download&id=1rgLjGOUzZ8r4P1JQp_cotnwD-qon5LwP",
                        "Chapter 22: Hydrocarbons" to "https://drive.google.com/uc?export=download&id=1Zaabyu3ExqQueY5gJ9G-q1rU8VSYHqDV",
                        "Chapter 23: Monohydroxy Alkanes or Alcohols" to "https://drive.google.com/uc?export=download&id=1FKJ0XE-ZKyXVuTMO3MATsu6vupaUmNp4",
                        "Chapter 24: Carboxylic Acids" to "https://drive.google.com/uc?export=download&id=1RjLvA5UJCVE5kcXL_ddh2gjvzClyF7VD",
                        "Chapter 25" to "COMING_SOON",
                        "Chapter 26: Polymers" to "https://drive.google.com/uc?export=download&id=1GUCWIAEMCi1yMrvsTIlfeZveOShTvOo8",
                        "Solved Exercise - Al Haseeb" to "https://drive.google.com/uc?export=download&id=1RlfF9wSBPv3xYK0J-lQMRGzcP0UtmEPX"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_CHEM_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_CHEM_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_CHEM_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1s13_n-Jkjs9FjLrJhs4Yy2soqha87AuY",
                        "2026" to "https://drive.google.com/uc?export=download&id=1v_-GVS__x3BDQKCzTxxXlNmw2o-ykhBU"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "2027" to "https://drive.google.com/uc?export=download&id=14PcRYxQe6qenQPX0LdpEcp8GeUTmzmOc",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_CHEM_GP_2026",
                        "Practicals" to "https://drive.google.com/uc?export=download&id=16_yRe4GEDDMzEFq_CqA8A09QUjYSqcAM"
                    )
                ),
                "Urdu" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1YGc4bd5mdSXthR73Hw86pvoewqkvEzYk",
                    "Book" to "https://drive.google.com/uc?export=download&id=1YGc4bd5mdSXthR73Hw86pvoewqkvEzYk",
                    "Notes" to mapOf(
                        "Chapter 1: حمد" to "https://drive.google.com/uc?export=download&id=1XzPkkfNGX4nFFXEu8nlpPhbqT6fDPdNR",
                        "Chapter 2: نعت" to "https://drive.google.com/uc?export=download&id=1ue3vB61wAA10pyQaA6uGig8i6-mawD1D",
                        "Chapter 3: اخلاق نبوی خاتم النبیین ﷺ" to "https://drive.google.com/uc?export=download&id=1qZ1NVIk6CfwqncxmolfXNL3wBDL-gmB8",
                        "Chapter 4: سرسید کا بچپن" to "https://drive.google.com/uc?export=download&id=1fX-XfDlIihF8fkbERkwOIE6tsWHurVxc",
                        "Chapter 5: محسن محلہ" to "https://drive.google.com/uc?export=download&id=1KQYr9KdvMlD2TFh-KivCiDQu3pJpW-jg",
                        "Chapter 6: کفارہ" to "https://drive.google.com/uc?export=download&id=1rmGA8Q-cpmGPi-y0heBKLAGybkpzIimq",
                        "Chapter 7: سویرے جو کل آنکھ میری کھلی" to "https://drive.google.com/uc?export=download&id=1R1V6sRMw0TRxNm75EpL_kWNNNtuVlDUq",
                        "Chapter 8: دوستی کا پھل" to "https://drive.google.com/uc?export=download&id=1KuI-w5ZkDFD6NdLc72t9MvDyMPCP4zeV",
                        "Chapter 9: میرا گاؤں" to "https://drive.google.com/uc?export=download&id=1xH12sejiNwx4O7og3Q3vnXNvC8xrVBMn",
                        "Chapter 10: بابل کے کھنڈر" to "https://drive.google.com/uc?export=download&id=1EZqqpimhtPTyApMvD51vN8VD_pqrjRWX",
                        "Chapter 11: اولڈ ایج ہوم" to "https://drive.google.com/uc?export=download&id=1E1NQurJMLk0Y6FlSHme4qqfqn-5ZadgX",
                        "Chapter 12: کچھ ذریعہ تعلیم کے باب میں" to "https://drive.google.com/uc?export=download&id=15vwBmYcna5RKMXFCcyeus431nylAWSqV",
                        "Chapter 13: آدمی نامہ" to "https://drive.google.com/uc?export=download&id=17iXff2MptbQidJ4LGsitzxRvk36aXCDo",
                        "Chapter 15: خطاب بہ جوانانِ اسلام" to "https://drive.google.com/uc?export=download&id=1oIro4WTTku6S2LIeXhebwB9d9qpGFwlS",
                        "Chapter 17: بازیچۂ اطفال ہے دنیا مرے آگے" to "https://drive.google.com/uc?export=download&id=1XO7ejIeHm8VSE3jBmzleSSrktcuHlzl-",
                        "Chapter 18: اثر اس کو ذرا نہیں ہوتا" to "https://drive.google.com/uc?export=download&id=188obO70Q-5tz0oWLH_0ZkwMsnT8GuVB3",
                        "Chapter 19: ہے مشتاق جاری، چنگی کی مشقت بھی" to "https://drive.google.com/uc?export=download&id=1LVEMWWcu6LEXO2eId2E3kGuyZ_iqHQJn",
                        "Chapter 20: یوں کہنے کو بیرایۂ اظہار بہت ہے" to "https://drive.google.com/uc?export=download&id=19QYjwXKEyhLtuMcxtWOpPK1_-vNIrcSN",
                        "Grammar: Mazameen (Essays)" to "https://drive.google.com/uc?export=download&id=1VeXu73tvcAVU8zcZCAyoekmEou4Fz7sR",
                        "Grammar: Tafheem-e-Ebaraat (Comprehension)" to "https://drive.google.com/uc?export=download&id=1-Q8WndJqYY8Nf36yJLehlOCXaKS3MwKy"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_URDU_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_URDU_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_URDU_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1KoPqfQhkPLsyAzPN1rRDHhThOBj60Z4e",
                        "2026" to "https://drive.google.com/uc?export=download&id=16Ke9SkBNZ3haprUVEYLV7EAHGUfcqaMV"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Test Series" to "https://drive.google.com/uc?export=download&id=1Gh_ugamkgol29t4BdLE5cM9sER9kmJ5Z",
                        "2027" to "https://drive.google.com/uc?export=download&id=1XRPoAVmnAeR_ZOVebN6oFHzNAyoFM3sX",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_URDU_GP_2026"
                    )
                ),
                "Math" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1TiZFVUnjdmGnZPc5Zsn7Ia-k6-P0gUFN",
                    "Book" to "https://drive.google.com/uc?export=download&id=1TiZFVUnjdmGnZPc5Zsn7Ia-k6-P0gUFN",
                    "Notes" to mapOf(
                        "Chapter 1: Complex Numbers" to "https://drive.google.com/uc?export=download&id=1XFsH54ifPZLpMr0EOs9UQO-ChMV1VMh-",
                        "Chapter 2: Quadratic Equations and Inequalities" to "https://drive.google.com/uc?export=download&id=14k5vGkvIVYviiUm34ioP0q3U4scYH4Nn",
                        "Chapter 3: Matrices and Determinants" to "https://drive.google.com/uc?export=download&id=1FkYccJwmWFIRly3_RkkaheB6NP9My7td",
                        "Chapter 4: Functions and Graphs" to "https://drive.google.com/uc?export=download&id=1G-o1HBtGcPwiqViRezPk24pSXNhn6x_o",
                        "Chapter 5: Algebraic Fractions" to "https://drive.google.com/uc?export=download&id=14r5ZYwjqE4OHgz4knSPYhFNn8IJG84uz",
                        "Chapter 6: Vectors in Plane" to "https://drive.google.com/uc?export=download&id=1qUsB5koJMSzRUg5KBFgpAEcHwgdsCaV7",
                        "Chapter 7: Trigonometry" to "https://drive.google.com/uc?export=download&id=1GVMXtFXMC7ru7ijGBcdOQ6MN6HTueOnL",
                        "Chapter 8: Chords and Arcs of a Circle" to "https://drive.google.com/uc?export=download&id=1dv8VydpJ2Jwn7OJ9J8Ijq1x4-AKry6j1",
                        "Chapter 9: Tangent and Angles of a Circle" to "https://drive.google.com/uc?export=download&id=1BAxwMMwsfMUpOk37jHcdqMQSCMz6vv86",
                        "Chapter 10: Practical Geometry of Circles" to "https://drive.google.com/uc?export=download&id=1cSICADiSaYXKSEk-r7fCKv4PUzuQrMx_",
                        "Chapter 11: Information Handling" to "https://drive.google.com/uc?export=download&id=172D0Z6u6hSEFpYquCLY-N23Ma7wLFTPa",
                        "Chapter 12: Probability" to "https://drive.google.com/uc?export=download&id=1SO3PSrQF547MPFqw5edAp6SCoHNmZzBW",
                        "Answers" to "https://drive.google.com/uc?export=download&id=1FRbrsJ3oYSvHRlaEIcIMw2XPPUnTKw6C",
                        "Glossary" to "https://drive.google.com/uc?export=download&id=1GJp_VgcRuA1CroNmvWUxIqzIycSfAlNp",
                        "Symbols" to "https://drive.google.com/uc?export=download&id=1zEg8kXuqfzYFu6Iz2I6_ufE2yAJh0vU1",
                        "Symbols and Notations" to "https://drive.google.com/uc?export=download&id=1zEg8kXuqfzYFu6Iz2I6_ufE2yAJh0vU1",
                        "Full Book Short Questions - Ferozi" to "https://drive.google.com/uc?export=download&id=1SMvVQfHPDM7ZphfhnaEXZV4dyIyr4hEQ",
                        "Solved Exercise (Units 1-4) - Al Haseeb" to "https://drive.google.com/uc?export=download&id=1Idtz3mXmeGRLkSADuiLxcL7d7WcI7oDY",
                        "Solved Exercise (Units 1-4) - Urdu (Handwritten)" to "https://drive.google.com/uc?export=download&id=1mCDK-PH-6yrfxDetMrVUCfyaQiKVTAV4"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_MATH_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_MATH_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_MATH_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1Drk26UzTAM3nW3QRYa5pO8gmejZCX8IE",
                        "2026" to "https://drive.google.com/uc?export=download&id=1MZeFIiZYYHEejDuxcPxPUr4U4hDEVqTD"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "2027" to "https://drive.google.com/uc?export=download&id=1GVCXRvzqmr8BE5lCEl3OovYkU3KJy3F8",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_MATH_GP_2026"
                    )
                ),
                // Pak Studies replaces Islamiyat in Class 10 (Islamiyat completely removed)
                "Pak Studies" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1-4tyA97RPFni6fju0-vTA_w1thjBjtVs",
                    "Book" to "https://drive.google.com/uc?export=download&id=1-4tyA97RPFni6fju0-vTA_w1thjBjtVs",
                    "Notes" to mapOf(
                        "Chapter 1: پاکستان کی نظریاتی اساس (حصہ اول)" to "https://drive.google.com/uc?export=download&id=1fEPcK5DLoTY9EIHjZbqrWdt4m7EUG4hp",
                        "Chapter 2: تحریک پاکستان (حصہ اول)" to "https://drive.google.com/uc?export=download&id=1DE8Z8I-lCtfN3X8nqr7DReaatxqphn2l",
                        "Chapter 3: پاکستان کی تاریخ (1947ء تاحال) اور پاکستان میں آئینی ترقی (حصہ اول)" to "https://drive.google.com/uc?export=download&id=1oMo6TC-x-dC3lUynJESeoyyx68Q2ZqOo",
                        "Chapter 4: پاکستان کا جغرافیہ (حصہ اول)" to "https://drive.google.com/uc?export=download&id=1qOLkRmEvFklK77OwaGsYL4NzIOK4JAQi",
                        "Chapter 5: پاکستان اور بین الاقوامی امور" to "https://drive.google.com/uc?export=download&id=1pX6QklrIPE-pM2Yq10XrNMaIBrol9Bmc",
                        "Chapter 6: پاکستان کے وسائل اور معاشی ترقی (حصہ اول)" to "https://drive.google.com/uc?export=download&id=1sJUIbgIc95rED7Jww-FAGtBgExCcdMaT",
                        "Chapter 7: آبادی، معاشرہ اور پاکستان میں ثقافتی تنوع (حصہ اول)" to "https://drive.google.com/uc?export=download&id=1Ae7ZQFwYUyhFLRtQH9oYIs8Jrrr3jTpJ",
                        "Chapter 8: پاکستان میں خواتین کو با اختیار بنانا (حصہ اول)" to "https://drive.google.com/uc?export=download&id=1eFTP0ebAoWbRp3NkxaG23kK0GefVMGRl"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_PS_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_PS_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_PS_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1Rs8LrQmQ1FyQT8LChTRjSPK77edVDbdo",
                        "2026" to "https://drive.google.com/uc?export=download&id=1oqZlA6o0ZvOj7JcbJTGombMCsh893zHw"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Test Series" to "https://drive.google.com/uc?export=download&id=104UtF9EkJMK6IlpRvvAOQ4u5gddxZq5f",
                        "Short Test Series" to "https://drive.google.com/uc?export=download&id=1AwYsxS_Ix2hJ76jxOE55s5rA8wLAdO4d",
                        "Chapter-wise Papers" to "https://drive.google.com/uc?export=download&id=1udu5BWU5hzFJzF9LGEkcQQm_oEw4Z92K",
                        "2027" to "https://drive.google.com/uc?export=download&id=1f9PgwNu61XIGyhGeFWTtxqcJOjjuJyxT",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_PS_GP_2026"
                    )
                ),
                "Tarjuma-tul-Quran" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1wIYQp54VQSlq5T3KZS5_MmriIdsS_be7",
                    "Book" to "https://drive.google.com/uc?export=download&id=1wIYQp54VQSlq5T3KZS5_MmriIdsS_be7",
                    "Notes" to mapOf(
                        "Chapter 1: Surah Al Anam" to "https://drive.google.com/uc?export=download&id=1HaDYHKpxLLVCwU1nfWDMxCzZ13Bv0md9",
                        "Chapter 2: Surah A'araf" to "https://drive.google.com/uc?export=download&id=122oAbTsS7uBqjftGxGHJ24lQiE9Ij_yY",
                        "Chapter 3: Surah Yunus" to "https://drive.google.com/uc?export=download&id=1cjNVYxR12zd1ZnM9qkjpMIblsDJs9ITe",
                        "Chapter 4: Surah Hud" to "https://drive.google.com/uc?export=download&id=17AFcXriRBTGV98yLA1Hpt9RPSSbltTYS",
                        "Chapter 5: Surah Ra'ad" to "https://drive.google.com/uc?export=download&id=1sT3bAW1ipDO67tS6RBK9kYvNyxs9ZV4h",
                        "Chapter 6: Surah Ibrahim" to "https://drive.google.com/uc?export=download&id=1N_g0P7UtUpO_ET6vjP_Lctl-XW9Jn9-U",
                        "Chapter 7: Surah Hijr" to "https://drive.google.com/uc?export=download&id=1HO-EoKxXujN7dxc6KCxo67psCYqQQVTd",
                        "Chapter 8: Surah Nahl" to "https://drive.google.com/uc?export=download&id=14sMF7FVN3HywvvwmpA4E-yIc_3Xnzldd",
                        "Chapter 9: Surah Isra / Bani Israel" to "https://drive.google.com/uc?export=download&id=1I7v2U725BaQ8Dpv4Ihs9cJJte6dg6heE",
                        "Chapter 10: Surah Kahf" to "https://drive.google.com/uc?export=download&id=1S3oPh8aXYprP4jGBU7CNijkhHZ-s9khw",
                        "Chapter 11: Surah Mominoon" to "https://drive.google.com/uc?export=download&id=1i3nVnuRuV5YbWxkstnUbDPp5rJnANk8-",
                        "Chapter 12: Surah Zumar" to "https://drive.google.com/uc?export=download&id=13vUYFbZddEZpfSjoFexUASQ35dG5g9Uz",
                        "Chapter 13: Surah Ghafir / Momin" to "https://drive.google.com/uc?export=download&id=1YR0naMH0org0KboPlhB_JMG894FORNx5",
                        "Chapter 14: Surah Fussilat / Hamim Sajdah" to "https://drive.google.com/uc?export=download&id=1Bl5NhD2SaFq7tSb8f8fAuRPhXDgApupC",
                        "Chapter 15: Surah Shura" to "https://drive.google.com/uc?export=download&id=1EkJdOnhTqQcaL5npxHDptg1fC0Ki43Vb"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=10_TQ_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=10_TQ_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=10_TQ_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=1i40oORh4wQhkWCmadbIoRCM3PaeFvSXI",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_TQ_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Test Series" to "https://drive.google.com/uc?export=download&id=1Ud3f6EjQe4Z5aXq1v2iqOxOggh96CXSs",
                        "2027" to "https://drive.google.com/uc?export=download&id=1526drjU9IkRSWfdBe2AgVNyZOYOcDRZh",
                        "2026" to "https://drive.google.com/uc?export=download&id=10_TQ_GP_2026"
                    )
                )
            ),
            "11" to mapOf(
                "English" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=1NOnmAo1gHcaabG_j01Wu1WA_owiG2oMZ",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1afCHfN2cVXldmsm-NqNI-LY4OqjADp-9",
                    "Book" to "https://drive.google.com/uc?export=download&id=1afCHfN2cVXldmsm-NqNI-LY4OqjADp-9",
                    "Notes" to mapOf(
                        "Chapter 1: Khatam-un-Nabiyeen Hazrat Muhammad" to "https://drive.google.com/uc?export=download&id=1B8rTLoSTydG5ATjtksoZvy2EANhnJ3JL",
                        "Chapter 2: Responsibilities of Youth in Nation-Building" to "https://drive.google.com/uc?export=download&id=1b8eYscuFOy6SqhjdI7wPwEx31hkJyxV2",
                        "Chapter 3: A Bird Came Down the Walk" to "https://drive.google.com/uc?export=download&id=1UGJzl3-icQYQmxgS1wCav1ULGcdN5XmS",
                        "Chapter 4: Team Moon" to "https://drive.google.com/uc?export=download&id=1lyyJhTIiZ3jhhHOwQDYzIg1nsNYbtk2F",
                        "Chapter 5: Impact of Global Warming on Pakistan" to "https://drive.google.com/uc?export=download&id=1wOREdRPtShwGWyReTnQqh2mtryvUhW_B",
                        "Chapter 6: The Echoing Green" to "https://drive.google.com/uc?export=download&id=1hkF8MpobZ3u2S6X7eGKYkQdIx7V7kW9M",
                        "Chapter 7: What You Do Is What You Are" to "https://drive.google.com/uc?export=download&id=1xw-mOLSWdJpp3ulqo0dQ6NwUAHYZdssi",
                        "Chapter 8: Clean Water" to "https://drive.google.com/uc?export=download&id=11XBHd3bsho62isOvjkdn1-aAAHtBtZoi",
                        "Chapter 9: Freedom" to "https://drive.google.com/uc?export=download&id=1qEsfXWg6uSx-gCVuxsXMmoWY4wj6i096",
                        "Chapter 10: The Punishment of Shahpesh the Persian on Khipil the Builder" to "https://drive.google.com/uc?export=download&id=1zSYYQyzlwb0otXGmeslALwOuk1-K6hfi",
                        "Chapter 11: Those Winter Sundays" to "https://drive.google.com/uc?export=download&id=1wj1MXxQz-O_NdxFy00Tq-srFbx42jiQu",
                        "Chapter 12: The Impact of AI on Society, Human Relationships, and Ethics" to "https://drive.google.com/uc?export=download&id=1m6Yplr3cjpyWF0U3tBbhO1C9EG74BJDD",
                        "Chapter 13: Rubaiyat" to "https://drive.google.com/uc?export=download&id=1ZjgFaks66AccELJf2C-YAqwn82duXvMl",
                        "Chapter 14: The End of the Beginning" to "https://drive.google.com/uc?export=download&id=1rN8_fUR0chHGFrzKPqk9Q9XrypzbaAut",
                        "Grammar" to "https://drive.google.com/uc?export=download&id=1yZbYmia88_gZxFaZjCGYou_39bqzGJV8",
                        "Letter or Application" to "https://drive.google.com/uc?export=download&id=1qdxh8UlcBOI1Zs0s-LeI406dwTpMKCSa",
                        "Stories" to "https://drive.google.com/uc?export=download&id=1zI_bf-4iPSVEV0L6KBwZGLbk8Z_BVbKL",
                        "Punctuations" to "https://drive.google.com/uc?export=download&id=1aqXzcCebnZxHobMReSgxAQYErT0bWIac",
                        "Pair of Words" to "https://drive.google.com/uc?export=download&id=1A_S6O-5bHRzc_VdjsyEdQYFJp-12gN1P"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_ENG_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_ENG_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_ENG_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_ENG_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1uGjeEn48S-LRQfoT5jYewBzdvzaIYXo6"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=1G-J50BphPc2S20_h2d1m3WfoEgTXieoJ",
                        "2026" to "https://drive.google.com/uc?export=download&id=1ctSSlJGw7YF3ro0k__ugwagxtXGy8I2f"
                    )
                ),
                "Urdu" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=1Msw8bftp_-SEkyVpyzpdTMhiDjK5zFLd",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1aTi2KkZlVr4M6GPYzkFANFTiaZE6OgjF",
                    "Book" to "https://drive.google.com/uc?export=download&id=1aTi2KkZlVr4M6GPYzkFANFTiaZE6OgjF",
                    "Notes" to listOf("COMING_SOON"),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_URDU_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_URDU_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_URDU_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_URDU_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1UvM4SuGmscPGUFEpGry50R9J55fdniLe"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=11_URDU_GP_2027",
                        "2026" to "https://drive.google.com/uc?export=download&id=11_URDU_GP_2026"
                    )
                ),
                "Physics" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=14ApN_a0W0wEWa8C0z48kPfFdtFHANYri",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1ab4VrP-GImvORivWM-sCPYBzkPeZ-6tk",
                    "Book" to "https://drive.google.com/uc?export=download&id=1ab4VrP-GImvORivWM-sCPYBzkPeZ-6tk",
                    "Notes" to mapOf(
                        "Chapter 1: Measurements" to "https://drive.google.com/uc?export=download&id=1q_wbehgin6YnR3yGHZnvl2ijuiaiUTyb",
                        "Chapter 2: Force and Motion" to "https://drive.google.com/uc?export=download&id=1oT9vczT4OfbmLq8-_I_2b-jdqD-65bd3",
                        "Chapter 3: Circular and Rotational Motion" to "https://drive.google.com/uc?export=download&id=13FT6ukdQc9adq-nDB2-l7PgtDuyZvxIJ",
                        "Chapter 4: Work, Energy and Power" to "https://drive.google.com/uc?export=download&id=1fNqyJj79USoYgOcGf5G2tVT-mqlxUPXk",
                        "Chapter 5: Solids and Fluid Dynamics" to "https://drive.google.com/uc?export=download&id=1Ug4soLc46e0tPnWeNA73uTuKkpuv_C7w",
                        "Chapter 6: Heat and Thermodynamics" to "https://drive.google.com/uc?export=download&id=13Vt0XSa1RTMeMMWUALWImBQ-c5bh0W_0",
                        "Chapter 7: Waves and Vibrations" to "https://drive.google.com/uc?export=download&id=1m3bRLKMV7vL8tbIavfZGS0CyKhkIojP4",
                        "Chapter 8: Physical Optics and Gravitational Waves" to "https://drive.google.com/uc?export=download&id=1sfrFW8_-qRil_U8JN9Thz-TAJDkiX86e",
                        "Chapter 9: Electrostatics and Current Electricity" to "https://drive.google.com/uc?export=download&id=1WXO_sbyX5H85HZmhNoGrN-LOqPvipNCL",
                        "Chapter 10: Electromagnetism" to "https://drive.google.com/uc?export=download&id=1EeQ1MOx3_C8JxccQxWqxK6gIU8PNivWo",
                        "Chapter 11: Special Theory of Relativity" to "https://drive.google.com/uc?export=download&id=1NpLCOZITQXxZ3J1EckbteZtIeYt3pGYp",
                        "Chapter 12: Nuclear and Particle Physics" to "https://drive.google.com/uc?export=download&id=1WnkcnOf5YBPsQGCw9zPw6Mc8YXSBfM5s"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_PHY_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_PHY_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_PHY_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_PHY_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1AzAd6_kDN6ATlHtu4YujiAZzUF6ibJi9"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=11_PHY_GP_2027",
                        "2026" to "https://drive.google.com/uc?export=download&id=1PSdZEhfhYbzRRKO_BqjwGAO4Yc2xPpkp"
                    )
                ),
                "Chemistry" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=1Ckj-o8wuAnr5-RBqiQuXh-OtTQf4OFfJ",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=12PA-4aas6C44ICsKaP6BtoWUtikIgtap",
                    "Book" to "https://drive.google.com/uc?export=download&id=12PA-4aas6C44ICsKaP6BtoWUtikIgtap",
                    "Notes" to listOf("COMING_SOON"),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_CHEM_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_CHEM_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_CHEM_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_CHEM_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1YZ-l3bjJyhsXr_DwxHEfwyhCsEzgZpow"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=11_CHEM_GP_2027",
                        "2026" to "https://drive.google.com/uc?export=download&id=104I0fwaKcHZeShGuPDvyCJA7VDYB5940"
                    )
                ),
                "Biology" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=1UdQveoKLA_tzI1sNKUixnq3mgh6qG-2O",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1awJObZJNIrMj0-m2lM-8i5mRLZhJsFe0",
                    "Book" to "https://drive.google.com/uc?export=download&id=1awJObZJNIrMj0-m2lM-8i5mRLZhJsFe0",
                    "Notes" to mapOf(
                        "Chapter 1: Biodiversity and Classification" to "https://drive.google.com/uc?export=download&id=1m7Kig55O7g6yPLgFYDqsKKDqRytoO1PX",
                        "Chapter 2: Bacteria and Viruses" to "https://drive.google.com/uc?export=download&id=1WxygpeR0n2KUWjUhabBj4bUrE_a_q0dJ",
                        "Chapter 3: Cell and Subcellular Organelles" to "https://drive.google.com/uc?export=download&id=1kC4pOVgy89IfjYTfZWiozNeAdqCDzW-b",
                        "Chapter 4: Biomolecules" to "https://drive.google.com/uc?export=download&id=1l-WjfBltf8vK4qHQ_jgCEfC2ynElnBW9",
                        "Chapter 5: Enzymes" to "https://drive.google.com/uc?export=download&id=14i67rQJMgTanI3x8PPeAYNoF3xguujMQ",
                        "Chapter 6: Bioenergetics" to "https://drive.google.com/uc?export=download&id=1Itga9mWCcpVW3Noh50S2qdc51TH9OcXg",
                        "Chapter 7: Structural and Computational Biology" to "https://drive.google.com/uc?export=download&id=1rJtVzawIyL-7y6ucuRbUX_GiW3VfHjQV",
                        "Chapter 8: Plant Physiology" to "https://drive.google.com/uc?export=download&id=1L3gVjZBRxiFSvhJQS_hJdJRKSMV5G_Uh",
                        "Chapter 10: Human Respiratory System" to "https://drive.google.com/uc?export=download&id=1u0SPq6_v_0DI9K9HC37N7LVWREwdcygX",
                        "Chapter 11: Human Circulatory System" to "https://drive.google.com/uc?export=download&id=1inMeFc5L1Gc7uYlAK133mh1s5U56yMUT",
                        "Chapter 12: Human Skeletal and Muscular System" to "https://drive.google.com/uc?export=download&id=1PINP18C_7SQXqVOITVg5ndfgrL-zo-R-"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_BIO_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_BIO_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_BIO_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_BIO_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1ymzCnE-zpw9ObNk9-U5uvLiRJ6uA3rJ_"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=11_BIO_GP_2027",
                        "2026" to "https://drive.google.com/uc?export=download&id=13tLhINaaHFY-3oxn9XiGJzNTlWMMoORF"
                    )
                ),
                "Math" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=1xhTh699Pzzc5T18rbVPDXO7B8ZOvlHsj",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=12KTRPM54MV7_Nc9ifN_kjPMek6wT1oRX",
                    "Book" to "https://drive.google.com/uc?export=download&id=12KTRPM54MV7_Nc9ifN_kjPMek6wT1oRX",
                    "Notes" to listOf("COMING_SOON"),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_MATH_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_MATH_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_MATH_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_MATH_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=1aUQcwr9BnayGBdpoQqevBZDx5CeDbq4S"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=12PPfdlqcTjeg6YB2yjtrkbOujuO9RJla",
                        "2026" to "https://drive.google.com/uc?export=download&id=1sLJ5ynsvaXyUUhYRirCf489dxEpOVhNm"
                    )
                ),
                "Computer" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=1uWqrEX8wRXGOrVqKWYtJct09m-U-5vwH",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1a_YzrEd7kiFt7xC52ZMLEc3uP7aliRb3",
                    "Book" to "https://drive.google.com/uc?export=download&id=1a_YzrEd7kiFt7xC52ZMLEc3uP7aliRb3",
                    "Notes" to mapOf(
                        "Unit 1: Introduction to Software Development" to "https://drive.google.com/uc?export=download&id=1XXZgqOoaGiGwBt3X9C0RrWsDWtnxwEVR",
                        "Unit 2: Python Programming" to "https://drive.google.com/uc?export=download&id=1P45tJl1PUk48_fN7cpjV5KP6ii1acniG"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_CS_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_CS_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_CS_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_CS_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=11_CS_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=11_CS_GP_2027",
                        "2026" to "https://drive.google.com/uc?export=download&id=1QxlY1FyYyq_CmwIQYtIHV92TNqy-IHT8"
                    )
                ),
                "Islamiyat" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=1gL4dhVtp_hJKAKJ2XN1Q6ay3KNSDCn7O",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=12_6Yg-5gbYju8u1yIvOnYf9XjpJiWY10",
                    "Book" to "https://drive.google.com/uc?export=download&id=12_6Yg-5gbYju8u1yIvOnYf9XjpJiWY10",
                    "Notes" to listOf("COMING_SOON"),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_ISL_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_ISL_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_ISL_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_ISL_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=11_ISL_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=1zja99bOQSaiIdQPLWyXLe7CxEV8W9J4T",
                        "2026" to "https://drive.google.com/uc?export=download&id=19zxrcuWEZOGcJPRvt7JljuRl76qbyEJE"
                    )
                ),
                "Tarjuma-tul-Quran" to mapOf(
                    "Pairing Scheme" to "https://drive.google.com/uc?export=download&id=1q3Pd97K0dpU3ZrMSosVUtCeCRSAa1CGq",
                    "Textbook" to "https://drive.google.com/uc?export=download&id=13-5E7OTI7SXT_n8n3JVr2w1FoA-3YC5k",
                    "Book" to "https://drive.google.com/uc?export=download&id=13-5E7OTI7SXT_n8n3JVr2w1FoA-3YC5k",
                    "Notes" to listOf("COMING_SOON"),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=11_TQ_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=11_TQ_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=11_TQ_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=11_TQ_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=11_TQ_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                            "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1OJmzMI_LvoFMG-uXE8tOW-nV6TN4R04i",
                        "2027" to "https://drive.google.com/uc?export=download&id=11_TQ_GP_2027",
                        "2026" to "https://drive.google.com/uc?export=download&id=1S1Gt-vvixvBIutk2gaF0Zwd150H0BuCt"
                    )
                )
            ),
            "12" to mapOf(
                "English" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1SUNMFPtc7RoW35MdX4vFT2f4D7Xo3B8C",
                    "Book" to "https://drive.google.com/uc?export=download&id=1SUNMFPtc7RoW35MdX4vFT2f4D7Xo3B8C",
                    "Notes" to mapOf(
                        "Chapter 13: The Pearl" to "https://drive.google.com/uc?export=download&id=1dsr69d668saW_EmBkNGxkvQn5DULrF3I",
                        "Essays" to "https://drive.google.com/uc?export=download&id=1B17KDIQiPjzx82iFrworJH3km8pN6I-S"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_ENG_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_ENG_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_ENG_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_ENG_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_ENG_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=1kIYv-UAOCSnr0aHcWfYz6aWNpug3Wpf_",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_ENG_GP_2026"
                    )
                ),
                "Urdu" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=16VYW69kAD2812Nk1tuA1pRhvB7WTyRG1",
                    "Book" to "https://drive.google.com/uc?export=download&id=16VYW69kAD2812Nk1tuA1pRhvB7WTyRG1",
                    "Notes" to mapOf(
                        "مضمون: تعلیم نسواں" to "https://drive.google.com/uc?export=download&id=1QFrxjaRnFASJZGLdSA0OU-HZk8ON_IQP",
                        "مضمون: زراعت اور صنعت" to "https://drive.google.com/uc?export=download&id=1MMuRIDfr9S41Ldcos_RGcM70UpM_5a_n",
                        "مضمون: پاکستان کا قومی کھیل (ہاکی)" to "https://drive.google.com/uc?export=download&id=1qmiz5AEYlxbx121J3bLqXu6gaEotypSu",
                        "مضمون: پاکستان میں آبادی کے مسائل" to "https://drive.google.com/uc?export=download&id=1W7kZyaG8uPMCpXaeL00Eq2zaBCfaDYGu",
                        "مضمون: سیرت نبوی ﷺ" to "https://drive.google.com/uc?export=download&id=1CNMaCFanGp_qRJmGYq1cfjSmA82eDpPF",
                        "مضمون: قائد اعظم اور دو قومی نظریہ" to "https://drive.google.com/uc?export=download&id=1TMgaW6QeMHI7vLLO63Ea2OG32bzs8UJc",
                        "خطوط (Letters 1-10)" to "https://drive.google.com/uc?export=download&id=1byLlLbDdYIKlO-ulffI3tHH0iKeNKYar",
                        "نظم: اشعار" to "https://drive.google.com/uc?export=download&id=1ZfNEQFPIGUeY7LyMNPIWStkFODuKW7oS"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_URDU_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_URDU_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_URDU_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_URDU_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_URDU_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=171NlxEiogRQgXM55crQBY4iwiceTLP31",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_URDU_GP_2026"
                    )
                ),
                "Physics" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1j0fVpaaMbChf0LYUdiizmSq5ZKy7myyP",
                    "Book" to "https://drive.google.com/uc?export=download&id=1j0fVpaaMbChf0LYUdiizmSq5ZKy7myyP",
                    "Notes" to mapOf(
                        "Chapter 13: Thermal Physics" to "https://drive.google.com/uc?export=download&id=1Oy9DnC_ItnZYnUt47AnhJkU63Dy4WNxR",
                        "Chapter 14: Simple Harmonic Motion" to "https://drive.google.com/uc?export=download&id=1EP-W9vMQS-MNkwl_RXqGjlICSwC7YjF2",
                        "Chapter 15: Physical Optics" to "https://drive.google.com/uc?export=download&id=1h-QipQUg7VRc4OYo6CJv_S6ZfVaNWHuT",
                        "Chapter 16: Electrostatics" to "https://drive.google.com/uc?export=download&id=1Od_QmJZg6uIOIj0Ox7Ohw_4vloTsTNwo",
                        "Chapter 17: Alternating Current" to "https://drive.google.com/uc?export=download&id=1Pz6WnitQ4nSsd_NDsCUPgTYuSfva2yw1",
                        "Chapter 18: Quantum Physics" to "https://drive.google.com/uc?export=download&id=1yOdJOB4S_MxYiafg3othRqqhPVhVJFAx"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_PHY_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_PHY_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_PHY_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_PHY_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_PHY_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=1ZrbstKtvXa1VS3l_ZGJbQ7NdRfSIJlvI",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_PHY_GP_2026"
                    )
                ),
                "Chemistry" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1_3_fJt9AWxRP7AQEmvhVb8n6rOOlqv3q",
                    "Book" to "https://drive.google.com/uc?export=download&id=1_3_fJt9AWxRP7AQEmvhVb8n6rOOlqv3q",
                    "Notes" to mapOf(
                        "Chapter 17: Group 2 Elements" to "https://drive.google.com/uc?export=download&id=1rr5-XCMxXu6xAnc8Pz5EcFtaBQw57ob3",
                        "Chapter 18: Transition Metals" to "https://drive.google.com/uc?export=download&id=1AH-lAkKSqLDByn0eJstRacglOQuSkImT",
                        "Chapter 19: Basics of Organic Chemistry" to "https://drive.google.com/uc?export=download&id=137hQGQiqDQrII5C-P9o5dYqhZ7uKqtdM",
                        "Chapter 20: Aromatic Hydrocarbons" to "https://drive.google.com/uc?export=download&id=1xr2O0BzhaA3yWycjyA2xr4Rogs_zCnqm",
                        "Chapter 21: Haloalkanes" to "https://drive.google.com/uc?export=download&id=14N9zzmyP3eQZDzsZRNM-BF5IAIlIR6Uo"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_CHEM_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_CHEM_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_CHEM_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_CHEM_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_CHEM_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=1zgT562hztNurzxlkFy-Zgilz7nA_OrpX",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_CHEM_GP_2026"
                    )
                ),
                "Biology" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1e5B3_0-RLIhOvw6PPhJ4o6sjuiqgCtb8",
                    "Book" to "https://drive.google.com/uc?export=download&id=1e5B3_0-RLIhOvw6PPhJ4o6sjuiqgCtb8",
                    "Notes" to mapOf(
                        "Chapter 13: Thermoregulation & Osmoregulation" to "https://drive.google.com/uc?export=download&id=17FaTM-x760IEHWHcS-PZvham37iGE9XG"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_BIO_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_BIO_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_BIO_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_BIO_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_BIO_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=15KjQLzk_0yv3LkuhsG4znlBYRhdlL70l",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_BIO_GP_2026"
                    )
                ),
                "Math" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1Dm1yRrWyxA7xxXvTDQGpu8C5AONdAsPb",
                    "Book" to "https://drive.google.com/uc?export=download&id=1Dm1yRrWyxA7xxXvTDQGpu8C5AONdAsPb",
                    "Notes" to mapOf(
                        "Unit 1: Graphical Representation of Functions" to "https://drive.google.com/uc?export=download&id=14jxnbLEoTWUiuk3FaOrsiEaPRNHmPDAq",
                        "Unit 2: Further Differentiation" to "https://drive.google.com/uc?export=download&id=1O5vfBRnbhtwL3zJJlM2urO1cjNEcygBT"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_MATH_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_MATH_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_MATH_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_MATH_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_MATH_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Pairing Scheme 2027" to "https://drive.google.com/uc?export=download&id=1dUFDvYJBueaZrajJrixNDk_x0wGLBGgP",
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=10eHUFP9LuFRBSrD4onotbeJAWLEbChJ4",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_MATH_GP_2026"
                    )
                ),
                "Computer" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1EYvLvQlb20T9ZGxL7wcxZhgVJtSf1Rlr",
                    "Book" to "https://drive.google.com/uc?export=download&id=1EYvLvQlb20T9ZGxL7wcxZhgVJtSf1Rlr",
                    "Notes" to mapOf(
                        "Unit 1: Computer Networks" to "https://drive.google.com/uc?export=download&id=1aF4ic_2bH_16oy3QLO9fbEfKRG5RFYL4",
                        "Unit 2: Computational Thinking and Algorithms" to "https://drive.google.com/uc?export=download&id=1GrSxQxJLd8vByB9c_4eMVdvwhbqXn4Rb",
                        "Unit 3: Object-Oriented Programming using Python" to "https://drive.google.com/uc?export=download&id=1yoXBAqVz3v11E2lAkcVoc0nb2_lFgplZ"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_CS_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_CS_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_CS_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_CS_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_CS_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=11uE01ZuAr0c1QclSfSVnXOCBdow23tea",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_CS_GP_2026"
                    )
                ),
                // Pak Studies replaces Islamiyat in Class 12 (Islamiyat completely removed)
                "Statistics" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1BcwONVmiPqToUfd2VXkRgdGk7T5A299h",
                    "Book" to "https://drive.google.com/uc?export=download&id=1BcwONVmiPqToUfd2VXkRgdGk7T5A299h",
                    "Notes" to mapOf(
                        "Short Questions Bank" to "https://drive.google.com/uc?export=download&id=1XzMrKPjEvjHeSQ8B6CT_1YOngXsm9j3v",
                        "Definitions & Formulae" to "https://drive.google.com/uc?export=download&id=1wsmTkEGLY_yrr1_Pp058P_SnxKTSglm6"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_STAT_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_STAT_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_STAT_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_STAT_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_STAT_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "Practicals" to "https://drive.google.com/uc?export=download&id=1iyHln9s60IQKZpVTYM82djmNHhYtu_R5",
                        "2027" to "https://drive.google.com/uc?export=download&id=1gARN9tHeJ72tAORci2fYasutBfuN8IZt",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_STAT_GP_2026"
                    )
                ),
                "Pak Studies" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1TQuTcoSw-EUKU76VBHNtleIE3yyuU_C0",
                    "Book" to "https://drive.google.com/uc?export=download&id=1TQuTcoSw-EUKU76VBHNtleIE3yyuU_C0",
                    "Notes" to mapOf(
                        "Chapter 1: Islam and Pakistan" to "https://drive.google.com/uc?export=download&id=12cO0o906SyDeZ0_q9bWxJW4JXRFPZNv_",
                        "Chapter 2: Constitutional and Political Developments in Pakistan" to "https://drive.google.com/uc?export=download&id=1Y1zKLyekFc82pgh-RIjg_dxXUW7hvdb8"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_PS_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_PS_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_PS_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_PS_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_PS_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=1RPr9kC02eMuOgnaylvrcqDC4pHFRODOH",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_PS_GP_2026"
                    )
                ),
                "Tarjuma-tul-Quran" to mapOf(
                    "Textbook" to "https://drive.google.com/uc?export=download&id=1BYO3WE1_zdfx3xdTEtz6h83eTsLfBPdY",
                    "Book" to "https://drive.google.com/uc?export=download&id=1BYO3WE1_zdfx3xdTEtz6h83eTsLfBPdY",
                    "Notes" to mapOf(
                        "Complete Notes (All Surahs)" to "https://drive.google.com/uc?export=download&id=1Jru68a4A8pzfvZ9Bs2nVxVAL4TEz38tY"
                    ),
                    "Past Papers" to mapOf(
                        "2022" to "https://drive.google.com/uc?export=download&id=12_TQ_PP_2022",
                        "2023" to "https://drive.google.com/uc?export=download&id=12_TQ_PP_2023",
                        "2024" to "https://drive.google.com/uc?export=download&id=12_TQ_PP_2024",
                        "2025" to "https://drive.google.com/uc?export=download&id=12_TQ_PP_2025",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_TQ_PP_2026"
                    ),
                    "MCQs" to "COMING_SOON",
                    "Guess Papers" to mapOf(
                        "Smart Syllabus 2027" to "https://drive.google.com/uc?export=download&id=1PFkhysBq7uMhAj_KXa1zT_hmMM5XGbCT",
                        "2027" to "https://drive.google.com/uc?export=download&id=1ES8HFlzoNYvN_u8uUd3FSyUDwU8KeKEG",
                        "2026" to "https://drive.google.com/uc?export=download&id=12_TQ_GP_2026"
                    )
                )
            )
        )

        // Enrich with alias keys for each class
        val enrichedPdfLinks = basePdfLinks.mapValues { (_, subjectsMap) ->
            val enriched = subjectsMap.toMutableMap()
            subjectsMap["Math"]?.let { enriched["Mathematics"] = it }
            subjectsMap["Computer"]?.let { enriched["Computer Science"] = it }
            subjectsMap["Tarjuma-tul-Quran"]?.let { enriched["Tarjuma tul Quran"] = it }
            subjectsMap["Pak Studies"]?.let { enriched["Pakistan Studies"] = it }
            subjectsMap["Islamiyat"]?.let { enriched["Islamiat"] = it }
            enriched.toMap()
        }

        val pdfLinks = enrichedPdfLinks + enrichedPdfLinks.mapKeys { "${it.key}th" }
        val subjectMap = pdfLinks[rawGrade] ?: pdfLinks[gradeKey] ?: pdfLinks["${gradeKey}th"] ?: emptyMap()

        val capitalizedSubject = rawSubject.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

        val defaultFallbackMap = mapOf(
            "Textbook" to "COMING_SOON",
            "Book" to "COMING_SOON",
            "Notes" to listOf("COMING_SOON"),
            "Past Papers" to mapOf(
                "2022" to "COMING_SOON",
                "2023" to "COMING_SOON",
                "2024" to "COMING_SOON",
                "2025" to "COMING_SOON",
                "2026" to "COMING_SOON"
            ),
            "MCQs" to "COMING_SOON",
                    "Guess Papers" to "COMING_SOON"
        )

        val resolvedSubjectData = subjectMap[rawSubject]
            ?: subjectMap[normalizedSubject]
            ?: subjectMap[capitalizedSubject]
            ?: subjectMap["Tarjuma-tul-Quran"]
            ?: subjectMap["Tarjuma tul Quran"]
            ?: subjectMap["Pak Studies"]
            ?: subjectMap["Pakistan Studies"]
            ?: subjectMap["Islamiyat"]
            ?: subjectMap["Islamiat"]
            ?: subjectMap["Math"]
            ?: subjectMap["Computer"]
            ?: defaultFallbackMap

        // Direct chapter open: the student already picked a chapter in the chapter
        // list, so open that chapter's own notes PDF right away (or honestly say
        // Coming Soon). Never fall through to the subject-level chapter list.
        if (wantsChapterDirect) {
            // Only a real "Chapter/Unit N" reference counts. A bare digit inside
            // an internal section id (e.g. "mb3" for Symbols) must NOT be read as
            // a chapter number — that bug opened Chapter 3 notes for Symbols,
            // Chapter 1 for Answers and Chapter 2 for Glossary.
            val chapterRef = Regex("""(?:Chapter|Ch\.?|Unit)\s*(\d+)""", RegexOption.IGNORE_CASE)
            val chapterNum = chapterRef.find(chapterExtra)?.groupValues?.get(1)?.toIntOrNull()
                ?: chapterRef.find(chapterTitle)?.groupValues?.get(1)?.toIntOrNull()
            val notesAny = resolvedSubjectData["Notes"]
            val directUrl: String? = when (notesAny) {
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    val allNotes = notesAny as Map<String, String>
                    // In English mode a chapter tap must never open an
                    // Urdu-medium file: Physics-10, for example, has no
                    // English chapter entries except Ch10.
                    val nMap = if (notesMedium == MEDIUM_URDU) allNotes
                        else allNotes.filterKeys { !isUrduMediumEntry(it) }
                    val chapterRegex = Regex("""(?:Chapter|Ch\.?|Unit)\s*(\d+)""", RegexOption.IGNORE_CASE)
                    val direct = nMap.entries.firstOrNull { e ->
                        val keyNum = chapterRegex.find(e.key)?.groupValues?.get(1)?.toIntOrNull()
                        (chapterNum != null && keyNum == chapterNum) ||
                            e.key.equals(chapterTitle, ignoreCase = true)
                    }?.value
                    // Collection-style Notes map (no "Chapter/Unit N" keys, e.g. Class 10
                    // English whole-book notes + Essays): a chapter tap opens the first
                    // file instead of showing Coming Soon.
                    direct ?: if (nMap.keys.none { chapterRegex.containsMatchIn(it) }) nMap.values.firstOrNull() else null
                }
                is List<*> -> notesAny.filterIsInstance<String>().firstOrNull()
                is String -> notesAny
                else -> null
            }
            if (!directUrl.isNullOrBlank() && !isPlaceholderUrl(directUrl)) {
                open(directUrl, chapterTitle.ifBlank { "${rawSubject.ifBlank { normalizedSubject }} Notes" }, gradeKey, normalizedSubject)
            } else {
                Toast.makeText(this, "Notes Coming Soon", Toast.LENGTH_SHORT).show()
            }
            finish()
            return
        }

        // If material is MCQs, launch QuizActivity directly
        if (material.equals("MCQs", ignoreCase = true) || material.equals("MCQ Practice", ignoreCase = true)) {
            val sheetName = "Class_${gradeKey}th"
            val quizIntent = Intent(this, QuizActivity::class.java).apply {
                putExtra("sheetName", sheetName)
                putExtra("subject", rawSubject.ifBlank { normalizedSubject })
                putExtra("chapter", "")
            }
            startActivity(quizIntent)
            finish()
            return
        }

        val ids = listOf(
            R.id.btnCh1, R.id.btnCh2, R.id.btnCh3,
            R.id.btnCh4, R.id.btnCh5, R.id.btnCh6,
            R.id.btnCh7, R.id.btnCh8, R.id.btnCh9,
            R.id.btnCh10, R.id.btnCh11
        )

        // Reset visibility of all buttons initially
        ids.forEach { findViewById<MaterialButton>(it).visibility = View.GONE }

        val displaySubject = if (rawSubject.isNotBlank()) rawSubject else normalizedSubject

        // If no material specified, show the 4 strictly required material buttons:
        // 1. Textbook, 2. Notes, 3. Past Papers, 4. MCQs
        if (material.isBlank()) {
            findViewById<TextView>(R.id.tvNotesTitle).text = "$displaySubject Study Material"

            val materialOptions = listOf("Textbook", "Notes", "Past Papers", "Guess Papers", "MCQs")
            materialOptions.forEachIndexed { index, mat ->
                findViewById<MaterialButton>(ids[index]).apply {
                    visibility = View.VISIBLE
                    text = when (mat) {
                        "Textbook" -> "Textbook"
                        "Notes" -> "Solved Notes"
                        "Past Papers" -> "Past Papers (2022-2026)"
                        "MCQs" -> "MCQs Practice"
                        else -> mat
                    }
                    setOnClickListener {
                        if (mat == "MCQs") {
                            val sheetName = "Class_${gradeKey}th"
                            val quizIntent = Intent(this@NotesActivity, QuizActivity::class.java).apply {
                                putExtra("sheetName", sheetName)
                                putExtra("subject", displaySubject)
                                putExtra("chapter", "")
                            }
                            startActivity(quizIntent)
                        } else {
                            val intent = Intent(this@NotesActivity, NotesActivity::class.java).apply {
                                putExtra("grade", gradeKey)
                                putExtra("class", gradeKey)
                                putExtra("subject", displaySubject)
                                putExtra("material", mat)
                            }
                            startActivity(intent)
                        }
                    }
                }
            }
            return
        }

        findViewById<TextView>(R.id.tvNotesTitle).text = when {
            material.equals("Notes", ignoreCase = true) || material.equals("Solved Notes", ignoreCase = true) -> "$displaySubject Solved Notes"
            material.equals("Book", ignoreCase = true) || material.equals("Textbook", ignoreCase = true) -> "$displaySubject Textbook"
            material.equals("Past Papers", ignoreCase = true) -> "$displaySubject Past Papers (2022-2026)"
            material.equals("Guess Papers", ignoreCase = true) -> "$displaySubject Guess Papers 2027"
            material.equals("Pairing Scheme", ignoreCase = true) -> "$displaySubject Pairing Scheme 2027"
            else -> displaySubject
        }

        // Medium toggle: only the three list branches below show it (the
        // material menu, direct chapter open, MCQs and single-file opens
        // all return before this point).
        val showsList = material.equals("Past Papers", ignoreCase = true) ||
            (material.equals("Notes", ignoreCase = true) && resolvedSubjectData["Notes"] is Map<*, *>) ||
            (material.equals("Guess Papers", ignoreCase = true) && resolvedSubjectData["Guess Papers"] is Map<*, *>)
        if (showsList) setupMediumToggle()

        if (material.equals("Past Papers", ignoreCase = true)) {
            @Suppress("UNCHECKED_CAST")
            val pastPapersMap = resolvedSubjectData["Past Papers"] as? Map<String, String> ?: emptyMap()
            val years = listOf("2022", "2023", "2024", "2025", "2026")
                .filter { notesMedium == MEDIUM_URDU || !isUrduMediumEntry(it) }

            ids.zip(years).forEach { (id, year) ->
                val btn = findViewById<MaterialButton>(id)
                val url = pastPapersMap[year] ?: ""
                btn.visibility = View.VISIBLE
                btn.text = "Past Paper $year"
                btn.setOnClickListener {
                    open(url, "$displaySubject Past Paper $year", gradeKey, displaySubject)
                }
            }
        } else if (material.equals("Notes", ignoreCase = true) &&
            resolvedSubjectData["Notes"] is Map<*, *>
        ) {
            @Suppress("UNCHECKED_CAST")
            val notesMap = resolvedSubjectData["Notes"] as Map<String, String>
            // English mode hides "(Urdu Medium)" / "(Urdu)" entries; Urdu
            // mode shows everything.
            val visibleNotes = if (notesMedium == MEDIUM_URDU) notesMap
                else notesMap.filterKeys { !isUrduMediumEntry(it) }

            // Chapter cards (approved design): one white card row per chapter
            // with a teal number badge — same destination as the old buttons,
            // and no 11-row cap, so chapters beyond 11 are no longer cut off.
            findViewById<RecyclerView>(R.id.chapterCardList).apply {
                visibility = View.VISIBLE
                layoutManager = LinearLayoutManager(this@NotesActivity)
                adapter = GenericGridAdapter(
                    visibleNotes.entries.map { entry ->
                        GridItem(entry.key, entry.key, 0, "")
                    },
                    useListRow = true
                ) { item ->
                    val url = visibleNotes[item.id] ?: ""
                    open(url, "$displaySubject ${item.title}", gradeKey, displaySubject)
                }
            }
        } else if (material.equals("Guess Papers", ignoreCase = true) &&
            resolvedSubjectData["Guess Papers"] is Map<*, *>
        ) {
            @Suppress("UNCHECKED_CAST")
            val guessPapersMap = resolvedSubjectData["Guess Papers"] as Map<String, String>
            val years = guessPapersMap.keys.sortedDescending()
                .filter { notesMedium == MEDIUM_URDU || !isUrduMediumEntry(it) }

            ids.zip(years).forEach { (id, year) ->
                val btn = findViewById<MaterialButton>(id)
                val url = guessPapersMap[year] ?: ""
                btn.visibility = View.VISIBLE
                btn.text = when (year) {
                    "Practicals" -> "Practicals"
                    "Test Series" -> "Test Series"
                    "Short Test Series" -> "Short Test Series"
                    "Chapter-wise Papers" -> "Chapter-wise Papers"
                    "Practicals (Urdu)" -> "Practicals (Urdu)"
                    else -> "Guess Paper $year"
                }
                btn.setOnClickListener {
                    open(url, when (year) {
                        "Practicals" -> "$displaySubject Practicals"
                        "Test Series" -> "$displaySubject Test Series"
                        "Short Test Series" -> "$displaySubject Short Test Series"
                        "Chapter-wise Papers" -> "$displaySubject Chapter-wise Papers"
                        "Practicals (Urdu)" -> "$displaySubject Practicals (Urdu)"
                        else -> "$displaySubject Guess Paper $year"
                    }, gradeKey, displaySubject)
                }
            }
        } else {
            val linksAny = if (material.equals("Textbook", ignoreCase = true) || material.equals("Book", ignoreCase = true)) {
                resolvedSubjectData["Textbook"] ?: resolvedSubjectData["Book"]
            } else {
                resolvedSubjectData[material]
            }

            val links = when (linksAny) {
                is List<*> -> linksAny.filterIsInstance<String>()
                is String -> listOf(linksAny)
                else -> emptyList()
            }

            if (links.size > 1) {
                ids.zip(links).forEachIndexed { index, (id, url) ->
                    findViewById<MaterialButton>(id).apply {
                        visibility = View.VISIBLE
                        text = "$material Part ${index + 1}"
                        setOnClickListener { open(url, "$displaySubject $material Part ${index + 1}", gradeKey, displaySubject) }
                    }
                }
            } else {
                // Direct open for single Notes or Textbook
                val url = links.firstOrNull() ?: ""
                if (!isPlaceholderUrl(url)) {
                    open(url, "$displaySubject $material", gradeKey, displaySubject)
                    finish()
                } else {
                    Toast.makeText(this, "$material Coming Soon", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }
}