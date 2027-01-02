package com.example.studypoint.practicetest

import android.app.Activity
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.text.Editable
import android.text.TextWatcher
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.example.studypoint.MathText
import com.example.studypoint.R
import com.example.studypoint.TextbookBoard
import com.example.studypoint.teacher.SavedPaper
import com.example.studypoint.teacher.TeacherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Paper Generator — one screen for MCQs, Short Questions, Long Questions and
 * Combined papers. MCQs come from the class tabs (same source as the quiz);
 * Short/Long questions come from the "Shorts"/"Longs" tabs of the same
 * spreadsheet. Generates a printable PDF (solved or unsolved) with preview,
 * share and save — reusing the established generator patterns of this app.
 */
class PaperGeneratorActivity : AppCompatActivity() {

    private enum class PaperType { MCQS, SHORT, LONG, COMBINED, BOARD }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var loadJob: Job? = null
    // Monotonic token: every loadData() call bumps it, and only the
    // NEWEST call may build the chapter list. An older job already past
    // its fetches (inside the non-cancellable UI build) used to append a
    // second, stale copy of the list — that duplicated the section headers
    // (Textbook Chapters + Sabaq twice) and mixed English into Urdu.
    private var loadGeneration = 0
    private lateinit var quizRepository: QuizRepository
    private lateinit var paperRepository: PaperRepository

    private lateinit var spinnerClass: Spinner
    private lateinit var spinnerSubject: Spinner
    private lateinit var progress: ProgressBar
    private lateinit var tvChapterStatus: TextView
    private lateinit var checkAllChapters: CheckBox
    private lateinit var layoutChapters: LinearLayout
    private lateinit var radioTypeMcqs: RadioButton
    private lateinit var radioTypeShort: RadioButton
    private lateinit var radioTypeLong: RadioButton
    private lateinit var radioTypeCombined: RadioButton
    private lateinit var radioTypeBoard: RadioButton
    private lateinit var tvBoardInfo: TextView
    private lateinit var layoutChapterSection: LinearLayout
    private lateinit var layoutModeSection: LinearLayout
    private lateinit var layoutOrderSection: LinearLayout
    private lateinit var radioCustom: RadioButton
    private lateinit var etCustomCount: EditText
    private lateinit var radioSolved: RadioButton
    private lateinit var radioRandom: RadioButton
    private lateinit var radioFormatDocx: RadioButton
    private lateinit var etTitle: EditText
    private lateinit var etTime: EditText
    private lateinit var etSchoolName: EditText
    private lateinit var etSchoolAddress: EditText
    private lateinit var etSchoolPhone: EditText
    private lateinit var etPaperCode: EditText
    private lateinit var ivSchoolLogo: ImageView
    private lateinit var btnPickLogo: Button
    private lateinit var btnRemoveLogo: Button
    private lateinit var btnGenerate: Button
    private lateinit var tvStatus: TextView
    private lateinit var layoutActions: LinearLayout

    private val classLabels = listOf("Class 9th", "Class 10th", "Class 11th", "Class 12th")
    private val classSheets = listOf("Class_9th", "Class_10th", "Class_11th", "Class_12th")

    private var mcqAll: List<Question> = emptyList()
    private var shortRaw: List<WrittenQuestion> = emptyList()
    private var longRaw: List<WrittenQuestion> = emptyList()
    private var shortTabLoaded = false
    private var longTabLoaded = false
    private var shortAll: List<WrittenQuestion> = emptyList()
    private var longAll: List<WrittenQuestion> = emptyList()
    private var chapterNames: List<String> = emptyList()
    private val chapterChecks = mutableListOf<CheckBox>()
    private val sectionChecks = mutableListOf<CheckBox>()
    private val groupChecks = mutableListOf<CheckBox>()
    private var lastFile: File? = null
    private var loading = false

    // --- Class / subject row pickers (vertical lists replacing the spinners) ---
    // The spinners stay as the single source of truth for class/subject state
    // (hidden) — every existing reader (loadData, generate, buildSummary)
    // keeps working unchanged; the rows only drive setSelection on them.
    // Wizard steps (7): 1 Class, 2 Paper Type, 3 Subject, 4 Chapters,
    // 5 Questions & Counts, 6 Options, 7 Preview & Generate.
    // (Step order changed 2026-11-27 at the user's request: Class first,
    // then Paper Type.)
    // Step 4 is skipped for Board Pattern. Chapters and Topics are one
    // step: the chapter list's portion headers select whole topics.
    private var bankSnapshot: QuestionBankStats.BankSnapshot? = null
    private var classFilter = ""
    private var subjectFilter = ""
    private lateinit var layoutClassStage: LinearLayout
    private lateinit var layoutSubjectStage: LinearLayout
    private lateinit var layoutSelectedClass: LinearLayout
    private lateinit var layoutSelectedSubject: LinearLayout
    private lateinit var layoutSelectedSummary: LinearLayout
    private lateinit var tvSelectedClass: TextView
    private lateinit var tvSelectedSubject: TextView
    private lateinit var etSearchClass: EditText
    private lateinit var etSearchSubject: EditText
    private lateinit var layoutClassRows: LinearLayout
    private lateinit var layoutSubjectRows: LinearLayout
    private lateinit var layoutTypeCards: LinearLayout
    private lateinit var pickStepCircles: List<TextView>
    private lateinit var pickStepLabels: List<TextView>
    // Topic (section) -> chapter tags, built in loadData; used by the
    // chapter list's section headers to toggle whole portions at once.
    private var sectionChapterTags: Map<String, List<String>> = emptyMap()
    private var sectionHeaderBoxes: Map<String, CheckBox> = emptyMap()

    private lateinit var radioModeManual: RadioButton
    private lateinit var layoutAuto: LinearLayout
    private lateinit var layoutManual: LinearLayout
    private lateinit var etCountShort: EditText
    private lateinit var etCountLong: EditText
    private lateinit var radioSelectRandom: RadioButton
    private lateinit var etSearch: EditText
    private lateinit var layoutQuestions: LinearLayout
    private val selectedMcqIds = mutableSetOf<Int>()
    private val selectedShortIds = mutableSetOf<Int>()
    private val selectedLongIds = mutableSetOf<Int>()
    // Manual question browser tab: 0 = MCQs, 1 = Short, 2 = Long.
    private var manualTab = 0
    // Question mode (Step 5, manual mode): 0 = Mixed (everything),
    // 1 = ALP only, 2 = Exercise only. ALP questions are green, the rest
    // red — see AlpQuestions.kt. Mixed is the default: nothing is hidden.
    private var questionMode = 0
    // Topic-wise (Milestone 6 final bundle, v160): Classes 9-12, all mapped subjects.
    // Expanded topic number ("1.5") or null = Table of Contents only;
    // expanded sub-topic name within that topic, or null = whole topic.
    private var expandedTopic: String? = null
    // Expanded exercise group ("Exercise 1.1") in Exercise mode, or null.
    private var expandedExercise: String? = null
    private var tvMcqCounter: TextView? = null
    private var tvShortCounter: TextView? = null
    private var tvLongCounter: TextView? = null

    // --- Wizard navigation (7 steps: Type, Class, Subject, Chapters,
    // Questions & Counts, Options, Preview & Generate). Chapters and
    // Topics are ONE step: the chapter list's portion headers
    // (Ghazal / Nazm / Asbaq / Grammar) select whole topics at once. ---
    private lateinit var scrollPaper: ScrollView
    private var spacerClassTop: View? = null
    private lateinit var stepContainers: List<LinearLayout>
    private lateinit var stepSegments: List<View>
    private lateinit var tvStepTitle: TextView
    private lateinit var tvStepSub: TextView
    private lateinit var tvSummary: TextView
    private lateinit var btnBackStep: Button
    private lateinit var btnNextStep: Button
    // Live selection count boxes above Back/Next (Step 5, manual mode):
    // "MCQs: N" / "Short: N" / "Long: N", updated on every checkbox tap.
    private lateinit var layoutCountBar: LinearLayout
    private lateinit var tvCountMcq: TextView
    private lateinit var tvCountShort: TextView
    private lateinit var tvCountLong: TextView
    private var currentStep = 1

    private val saveLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            val src = lastFile
            if (uri != null && src != null) {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        try {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                src.inputStream().use { it.copyTo(out) }
                            }
                            true
                        } catch (e: Exception) {
                            false
                        }
                    }
                    Toast.makeText(
                        this@PaperGeneratorActivity,
                        if (ok) "Saved" else "Save failed",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Teacher-only module: students never reach the Paper Generator.
        if (com.example.studypoint.RoleManager.cachedRole(this) == com.example.studypoint.RoleManager.ROLE_STUDENT) {
            android.widget.Toast.makeText(this, "Paper Generator is available in the Teacher dashboard.", android.widget.Toast.LENGTH_LONG).show()
            finish()
            return
        }
        setContentView(R.layout.activity_paper_generator)
        quizRepository = QuizRepository(applicationContext)
        paperRepository = PaperRepository()

        spinnerClass = findViewById(R.id.spinnerClassPaper)
        spinnerSubject = findViewById(R.id.spinnerSubjectPaper)
        progress = findViewById(R.id.progressPaper)
        tvChapterStatus = findViewById(R.id.tvChapterStatusPaper)
        checkAllChapters = findViewById(R.id.checkAllChaptersPaper)
        layoutChapters = findViewById(R.id.layoutChaptersPaper)
        radioTypeMcqs = findViewById(R.id.radioTypeMcqs)
        radioTypeShort = findViewById(R.id.radioTypeShort)
        radioTypeLong = findViewById(R.id.radioTypeLong)
        radioTypeCombined = findViewById(R.id.radioTypeCombined)
        radioTypeBoard = findViewById(R.id.radioTypeBoard)
        tvBoardInfo = findViewById(R.id.tvBoardInfoPaper)
        layoutChapterSection = findViewById(R.id.layoutChapterSectionPaper)
        layoutModeSection = findViewById(R.id.layoutModeSectionPaper)
        layoutOrderSection = findViewById(R.id.layoutOrderSectionPaper)
        radioCustom = findViewById(R.id.radioCustomPaper)
        etCustomCount = findViewById(R.id.etCustomCountPaper)
        radioSolved = findViewById(R.id.radioSolvedPaper)
        radioRandom = findViewById(R.id.radioRandomPaper)
        radioFormatDocx = findViewById(R.id.radioFormatDocxPaper)
        etTitle = findViewById(R.id.etPaperTitle)
        etTime = findViewById(R.id.etTimePaper)
        etSchoolName = findViewById(R.id.etSchoolName)
        etSchoolAddress = findViewById(R.id.etSchoolAddress)
        etSchoolPhone = findViewById(R.id.etSchoolPhone)
        etPaperCode = findViewById(R.id.etPaperCode)
        ivSchoolLogo = findViewById(R.id.ivSchoolLogo)
        btnPickLogo = findViewById(R.id.btnPickLogo)
        btnRemoveLogo = findViewById(R.id.btnRemoveLogo)
        setupPaperHeader()
        radioModeManual = findViewById(R.id.radioModeManualPaper)
        layoutAuto = findViewById(R.id.layoutAutoPaper)
        layoutManual = findViewById(R.id.layoutManualPaper)
        etCountShort = findViewById(R.id.etCountShortPaper)
        etCountLong = findViewById(R.id.etCountLongPaper)
        radioSelectRandom = findViewById(R.id.radioSelectRandomPaper)
        etSearch = findViewById(R.id.etSearchPaper)
        layoutQuestions = findViewById(R.id.layoutQuestionsPaper)
        btnGenerate = findViewById(R.id.btnGeneratePaper)
        tvStatus = findViewById(R.id.tvPaperStatus)
        layoutActions = findViewById(R.id.layoutActionsPaper)

        // Class / subject row pickers (vertical lists; the spinners stay as
        // the single source of truth, hidden — all existing logic reads them).
        layoutClassStage = findViewById(R.id.layoutClassStagePaper)
        layoutSubjectStage = findViewById(R.id.layoutSubjectStagePaper)
        layoutSelectedClass = findViewById(R.id.layoutSelectedClassPaper)
        layoutSelectedSubject = findViewById(R.id.layoutSelectedSubjectPaper)
        layoutSelectedSummary = findViewById(R.id.layoutSelectedSummaryPaper)
        tvSelectedClass = findViewById(R.id.tvSelectedClassPaper)
        tvSelectedSubject = findViewById(R.id.tvSelectedSubjectPaper)
        etSearchClass = findViewById(R.id.etSearchClassPaper)
        etSearchSubject = findViewById(R.id.etSearchSubjectPaper)
        layoutClassRows = findViewById(R.id.layoutClassRowsPaper)
        layoutSubjectRows = findViewById(R.id.layoutSubjectRowsPaper)
        layoutTypeCards = findViewById(R.id.layoutTypeCardsPaper)
        pickStepCircles = listOf(
            findViewById(R.id.pickStep1Circle),
            findViewById(R.id.pickStep2Circle),
            findViewById(R.id.pickStep3Circle),
            findViewById(R.id.pickStep4Circle)
        )
        pickStepLabels = listOf(
            findViewById(R.id.pickStep1Label),
            findViewById(R.id.pickStep2Label),
            findViewById(R.id.pickStep3Label),
            findViewById(R.id.pickStep4Label)
        )
        spinnerClass.visibility = View.GONE
        spinnerSubject.visibility = View.GONE
        etSearchClass.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                classFilter = s?.toString() ?: ""
                renderClassRows()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
        etSearchSubject.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                subjectFilter = s?.toString() ?: ""
                renderSubjectRows()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
        layoutSelectedClass.setOnClickListener { showClassStage() }
        layoutSelectedSubject.setOnClickListener { if (currentStep != 2) showSubjectStage() }
        renderClassRows()
        renderSubjectRows()
        renderPaperTypeCards()

        scrollPaper = findViewById(R.id.scrollPaper)
        spacerClassTop = findViewById(R.id.spacerClassTopPaper)
        // Re-centre the class block when the viewport changes
        // (rotation, keyboard, split screen).
        scrollPaper.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            centreClassStage()
        }
        // Class rows change with search filtering; content height
        // changes then, so re-centre on that too.
        scrollPaper.getChildAt(0)?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            centreClassStage()
        }
        // Step order: Class first, then Paper Type (user, 2026-11-27).
        // step2Paper holds the Class picker, step1Paper the Paper Type
        // picker — the list is indexed by wizard step, not by layout id.
        stepContainers = listOf(
            findViewById(R.id.step2Paper),
            findViewById(R.id.step1Paper),
            findViewById(R.id.step3Paper),
            findViewById(R.id.step4Paper),
            findViewById(R.id.step5Paper),
            findViewById(R.id.step6Paper),
            findViewById(R.id.step7Paper)
        )
        stepSegments = listOf(
            findViewById(R.id.stepSeg1Paper),
            findViewById(R.id.stepSeg2Paper),
            findViewById(R.id.stepSeg3Paper),
            findViewById(R.id.stepSeg4Paper),
            findViewById(R.id.stepSeg5Paper),
            findViewById(R.id.stepSeg6Paper),
            findViewById(R.id.stepSeg7Paper)
        )
        tvStepTitle = findViewById(R.id.tvStepTitlePaper)
        tvStepSub = findViewById(R.id.tvStepSubPaper)
        tvSummary = findViewById(R.id.tvSummaryPaper)
        btnBackStep = findViewById(R.id.btnBackStepPaper)
        btnNextStep = findViewById(R.id.btnNextStepPaper)
        layoutCountBar = findViewById(R.id.layoutCountBarPaper)
        tvCountMcq = findViewById(R.id.tvCountMcqPaper)
        tvCountShort = findViewById(R.id.tvCountShortPaper)
        tvCountLong = findViewById(R.id.tvCountLongPaper)
        btnBackStep.setOnClickListener { showStep(prevStep()) }
        btnNextStep.setOnClickListener {
            val next = nextStep()
            // Chapters must be loaded before the teacher picks them.
            if (next == 4 && currentType() != PaperType.BOARD) {
                if (loading) {
                    Toast.makeText(this, "Please wait — questions are loading", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (chapterNames.isEmpty()) {
                    Toast.makeText(
                        this,
                        "No chapters are loaded for this subject yet. Check your internet connection or choose another subject.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }
            }
            showStep(next)
        }
        showStep(1)

        findViewById<TextView>(R.id.btnBackPaper).setOnClickListener { finish() }

        val incomingGrade = (intent.getStringExtra("grade") ?: intent.getStringExtra("class") ?: "9")
            .filter { it.isDigit() }.ifBlank { "9" }
        spinnerClass.adapter = ArrayAdapter(this, R.layout.spinner_item_selected, classLabels).apply { setDropDownViewResource(R.layout.spinner_item_dropdown) }
        spinnerClass.setSelection(classSheets.indexOf("Class_${incomingGrade}th").coerceAtLeast(0))
        rebuildSubjects(intent.getStringExtra("subject") ?: "")

        spinnerClass.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                shortAll = emptyList(); longAll = emptyList()
                rebuildSubjects("")
                renderPaperTypeCards()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        spinnerSubject.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                // The item at this position is authoritative — read it from
                // the adapter, not from selectedItem (same async trap).
                selectedSubject = parent?.getItemAtPosition(position)?.toString()
                    ?: currentSubject()
                clearQuestionSelections()
                loadData()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        findViewById<RadioGroup>(R.id.radioTypeGroupPaper).setOnCheckedChangeListener { _, _ ->
            applyBoardVisibility()
            renderPaperTypeCards()
            updatePickStrip()
            loadData()
        }

        checkAllChapters.setOnCheckedChangeListener { _, checked ->
            chapterChecks.forEach { it.isEnabled = !checked }
            sectionChecks.forEach { it.isEnabled = !checked }
            groupChecks.forEach { it.isEnabled = !checked }
            renderQuestions()
        }
        findViewById<RadioButton>(R.id.radioAllPaper).setOnCheckedChangeListener { _, _ ->
            updateCountFieldsEnabled()
        }
        radioCustom.setOnCheckedChangeListener { _, checked ->
            updateCountFieldsEnabled()
            if (checked) etCustomCount.requestFocus()
        }
        findViewById<RadioGroup>(R.id.radioModeGroupPaper).setOnCheckedChangeListener { _, _ -> applyMode() }
        findViewById<RadioGroup>(R.id.radioAnswerGroupPaper).setOnCheckedChangeListener { _, _ -> renderQuestions() }
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { renderQuestions() }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
        findViewById<Button>(R.id.btnClearSearchPaper).setOnClickListener { etSearch.setText("") }

        btnGenerate.setOnClickListener { generate() }
        // MaterialButton theme tint (navy) overrides the XML pill background;
        // android:backgroundTint="@null" does NOT clear it (25 Dec repeat bug:
        // Preview/Share/Download/Regenerate dark-on-dark). Clear in code too.
        listOf(
            R.id.btnBackStepPaper, R.id.btnNextStepPaper, R.id.btnGeneratePaper,
            R.id.btnPreviewPaper, R.id.btnSharePaper, R.id.btnSavePaper,
            R.id.btnRegeneratePaper, R.id.btnClearSearchPaper
        ).forEach { findViewById<Button>(it).backgroundTintList = null }
        findViewById<Button>(R.id.btnPreviewPaper).setOnClickListener { previewPdf() }
        findViewById<Button>(R.id.btnSharePaper).setOnClickListener { sharePdf() }
        findViewById<Button>(R.id.btnSavePaper).setOnClickListener { savePdf() }
        findViewById<Button>(R.id.btnRegeneratePaper).setOnClickListener { generate() }

        loadData()

        // Live per-class / per-subject counts for the row pickers. Paint
        // the saved snapshot instantly first — the full 6-tab counts fetch
        // used to compete with the question downloads above on every open.
        QuestionBankStats.loadCached(this@PaperGeneratorActivity)?.let {
            bankSnapshot = it
            renderClassRows()
            renderSubjectRows()
            renderPaperTypeCards()
        }
        scope.launch {
            val snap = try {
                QuestionBankStats.load(this@PaperGeneratorActivity)
            } catch (e: Exception) {
                null
            }
            if (snap != null) {
                bankSnapshot = snap
                renderClassRows()
                renderSubjectRows()
                renderPaperTypeCards()
            }
        }
        // Initial wizard step: a deep-linked subject jumps straight to
        // Chapters; a deep-linked class starts at Subjects; otherwise the
        // wizard opens at Class (Step 1).
        val incomingSubject = intent.getStringExtra("subject") ?: ""
        val subjectMatched = incomingSubject.isNotBlank() &&
            subjectsFor(currentSheet()).any { it.equals(incomingSubject, ignoreCase = true) }
        val hasIncomingClass = intent.hasExtra("grade") || intent.hasExtra("class")
        val initialStep = when {
            subjectMatched -> 4
            hasIncomingClass -> 3
            else -> 1
        }
        showStep(initialStep)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // --- Wizard step navigation ---

    // ---------- Paper header (school name / logo, editable + remembered) ----------
    private fun headerPrefs() = getSharedPreferences("paper_header", MODE_PRIVATE)

    private fun logoFile() = File(filesDir, "paper_logo.png")

    private val logoPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    logoFile().outputStream().use { output -> input.copyTo(output) }
                }
                headerPrefs().edit().putString("logo_path", logoFile().absolutePath).apply()
                refreshLogoPreview()
                Toast.makeText(this, "Logo saved", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Could not save logo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupPaperHeader() {
        val prefs = headerPrefs()
        val savedName = prefs.getString("school_name", null)
        val savedAddress = prefs.getString("address", null)
        val savedPhone = prefs.getString("phone", null)
        etSchoolName.setText(
            if (savedName == null || savedName == "AL QURAN SYSTEM OF EDUCATION") "AL SAMAD ACADEMY BWP" else savedName
        )
        etSchoolAddress.setText(
            if (savedAddress == null || savedAddress == "Hussaini Chowk, Satellite Town, Bahawalpur") "" else savedAddress
        )
        etSchoolPhone.setText(
            if (savedPhone == null || savedPhone == "0300 5675271" ||
                savedPhone == "0301 23456789" || savedPhone.all { it == '0' || it == ' ' }
            ) "" else savedPhone
        )
        etPaperCode.setText(prefs.getString("paper_code", ""))
        refreshLogoPreview()
        btnPickLogo.setOnClickListener { logoPicker.launch("image/*") }
        btnRemoveLogo.setOnClickListener {
            logoFile().delete()
            headerPrefs().edit().remove("logo_path").apply()
            refreshLogoPreview()
            Toast.makeText(this, "Logo removed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshLogoPreview() {
        val f = logoFile()
        if (f.exists()) {
            val bmp = BitmapFactory.decodeFile(f.absolutePath)
            if (bmp != null) {
                ivSchoolLogo.setImageBitmap(bmp)
                return
            }
        }
        try {
            ivSchoolLogo.setImageDrawable(packageManager.getApplicationIcon(packageName))
        } catch (e: Exception) { /* keep the placeholder background */ }
    }

    private fun currentHeader(): PaperPdfGenerator.SchoolHeader {
        val name = etSchoolName.text.toString().trim()
        val address = etSchoolAddress.text.toString().trim()
        val phoneRaw = etSchoolPhone.text.toString().trim()
        // Hide placeholder numbers ("000", the old dummy default) from the paper.
        val phone = if (phoneRaw.all { it == '0' || it == ' ' } ||
            phoneRaw == "0301 23456789" || phoneRaw.count { it.isDigit() } < 7
        ) "" else phoneRaw
        val code = etPaperCode.text.toString().trim()
        headerPrefs().edit()
            .putString("school_name", name)
            .putString("address", address)
            .putString("phone", phone)
            .putString("paper_code", code)
            .apply()
        return PaperPdfGenerator.SchoolHeader(
            schoolName = name.ifBlank { "AL SAMAD ACADEMY BWP" },
            address = address,
            phone = phone,
            paperCode = code,
            logoPath = if (logoFile().exists()) logoFile().absolutePath else ""
        )
    }

    /** Current subject, from the hidden spinner (single source of truth). */
    private fun currentSubject(): String = selectedSubject.ifBlank { spinnerSubject.selectedItem?.toString() ?: "" }

    // Explicit subject pick. The hidden subject Spinner only applies a
    // setSelection() on the next layout pass, so reading selectedItem right
    // after setSelection() returns the PREVIOUS subject — Step 4 once loaded
    // a stale subject for Class 10th (0 questions) after the teacher tapped Pak
    // Studies. This field is the single source of truth for the subject
    // and is kept in sync in rebuildSubjects(), onSubjectRowSelected()
    // and the Spinner's own listener.
    private var selectedSubject: String = ""

    /** A wizard step applies unless it is Chapters under Board Pattern
     *  (Board Pattern has a fixed full-book structure, no chapter pick). */
    private fun isStepApplicable(step: Int): Boolean = when (step) {
        4 -> currentType() != PaperType.BOARD
        else -> true
    }

    private fun nextStep(): Int {
        var n = currentStep + 1
        while (n <= 7 && !isStepApplicable(n)) n++
        return if (n <= 7) n else currentStep
    }

    private fun prevStep(): Int {
        var n = currentStep - 1
        while (n >= 1 && !isStepApplicable(n)) n--
        return if (n >= 1) n else currentStep
    }

    private fun showStep(n: Int) {
        // Never land on a skipped step (e.g. Chapters under Board Pattern).
        var target = n.coerceIn(1, 7)
        if (!isStepApplicable(target)) {
            target = if (target > currentStep) nextStep() else prevStep()
        }
        currentStep = target
        stepContainers.forEachIndexed { i, v ->
            v.visibility = if (i == currentStep - 1) View.VISIBLE else View.GONE
        }
        stepSegments.forEachIndexed { i, v ->
            v.setBackgroundResource(when { i >= currentStep -> R.drawable.pg_jazz_segment_off; currentStep == 2 -> R.drawable.pg_type_segment_on; else -> R.drawable.pg_jazz_segment_on })
        }
        val titles = listOf(
            "Step 1 of 7 — Select Class",
            "Step 2 of 7 — Paper Type",
            "Step 3 of 7 — Select Subject",
            "Step 4 of 7 — Select Chapters",
            "Step 5 of 7 — Select Questions & Counts",
            "Step 6 of 7 — Paper Options",
            "Step 7 of 7 — Preview & Generate"
        )
        val subs = listOf(
            "Pick the class for this paper.",
            "Choose the kind of paper you want to create.",
            "Pick the subject for this paper.",
            "Choose the chapters to include. A portion header selects all its chapters at once. Tap Select All for the full book.",
            "Select questions yourself or set the numbers for automatic selection.",
            "Choose solved or unsolved, question order, title and time.",
            "Review your selected options before creating the test paper."
        )
        tvStepTitle.text = titles[currentStep - 1]
        tvStepSub.text = subs[currentStep - 1]
        btnBackStep.visibility = if (currentStep > 1) View.VISIBLE else View.GONE
        btnNextStep.visibility = if (currentStep < 7) View.VISIBLE else View.GONE
        btnGenerate.visibility = if (currentStep == 7) View.VISIBLE else View.GONE
        if (currentStep == 7) tvSummary.text = buildSummary()
        updateCountBar()
        updatePickStrip()
        scrollPaper.scrollTo(0, 0)
        centreClassStage()
    }

    /** Step 1: class cards centred in the free space, not stuck at
     *  the top (user 2026-12-25: "classes centr mn ho ziada upr na
     *  ho"). Half the leftover viewport height goes into the top
     *  spacer, half stays below Next. On small screens there is no
     *  leftover, the spacer collapses to 0 and scrolling is normal. */
    private fun centreClassStage() {
        val spacer = spacerClassTop ?: return
        if (!::scrollPaper.isInitialized) return
        if (currentStep != 1) {
            if (spacer.height != 0) {
                spacer.layoutParams = spacer.layoutParams.apply { height = 0 }
            }
            return
        }
        scrollPaper.post {
            if (currentStep != 1) return@post
            val content = scrollPaper.getChildAt(0) as? LinearLayout ?: return@post
            if (scrollPaper.height == 0 || content.height == 0) return@post
            // fillViewport stretches the content to at least the
            // viewport height, so sum the visible children (plus
            // margins/padding) for the true natural height.
            var natural = content.paddingTop + content.paddingBottom - spacer.height
            for (i in 0 until content.childCount) {
                val child = content.getChildAt(i)
                if (child.visibility == View.GONE) continue
                val lp = child.layoutParams as? LinearLayout.LayoutParams
                natural += child.height + (lp?.topMargin ?: 0) + (lp?.bottomMargin ?: 0)
            }
            val extra = scrollPaper.height - natural
            val target = (extra / 2).coerceAtLeast(0)
            if (kotlin.math.abs(target - spacer.height) > 2) {
                spacer.layoutParams = spacer.layoutParams.apply { height = target }
            }
        }
    }

    /** 4-item pick strip (Class → Paper Type → Subject → Chapter)
     *  in the common header, plus the Selected Class / Subject chips.
     *  On steps 5-7 every item is done. Chips appear once their pick is
     *  made (Class from step 2, Subject from step 4) and tap back to it. */
    private fun updatePickStrip() {
        if (!::pickStepCircles.isInitialized) return
        for (i in 0..3) {
            val circle = pickStepCircles[i]
            val label = pickStepLabels[i]
            when {
                i < currentStep - 1 -> {
                    circle.text = "✓"
                    if (currentStep == 2) {
                        circle.setBackgroundResource(R.drawable.pg_type_circle_done)
                        circle.setTextColor(Color.parseColor("#1E1433"))
                    } else {
                        circle.setBackgroundResource(R.drawable.pg_jazz_circle_yellow)
                        circle.setTextColor(Color.WHITE)
                    }
                    label.setTextColor(Color.parseColor("#7A7390"))
                    label.setTypeface(null, Typeface.NORMAL)
                }
                i == currentStep - 1 -> {
                    circle.text = "${i + 1}"
                    circle.setBackgroundResource(R.drawable.pg_jazz_circle_dark)
                    circle.setTextColor(Color.WHITE)
                    label.setTextColor(Color.parseColor("#1E1433"))
                    label.setTypeface(null, Typeface.BOLD)
                }
                else -> {
                    circle.text = "${i + 1}"
                    circle.setBackgroundResource(R.drawable.pg_jazz_circle_light)
                    circle.setTextColor(Color.parseColor("#7A7390"))
                    label.setTextColor(Color.parseColor("#7A7390"))
                    label.setTypeface(null, Typeface.NORMAL)
                }
            }
        }
        if (::layoutSelectedClass.isInitialized) {
            layoutSelectedSummary.visibility =
                if (currentStep >= 2) View.VISIBLE else View.GONE
            layoutSelectedClass.visibility =
                if (currentStep >= 2) View.VISIBLE else View.GONE
            layoutSelectedSubject.visibility =
                if (currentStep == 2 || currentStep >= 4) View.VISIBLE else View.GONE
            tvSelectedClass.text = "${classLabels[spinnerClass.selectedItemPosition.coerceIn(0, classLabels.lastIndex)]}  •  Change"
            tvSelectedSubject.text = if (currentStep == 2) {
                "Paper Type  •  " + when (currentType()) {
                    PaperType.MCQS -> "MCQs Test"
                    PaperType.SHORT -> "Short"
                    PaperType.LONG -> "Long"
                    PaperType.COMBINED -> "Mixed"
                    PaperType.BOARD -> "Board Pattern"
                }
            } else "${currentSubject()}  •  Change"
        }
    }

    private fun buildSummary(): String {
        val typeLabel = when (currentType()) {
            PaperType.MCQS -> "MCQs Test"
            PaperType.SHORT -> "Short Questions"
            PaperType.LONG -> "Long Questions"
            PaperType.COMBINED -> "Mixed Paper (MCQs + Short + Long)"
            PaperType.BOARD -> "Board Pattern Paper"
        }
        val classLabel = classLabels[spinnerClass.selectedItemPosition.coerceIn(0, classLabels.lastIndex)]
        val subject = currentSubject()
        val sb = StringBuilder()
        sb.append("Paper Type:  $typeLabel\n")
        sb.append("Class:  $classLabel\n")
        sb.append("Subject:  $subject\n")
        sb.append("School:  ${etSchoolName.text.toString().trim().ifBlank { "AL SAMAD ACADEMY BWP" }}\n")
        if (currentType() == PaperType.BOARD) {
            val sheetNow = classSheets[spinnerClass.selectedItemPosition.coerceIn(0, classSheets.lastIndex)]
            if ((sheetNow == "Class_9th" || sheetNow == "Class_10th") && subject.equals("Computer Science", ignoreCase = true)) {
                sb.append("Total Marks:  50  •  Time:  2 Hours\n")
                sb.append("Structure:  Q.1: 10 MCQs • Q.2–Q.4: Short answers (any 4 of 6 each) • Q.5–Q.7: Long questions (any 2 of 3)\n")
            } else if (sheetNow == "Class_11th" && subject.equals("English", ignoreCase = true)) {
                sb.append("Total Marks:  100  •  Time:  3 Hours\n")
                sb.append("Structure:  Q.1: 20 MCQs • Q.2: Prose shorts (any 7 of 10) • Q.3: Poem shorts (any 5 of 8) • Q.4: Play shorts (any 3 of 5) • Q.5: Letter/Application • Q.6: Story • Q.7: Reference/Punctuation/Pairs • Q.8: Translation\n")
            } else if (sheetNow == "Class_12th" && subject.equals("Physics", ignoreCase = true)) {
                sb.append("Total Marks:  85  •  Time:  3 Hours\n")
                sb.append("Structure:  Q.1: 17 MCQs • Q.2: Shorts Ch 13-15 (any 8 of 12) • Q.3: Shorts Ch 16-18 (any 8 of 12) • Q.4: Shorts Ch 19-21 (any 6 of 9) • Q.5-Q.9: Detailed questions (any 3 of 5)\n")
            } else if (sheetNow == "Class_10th" && subject.equals("Chemistry", ignoreCase = true)) {
                sb.append("Total Marks:  60  •  Time:  2 Hours\n")
                sb.append("Structure:  Q.1: 12 MCQs (one per chapter, Ch 14-24 and 26) • Q.2: Shorts Ch 14-18 (any 5 of 8) • Q.3: Shorts Ch 19-22 (any 5 of 8) • Q.4: Shorts Ch 23-26 (any 5 of 8) • Q.5-Q.7: Detailed questions (any 2 of 3)\n")
            } else if (sheetNow == "Class_9th" && subject.equals("English", ignoreCase = true)) {
                sb.append("Total Marks:  75  •  Time:  2 Hours 30 Minutes\n")
                sb.append("Structure:  Q.1: 19 MCQs (Verbs 5, Spelling 4, Meanings 5, Grammar 5) • Q.2: Shorts (any 4 of 7) • Q.3: Translate into Urdu (any 2 of 3) • Q.4: Poem summary • Q.5: Sentences (any 5 of 8) • Q.6: Letter/Story/Dialogue (any 1 of 3) • Q.7: Comprehension • Q.8: Translate into English (any 5 of 8) • Q.9: Active/Passive (5)\n")
            } else if (((sheetNow == "Class_9th" || sheetNow == "Class_10th") &&
                    (subject.equals("Physics", ignoreCase = true) || subject.equals("Biology", ignoreCase = true))) ||
                (sheetNow == "Class_10th" && subject.equals("Pak Studies", ignoreCase = true)) ||
                (sheetNow == "Class_9th" && subject.equals("Chemistry", ignoreCase = true))
            ) {
                sb.append("Total Marks:  60  •  Time:  2 Hours\n")
                sb.append("Structure:  Q.1: 12 MCQs (spread across chapters) • Q.2–Q.4: Short answers (any 5 of 8 each) • Q.5–Q.7: Detailed questions (any 2 of 3)\n")
            } else {
                sb.append("Total Marks:  75  •  Time:  2 Hours 30 Minutes\n")
                sb.append("Structure:  Q.1: 19 MCQs • Q.2: Short answers (any 5 of 8) • Q.3–Q.8: Board pattern sections\n")
            }
        } else {
            val chapters = when {
                checkAllChapters.isChecked -> "All Chapters / Full Book"
                selectedChapterLabels().isEmpty() -> "None selected"
                else -> selectedChapterLabels().joinToString(", ")
            }
            sb.append("Chapters:  $chapters\n")
            if (isManualMode()) {
                val m = eligibleMcqs().count { it.id in selectedMcqIds }
                val s = eligibleShorts().count { it.id in selectedShortIds }
                val l = eligibleLongs().count { it.id in selectedLongIds }
                sb.append("Selection:  Manual — $m MCQs, $s Short, $l Long selected\n")
            } else {
                val custom = radioCustom.isChecked
                fun cnt(field: EditText, pool: Int): String {
                    if (!custom) return "$pool (all)"
                    val n = field.text.toString().toIntOrNull()
                    return if (n == null || n < 1) "$pool (all)" else "${minOf(n, pool)} of $pool"
                }
                val parts = mutableListOf<String>()
                val t = currentType()
                if (t == PaperType.MCQS || t == PaperType.COMBINED) parts += "${cnt(etCustomCount, eligibleMcqs().size)} MCQs"
                if (t == PaperType.SHORT || t == PaperType.COMBINED) parts += "${cnt(etCountShort, eligibleShorts().size)} Short"
                if (t == PaperType.LONG || t == PaperType.COMBINED) parts += "${cnt(etCountLong, eligibleLongs().size)} Long"
                sb.append("Questions:  ${parts.joinToString(", ")}\n")
                sb.append("Selection Style:  ${if (radioSelectRandom.isChecked) "Random (no repeats)" else "First questions in original order"}\n")
            }
        }
        sb.append("Paper Mode:  ${if (radioSolved.isChecked) "Solved (with answers)" else "Unsolved (no answers)"}\n")
        sb.append("Format:  ${if (radioFormatDocx.isChecked) "MS Word (.docx)" else "PDF"}\n")
        if (currentType() != PaperType.BOARD) {
            sb.append("Order:  ${if (radioRandom.isChecked) "Random (shuffle)" else "Original"}\n")
            sb.append("Title:  ${etTitle.text.toString().trim().ifBlank { "Question Paper" }}\n")
            sb.append("Time Allowed:  ${etTime.text.toString().trim().ifBlank { "30 Minutes" }}")
        }
        return sb.toString()
    }

    // --- Class / subject row pickers ---

    private fun currentSheet(): String =
        classSheets[spinnerClass.selectedItemPosition.coerceIn(0, classSheets.lastIndex)]

    private fun selectedClassDigits(): String =
        currentSheet().filter { it.isDigit() }

    private fun classCountText(digits: String): String {
        val snap = bankSnapshot ?: return "No. of Questions: ..."
        val c = snap.perClass[digits] ?: return "No. of Questions: 0"
        return "No. of Questions: ${QuestionBankStats.formatCount(c.total)}"
    }

    private fun subjectCountText(subject: String): String {
        val snap = bankSnapshot ?: return "No. of Questions: ..."
        val counts = snap.perClassSubject[selectedClassDigits()]?.get(subject)
            ?: return "No. of Questions: 0"
        return "No. of Questions: ${QuestionBankStats.formatCount(counts.total)}"
    }

    // Class + subject rows are plain views in a LinearLayout (NOT a
    // RecyclerView): a RecyclerView with wrap_content inside the wizard's
    // ScrollView only measures the items that fit on screen, so the last
    // subjects (Computer Science / Islamiyat / Tarjuma-tul-Quran) were cut
    // off and unreachable by scrolling, while search still found them.
    // A LinearLayout measures every child, so all rows show and scroll.
    private fun renderClassRows() {
        if (!::layoutClassRows.isInitialized) return
        val selected = spinnerClass.selectedItemPosition
        val rows = classSheets.mapIndexed { i, sheet ->
            val digits = sheet.filter { it.isDigit() }
            ClassRow(
                digits = digits,
                label = "CLASS $digits",
                countText = classCountText(digits),
                selected = i == selected
            )
        }.filter { row ->
            classFilter.isBlank() ||
                row.label.contains(classFilter, ignoreCase = true) ||
                row.digits.contains(classFilter.trim())
        }
        layoutClassRows.removeAllViews()
        val inflater = LayoutInflater.from(this)
        for (row in rows) {
            val view = inflater.inflate(R.layout.item_class_row, layoutClassRows, false)
            view.findViewById<TextView>(R.id.tvRowCircle).text = row.digits.padStart(2, '0')
            view.findViewById<TextView>(R.id.tvRowTitle).text = row.label
            view.findViewById<TextView>(R.id.tvRowCount).text = row.countText
            view.setBackgroundResource(
                if (row.selected) R.drawable.pg_type_card_selected else R.drawable.pg_soft_card
            )
            view.setOnClickListener { onClassRowSelected(row.digits) }
            (view.layoutParams as LinearLayout.LayoutParams).bottomMargin = 24
            layoutClassRows.addView(view)
        }
    }

    private fun renderSubjectRows() {
        if (!::layoutSubjectRows.isInitialized) return
        val selected = currentSubject()
        val subjects = try { subjectsFor(currentSheet()) } catch (e: Exception) { emptyList() }
        val rows = subjects.map { name ->
            SubjectRow(
                name = name,
                countText = subjectCountText(name),
                selected = name.equals(selected, ignoreCase = true)
            )
        }.filter { row ->
            subjectFilter.isBlank() || row.name.contains(subjectFilter, ignoreCase = true)
        }
        layoutSubjectRows.removeAllViews()
        val inflater = LayoutInflater.from(this)
        for (row in rows) {
            val view = inflater.inflate(R.layout.item_subject_row, layoutSubjectRows, false)
            view.findViewById<TextView>(R.id.tvRowCircle).text = "▤"
            view.findViewById<TextView>(R.id.tvRowTitle).text = row.name
            view.findViewById<TextView>(R.id.tvRowCount).text = row.countText
            view.setBackgroundResource(
                if (row.selected) R.drawable.pg_type_card_selected else R.drawable.pg_soft_card
            )
            view.setOnClickListener { onSubjectRowSelected(row.name) }
            (view.layoutParams as LinearLayout.LayoutParams).bottomMargin = 24
            layoutSubjectRows.addView(view)
        }
    }


    /** Step 2 paper-type cards (mockup 2026-12-25): dark cards, light
     *  yellow titles/Select/selected border. Tile counts are the real
     *  per-class totals from the live bank snapshot, never hardcoded.
     *  The hidden radio group stays the state source of truth. */
    private fun renderPaperTypeCards() {
        if (!::layoutTypeCards.isInitialized) return
        val counts = bankSnapshot?.perClass?.get(selectedClassDigits())
        fun n(v: Int?) = if (v == null) "\u2026" else QuestionBankStats.formatCount(v)
        data class TypeCard(
            val radio: RadioButton, val title: String, val right: String,
            val sub: String, val rightSub: String,
            val tiles: List<Pair<String, String>>
        )
        val cards = listOf(
            TypeCard(radioTypeCombined, "Mixed Paper", "MCQs + Short + Long",
                "Complete test paper", "All chapters",
                listOf(n(counts?.mcqs) to "MCQS", n(counts?.shorts) to "SHORT", n(counts?.longs) to "LONG")),
            TypeCard(radioTypeMcqs, "MCQs Test", "Objective only",
                "Multiple choice questions", "With answer key",
                listOf(n(counts?.mcqs) to "MCQS", "1" to "MARK EACH", "Key" to "INCLUDED")),
            TypeCard(radioTypeShort, "Short Questions", "Short answers",
                "Short answer format", "2 marks each",
                listOf(n(counts?.shorts) to "SHORT", "2" to "MARKS EACH", "Key" to "OPTIONAL")),
            TypeCard(radioTypeLong, "Long Questions", "Detailed answers",
                "Detailed answer format", "5 marks each",
                listOf(n(counts?.longs) to "LONG", "5" to "MARKS EACH", "Key" to "OPTIONAL")),
            TypeCard(radioTypeBoard, "Board Pattern", "Full book",
                "Board paper structure", "Fixed pattern",
                listOf("Full" to "BOOK", "Fixed" to "PATTERN", "PDF" to "FORMAT"))
        )
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        fun text(t: String, size: Float, color: String, bold: Boolean = false) =
            TextView(this).apply {
                text = t; textSize = size
                setTextColor(Color.parseColor(color))
                if (bold) setTypeface(null, Typeface.BOLD)
            }
        layoutTypeCards.removeAllViews()
        for (card in cards) {
            val selected = card.radio.isChecked
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(
                    if (selected) R.drawable.pg_type_card_selected else R.drawable.pg_soft_card
                )
                setPadding(px(14), px(12), px(14), px(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = px(12) }
                setOnClickListener { card.radio.isChecked = true }
            }
            val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row1.addView(text(card.title, 16f, "#F2D06B", true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row1.addView(text(card.right, 13f, "#FFFFFF", true))
            box.addView(row1)
            val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row2.addView(text(card.sub, 11.5f, "#D8D2EA"),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row2.addView(text(card.rightSub, 11f, "#C9C2DC"))
            box.addView(row2)
            val tileRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = px(10) }
            }
            card.tiles.forEachIndexed { i, (value, label) ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.pg_soft_tile)
                    setPadding(px(10), px(8), px(10), px(8))
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { if (i > 0) marginStart = px(8) }
                }
                tile.addView(text(value, 15f, "#FFFFFF", true))
                tile.addView(text(label, 9f, "#C9C2DC"))
                tileRow.addView(tile)
            }
            box.addView(tileRow)
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = px(10) }
            }
            fun pill(t: String, bg: Int, color: String, bold: Boolean) = text(t, 12.5f, color, bold).apply {
                setBackgroundResource(bg)
                setPadding(px(22), px(7), px(22), px(7))
                setOnClickListener { card.radio.isChecked = true }
            }
            btnRow.addView(pill("View", R.drawable.pg_jazz_pill_white, "#1E1433", false))
            val selectPill = pill(
                if (selected) "Selected" else "Select",
                R.drawable.pg_type_pill_yellow, "#1E1433", true
            )
            selectPill.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = px(8) }
            btnRow.addView(selectPill)
            box.addView(btnRow)
            layoutTypeCards.addView(box)
        }
    }

    private fun showClassStage() {
        renderClassRows()
        showStep(1)
    }

    private fun showSubjectStage() {
        renderSubjectRows()
        showStep(3)
    }

    private fun showChapterStage() {
        // Always reload for the CURRENT class+subject. The spinner
        // listeners don't reliably fire when the wizard rows set the
        // selection (setting the same position fires no event), which
        // left Step 4 showing the stale first-load list (Class 9
        // English: 712 MCQs / 332 Short / 212 Long) for a Class 10
        // Urdu pick (real: 367 / 472 / 138). loadData() clears the
        // stale list, shows Loading, then rebuilds it fresh.
        // Guard: never open Step 4 with a subject that does not belong
        // to the selected class. A stale pick (e.g. Statistics, which the
        // selected class does not have) used to survive a class change and
        // load 0 questions — "No questions found" — after the teacher
        // had tapped Pak Studies. Fall back to the class's first subject.
        val subjects = subjectsFor(currentSheet())
        if (subjects.none { it.equals(selectedSubject, ignoreCase = true) }) {
            selectedSubject = subjects.firstOrNull().orEmpty()
            val idx = subjects.indexOfFirst { it.equals(selectedSubject, ignoreCase = true) }
            if (idx >= 0 && spinnerSubject.selectedItemPosition != idx) spinnerSubject.setSelection(idx)
        }
        loadData()
        showStep(4)
    }

    private fun onClassRowSelected(digits: String) {
        val pos = classSheets.indexOfFirst { it.filter { c -> c.isDigit() } == digits }
        if (pos >= 0) spinnerClass.setSelection(pos) // listener rebuilds subjects
        renderClassRows()
        // Class picked — the next step is Paper Type (step 2).
        showStep(2)
    }

    private fun onSubjectRowSelected(name: String) {
        val subjects = subjectsFor(currentSheet())
        val idx = subjects.indexOfFirst { it.equals(name, ignoreCase = true) }
        if (idx < 0) {
            // The tapped row is not a subject of this class — do not open
            // Step 4 with the previous (stale) subject.
            Toast.makeText(this, "That subject is not in Class ${selectedClassDigits()}.", Toast.LENGTH_SHORT).show()
            return
        }
        // Set the explicit pick FIRST: setSelection() only applies on the
        // next layout pass, so loadData() below must not read the Spinner.
        selectedSubject = subjects[idx]
        if (spinnerSubject.selectedItemPosition != idx) spinnerSubject.setSelection(idx) // listener reloads data
        renderSubjectRows()
        showChapterStage()
    }

    /**
     * Saves a generated paper to My Papers (Firestore teacher_papers) so it
     * shows in the Papers tab and counts toward the dashboard totals.
     * Silent on failure — a paper must never fail to generate because
     * saving the record failed (e.g. offline).
     */
    private fun recordGeneratedPaper(
        file: File,
        classLabel: String,
        subject: String,
        chaptersLabel: String,
        totalMarks: Int,
        mcqCount: Int,
        shortCount: Int,
        longCount: Int,
        paperTypeLabel: String
    ) {
        val paper = SavedPaper(
            classLabel = classLabel,
            subject = subject,
            chaptersLabel = chaptersLabel,
            totalMarks = totalMarks,
            mcqCount = mcqCount,
            shortCount = shortCount,
            longCount = longCount,
            totalQuestions = mcqCount + shortCount + longCount,
            paperType = paperTypeLabel,
            format = if (isDocx()) "Word" else "PDF",
            solved = radioSolved.isChecked,
            fileName = file.name,
            board = TextbookBoard.getBoard(this)
        )
        TeacherRepository.saveGeneratedPaper(paper, onOk = { }, onErr = { })
    }

    private fun currentType(): PaperType = when {
        radioTypeBoard.isChecked -> PaperType.BOARD
        radioTypeShort.isChecked -> PaperType.SHORT
        radioTypeLong.isChecked -> PaperType.LONG
        radioTypeCombined.isChecked -> PaperType.COMBINED
        else -> PaperType.MCQS
    }

    /** Board Pattern mode hides the chapter / selection-mode / order blocks —
     *  the full BISE structure is fixed. Supported: Class 10 English,
     *  Class 11 English, Class 12 Physics, Class 10 Chemistry and Class 9 Computer Science. */
    private fun applyBoardVisibility() {
        if (!::tvBoardInfo.isInitialized) return
        val board = currentType() == PaperType.BOARD
        tvBoardInfo.visibility = if (board) View.VISIBLE else View.GONE
        if (board) tvBoardInfo.text = boardInfoText()
        layoutModeSection.visibility = if (board) View.GONE else View.VISIBLE
        layoutOrderSection.visibility = if (board) View.GONE else View.VISIBLE
        // Chapters visibility is driven by the wizard step — if the
        // teacher is sitting on a step Board Pattern skips, move them on.
        if (board && currentStep == 4) showStep(5)
        else updatePickStrip()
    }

    private fun subjectsFor(sheet: String): List<String> = when (sheet) {
        "Class_9th", "Class_11th" -> listOf(
            "English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology",
            "Computer Science", "Islamiyat", "Tarjuma-tul-Quran"
        )

        // Class 12th: Statistics is a Science-group subject with a full
        // question bank (783 rows) — it must appear in the Paper Generator.
        "Class_12th" -> listOf(
            "English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology",
            "Computer Science", "Statistics", "Pak Studies", "Tarjuma-tul-Quran"
        )

        // Class 10th (else): Islamiyat has a full sheet bank (302 MCQ /
        // 143 Short / 39 Long) and belongs in the list. General
        // Science-10 is deliberately absent — decision still pending.
        else -> listOf(
            "English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology",
            "Computer Science", "Islamiyat", "Pak Studies", "Tarjuma-tul-Quran"
        )
    }

    private fun rebuildSubjects(incomingSubject: String) {
        val sheet = classSheets[spinnerClass.selectedItemPosition.coerceIn(0, classSheets.lastIndex)]
        val subjects = subjectsFor(sheet)
        spinnerSubject.adapter = ArrayAdapter(this, R.layout.spinner_item_selected, subjects).apply { setDropDownViewResource(R.layout.spinner_item_dropdown) }
        val idx = subjects.indexOfFirst { it.equals(incomingSubject, ignoreCase = true) }
        // Always land on a real subject of THIS class. setAdapter() resets
        // the position only implicitly, and a stale pick from the previous
        // class (e.g. Statistics, which Class 10th does not have) could
        // otherwise survive into the next load. Set the explicit pick here
        // so currentSubject() is correct even before the layout pass.
        val pick = if (idx >= 0) idx else 0
        selectedSubject = subjects.getOrNull(pick).orEmpty()
        if (spinnerSubject.selectedItemPosition != pick) spinnerSubject.setSelection(pick)
    }

    /** English writing sections (essays, paragraphs, letters, applications,
     *  stories) have no rows in the sheet - they are built from the board
     *  pattern content packs and offered as selectable "Writing:" chapters
     *  of long questions in the custom / mixed paper modes. */
    private fun englishWritingQuestions(sheet: String): List<WrittenQuestion> {
        val out = mutableListOf<WrittenQuestion>()
        fun add(idBase: Int, classNum: String, chapter: String, questions: List<String>) {
            questions.forEachIndexed { i, q ->
                if (q.isNotBlank()) out += WrittenQuestion(
                    id = -(idBase + i), classNum = classNum, subject = "English",
                    chapterNumber = "", chapterName = chapter,
                    question = q, answer = "", marks = ""
                )
            }
        }
        try {
            if (sheet == "Class_10th") {
                val pack = BoardPatternPack.load(applicationContext)
                if (pack != null) {
                    add(1000, "10th", "Writing: Essays",
                        pack.essayTopics.map { "Write an essay of 150-200 words on the topic: \"" + it + "\"" })
                    add(2000, "10th", "Writing: Paragraphs",
                        pack.paragraphTopics.map { "Write a paragraph of 100-150 words on the topic: \"" + it + "\"" } +
                            pack.tenSentenceTopics.map { "Write ten sentences on the topic: \"" + it + "\"" })
                    add(7000, "10th", "Writing: Translation (English to Urdu)",
                        pack.q3Paragraphs.map { "Translate the following paragraph into Urdu:\n" + it.text })
                    add(8000, "10th", "Writing: Translation (Urdu to English)",
                        pack.q8Paragraphs.map { "Translate the following paragraph into English:\n" + it.urdu })
                    add(9000, "10th", "Writing: Poem Summary",
                        pack.summaryPoems.map { "Write the summary of the poem: \"" + it + "\"." })
                    add(10000, "10th", "Writing: Paraphrase",
                        pack.paraphraseSets.map { "Paraphrase the following lines into simple English:\n" + it.lines })
                    add(11000, "10th", "Writing: Pair of Words",
                        pack.pairs.map { "Use the following pair of words in your own meaningful sentences: \"" + it.first + "\" and \"" + it.second + "\"." })
                }
            } else if (sheet == "Class_11th") {
                val pack = BoardPatternPack.loadEnglish11(applicationContext)
                if (pack != null) {
                    add(3000, "11th", "Writing: Letters", pack.letters)
                    add(4000, "11th", "Writing: Applications", pack.applications)
                    add(5000, "11th", "Writing: Stories",
                        pack.stories.map { "Write a story on the topic: \"" + it + "\"" })
                    add(6000, "11th", "Writing: Essays",
                        pack.essayTopics.map { "Write an essay on the topic: \"" + it + "\"" })
                }
            }
        } catch (e: Exception) { /* content packs are best-effort */ }
        return out
    }

    /**
     * Removes a leading textbook source label from a question text, so a paper shows only the
     * question itself with the paper's own numbering. Covered shapes (case-insensitive):
     * "Exercise 12.1 Q1(iv):", "Review Exercise 12 Q1(iv):", "Review Exercise Q1(iv):" (no
     * number), "Exercise Review 1 Q2(i):", "Exercise Review 4 QR2(i):", "Exercise Review
     * Exercise 2 Q2(i):", "Exercise 3.3 (banner ...) Q2(iii):" (a note between number and Q),
     * "Exercise 2.1 Q(iv):" (Q without a number), multi-part "Q2(a)(i):", and bare
     * "Exercise:". The loop re-strips if a label was doubled in the sheet. Parentheses
     * after Q are consumed only when they are part markers (roman numerals or a single
     * letter), so question content such as "(a + b) + c = ..." is never eaten, and anything
     * that is not this exact label shape (e.g. "Exercise..... man happy…") is left untouched.
     */
    private val bookLabelRegex =
        Regex("""^\s*(?:Review\s+)?Exercise(?:\s+Review)?(?:\s+Exercise)?(?:\s+Bab\s+[\d.]+\s*[A-Za-z]?\d*|\s*[\d.]*(?:\s+Section\s+[IVXivx]+)?)\s*(?:\([^)]*\)\s*)?Q\s*\.?\s*R?\s*\d*\s*(?:\((?:[ivxlcdm]+|[a-z])\)\s*)*[:.\-]?\s*""", RegexOption.IGNORE_CASE)
    private val bareExerciseRegex =
        Regex("""^\s*Exercise\s*:\s*""", RegexOption.IGNORE_CASE)

    /** Set-theory symbols typed as letters in the sheet ("A n B", "G u H",
     *  "empty set") must print as maths: A ∩ B, G ∪ H, ∅. Only single
     *  capital set names are touched, so ordinary English is safe. */
    private fun mathsSymbols(s: String): String = s
        .replace(Regex("""\b([A-Z]'?)\s+n\s+([A-Z]'?)(?=[\s:;,.)}\](]|$)"""), "$1 ∩ $2")
        .replace(Regex("""\b([A-Z]'?)\s+u\s+([A-Z]'?)(?=[\s:;,.)}\](]|$)"""), "$1 ∪ $2")
        .replace(Regex("""\{empty set\}""", RegexOption.IGNORE_CASE), "{∅}")
        .replace(Regex("""\bempty set\b""", RegexOption.IGNORE_CASE), "∅")

    private fun cleanPaperText(text: String): String {
        var s = text
        for (i in 0 until 3) {
            val t = bookLabelRegex.replaceFirst(s, "")
            val t2 = if (t == s) bareExerciseRegex.replaceFirst(s, "") else t
            if (t2 == s) break
            s = t2
        }
        return s.replace(
            // Urdu grammar books prefix every question with "سوال نمبر N:" — a paper
            // must show only its own numbering, never the book's.
            Regex("""^\s*سوال\s*(نمبر)?\s*[0-9۰-۹]+\s*[:۔.\-]?\s*"""),
            ""
        ).replace(
            Regex("""^\s*Question\s+\d+\s*[:.\-]?\s*""", RegexOption.IGNORE_CASE),
            ""
        ).replace(
            // Bare book numbering left in the stem ("6: Find...", "1. A train...")
            // — the paper prints its own (i)/(ii) numbering.
            Regex("""^\s*\d{1,3}\s*[:.)]\s+"""),
            ""
        ).let { mathsSymbols(it) }.trim()
    }

    private fun writtenMatches(q: WrittenQuestion, sheet: String, subject: String): Boolean {
        val classOk = q.classNum.filter { it.isDigit() } == sheet.filter { it.isDigit() }
        return classOk && subjectsMatch(q.subject, subject)
    }

    private fun loadData() {
        val sheet = classSheets[spinnerClass.selectedItemPosition.coerceIn(0, classSheets.lastIndex)]
        // Read the explicit pick, not the Spinner: setSelection() applies
        // on the next layout pass, so selectedItem can still hold the
        // previous subject right after a row tap (see selectedSubject).
        val subject = currentSubject()
        if (subject.isBlank()) return
        val type = currentType()
        loadJob?.cancel()
        // Only the newest load may build the list (see loadGeneration).
        val gen = ++loadGeneration
        loading = true
        progress.visibility = View.VISIBLE
        tvChapterStatus.text = "Loading questions..."
        val prevChecked = chapterChecks.filter { it.isChecked }.map { it.tag as String }.toSet()
        chapterChecks.clear()
        sectionChecks.clear()
        groupChecks.clear()
        loadJob = scope.launch {
            // Parallel, not sequential: the three gviz downloads used to run
            // one after another — Class 10th ~3.4 s + Shorts ~2.4 s + Longs
            // ~2.6 s of downloads alone (measured 2026-11-18), before any
            // parsing, so opening took 10–12 s on mobile data. Fetched
            // together they cost only the slowest single download (~3 s),
            // and the repository caches below make a reopen instant.
            val needsMcq = type == PaperType.MCQS || type == PaperType.COMBINED || type == PaperType.BOARD
            val needsShort = (type == PaperType.SHORT || type == PaperType.COMBINED || type == PaperType.BOARD) && shortRaw.isEmpty()
            val needsLong = (type == PaperType.LONG || type == PaperType.COMBINED || type == PaperType.BOARD) && longRaw.isEmpty()
            // Explicit Deferred types: without them kotlinc infers the
            // `if … else null` as Nothing? and the build fails (v140 CI run
            // 44364732049: "Type mismatch: inferred type is
            // Deferred<List<Question>> but Nothing? was expected").
            val mcqDeferred: Deferred<List<Question>>? = if (needsMcq) async {
                try {
                    quizRepository.fetchQuestions(sheet, applicationContext)
                } catch (e: Exception) {
                    emptyList()
                }
            } else null
            val shortDeferred: Deferred<List<WrittenQuestion>>? = if (needsShort) async {
                try {
                    paperRepository.fetchWritten(PaperRepository.TAB_SHORTS)
                } catch (e: Exception) {
                    emptyList()
                }
            } else null
            val longDeferred: Deferred<List<WrittenQuestion>>? = if (needsLong) async {
                try {
                    paperRepository.fetchWritten(PaperRepository.TAB_LONGS)
                } catch (e: Exception) {
                    emptyList()
                }
            } else null
            if (needsMcq) {
                mcqAll = (mcqDeferred?.await() ?: emptyList())
                    .filter { subjectsMatch(it.subject, subject) }
            }
            if (needsShort) {
                shortRaw = shortDeferred?.await() ?: emptyList()
                shortTabLoaded = true
            }
            if (needsLong) {
                longRaw = longDeferred?.await() ?: emptyList()
                longTabLoaded = true
            }
            shortAll = shortRaw.filter { writtenMatches(it, sheet, subject) }
            longAll = longRaw.filter { writtenMatches(it, sheet, subject) }
            if (type != PaperType.BOARD && subject.equals("English", ignoreCase = true)) {
                longAll = longAll + englishWritingQuestions(sheet)
            }
            // Strip textbook source labels from all pools so every paper (manual + board) shows clean questions.
            mcqAll = mcqAll.map { it.copy(questionText = cleanPaperText(it.questionText)) }
            shortAll = shortAll.map { it.copy(question = cleanPaperText(it.question), answer = mathsSymbols(it.answer)) }
            longAll = longAll.map { it.copy(question = cleanPaperText(it.question), answer = mathsSymbols(it.answer)) }

            // Stale-load guard: if a newer loadData() started while this
            // one was fetching, this job must NOT build the list — the
            // newer job owns the UI now. Without this, two overlapping
            // loads each appended their own copy and the section headers
            // (Textbook Chapters / Sabaq) showed twice.
            if (gen != loadGeneration) return@launch
            // Only the newest generation clears + rebuilds the list, so
            // the chapter list is built exactly once per selection.
            layoutChapters.removeAllViews()

            val labels = sortedSetOf(
                compareBy<String>({ chapterNumber(it) ?: Int.MAX_VALUE }, { it.lowercase() })
            )
            if (type == PaperType.MCQS || type == PaperType.COMBINED || type == PaperType.BOARD) labels += mcqAll.map { it.chapter }
            if (type == PaperType.SHORT || type == PaperType.COMBINED || type == PaperType.BOARD) labels += shortAll.map { it.chapterLabel }
            if (type == PaperType.LONG || type == PaperType.COMBINED) labels += longAll.map { it.chapterLabel }
            // Drop any absurdly long label (malformed feed mega-row, v156) so
            // it can never render as a giant chapter card.
            chapterNames = labels.filter { it.length <= 200 }

            // Selection rows mirror the printed book: Urdu buckets group under
            // portion headers (حصہ غزل / حصہ نظم / اسباق / Grammar), Islamiyat under
            // ابواب, English splits Chapters vs Grammar & Writing, and Physics /
            // Chemistry chapters split into Theory / Numericals rows — so the
            // per-portion numbering restarts never look like duplicate chapters.
            val splitNums = PaperSections.splitsNumericals(subject) &&
                type != PaperType.MCQS && type != PaperType.BOARD
            val rowTags = mutableListOf<String>()
            for (ch in chapterNames) {
                if (splitNums) {
                    val tCount = countForChapter("$ch|THEORY", type)
                    val nCount = countForChapter("$ch|NUM", type)
                    if (tCount > 0) rowTags += "$ch|THEORY"
                    if (nCount > 0) rowTags += "$ch|NUM"
                    if (tCount == 0 && nCount == 0) rowTags += ch
                } else rowTags += ch
            }
            val sections = PaperSections.sectionsFor(subject)
            fun sectionOf(tag: String): String? {
                if (sections.isEmpty()) return null
                val name = PaperSections.nameOf(tag.substringBefore("|"))
                return when {
                    subject.equals("Urdu", ignoreCase = true) -> PaperSections.urduPortion(name)
                    subject.equals("English", ignoreCase = true) -> PaperSections.englishSection(name)
                    else -> sections.first()
                }
            }
            fun displayNameFor(tag: String): String {
                val base = tag.substringBefore("|")
                val name = PaperSections.nameOf(base)
                val kind = when {
                    tag.endsWith("|NUM") -> "Numericals"
                    tag.endsWith("|THEORY") -> "Theory"
                    else -> null
                }
                val main = when {
                    subject.equals("Urdu", ignoreCase = true) ->
                        PaperSections.urduRowPrefix(PaperSections.urduPortion(name)) + ": " + name
                    subject.equals("Islamiyat", ignoreCase = true) ->
                        "باب " + (chapterNumber(base) ?: "") + ": " + name
                    else -> base
                }
                return main + (kind?.let { " \u2014 $it" } ?: "")
            }
            val orderedTags = if (sections.isEmpty()) rowTags
                else sections.flatMap { sec -> rowTags.filter { sectionOf(it) == sec } } +
                    rowTags.filter { sectionOf(it) !in sections }
            // Collapsible selection: every section gets an arrow toggle row
            // (arrow collapses/expands only, it never changes selection) plus a
            // parent checkbox that selects/deselects all its children, with a
            // real question-count badge on the header. English Grammar &
            // Composition additionally splits into Objective / Subjective
            // sub-groups, each collapsible with its own parent checkbox.
            // Generation still reads chapterChecks only, so collapsing a
            // section never drops its (hidden) selections.
            var currentSection: String? = null
            var currentGroupKey: String? = null
            val sectionChildren = mutableMapOf<String, MutableList<CheckBox>>()
            val sectionHeaders = mutableMapOf<String, CheckBox>()
            val sectionGroups = mutableMapOf<String, MutableList<CheckBox>>()
            val groupChildren = mutableMapOf<String, MutableList<CheckBox>>()
            val sectionContainers = mutableMapOf<String, LinearLayout>()
            val groupContainers = mutableMapOf<String, LinearLayout>()
            val groupHeaders = mutableMapOf<String, CheckBox>()
            fun collapsibleRow(
                container: LinearLayout,
                box: CheckBox
            ): TextView {
                val arrow = TextView(this@PaperGeneratorActivity).apply {
                    text = "\u25BC"
                    textSize = 14f
                    setTextColor(Color.parseColor("#1E1433"))
                    setPadding(8, 8, 8, 8)
                    setOnClickListener {
                        val expanded = container.visibility == View.VISIBLE
                        container.visibility = if (expanded) View.GONE else View.VISIBLE
                        text = if (expanded) "\u25B6" else "\u25BC"
                    }
                }
                LinearLayout(this@PaperGeneratorActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    addView(arrow)
                    addView(box)
                }.also { layoutChapters.addView(it) }
                return arrow
            }
            for (tag in orderedTags) {
                val sec = sectionOf(tag)
                var target: LinearLayout? = null
                var childPadding = 0
                if (sections.isNotEmpty() && sec != null) {
                    if (sec != currentSection) {
                        currentSection = sec
                        currentGroupKey = null
                        val secTotal = orderedTags.filter { sectionOf(it) == sec }
                            .sumOf { countForChapter(it, type) }
                        val container = LinearLayout(this@PaperGeneratorActivity).apply {
                            orientation = LinearLayout.VERTICAL
                        }
                        val header = CheckBox(this@PaperGeneratorActivity).apply {
                            text = "$sec  ($secTotal questions)"
                            textSize = 14f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor("#1F2937"))
                            buttonTintList = selectColors()
                            isEnabled = !checkAllChapters.isChecked
                            setOnCheckedChangeListener { btn, checked ->
                                if (btn.isPressed) {
                                    sectionChildren[sec]?.forEach { it.isChecked = checked }
                                    sectionGroups[sec]?.forEach { it.isChecked = checked }
                                    renderQuestions()
                                }
                            }
                        }
                        sectionChecks += header
                        sectionHeaders[sec] = header
                        collapsibleRow(container, header)
                        layoutChapters.addView(container)
                        sectionContainers[sec] = container
                    }
                    target = sectionContainers[sec]
                    childPadding = 56
                    // English Grammar & Composition sub-groups.
                    if (subject.equals("English", ignoreCase = true) &&
                        sec == PaperSections.WRITING
                    ) {
                        val grp = PaperSections.englishGrammarGroup(
                            PaperSections.nameOf(tag.substringBefore("|"))
                        )
                        val groupKey = "$sec|$grp"
                        if (groupKey != currentGroupKey) {
                            currentGroupKey = groupKey
                            val grpTotal = orderedTags.filter {
                                sectionOf(it) == sec &&
                                    PaperSections.englishGrammarGroup(
                                        PaperSections.nameOf(it.substringBefore("|"))
                                    ) == grp
                            }.sumOf { countForChapter(it, type) }
                            val gContainer = LinearLayout(this@PaperGeneratorActivity).apply {
                                orientation = LinearLayout.VERTICAL
                            }
                            val gHeader = CheckBox(this@PaperGeneratorActivity).apply {
                                text = "$grp  ($grpTotal questions)"
                                textSize = 13.5f
                                setTypeface(null, Typeface.BOLD)
                                setTextColor(Color.parseColor("#1E1433"))
                                buttonTintList = selectColors()
                                isEnabled = !checkAllChapters.isChecked
                                setOnCheckedChangeListener { btn, checked ->
                                    if (btn.isPressed) {
                                        groupChildren[groupKey]?.forEach { it.isChecked = checked }
                                        renderQuestions()
                                    }
                                }
                            }
                            groupChecks += gHeader
                            groupHeaders[groupKey] = gHeader
                            sectionGroups.getOrPut(sec) { mutableListOf() } += gHeader
                            // Group header row is indented inside its section.
                            LinearLayout(this@PaperGeneratorActivity).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = android.view.Gravity.CENTER_VERTICAL
                                setPadding(56, 0, 0, 0)
                                val gArrow = TextView(this@PaperGeneratorActivity).apply {
                                    text = "\u25BC"
                                    textSize = 13f
                                    setTextColor(Color.parseColor("#1E1433"))
                                    setPadding(8, 8, 8, 8)
                                    setOnClickListener {
                                        val expanded = gContainer.visibility == View.VISIBLE
                                        gContainer.visibility =
                                            if (expanded) View.GONE else View.VISIBLE
                                        text = if (expanded) "\u25B6" else "\u25BC"
                                    }
                                }
                                addView(gArrow)
                                addView(gHeader)
                            }.also { sectionContainers[sec]?.addView(it) }
                            sectionContainers[sec]?.addView(gContainer)
                            groupContainers[groupKey] = gContainer
                        }
                        target = groupContainers[groupKey]
                        childPadding = 112
                    } else {
                        currentGroupKey = null
                    }
                }
                // Leaf chapter row = SMALL CARD (reference template): compact
                // card, chapter name + live MCQs / Short / Long chips, checkbox
                // on the right. The card's CheckBox is the real selection
                // control — it goes into chapterChecks with the chapter tag,
                // so generation, Select All and section parents are unchanged.
                val card = layoutInflater.inflate(
                    R.layout.item_chapter_small, target ?: layoutChapters, false
                )
                val tvChName = card.findViewById<TextView>(R.id.tvChapterNameSmall)
                val chipMcq = card.findViewById<TextView>(R.id.chipMcqSmall)
                val chipShort = card.findViewById<TextView>(R.id.chipShortSmall)
                val chipLong = card.findViewById<TextView>(R.id.chipLongSmall)
                val cb = card.findViewById<CheckBox>(R.id.checkChapterSmall)
                tvChName.text = displayNameFor(tag)
                val (nMcq, nShort, nLong) = countsForChapter(tag, type)
                chipMcq.text = "MCQs $nMcq"
                chipShort.text = "Short $nShort"
                chipLong.text = "Long $nLong"
                chipMcq.visibility = if (nMcq > 0) View.VISIBLE else View.GONE
                chipShort.visibility = if (nShort > 0) View.VISIBLE else View.GONE
                chipLong.visibility = if (nLong > 0) View.VISIBLE else View.GONE
                cb.apply {
                    this.tag = tag
                    buttonTintList = selectColors()
                    isChecked = prevChecked.contains(tag)
                    isEnabled = !checkAllChapters.isChecked
                    setOnCheckedChangeListener { _, _ -> renderQuestions() }
                }
                card.setOnClickListener { cb.isChecked = !cb.isChecked }
                val cardLp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                cardLp.setMargins(
                    childPadding,
                    0,
                    0,
                    (8 * resources.displayMetrics.density).toInt()
                )
                card.layoutParams = cardLp
                chapterChecks += cb
                if (sec != null) sectionChildren.getOrPut(sec) { mutableListOf() } += cb
                if (currentGroupKey != null) {
                    groupChildren.getOrPut(currentGroupKey!!) { mutableListOf() } += cb
                }
                (target ?: layoutChapters).addView(card)
            }
            // Parent boxes reflect a fully-restored selection (programmatic
            // sets do not re-fire the isPressed-guarded listeners above).
            for ((sec, header) in sectionHeaders) {
                val kids = sectionChildren[sec]
                if (!kids.isNullOrEmpty() && kids.all { it.isChecked }) header.isChecked = true
            }
            for ((key, header) in groupHeaders) {
                val kids = groupChildren[key]
                if (!kids.isNullOrEmpty() && kids.all { it.isChecked }) header.isChecked = true
            }
            // The chapter list's section headers read these: section ->
            // its chapter tags, and the section header boxes, so a portion
            // toggle stays in step with the chapter list.
            sectionChapterTags = sections.associateWith { sec ->
                orderedTags.filter { sectionOf(it) == sec }
            }
            sectionHeaderBoxes = sectionHeaders.toMap()
            tvChapterStatus.text = statusText(type)
            tvBoardInfo.text = boardInfoText()
            progress.visibility = View.GONE
            loading = false
            updateCountFieldsEnabled()
            renderQuestions()
        }
    }

    /** Board Pattern info line for the CURRENTLY selected class + subject only. */
    private fun boardInfoText(): String {
        val sheet = classSheets[spinnerClass.selectedItemPosition.coerceIn(0, classSheets.lastIndex)]
        val subject = currentSubject()
        return when {
            sheet == "Class_10th" && subject.equals("English", ignoreCase = true) ->
                "Board Pattern - Class 10 English (75 Marks, 2 Hours 30 Minutes)\n" +
                    "Q.1: 19 MCQs  -  Q.2: Short answers (any 5 of 8)\n" +
                    "Q.3: Paragraph translation / simple English  -  Q.4: Poem summary / paraphrase\n" +
                    "Q.5: Essay or Paragraph  -  Q.6: Direct to Indirect (any 5 of 8)\n" +
                    "Q.7: Pair of Words (any 5 of 8)  -  Q.8: Urdu paragraph translation / ten sentences"
            sheet == "Class_10th" && subject.equals("Chemistry", ignoreCase = true) ->
                "Board Pattern - Class 10 Chemistry (60 Marks, 2 Hours)\n" +
                    "Q.1: 12 MCQs (one per chapter, Ch 14-24 and 26)\n" +
                    "Q.2: Shorts Ch 14-18 (any 5 of 8)  -  Q.3: Shorts Ch 19-22 (any 5 of 8)\n" +
                    "Q.4: Shorts Ch 23-26 (any 5 of 8)  -  Q.5-Q.7: Detailed questions (any 2 of 3)"
            sheet == "Class_10th" && subject.contains("Tarjuma", ignoreCase = true) ->
                "Board Pattern - Class 10 Tarjuma-tul-Quran (50 Marks)\n" +
                    "Q.1: 10 MCQs  -  Q.2: Short answers (any 5 of 8)\n" +
                    "Q.3: Word meanings (any 5 of 8)  -  Q.4: Ayat translation (any 3 of 5)\n" +
                    "Q.5: Detailed question (any 1 of 2)"
            sheet == "Class_11th" && subject.equals("English", ignoreCase = true) ->
                "Board Pattern - Class 11 English (100 Marks, 3 Hours)\n" +
                    "Q.1: 20 MCQs  -  Q.2: Prose shorts (any 7 of 10)  -  Q.3: Poem shorts (any 5 of 8)\n" +
                    "Q.4: Play shorts (any 3 of 5)  -  Q.5: Letter or Application  -  Q.6: Story\n" +
                    "Q.7: Reference / Punctuation / Pairs  -  Q.8: Translation into Urdu"
            sheet == "Class_12th" && subject.equals("Physics", ignoreCase = true) ->
                "Board Pattern - Class 12 Physics (85 Marks, 3 Hours)\n" +
                    "Q.1: 17 MCQs  -  Q.2: Shorts Ch 13-15 (any 8 of 12)  -  Q.3: Shorts Ch 16-18 (any 8 of 12)\n" +
                    "Q.4: Shorts Ch 19-21 (any 6 of 9)  -  Q.5-Q.9: Detailed questions (any 3 of 5)"
            sheet == "Class_10th" && (subject.equals("Mathematics", ignoreCase = true) || subject.equals("Math", ignoreCase = true)) ->
                "Board Pattern - Class 10 Mathematics (75 Marks, 2 Hours 30 Minutes)\n" +
                    "Objective (20 Min, 15 Marks): Q.1: 15 MCQs (1 each from Chapters 1-8 and 10, 2 each from Chapters 9, 11, 12)\n" +
                    "Subjective (2:10 Hours, 60 Marks): Q.2: Shorts Ch 1-4 (any 6 of 9)  -  Q.3: Shorts Ch 5-8 (any 6 of 9)\n" +
                    "Q.4: Shorts Ch 9-12 (any 6 of 9)  -  Part-II: Q.5 (Ch 1+2), Q.6 (Ch 3+4), Q.7 (Ch 5+7) - any 2\n" +
                    "Part-III: Q.8 (Ch 6 + 8/11), Q.9 (Ch 10 + 9/12) - any 1"
            (sheet == "Class_9th" || sheet == "Class_10th") && subject.equals("Urdu", ignoreCase = true) ->
                "Board Pattern - Urdu (75 Marks, 2 Hours 10 Minutes) \u2014 in exact board paper order\n" +
                    "Q.1: 15 MCQs  -  Q.2: Ashaar tashreeh, Nazm 3 + Ghazal 2 (10)\n" +
                    "Q.3: Ibarat tashreeh (10)  -  Q.4: Short answers (any 5 of 8)\n" +
                    "Q.5: Khulasa (any 1 of 2)  -  Q.6: Markazi Khayal (5)\n" +
                    "Q.7: Khat / Darkhwast (10)  -  Q.8: Kahani / Mukalma (5)  -  Q.9: Muhawaray (5)"
            sheet == "Class_9th" && subject.equals("Computer Science", ignoreCase = true) ->
                "Board Pattern - Class 9 Computer Science (50 Marks, 2 Hours)\n" +
                    "Q.1: 10 MCQs  -  Q.2-Q.4: Short answers (any 4 of 6 each)\n" +
                    "Q.5-Q.7: Long questions (any 2 of 3)"
            (sheet == "Class_9th" || sheet == "Class_10th") &&
                (subject.equals("Physics", ignoreCase = true) || subject.equals("Biology", ignoreCase = true)) ||
                (sheet == "Class_10th" && subject.equals("Pak Studies", ignoreCase = true)) ||
                (sheet == "Class_9th" && subject.equals("Chemistry", ignoreCase = true)) ->
                "Board Pattern - " + classLabels[spinnerClass.selectedItemPosition.coerceIn(0, classLabels.lastIndex)] + " " + subject + " (60 Marks, 2 Hours)\n" +
                    "Q.1: 12 MCQs (spread across chapters)\n" +
                    "Q.2-Q.4: Short answers (any 5 of 8 each)  -  Q.5-Q.7: Detailed questions (any 2 of 3)"
            sheet == "Class_10th" && subject.equals("Computer Science", ignoreCase = true) ->
                "Board Pattern - Class 10 Computer Science (50 Marks, 2 Hours)\n" +
                    "Q.1: 10 MCQs  -  Q.2-Q.4: Short answers (any 4 of 6 each)\n" +
                    "Q.5-Q.7: Long questions (any 2 of 3)"
            sheet == "Class_9th" && subject.equals("English", ignoreCase = true) ->
                "Board Pattern - Class 9 English (75 Marks, 2 Hours 30 Minutes)\n" +
                    "Q.1: 19 MCQs (Verbs 5, Spelling 4, Meanings 5, Grammar 5)  -  Q.2: Short answers (any 4 of 7)\n" +
                    "Q.3: Translate into Urdu (any 2 of 3)  -  Q.4: Poem summary  -  Q.5: Sentences (any 5 of 8)\n" +
                    "Q.6: Letter/Story/Dialogue (any 1 of 3)  -  Q.7: Comprehension\n" +
                    "Q.8: Translate into English (any 5 of 8)  -  Q.9: Active/Passive Voice (5)"
            else ->
                "Board Pattern is available for Class 9/10 Urdu, Class 9 English, Class 10 English, Class 10 Chemistry, " +
                    "Class 10 Tarjuma-tul-Quran, Class 10 Mathematics, Class 11 English, " +
                    "Class 12 Physics, Class 9/10 Computer Science, Class 9/10 Physics, Class 9/10 Biology, " +
                    "Class 10 Pak Studies and Class 9 Chemistry. Select one of these " +
                    "to generate a board pattern paper."
        }
    }

    private fun statusText(type: PaperType): String {
        val parts = mutableListOf<String>()
        if (type == PaperType.MCQS || type == PaperType.COMBINED || type == PaperType.BOARD) parts += "${mcqAll.size} MCQs"
        if (type == PaperType.SHORT || type == PaperType.COMBINED || type == PaperType.BOARD) parts += "${shortAll.size} Short"
        if (type == PaperType.LONG || type == PaperType.COMBINED) parts += "${longAll.size} Long"
        val total = parts.joinToString(" • ")
        return when {
            chapterNames.isEmpty() && (type == PaperType.SHORT) ->
                "No Short Questions available yet for this class/subject. Add data in the 'Shorts' tab of the Google Sheet."
            chapterNames.isEmpty() && (type == PaperType.LONG) ->
                "No Long Questions available yet for this class/subject. Add data in the 'Longs' tab of the Google Sheet."
            chapterNames.isEmpty() ->
                "No questions found for this subject yet. Check your internet connection, or try another subject."
            else -> "$total available in ${chapterNames.size} chapter(s)."
        }
    }

    private fun writtenInChapter(q: WrittenQuestion, label: String): Boolean {
        var base = label
        var wantNum: Boolean? = null
        if (label.endsWith("|NUM")) { base = label.dropLast(4); wantNum = true }
        else if (label.endsWith("|THEORY")) { base = label.dropLast(7); wantNum = false }
        if (wantNum != null && PaperSections.isNumerical(q) != wantNum) return false
        if (q.chapterLabel == base) return true
        val n = chapterNumber(base) ?: return false
        if (chapterNumber(q.chapterLabel) != n) return false
        // Urdu portions restart numbering per portion (حمد and اسم و کلمہ are both
        // "Chapter 1"), so a shared number alone must never merge two buckets:
        // the chapter NAME has to agree as well.
        val a = PaperSections.nameOf(base).lowercase().filter { it.isLetterOrDigit() }
        val b = PaperSections.nameOf(q.chapterLabel).lowercase().filter { it.isLetterOrDigit() }
        return a == b
    }

    private fun countForChapter(label: String, type: PaperType): Int {
        var n = 0
        if ((type == PaperType.MCQS || type == PaperType.COMBINED) && !label.contains("|")) {
            n += mcqAll.count { it.chapter == label }
        }
        if (type == PaperType.SHORT || type == PaperType.COMBINED) {
            n += shortAll.count { writtenInChapter(it, label) }
        }
        if (type == PaperType.LONG || type == PaperType.COMBINED) {
            n += longAll.count { writtenInChapter(it, label) }
        }
        return n
    }

    /** Per-kind (MCQs, Short, Long) counts for one chapter label — the
     *  chips on a chapter small card. Same rules as [countForChapter]. */
    private fun countsForChapter(label: String, type: PaperType): Triple<Int, Int, Int> {
        var m = 0
        var s = 0
        var l = 0
        if ((type == PaperType.MCQS || type == PaperType.COMBINED) && !label.contains("|")) {
            m = mcqAll.count { it.chapter == label }
        }
        if (type == PaperType.SHORT || type == PaperType.COMBINED) {
            s = shortAll.count { writtenInChapter(it, label) }
        }
        if (type == PaperType.LONG || type == PaperType.COMBINED) {
            l = longAll.count { writtenInChapter(it, label) }
        }
        return Triple(m, s, l)
    }


    // --- Selection mode + manual question browser ---

    private fun isManualMode(): Boolean = radioModeManual.isChecked

    private fun applyMode() {
        val manual = isManualMode()
        layoutManual.visibility = if (manual) View.VISIBLE else View.GONE
        layoutAuto.visibility = if (manual) View.GONE else View.VISIBLE
        if (manual) renderQuestions()
    }

    private fun clearQuestionSelections() {
        selectedMcqIds.clear()
        selectedShortIds.clear()
        selectedLongIds.clear()
        if (::etSearch.isInitialized) etSearch.setText("")
    }

    private fun updateCountFieldsEnabled() {
        if (!::etCountShort.isInitialized) return
        val custom = radioCustom.isChecked
        val type = currentType()
        etCustomCount.isEnabled = custom && (type == PaperType.MCQS || type == PaperType.COMBINED)
        etCountShort.isEnabled = custom && (type == PaperType.SHORT || type == PaperType.COMBINED)
        etCountLong.isEnabled = custom && (type == PaperType.LONG || type == PaperType.COMBINED)
    }

    private fun selectedChapterLabels(): List<String> =
        if (checkAllChapters.isChecked) chapterNames
        else chapterChecks.filter { it.isChecked }.map { it.tag as String }

    private fun eligibleMcqs(): List<Question> {
        val sel = selectedChapterLabels().map { it.substringBefore("|") }.toSet()
        return mcqAll.filter { it.chapter in sel }.sortedBy { it.id }
    }

    private fun eligibleShorts(): List<WrittenQuestion> {
        val sel = selectedChapterLabels()
        return shortAll.filter { wq -> sel.any { writtenInChapter(wq, it) } }.sortedBy { it.id }
    }

    private fun eligibleLongs(): List<WrittenQuestion> {
        val sel = selectedChapterLabels()
        return longAll.filter { wq -> sel.any { writtenInChapter(wq, it) } }.sortedBy { it.id }
    }

    /** Eligible pools after the ALP / Exercise / Mixed mode filter
     *  (questionMode 1 = ALP, 2 = Exercise, else Mixed = everything).
     *  Tab counts and "Selected: x of y" counters use these so the numbers
     *  always match the list actually shown for the selected mode. */
    private fun modeMcqs(): List<Question> = when (questionMode) {
        1 -> eligibleMcqs().filter { AlpQuestions.isAlp(it) }
        2 -> eligibleMcqs().filter { AlpQuestions.isExerciseMcq(it) }
        else -> eligibleMcqs()
    }

    private fun modeShorts(): List<WrittenQuestion> = when (questionMode) {
        1 -> eligibleShorts().filter { AlpQuestions.isAlpShort(it) }
        2 -> eligibleShorts().filter { AlpQuestions.isExerciseShort(it) }
        else -> eligibleShorts()
    }

    private fun modeLongs(): List<WrittenQuestion> = when (questionMode) {
        1 -> eligibleLongs().filter { AlpQuestions.isAlpLong(it) }
        2 -> eligibleLongs().filter { AlpQuestions.isExerciseLong(it) }
        else -> eligibleLongs()
    }

    /** Selection colours (user-requested): green when an item is selected,
     *  red when it is not - one glance shows what is picked. */
    private fun selectColors(): android.content.res.ColorStateList =
        android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.parseColor("#16A34A"), Color.parseColor("#DC2626"))
        )

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun divider(): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        setBackgroundColor(Color.parseColor("#E4DEEF"))
    }

    private fun noteView(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(Color.parseColor("#7A7390"))
        setPadding(2, 8, 2, 8)
    }

    private fun counterView(): TextView = TextView(this).apply {
        textSize = 12f
        setTextColor(Color.parseColor("#7A7390"))
        setPadding(2, 2, 2, 2)
    }

    private fun sectionHeader(title: String, visibleIds: List<Int>, selection: MutableSet<Int>): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 12, 0, 2)
        }
        val tv = TextView(this).apply {
            text = title
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E1433"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnAll = Button(this).apply {
            text = "Select All"
            textSize = 11f
            maxLines = 1
            minHeight = dp(36)
            setBackgroundResource(R.drawable.pg_jazz_pill_white)
            backgroundTintList = null
            setTextColor(Color.parseColor("#1E1433"))
            setPadding(dp(12), 4, dp(12), 4)
            setOnClickListener {
                selection.addAll(visibleIds)
                renderQuestions()
            }
        }
        val btnNone = Button(this).apply {
            text = "Deselect All"
            textSize = 11f
            maxLines = 1
            minHeight = dp(36)
            setBackgroundResource(R.drawable.pg_jazz_pill_dark)
            backgroundTintList = null
            setTextColor(Color.WHITE)
            setPadding(dp(12), 4, dp(12), 4)
            setOnClickListener {
                selection.removeAll(visibleIds.toSet())
                renderQuestions()
            }
        }
        row.addView(tv)
        row.addView(btnAll)
        row.addView(btnNone)
        return row
    }

    /** Manual-mode question card (reference Biology screen): chapter label
     *  top-left, checkbox top-right, question text, options A–D, and the
     *  correct answer shown in green when the paper is Solved. Tapping
     *  anywhere on the card toggles the checkbox. */
    /** Stem-figure thumbnail for a picker card, or null when the question
     *  has no bundled stem diagram. Answer-place figures are NEVER shown
     *  in the picker (they would give the answer away while selecting). */
    private fun diagramThumb(key: String?): ImageView? {
        val bmp = Diagrams.bitmap(this, key, Diagrams.PLACE_STEM) ?: return null
        return ImageView(this).apply {
            setImageBitmap(bmp)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            maxHeight = dp(220)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(6), 0, 0) }
        }
    }

    private fun mcqRow(q: Question): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // ALP questions are green, the rest red — but only where ALP
            // data exists for this class + subject (else the plain card).
            setBackgroundResource(R.drawable.pg_jazz_card)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val tvChapter = TextView(this).apply {
            text = q.chapter
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(
                Color.parseColor(
                    when {
                        !AlpQuestions.hasAlp(q) -> "#A8B6CC"
                        AlpQuestions.isAlp(q) -> "#8FC7A3"
                        else -> "#FCA5A5"
                    }
                )
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val cb = CheckBox(this).apply {
            buttonTintList = selectColors()
            isChecked = q.id in selectedMcqIds
            setOnCheckedChangeListener { _, checked ->
                if (checked) selectedMcqIds += q.id else selectedMcqIds -= q.id
                updateCounters()
            }
        }
        header.addView(tvChapter)
        header.addView(cb)
        card.addView(header)
        card.addView(TextView(this).apply {
            text = MathText.render(q.questionText)
            textSize = 13.5f
            setTextColor(Color.WHITE)
            setPadding(0, dp(6), 0, 0)
        })
        diagramThumb(Diagrams.keyForMcq(q))?.let { card.addView(it) }
        card.addView(TextView(this).apply {
            text = MathText.render(q.options.mapIndexed { i, o -> "${'A' + i}) $o" }.joinToString("\n"))
            textSize = 12f
            setTextColor(Color.parseColor("#D8D2E8"))
            setPadding(0, dp(6), 0, 0)
        })
        if (radioSolved.isChecked) {
            card.addView(TextView(this).apply {
                val letter = if (q.correctAnswerIndex in q.options.indices) ('A' + q.correctAnswerIndex).toString() else "?"
                val ansText = q.options.getOrNull(q.correctAnswerIndex) ?: ""
                var line = "\u2713 Correct answer: $letter) $ansText"
                if (q.explanation.isNotBlank()) line += "\n" + q.explanation
                text = MathText.render(line)
                textSize = 12f
                setTextColor(Color.parseColor("#8FC7A3"))
                setPadding(0, dp(6), 0, 0)
            })
        }
        card.setOnClickListener { cb.isChecked = !cb.isChecked }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 0, 0, dp(8))
        card.layoutParams = lp
        return card
    }

    /** Manual-mode written-question card: chapter label top-left, checkbox
     *  top-right, question text, and (when Solved) the Show/Hide Answer
     *  toggle with the answer below it. Tapping the card toggles it. */
    private fun writtenRow(q: WrittenQuestion, selection: MutableSet<Int>, isLong: Boolean = false, displayText: String? = null): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.pg_jazz_card)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val tvChapter = TextView(this).apply {
            text = q.chapterLabel + if (q.marks.isNotBlank()) " \u2022 ${q.marks} marks" else ""
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(
                Color.parseColor(
                    when {
                        isLong && !AlpQuestions.hasAlpLong(q) -> "#A8B6CC"
                        isLong && AlpQuestions.isAlpLong(q) -> "#8FC7A3"
                        isLong -> "#FCA5A5"
                        !AlpQuestions.hasAlpShort(q) -> "#A8B6CC"
                        AlpQuestions.isAlpShort(q) -> "#8FC7A3"
                        else -> "#FCA5A5"
                    }
                )
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val cb = CheckBox(this).apply {
            buttonTintList = selectColors()
            isChecked = q.id in selection
            setOnCheckedChangeListener { _, checked ->
                if (checked) selection += q.id else selection -= q.id
                updateCounters()
            }
        }
        header.addView(tvChapter)
        header.addView(cb)
        card.addView(header)
        card.addView(TextView(this).apply {
            text = MathText.render(displayText ?: q.question)
            textSize = 13.5f
            setTextColor(Color.WHITE)
            setPadding(0, dp(6), 0, 0)
        })
        diagramThumb(
            Diagrams.keyForWritten(if (isLong) "Longs" else "Shorts", q)
        )?.let { card.addView(it) }
        if (radioSolved.isChecked) {
            val answerView = TextView(this).apply {
                text = if (q.answer.isNotBlank()) MathText.render("Answer: ${q.answer}")
                    else "(Answer not available in the source data)"
                textSize = 12f
                setTextColor(Color.parseColor("#CFE3D6"))
                setPadding(0, dp(6), 0, 0)
                visibility = View.GONE
            }
            val toggle = TextView(this).apply {
                text = "Show Answer \u25be"
                textSize = 12f
                setTextColor(Color.parseColor("#9CC7AC"))
                setPadding(0, dp(6), 0, 0)
                setOnClickListener {
                    val show = answerView.visibility == View.GONE
                    answerView.visibility = if (show) View.VISIBLE else View.GONE
                    text = if (show) "Hide Answer \u25b4" else "Show Answer \u25be"
                }
            }
            card.addView(toggle)
            card.addView(answerView)
        }
        card.setOnClickListener { cb.isChecked = !cb.isChecked }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 0, 0, dp(8))
        card.layoutParams = lp
        return card
    }

    private fun updateCounters() {
        val type = currentType()
        if (type == PaperType.MCQS || type == PaperType.COMBINED) {
            val e = modeMcqs()
            tvMcqCounter?.text = "Selected: ${e.count { it.id in selectedMcqIds }} of ${e.size} MCQs"
        }
        if (type == PaperType.SHORT || type == PaperType.COMBINED) {
            val e = modeShorts()
            tvShortCounter?.text = "Selected: ${e.count { it.id in selectedShortIds }} of ${e.size} Short Questions"
        }
        if (type == PaperType.LONG || type == PaperType.COMBINED) {
            val e = modeLongs()
            tvLongCounter?.text = "Selected: ${e.count { it.id in selectedLongIds }} of ${e.size} Long Questions"
        }
        updateCountBar()
    }

    /** Bottom count boxes above Back/Next ("MCQs: N" / "Short: N" / "Long: N").
     *  Shown only on Step 5 (Select Questions & Counts) in manual mode, where
     *  the teacher ticks question checkboxes. Each box shows only when the
     *  paper type uses that kind, and the numbers update live on every tap. */
    private fun updateCountBar() {
        if (!::layoutCountBar.isInitialized) return
        val show = currentStep == 5 && isManualMode()
        layoutCountBar.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        val type = currentType()
        val showMcq = type == PaperType.MCQS || type == PaperType.COMBINED
        val showShort = type == PaperType.SHORT || type == PaperType.COMBINED
        val showLong = type == PaperType.LONG || type == PaperType.COMBINED
        tvCountMcq.visibility = if (showMcq) View.VISIBLE else View.GONE
        tvCountShort.visibility = if (showShort) View.VISIBLE else View.GONE
        tvCountLong.visibility = if (showLong) View.VISIBLE else View.GONE
        if (showMcq) {
            val e = eligibleMcqs()
            tvCountMcq.text = "MCQs: ${e.count { it.id in selectedMcqIds }}"
        }
        if (showShort) {
            val e = eligibleShorts()
            tvCountShort.text = "Short: ${e.count { it.id in selectedShortIds }}"
        }
        if (showLong) {
            val e = eligibleLongs()
            tvCountLong.text = "Long: ${e.count { it.id in selectedLongIds }}"
        }
    }

    /** Top tabs for the manual question browser: MCQ / Short / Long with
     *  LIVE eligible counts. A tab is shown only when the paper type uses
     *  that kind. Tapping a tab shows only that kind's questions. */
    /** Mode selector (Step 5, manual mode): three options — ALP, Exercise,
     *  Mixed. Only the options with data for this class + subject + tab are
     *  shown; Mixed is always shown. When showAll is true (Classes 9 and 10,
     *  user spec 21 Nov 2026) all three options are shown even where a mode
     *  has no data yet — that mode then lists nothing and the "No ..."
     *  note explains it. Green = ALP, red = other questions.
     *  A mode with no questions in the selected chapters shows the
     *  "No ... questions" note instead of a list (see renderQuestions). */
    private fun modeFilterRow(alpAvailable: Boolean, exerciseAvailable: Boolean, showAll: Boolean = false): LinearLayout {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(8))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val modes = mutableListOf<Pair<Int, String>>()
        if (showAll || alpAvailable) modes += 1 to "ALP"
        if (showAll || exerciseAvailable) modes += 2 to "Exercise"
        modes += 0 to "Mixed"
        // Keep the active mode on a visible option (e.g. after a subject change).
        if (modes.none { it.first == questionMode }) questionMode = 0
        for ((mode, label) in modes) {
            val tab = TextView(this).apply {
                text = label
                textSize = 13f
                setTypeface(null, if (mode == questionMode) Typeface.BOLD else Typeface.NORMAL)
                gravity = android.view.Gravity.CENTER
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginEnd = dp(6) }
                if (mode == questionMode) {
                    setBackgroundResource(R.drawable.pg_jazz_tab_yellow)
                    setTextColor(Color.WHITE)
                } else {
                    setBackgroundResource(R.drawable.pg_jazz_tab_light)
                    setTextColor(Color.parseColor("#1E1433"))
                }
                setOnClickListener {
                    questionMode = mode
                    renderQuestions()
                }
            }
            row.addView(tab)
        }
        val hint = TextView(this).apply {
            text = "Green = ALP, red = other"
            textSize = 11.5f
            setTextColor(Color.parseColor("#7A7390"))
            setPadding(dp(2), dp(6), 0, 0)
        }
        col.addView(row)
        col.addView(hint)
        return col
    }

    private fun manualTabRow(type: PaperType): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(8))
        }
        val kinds = mutableListOf<Triple<Int, String, Int>>()
        if (type == PaperType.MCQS || type == PaperType.COMBINED) {
            kinds += Triple(0, "MCQs", modeMcqs().size)
        }
        if (type == PaperType.SHORT || type == PaperType.COMBINED) {
            kinds += Triple(1, "Short", modeShorts().size)
        }
        if (type == PaperType.LONG || type == PaperType.COMBINED) {
            kinds += Triple(2, "Long", modeLongs().size)
        }
        // Keep the active tab on a visible kind (e.g. after a type change).
        if (kinds.none { it.first == manualTab }) manualTab = kinds.firstOrNull()?.first ?: 0
        for ((idx, label, count) in kinds) {
            val tab = TextView(this).apply {
                text = "$label ($count)"
                textSize = 13f
                setTypeface(null, if (idx == manualTab) Typeface.BOLD else Typeface.NORMAL)
                gravity = android.view.Gravity.CENTER
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginEnd = dp(6) }
                if (idx == manualTab) {
                    setBackgroundResource(R.drawable.pg_jazz_tab_dark)
                    setTextColor(Color.WHITE)
                } else {
                    setBackgroundResource(R.drawable.pg_jazz_tab_light)
                    setTextColor(Color.parseColor("#1E1433"))
                }
                setOnClickListener {
                    manualTab = idx
                    renderQuestions()
                }
            }
            row.addView(tab)
        }
        return row
    }

    /** Topic-wise (Milestone 6 final bundle, v160): true only for
     *  Classes 9-12 with a mapped chapter alone selected (any mapped
     *  subject). Everything else keeps the flat chapter-level question
     *  list. */
    private fun isTopicView(): Boolean {
        if (!isManualMode()) return false
        if (selectedClassDigits() !in setOf("9", "10", "11", "12")) return false
        val sel = selectedChapterLabels()
        if (sel.size != 1) return false
        val chNum = chapterNumber(sel[0]) ?: return false
        return TopicQuestions.topicsFor(selectedClassDigits(), currentSubject(), chNum) != null
    }

    /** Topic-wise question browser (Milestone 6 final bundle, Classes 9-12 all mapped subjects):
     *  Table of Contents — one collapsible section per topic with live
     *  per-type counts for the current mode; an open topic shows its
     *  questions grouped by type (MCQs, then Shorts, then Longs), with
     *  sub-topic chips where the topic has them. Questions that
     *  belong to no topic sit in "Chapter Questions" at the end.
     *  Selection, colours and counters work exactly as in the flat view. */
    private fun renderTopicQuestions() {
        val type = currentType()
        val query = etSearch.text.toString().trim().lowercase()
        val chNum = chapterNumber(selectedChapterLabels().firstOrNull() ?: "") ?: return
        val topics = TopicQuestions.topicsFor(selectedClassDigits(), currentSubject(), chNum) ?: return
        val showMcq = type == PaperType.MCQS || type == PaperType.COMBINED
        val showShort = type == PaperType.SHORT || type == PaperType.COMBINED
        val showLong = type == PaperType.LONG || type == PaperType.COMBINED
        // Mode-filtered pools (same predicates as the flat view).
        val mcqs = when (questionMode) {
            1 -> eligibleMcqs().filter { AlpQuestions.isAlp(it) }
            2 -> eligibleMcqs().filter { AlpQuestions.isExerciseMcq(it) }
            else -> eligibleMcqs()
        }
        val shorts = when (questionMode) {
            1 -> eligibleShorts().filter { AlpQuestions.isAlpShort(it) }
            2 -> eligibleShorts().filter { AlpQuestions.isExerciseShort(it) }
            else -> eligibleShorts()
        }
        val longs = when (questionMode) {
            1 -> eligibleLongs().filter { AlpQuestions.isAlpLong(it) }
            2 -> eligibleLongs().filter { AlpQuestions.isExerciseLong(it) }
            else -> eligibleLongs()
        }
        // Mode pills (same row as the flat view).
        val alpAvailable = AlpQuestions.hasAlp(selectedClassDigits(), currentSubject()) ||
            AlpQuestions.hasAlpShort(selectedClassDigits(), currentSubject()) ||
            AlpQuestions.hasAlpLong(selectedClassDigits(), currentSubject())
        val exerciseAvailable = AlpQuestions.hasExerciseMcq(selectedClassDigits(), currentSubject()) ||
            eligibleMcqs().any { AlpQuestions.isExerciseMcq(it) } ||
            eligibleShorts().any { AlpQuestions.isExerciseShort(it) } ||
            eligibleLongs().any { AlpQuestions.isExerciseLong(it) }
        val showAllModes = selectedClassDigits() == "9" || selectedClassDigits() == "10"
        if (showAllModes || alpAvailable || exerciseAvailable) {
            layoutQuestions.addView(modeFilterRow(alpAvailable, exerciseAvailable, showAllModes))
        }
        // Counters (same as the flat view).
        if (showMcq) { tvMcqCounter = counterView(); layoutQuestions.addView(tvMcqCounter) }
        if (showShort) { tvShortCounter = counterView(); layoutQuestions.addView(tvShortCounter) }
        if (showLong) { tvLongCounter = counterView(); layoutQuestions.addView(tvLongCounter) }
        val eligibleTotal = eligibleMcqs().size + eligibleShorts().size + eligibleLongs().size
        val poolTotal = (if (showMcq) mcqs.size else 0) +
            (if (showShort) shorts.size else 0) + (if (showLong) longs.size else 0)
        if (eligibleTotal == 0) {
            layoutQuestions.addView(noteView("No questions available for the selected chapter."))
            updateCounters()
            return
        }
        if (questionMode != 0 && poolTotal == 0) {
            layoutQuestions.addView(
                noteView(
                    "No ${if (questionMode == 1) "ALP" else "Exercise"} questions in this chapter. " +
                        "Switch to Mixed to see all questions."
                )
            )
            updateCounters()
            return
        }
        val mcqVisible: (Question) -> Boolean = {
            query.isBlank() || it.questionText.lowercase().contains(query) ||
                it.options.any { o -> o.lowercase().contains(query) }
        }
        val writtenVisible: (WrittenQuestion) -> Boolean = {
            query.isBlank() || it.question.lowercase().contains(query)
        }
        var anyVisible = false
        for (topic in topics) {
            val tMcqs = if (showMcq) mcqs.filter { it.id in topic.mcqIds } else emptyList()
            val tShorts = if (showShort) shorts.filter { it.id in topic.shortIds } else emptyList()
            val tLongs = if (showLong) longs.filter { it.id in topic.longIds } else emptyList()
            if (tMcqs.none(mcqVisible) && tShorts.none(writtenVisible) && tLongs.none(writtenVisible)) continue
            anyVisible = true
            val open = expandedTopic == topic.number
            // Table of contents: the whole topic's questions are shown, grouped
            // under their sub-topic. No chip filter — a chip could hide every
            // question and leave a big empty gap.
            val vMcqs = tMcqs.filter(mcqVisible)
            val vShorts = tShorts.filter(writtenVisible)
            val vLongs = tLongs.filter(writtenVisible)
            // Header counts use the mode-filtered (pre-search) totals.
            val counts = listOf(
                if (showMcq) "MCQ ${tMcqs.size}" else null,
                if (showShort) "Short ${tShorts.size}" else null,
                if (showLong) "Long ${tLongs.size}" else null
            ).filterNotNull().joinToString("  •  ")
            val head = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.pg_jazz_card)
                setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            val tvTitle = TextView(this).apply {
                text = "${topic.number}  ${topic.title}"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvCounts = TextView(this).apply {
                text = counts
                textSize = 11.5f
                setTextColor(Color.parseColor("#CFC8E0"))
                setPadding(dp(8), 0, dp(8), 0)
            }
            val tvChevron = TextView(this).apply {
                text = if (open) "▲" else "▼"
                textSize = 12f
                setTextColor(Color.WHITE)
            }
            head.addView(tvTitle)
            head.addView(tvCounts)
            head.addView(tvChevron)
            head.setOnClickListener {
                expandedTopic = if (open) null else topic.number
                renderQuestions()
            }
            val headWrap = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(8)) }
            head.layoutParams = headWrap
            layoutQuestions.addView(head)
            if (!open) continue
            if (vMcqs.isEmpty() && vShorts.isEmpty() && vLongs.isEmpty()) {
                layoutQuestions.addView(noteView("No questions match your search."))
                continue
            }
            if (vMcqs.isNotEmpty()) {
                layoutQuestions.addView(sectionHeader("MCQs", vMcqs.map { it.id }, selectedMcqIds))
                renderGrouped(vMcqs, { it.id }, topic, { it.mcqIds }) { layoutQuestions.addView(mcqRow(it)) }
            }
            if (vShorts.isNotEmpty()) {
                layoutQuestions.addView(sectionHeader("Short Questions", vShorts.map { it.id }, selectedShortIds))
                renderGrouped(vShorts, { it.id }, topic, { it.shortIds }) { layoutQuestions.addView(writtenRow(it, selectedShortIds)) }
            }
            if (vLongs.isNotEmpty()) {
                layoutQuestions.addView(sectionHeader("Long Questions", vLongs.map { it.id }, selectedLongIds))
                renderGrouped(vLongs, { it.id }, topic, { it.longIds }) { layoutQuestions.addView(writtenRow(it, selectedLongIds, isLong = true)) }
            }
        }
        // Questions that belong to no topic (ambiguous MCQs/Shorts/Longs) sit at the end.
        val chapterMcqs = if (showMcq) {
            mcqs.filter { it.id in TopicQuestions.chapterLevelMcqIds(selectedClassDigits(), currentSubject(), chNum) }
        } else emptyList()
        val chapterShorts = if (showShort) {
            shorts.filter { it.id in TopicQuestions.chapterLevelShortIds(selectedClassDigits(), currentSubject(), chNum) }
        } else emptyList()
        val chapterLongs = if (showLong) {
            longs.filter { it.id in TopicQuestions.chapterLevelLongIds(selectedClassDigits(), currentSubject(), chNum) }
        } else emptyList()
        val vChapterMcqs = chapterMcqs.filter(mcqVisible)
        if (vChapterMcqs.isNotEmpty()) {
            anyVisible = true
            layoutQuestions.addView(
                sectionHeader("Chapter Questions", vChapterMcqs.map { it.id }, selectedMcqIds)
            )
            vChapterMcqs.forEach { layoutQuestions.addView(mcqRow(it)) }
        }
        val vChapterShorts = chapterShorts.filter(writtenVisible)
        if (vChapterShorts.isNotEmpty()) {
            anyVisible = true
            layoutQuestions.addView(
                sectionHeader("Chapter Questions", vChapterShorts.map { it.id }, selectedShortIds)
            )
            vChapterShorts.forEach { layoutQuestions.addView(writtenRow(it, selectedShortIds)) }
        }
        val vChapterLongs = chapterLongs.filter(writtenVisible)
        if (vChapterLongs.isNotEmpty()) {
            anyVisible = true
            layoutQuestions.addView(
                sectionHeader("Chapter Questions", vChapterLongs.map { it.id }, selectedLongIds)
            )
            vChapterLongs.forEach { layoutQuestions.addView(writtenRow(it, selectedLongIds, isLong = true)) }
        }
        if (!anyVisible) {
            layoutQuestions.addView(noteView("No questions match your search."))
        }
        updateCounters()
    }

    /** Table of contents: render one question type's visible rows grouped
     *  under their sub-topic (indented sub-header, then the questions).
     *  Questions that belong to no sub-topic come last under
     *  "Other questions". A sub-topic with no visible question is omitted,
     *  so the list never shows an empty group. `idsOf` picks the
     *  sub-topic's id set for this question type. */
    private fun <T> renderGrouped(
        visible: List<T>,
        idOf: (T) -> Int,
        topic: TopicDef,
        idsOf: (SubtopicDef) -> Set<Int>,
        row: (T) -> Unit
    ) {
        var groupedAny = false
        for (st in topic.subtopics) {
            val ids = idsOf(st)
            val inGroup = visible.filter { idOf(it) in ids }
            if (inGroup.isEmpty()) continue
            groupedAny = true
            layoutQuestions.addView(subtopicHeader(st.name))
            inGroup.forEach { row(it) }
        }
        val groupedIds = topic.subtopics.flatMap { idsOf(it) }.toSet()
        val rest = visible.filter { idOf(it) !in groupedIds }
        if (rest.isNotEmpty()) {
            if (groupedAny) layoutQuestions.addView(subtopicHeader("Other questions"))
            rest.forEach { row(it) }
        }
    }

    /** Small indented sub-header for one sub-topic inside an open topic. */
    private fun subtopicHeader(name: String): TextView = TextView(this).apply {
        text = MathText.render("▸ $name")
        textSize = 12.5f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#1E1433"))
        setPadding(dp(12), dp(10), dp(4), dp(2))
    }

    /** Common stem shared by every part of one book Q ("Find the
     *  multiplicative inverse of"), shown once in the Q header so each
     *  part row carries only its own value, like the printed book.
     *  Word-boundary prefix only; "" when no safe stem is shared. */
    private fun commonStem(texts: List<String>): String {
        if (texts.size < 2) return ""
        var stem = texts[0]
        for (t in texts.drop(1)) {
            var j = 0
            while (j < stem.length && j < t.length && stem[j] == t[j]) j++
            stem = stem.substring(0, j)
            if (stem.isEmpty()) return ""
        }
        val cut = stem.lastIndexOf(' ')
        if (cut < 12) return ""
        stem = stem.substring(0, cut).trimEnd(' ', ':')
        if (texts.any { it.removePrefix(stem).trimStart(' ', ':').isBlank() }) return ""
        return stem
    }

    /** Exercise-wise browser (2 Jan 2027 order, approved preview): Exercise
     *  mode opens straight to the textbook exercises — "Exercise 1.1",
     *  "Exercise 1.2", ... "Review Exercise 1" — never topic-wise. The
     *  exercise number is parsed from the sheet's own leading label at
     *  parse time (WrittenQuestion.exerciseGroup); a bare "Exercise:"
     *  label falls under "Exercise Questions". Physics numericals get
     *  their own Numericals sub-group inside each exercise. Exercise
     *  MCQs carry no label in the sheet (tagged by id), so they sit in
     *  one "Exercise MCQs" group. Mixed stays topic-wise/all data and
     *  ALP stays ALP-only; this view is Exercise mode only. */
    private fun renderExerciseQuestions() {
        val type = currentType()
        val query = etSearch.text.toString().trim().lowercase()
        val showMcq = type == PaperType.MCQS || type == PaperType.COMBINED
        val showShort = type == PaperType.SHORT || type == PaperType.COMBINED
        val showLong = type == PaperType.LONG || type == PaperType.COMBINED
        val mcqs = if (showMcq) eligibleMcqs().filter { AlpQuestions.isExerciseMcq(it) } else emptyList()
        val shorts = if (showShort) eligibleShorts().filter { AlpQuestions.isExerciseShort(it) || it.isExample } else emptyList()
        val longs = if (showLong) eligibleLongs().filter { AlpQuestions.isExerciseLong(it) || it.isExample } else emptyList()
        val alpAvailable = AlpQuestions.hasAlp(selectedClassDigits(), currentSubject()) ||
            AlpQuestions.hasAlpShort(selectedClassDigits(), currentSubject()) ||
            AlpQuestions.hasAlpLong(selectedClassDigits(), currentSubject())
        val exerciseAvailable = mcqs.isNotEmpty() || shorts.isNotEmpty() || longs.isNotEmpty() ||
            AlpQuestions.hasExerciseMcq(selectedClassDigits(), currentSubject())
        val showAllModes = selectedClassDigits() == "9" || selectedClassDigits() == "10"
        if (showAllModes || alpAvailable || exerciseAvailable) {
            layoutQuestions.addView(modeFilterRow(alpAvailable, exerciseAvailable, showAllModes))
        }
        if (showMcq) { tvMcqCounter = counterView(); layoutQuestions.addView(tvMcqCounter) }
        if (showShort) { tvShortCounter = counterView(); layoutQuestions.addView(tvShortCounter) }
        if (showLong) { tvLongCounter = counterView(); layoutQuestions.addView(tvLongCounter) }
        if (mcqs.isEmpty() && shorts.isEmpty() && longs.isEmpty()) {
            layoutQuestions.addView(
                noteView("No Exercise questions in the selected chapters. Switch to Mixed to see all questions.")
            )
            updateCounters()
            return
        }
        val multiChapter = selectedChapterLabels().size > 1
        fun groupKey(chapterNumber: String, title: String): String =
            if (multiChapter && chapterNumber.isNotBlank()) "Chapter $chapterNumber \u2022 $title" else title
        fun writtenTitle(q: WrittenQuestion): String =
            if (q.isExample) groupKey(q.chapterNumber, "Examples / Numericals")
            else groupKey(q.chapterNumber, q.exerciseGroup.ifBlank { "Exercise Questions" })
        // Sort: Exercise MCQs first, then Exercise X.Y in book order,
        // Review Exercise after its chapter's exercises, unnumbered last.
        fun sortKey(title: String): List<Int> {
            val t = title.substringAfter("\u2022 ").trim()
            if (t == "Examples / Numericals") return listOf(0, -1, 0)
            if (t == "Exercise MCQs") return listOf(0, 0, 0)
            if (t == "Exercise Questions") return listOf(999, 999, 9)
            val nums = Regex("[0-9]+").findAll(t).map { it.value.toInt() }.toList()
            val first = nums.getOrElse(0) { 999 }
            return when {
                t.startsWith("Review") -> listOf(first, 900, 1)
                t.contains("Bab") -> listOf(first, 500, 2)
                else -> listOf(first, nums.getOrElse(1) { 0 }, 0)
            }
        }
        val shortGroups = shorts.groupBy { writtenTitle(it) }
        val longGroups = longs.groupBy { writtenTitle(it) }
        val titles = (shortGroups.keys + longGroups.keys +
            if (mcqs.isNotEmpty()) listOf("Exercise MCQs") else emptyList())
            .distinct()
            .sortedWith(compareBy({ sortKey(it)[0] }, { sortKey(it)[1] }, { sortKey(it)[2] }, { it }))
        val mcqVisible: (Question) -> Boolean = {
            query.isBlank() || it.questionText.lowercase().contains(query) ||
                it.options.any { o -> o.lowercase().contains(query) }
        }
        val writtenVisible: (WrittenQuestion) -> Boolean = {
            query.isBlank() || it.question.lowercase().contains(query)
        }
        var anyVisible = false
        for (title in titles) {
            val gMcqs = if (title == "Exercise MCQs") mcqs else emptyList()
            val gShortsAll = shortGroups[title] ?: emptyList()
            val gLongsAll = longGroups[title] ?: emptyList()
            val gShorts = gShortsAll.filter { !it.isNumerical }
            val gLongs = gLongsAll.filter { !it.isNumerical }
            val numShorts = gShortsAll.filter { it.isNumerical }
            val numLongs = gLongsAll.filter { it.isNumerical }
            val vMcqs = gMcqs.filter(mcqVisible)
            val vShorts = gShorts.filter(writtenVisible)
            val vLongs = gLongs.filter(writtenVisible)
            val vNumShorts = numShorts.filter(writtenVisible)
            val vNumLongs = numLongs.filter(writtenVisible)
            if (vMcqs.isEmpty() && vShorts.isEmpty() && vLongs.isEmpty() &&
                vNumShorts.isEmpty() && vNumLongs.isEmpty()) continue
            anyVisible = true
            val open = expandedExercise == title
            val counts = listOf(
                if (gMcqs.isNotEmpty()) "MCQ ${gMcqs.size}" else null,
                if (gShorts.isNotEmpty()) "Short ${gShorts.size}" else null,
                if (numShorts.isNotEmpty() || numLongs.isNotEmpty())
                    "Numericals ${numShorts.size + numLongs.size}" else null,
                if (gLongs.isNotEmpty()) "Long ${gLongs.size}" else null
            ).filterNotNull().joinToString("  \u2022  ")
            val head = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.pg_jazz_card)
                setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            val tvTitle = TextView(this).apply {
                text = title
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvCounts = TextView(this).apply {
                text = counts
                textSize = 11.5f
                setTextColor(Color.parseColor("#CFC8E0"))
                setPadding(dp(8), 0, dp(8), 0)
            }
            val tvChevron = TextView(this).apply {
                text = if (open) "\u25B2" else "\u25BC"
                textSize = 12f
                setTextColor(Color.WHITE)
            }
            head.addView(tvTitle)
            head.addView(tvCounts)
            head.addView(tvChevron)
            head.setOnClickListener {
                expandedExercise = if (open) null else title
                renderQuestions()
            }
            head.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(8)) }
            layoutQuestions.addView(head)
            if (!open) continue
            if (vMcqs.isNotEmpty()) {
                layoutQuestions.addView(sectionHeader("MCQs", vMcqs.map { it.id }, selectedMcqIds))
                vMcqs.forEach { layoutQuestions.addView(mcqRow(it)) }
            }
            // Book order inside the exercise (2 Jan 2027): Q1, Q2, ... Q9
            // exactly like the textbook, each Q holding all its parts
            // (i)(ii)(iii)(iv) together — Short and Long rows of the same
            // Q merged, parts never scattered. Rows whose sheet label has
            // no Q number keep the old Short/Long groups afterwards.
            val writtenPairs = vShorts.map { it to false } + vLongs.map { it to true }
            val byQ = writtenPairs.filter { it.first.exerciseQ > 0 }
                .groupBy { it.first.exerciseQ }
            val romanOrder = mapOf(
                "i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5,
                "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9, "x" to 10
            )
            for (qNum in byQ.keys.sorted()) {
                val rows = byQ.getValue(qNum).sortedWith(
                    compareBy(
                        { romanOrder[it.first.exercisePart] ?: (if (it.first.exercisePart.isEmpty()) 0 else 100) },
                        { it.first.id }
                    )
                )
                val stem = if (rows.size > 1) commonStem(rows.map { it.first.question }) else ""
                layoutQuestions.addView(subtopicHeader(
                    if (stem.isBlank()) "Q$qNum" else "Q$qNum. $stem"
                ))
                for ((q, isLongRow) in rows) {
                    var text = q.question
                    if (stem.isNotBlank()) {
                        text = text.removePrefix(stem).trimStart(' ', ':')
                    }
                    val prefix = if (q.exercisePart.isNotBlank()) "(${q.exercisePart}) " else ""
                    layoutQuestions.addView(writtenRow(
                        q,
                        if (isLongRow) selectedLongIds else selectedShortIds,
                        isLong = isLongRow,
                        displayText = prefix + text
                    ))
                }
            }
            val unnumberedShorts = vShorts.filter { it.exerciseQ == 0 }
            val unnumberedLongs = vLongs.filter { it.exerciseQ == 0 }
            if (unnumberedShorts.isNotEmpty()) {
                layoutQuestions.addView(sectionHeader("Short Questions", unnumberedShorts.map { it.id }, selectedShortIds))
                unnumberedShorts.forEach { layoutQuestions.addView(writtenRow(it, selectedShortIds)) }
            }
            if (vNumShorts.isNotEmpty()) {
                layoutQuestions.addView(sectionHeader("Numericals", vNumShorts.map { it.id }, selectedShortIds))
                vNumShorts.forEach { layoutQuestions.addView(writtenRow(it, selectedShortIds)) }
            }
            if (vNumLongs.isNotEmpty()) {
                layoutQuestions.addView(sectionHeader("Numericals", vNumLongs.map { it.id }, selectedLongIds))
                vNumLongs.forEach { layoutQuestions.addView(writtenRow(it, selectedLongIds, isLong = true)) }
            }
            if (unnumberedLongs.isNotEmpty()) {
                layoutQuestions.addView(sectionHeader("Constructed Questions", unnumberedLongs.map { it.id }, selectedLongIds))
                unnumberedLongs.forEach { layoutQuestions.addView(writtenRow(it, selectedLongIds, isLong = true)) }
            }
        }
        if (!anyVisible) {
            layoutQuestions.addView(noteView("No questions match your search."))
        }
        updateCounters()
    }

    private fun renderQuestions() {
        if (!::layoutQuestions.isInitialized || !::radioModeManual.isInitialized) return
        if (!isManualMode()) return
        layoutQuestions.removeAllViews()
        tvMcqCounter = null
        tvShortCounter = null
        tvLongCounter = null
        // Exercise mode is exercise-wise (2 Jan 2027), never topic-wise.
        if (questionMode == 2) {
            renderExerciseQuestions()
            return
        }
        if (!isTopicView()) {
            expandedTopic = null
        } else {
            renderTopicQuestions()
            return
        }
        val type = currentType()
        val query = etSearch.text.toString().trim().lowercase()
        layoutQuestions.addView(manualTabRow(type))
        if (manualTab == 0 && (type == PaperType.MCQS || type == PaperType.COMBINED)) {
            val eligible = eligibleMcqs()
            val alpAvailable = AlpQuestions.hasAlp(selectedClassDigits(), currentSubject())
            val exerciseAvailable = AlpQuestions.hasExerciseMcq(selectedClassDigits(), currentSubject()) ||
                eligible.any { AlpQuestions.isExerciseMcq(it) }
            // Classes 9 and 10 always show all three options (user spec 21 Nov 2026);
            // other classes show only the options with data. A mode with no data
            // for the subject lists nothing (isAlp/isExercise is false for every
            // question), and the "No ..." note below explains it.
            val showAllModes = selectedClassDigits() == "9" || selectedClassDigits() == "10"
            if (showAllModes || alpAvailable || exerciseAvailable) layoutQuestions.addView(modeFilterRow(alpAvailable, exerciseAvailable, showAllModes))
            val pool = when {
                questionMode == 1 -> eligible.filter { AlpQuestions.isAlp(it) }
                questionMode == 2 -> eligible.filter { AlpQuestions.isExerciseMcq(it) }
                else -> eligible
            }
            val visible = pool.filter {
                query.isBlank() || it.questionText.lowercase().contains(query) ||
                    it.options.any { o -> o.lowercase().contains(query) }
            }
            layoutQuestions.addView(sectionHeader("MCQs", visible.map { it.id }, selectedMcqIds))
            tvMcqCounter = counterView()
            layoutQuestions.addView(tvMcqCounter)
            when {
                eligible.isEmpty() -> layoutQuestions.addView(noteView("No MCQs available for the selected chapters."))
                questionMode == 1 && pool.isEmpty() -> layoutQuestions.addView(noteView("No ALP MCQs in the selected chapters. Switch to Mixed to see all questions."))
                questionMode == 2 && pool.isEmpty() -> layoutQuestions.addView(noteView("No Exercise MCQs in the selected chapters. Switch to Mixed to see all questions."))
                visible.isEmpty() -> layoutQuestions.addView(noteView("No MCQs match your search."))
                else -> visible.forEach { layoutQuestions.addView(mcqRow(it)) }
            }
        }
        if (manualTab == 1 && (type == PaperType.SHORT || type == PaperType.COMBINED)) {
            val eligible = eligibleShorts()
            val alpAvailable = AlpQuestions.hasAlpShort(selectedClassDigits(), currentSubject())
            val exerciseAvailable = eligible.any { AlpQuestions.isExerciseShort(it) }
            val showAllModes = selectedClassDigits() == "9" || selectedClassDigits() == "10"
            if (showAllModes || alpAvailable || exerciseAvailable) layoutQuestions.addView(modeFilterRow(alpAvailable, exerciseAvailable, showAllModes))
            val pool = when {
                questionMode == 1 -> eligible.filter { AlpQuestions.isAlpShort(it) }
                questionMode == 2 -> eligible.filter { AlpQuestions.isExerciseShort(it) }
                else -> eligible
            }
            val visible = pool.filter {
                query.isBlank() || it.question.lowercase().contains(query)
            }
            layoutQuestions.addView(sectionHeader("Short Questions", visible.map { it.id }, selectedShortIds))
            tvShortCounter = counterView()
            layoutQuestions.addView(tvShortCounter)
            when {
                eligible.isEmpty() && shortAll.isEmpty() ->
                    layoutQuestions.addView(noteView("No Short Questions available yet for this class/subject. Add data in the 'Shorts' tab of the Google Sheet."))
                eligible.isEmpty() -> layoutQuestions.addView(noteView("No Short Questions available for the selected chapters."))
                questionMode == 1 && pool.isEmpty() -> layoutQuestions.addView(noteView("No ALP Short Questions in the selected chapters. Switch to Mixed to see all questions."))
                questionMode == 2 && pool.isEmpty() -> layoutQuestions.addView(noteView("No Exercise Short Questions in the selected chapters. Switch to Mixed to see all questions."))
                visible.isEmpty() -> layoutQuestions.addView(noteView("No Short Questions match your search."))
                else -> visible.forEach { layoutQuestions.addView(writtenRow(it, selectedShortIds)) }
            }
        }
        if (manualTab == 2 && (type == PaperType.LONG || type == PaperType.COMBINED)) {
            val eligible = eligibleLongs()
            val alpAvailable = AlpQuestions.hasAlpLong(selectedClassDigits(), currentSubject())
            val exerciseAvailable = eligible.any { AlpQuestions.isExerciseLong(it) }
            val showAllModes = selectedClassDigits() == "9" || selectedClassDigits() == "10"
            if (showAllModes || alpAvailable || exerciseAvailable) layoutQuestions.addView(modeFilterRow(alpAvailable, exerciseAvailable, showAllModes))
            val pool = when {
                questionMode == 1 -> eligible.filter { AlpQuestions.isAlpLong(it) }
                questionMode == 2 -> eligible.filter { AlpQuestions.isExerciseLong(it) }
                else -> eligible
            }
            val visible = pool.filter {
                query.isBlank() || it.question.lowercase().contains(query)
            }
            layoutQuestions.addView(sectionHeader("Long Questions", visible.map { it.id }, selectedLongIds))
            tvLongCounter = counterView()
            layoutQuestions.addView(tvLongCounter)
            when {
                eligible.isEmpty() && longAll.isEmpty() ->
                    layoutQuestions.addView(noteView("No Long Questions available yet for this class/subject. Add data in the 'Longs' tab of the Google Sheet."))
                eligible.isEmpty() -> layoutQuestions.addView(noteView("No Long Questions available for the selected chapters."))
                questionMode == 1 && pool.isEmpty() -> layoutQuestions.addView(noteView("No ALP Long Questions in the selected chapters. Switch to Mixed to see all questions."))
                questionMode == 2 && pool.isEmpty() -> layoutQuestions.addView(noteView("No Exercise Long Questions in the selected chapters. Switch to Mixed to see all questions."))
                visible.isEmpty() -> layoutQuestions.addView(noteView("No Long Questions match your search."))
                else -> visible.forEach { layoutQuestions.addView(writtenRow(it, selectedLongIds, isLong = true)) }
            }
        }
        updateCounters()
    }

    /** Automatic-mode picking: first-N or random selection (no repeats).
     *  A blank/invalid count field means "all available". Returns the picked
     *  list plus an optional shortfall note. */
    private fun <T> applyCount(pool: List<T>, field: EditText, label: String): Pair<List<T>, String?> {
        val n = field.text.toString().toIntOrNull()
        if (n == null || n < 1) return pool to null
        val picked = if (radioSelectRandom.isChecked) pool.shuffled().take(n) else pool.take(n)
        val note = if (n > pool.size) "Only ${pool.size} $label available - all included." else null
        return picked to note
    }

    private fun generate() {
        if (loading) {
            Toast.makeText(this, "Please wait \u2014 questions are loading", Toast.LENGTH_SHORT).show()
            return
        }
        if (currentType() == PaperType.BOARD) {
            generateBoardPattern()
            return
        }
        val type = currentType()
        if (chapterNames.isEmpty()) {
            Toast.makeText(
                this,
                "No chapters are loaded for this subject yet. Check your internet connection or choose another subject.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val selected = selectedChapterLabels()
        if (selected.isEmpty()) {
            Toast.makeText(this, "Select at least one chapter", Toast.LENGTH_SHORT).show()
            return
        }
        var mcqs: List<Question> = emptyList()
        var shorts: List<WrittenQuestion> = emptyList()
        var longs: List<WrittenQuestion> = emptyList()
        var shortfallNote = ""
        if (isManualMode()) {
            if (type == PaperType.MCQS || type == PaperType.COMBINED) {
                mcqs = eligibleMcqs().filter { it.id in selectedMcqIds }
            }
            if (type == PaperType.SHORT || type == PaperType.COMBINED) {
                shorts = eligibleShorts().filter { it.id in selectedShortIds }
            }
            if (type == PaperType.LONG || type == PaperType.COMBINED) {
                longs = eligibleLongs().filter { it.id in selectedLongIds }
            }
            if (mcqs.size + shorts.size + longs.size == 0) {
                Toast.makeText(
                    this,
                    "Select at least one question to include in the paper",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        } else {
            if (type == PaperType.MCQS || type == PaperType.COMBINED) mcqs = eligibleMcqs()
            if (type == PaperType.SHORT || type == PaperType.COMBINED) shorts = eligibleShorts()
            if (type == PaperType.LONG || type == PaperType.COMBINED) longs = eligibleLongs()
            if (radioCustom.isChecked) {
                val notes = mutableListOf<String>()
                if (type == PaperType.MCQS || type == PaperType.COMBINED) {
                    val r = applyCount(mcqs, etCustomCount, "MCQs"); mcqs = r.first; r.second?.let { notes += it }
                }
                if (type == PaperType.SHORT || type == PaperType.COMBINED) {
                    val r = applyCount(shorts, etCountShort, "Short Questions"); shorts = r.first; r.second?.let { notes += it }
                }
                if (type == PaperType.LONG || type == PaperType.COMBINED) {
                    val r = applyCount(longs, etCountLong, "Long Questions"); longs = r.first; r.second?.let { notes += it }
                }
                shortfallNote = notes.joinToString(" ")
            }
            if (mcqs.size + shorts.size + longs.size == 0) {
                Toast.makeText(this, "No questions in the selected chapters", Toast.LENGTH_SHORT).show()
                return
            }
        }
        if (radioRandom.isChecked) {
            mcqs = mcqs.shuffled(); shorts = shorts.shuffled(); longs = longs.shuffled()
        }
        val total = mcqs.size + shorts.size + longs.size
        // Total marks are required: block generation when the selected
        // questions carry no marks at all (MCQs count 1 each, written
        // questions count their sheet marks). The header always prints
        // the computed total, never a blank.
        val totalMarks = mcqs.size + shorts.sumOf { it.marksOrDefault(false) } + longs.sumOf { it.marksOrDefault(true) }
        if (totalMarks <= 0) {
            Toast.makeText(
                this,
                "Total marks are required: the selected questions carry no marks. Please select questions with marks.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val defaultTitle = when (type) {
            PaperType.MCQS -> "MCQs Test Paper"
            PaperType.SHORT -> "Short Questions Paper"
            PaperType.LONG -> "Long Questions Paper"
            PaperType.COMBINED -> "Question Paper"
            PaperType.BOARD -> "Board Pattern Paper"
        }
        val title = etTitle.text.toString().trim().ifBlank { defaultTitle }
        val time = etTime.text.toString().trim().ifBlank { "$total Minutes" }
        val contributing = (mcqs.map { it.chapter } + shorts.map { it.chapterLabel } + longs.map { it.chapterLabel }).distinct()
        val chaptersLabel = when {
            contributing.size == chapterNames.size && contributing.isNotEmpty() -> "Full Book (All Chapters)"
            contributing.size == 1 -> contributing[0]
            contributing.isNotEmpty() -> contributing.joinToString(", ")
            else -> selected.joinToString(", ") { it.substringBefore("|") }
        }
        val data = PaperPdfGenerator.PaperData(
            testTitle = title,
            classLabel = classLabels[spinnerClass.selectedItemPosition.coerceIn(0, classLabels.lastIndex)],
            subject = currentSubject(),
            header = currentHeader(),
            chaptersLabel = chaptersLabel,
            timeAllowed = time,
            mcqs = mcqs,
            shorts = shorts,
            longs = longs,
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val safeSubject = data.subject.replace(Regex("[^A-Za-z0-9]+"), "_")
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "Paper_${safeSubject}_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generate(applicationContext, data, out)
                    else PaperPdfGenerator.generate(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(
                    file, data.classLabel, data.subject, data.chaptersLabel, totalMarks,
                    mcqs.size, shorts.size, longs.size,
                    when (type) {
                        PaperType.MCQS -> "MCQs Test"
                        PaperType.SHORT -> "Short Questions"
                        PaperType.LONG -> "Long Questions"
                        PaperType.COMBINED -> "Mixed Paper"
                        else -> "Board Pattern"
                    }
                )
                layoutActions.visibility = View.VISIBLE
                var msg = "Paper ready: $total questions (${mcqs.size} MCQs, ${shorts.size} Short, ${longs.size} Long) \u2022 ${file.name}"
                if (shortfallNote.isNotBlank()) msg += " $shortfallNote"
                tvStatus.text = msg
                Toast.makeText(this@PaperGeneratorActivity, "Paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 10 English): fixed BISE structure —
     *  Q.1 19 MCQs, Q.2 shorts (any 5 of 8), Q.3-Q.8 from the content pack. */
    private fun generateBoardPattern() {
        val sheet = classSheets[spinnerClass.selectedItemPosition.coerceIn(0, classSheets.lastIndex)]
        val subject = currentSubject()
        if ((sheet == "Class_9th" || sheet == "Class_10th") && subject.equals("Computer Science", ignoreCase = true)) {
            generateBoardPatternCs()
            return
        }
        if ((sheet == "Class_9th" || sheet == "Class_10th") && subject.equals("Urdu", ignoreCase = true)) {
            generateBoardPatternUrdu()
            return
        }
        if (sheet == "Class_11th" && subject.equals("English", ignoreCase = true)) {
            generateBoardPatternEng11()
            return
        }
        if (sheet == "Class_12th" && subject.equals("Physics", ignoreCase = true)) {
            generateBoardPatternPhy12()
            return
        }
        if (sheet == "Class_10th" && subject.equals("Chemistry", ignoreCase = true)) {
            generateBoardPatternChem10()
            return
        }
        if (sheet == "Class_10th" && subject.contains("Tarjuma", ignoreCase = true)) {
            generateBoardPatternTq()
            return
        }
        if (sheet == "Class_10th" && (subject.equals("Mathematics", ignoreCase = true) || subject.equals("Math", ignoreCase = true))) {
            generateBoardPatternMath10()
            return
        }
        val isSixty = ((sheet == "Class_9th" || sheet == "Class_10th") &&
            (subject.equals("Physics", ignoreCase = true) || subject.equals("Biology", ignoreCase = true))) ||
            (sheet == "Class_10th" && subject.equals("Pak Studies", ignoreCase = true)) ||
            (sheet == "Class_9th" && subject.equals("Chemistry", ignoreCase = true))
        if (isSixty) {
            generateBoardPattern60()
            return
        }
        if (sheet == "Class_9th" && subject.equals("English", ignoreCase = true)) {
            generateBoardPatternEng9()
            return
        }
        if (sheet != "Class_10th" || !subject.equals("English", ignoreCase = true)) {
            Toast.makeText(
                this,
                "Board Pattern is available for Class 9/10 Urdu, Class 9 English, Class 10 English, Class 10 Chemistry, Class 10 Tarjuma-tul-Quran, Class 10 Mathematics, Class 11 English, Class 12 Physics, Class 9/10 Computer Science, Class 9/10 Physics, Class 9/10 Biology, Class 10 Pak Studies and Class 9 Chemistry only",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (mcqAll.size < 19) {
            Toast.makeText(
                this,
                "Not enough MCQs loaded yet (${mcqAll.size} found, 19 needed). Check your internet connection.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val diMcqs = mcqAll.filter {
            it.chapter.contains("Direct", ignoreCase = true) &&
                it.chapter.contains("Indirect", ignoreCase = true)
        }
        if (diMcqs.size < 8) {
            Toast.makeText(
                this,
                "Direct and Indirect Speech questions are not loaded yet (needed for Q.6).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (shortAll.size < 8) {
            Toast.makeText(
                this,
                "Not enough Short Questions loaded yet (${shortAll.size} found, 8 needed for Q.2).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val pack = BoardPatternPack.load(applicationContext)
        if (pack == null || pack.q3Paragraphs.isEmpty() || pack.q8Paragraphs.isEmpty() ||
            pack.pairs.size < 8 || pack.essayTopics.size < 3 || pack.paragraphTopics.size < 3 ||
            pack.summaryPoems.isEmpty() || pack.paraphraseSets.isEmpty() || pack.tenSentenceTopics.isEmpty()
        ) {
            Toast.makeText(this, "Board pattern content is missing in this build", Toast.LENGTH_LONG).show()
            return
        }
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)
        val narration = pick(diMcqs, 8).map { q ->
            val sentence = q.questionText
                .replace("Grammar: Choose the correct indirect speech of: ", "")
                .replace("Choose the correct indirect speech of: ", "")
                .trim()
            PaperPdfGenerator.NarrItem(
                sentence,
                q.options.getOrNull(q.correctAnswerIndex) ?: ""
            )
        }
        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.BoardPaperData(
            testTitle = title,
            classLabel = "Class 10th",
            subject = "English",
            header = currentHeader(),
            mcqs = pick(mcqAll, 19),
            shorts = pick(shortAll, 8),
            q3 = pack.q3Paragraphs.random(rnd),
            poemSummary = pack.summaryPoems.random(rnd),
            paraphrase = pack.paraphraseSets.random(rnd),
            essayTopics = pick(pack.essayTopics, 3),
            paragraphTopics = pick(pack.paragraphTopics, 3),
            narration = narration,
            pairs = pick(pack.pairs, 8),
            q8 = pack.q8Paragraphs.random(rnd),
            tenSentenceTopic = pack.tenSentenceTopics.random(rnd),
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_English10_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPattern(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPattern(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, "Class 10th", "English", "Full Book (All Chapters)", 75, 19, 8, 0, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Q.1: 19 MCQs, Q.2-Q.8 complete) \u2022 ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 11 English, PECTAA model paper): 100 marks —
     *  Q.1 20 MCQs; Q.2 prose shorts (any 7 of 10); Q.3 poem shorts (any 5 of 8);
     *  Q.4 play shorts (any 3 of 5); Q.5 letter OR application; Q.6 story;
     *  Q.7 reference / punctuation / pairs; Q.8 translation into Urdu. */
    private fun generateBoardPatternEng11() {
        fun isPlay(q: WrittenQuestion): Boolean {
            val s = (q.chapterName + " " + q.chapterLabel).lowercase()
            return s.contains("play") || s.contains("end of the beginning")
        }
        fun isPoem(q: WrittenQuestion): Boolean {
            val s = (q.chapterName + " " + q.chapterLabel).lowercase()
            return s.contains("poem") || s.contains("poetry") ||
                s.contains("echoing green") || s.contains("winter sundays") ||
                s.contains("ruba") || s.contains("bird came down")
        }
        val prosePool = shortAll.filter { !isPlay(it) && !isPoem(it) }
        val poemPool = shortAll.filter { isPoem(it) && !isPlay(it) }
        val playPool = shortAll.filter { isPlay(it) }
        if (mcqAll.size < 20) {
            Toast.makeText(
                this,
                "Not enough MCQs loaded yet (${mcqAll.size} found, 20 needed). Check your internet connection.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (prosePool.size < 10) {
            Toast.makeText(
                this,
                "Not enough prose Short Questions loaded yet (${prosePool.size} found, 10 needed for Q.2).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (poemPool.size < 8) {
            Toast.makeText(
                this,
                "Not enough poem Short Questions loaded yet (${poemPool.size} found, 8 needed for Q.3).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (playPool.size < 5) {
            Toast.makeText(
                this,
                "Not enough play Short Questions loaded yet (${playPool.size} found, 5 needed for Q.4).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val pack = BoardPatternPack.loadEnglish11(applicationContext)
        if (pack == null || pack.letters.isEmpty() || pack.applications.isEmpty() ||
            pack.stories.size < 2 || pack.pairs.size < 8 || pack.referenceSets.isEmpty() ||
            pack.punctuation.isEmpty() || pack.translationParas.isEmpty() || pack.essayTopics.isEmpty()
        ) {
            Toast.makeText(this, "Board pattern content is missing in this build", Toast.LENGTH_LONG).show()
            return
        }
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)
        val stories = pick(pack.stories, 2)
        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.Eng11BoardPaperData(
            testTitle = title,
            classLabel = "Class 11th",
            subject = "English",
            header = currentHeader(),
            mcqs = pick(mcqAll, 20),
            proseShorts = pick(prosePool, 10),
            poemShorts = pick(poemPool, 8),
            playShorts = pick(playPool, 5),
            letterTopic = pack.letters.random(rnd),
            applicationTopic = pack.applications.random(rnd),
            storyA = stories[0],
            storyB = stories[1],
            refLines = pack.referenceSets.random(rnd).lines,
            punctuation = pack.punctuation.random(rnd),
            pairs = pick(pack.pairs, 8),
            translation = pack.translationParas.random(rnd),
            essayTopic = pack.essayTopics.random(rnd),
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_English11_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPatternEng11(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPatternEng11(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, "Class 11th", "English", "Full Book (All Chapters)", 100, 20, 23, 0, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Q.1: 20 MCQs, Q.2-Q.8 complete) • ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 12 Physics, official pairing scheme): 85 marks —
     *  Q.1 17 MCQs (2 each from Chapters 13-20, 1 from Chapter 21); Q.2 shorts
     *  from Chapters 13-15 (any 8 of 12); Q.3 from Chapters 16-18 (any 8 of 12);
     *  Q.4 from Chapters 19-21 (any 6 of 9); Q.5-Q.9 detailed (any 3 of 5). */
    private fun generateBoardPatternPhy12() {
        fun mcqChapter(q: Question): Int =
            Regex("^Chapter\\s+(\\d+)").find(q.chapter.trim())?.groupValues?.get(1)?.toIntOrNull() ?: -1
        fun wqChapter(q: WrittenQuestion): Int =
            q.chapterNumber.filter { it.isDigit() }.toIntOrNull() ?: -1
        if (mcqAll.size < 17) {
            Toast.makeText(
                this,
                "Not enough MCQs loaded yet (${mcqAll.size} found, 17 needed). Check your internet connection.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)

        // Q.1 chapter distribution per the pairing scheme
        val mcqByCh = mcqAll.groupBy { mcqChapter(it) }
        val pickedMcqs = mutableListOf<Question>()
        for (ch in 13..20) pickedMcqs += pick(mcqByCh[ch] ?: emptyList(), 2)
        pickedMcqs += pick(mcqByCh[21] ?: emptyList(), 1)
        if (pickedMcqs.size < 17) {
            pickedMcqs += pick(mcqAll - pickedMcqs.toSet(), 17 - pickedMcqs.size)
        }
        val mcqs = pickedMcqs.take(17).shuffled(rnd)

        fun shortsQuota(chapters: List<Int>, perChapter: Int, total: Int): List<WrittenQuestion> {
            val out = mutableListOf<WrittenQuestion>()
            for (ch in chapters) {
                out += pick(shortAll.filter { wqChapter(it) == ch }, perChapter)
            }
            if (out.size < total) {
                val rest = shortAll.filter { wqChapter(it) in chapters } - out.toSet()
                out += pick(rest, total - out.size)
            }
            return out.take(total)
        }
        val q2 = shortsQuota(listOf(13, 14, 15), 4, 12)
        if (q2.size < 12) {
            Toast.makeText(
                this,
                "Not enough Short Questions from Chapters 13-15 loaded yet (${q2.size} found, 12 needed for Q.2).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val q3 = shortsQuota(listOf(16, 17, 18), 4, 12)
        if (q3.size < 12) {
            Toast.makeText(
                this,
                "Not enough Short Questions from Chapters 16-18 loaded yet (${q3.size} found, 12 needed for Q.3).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val q4 = shortsQuota(listOf(19, 20, 21), 3, 9)
        if (q4.size < 9) {
            Toast.makeText(
                this,
                "Not enough Short Questions from Chapters 19-21 loaded yet (${q4.size} found, 9 needed for Q.4).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val pairGroups = listOf(listOf(13, 14), listOf(15, 16), listOf(17), listOf(18, 19), listOf(20, 21))
        val detailed = mutableListOf<WrittenQuestion>()
        for (g in pairGroups) {
            val pool = longAll.filter { wqChapter(it) in g }
            if (pool.isNotEmpty()) detailed += pick(pool, 1)
        }
        if (detailed.size < 5) {
            detailed += pick(longAll - detailed.toSet(), 5 - detailed.size)
        }
        if (detailed.size < 5) {
            Toast.makeText(
                this,
                "Not enough Long Questions loaded yet (${longAll.size} found, 5 needed for Q.5-Q.9).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.Phy12BoardPaperData(
            testTitle = title,
            classLabel = "Class 12th",
            subject = "Physics",
            header = currentHeader(),
            mcqs = mcqs,
            q2Shorts = q2,
            q3Shorts = q3,
            q4Shorts = q4,
            detailed = detailed.take(5),
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_Physics12_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPatternPhy12(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPatternPhy12(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, "Class 12th", "Physics", "Full Book (All Chapters)", 85, 17, 33, 5, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Q.1: 17 MCQs, Q.2-Q.9 complete) • ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 10 Chemistry, official pairing scheme):
     *  60 marks — Q.1 12 MCQs (one per chapter), Q.2-Q.4 shorts (any 5 of 8),
     *  Q.5-Q.7 detailed (any 2 of 3). */
    private fun generateBoardPatternChem10() {
        fun mcqChapter(q: Question): Int =
            Regex("^Chapter\\s+(\\d+)").find(q.chapter.trim())?.groupValues?.get(1)?.toIntOrNull() ?: -1
        fun wqChapter(q: WrittenQuestion): Int =
            q.chapterNumber.filter { it.isDigit() }.toIntOrNull() ?: -1
        if (mcqAll.size < 12) {
            Toast.makeText(
                this,
                "Not enough MCQs loaded yet (${mcqAll.size} found, 12 needed). Check your internet connection.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)

        // Q.1: one MCQ from each chapter of the pairing scheme (Ch 25 has none)
        val mcqChapters = listOf(14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26)
        val mcqByCh = mcqAll.groupBy { mcqChapter(it) }
        val pickedMcqs = mutableListOf<Question>()
        for (ch in mcqChapters) pickedMcqs += pick(mcqByCh[ch] ?: emptyList(), 1)
        if (pickedMcqs.size < 12) {
            pickedMcqs += pick(mcqAll - pickedMcqs.toSet(), 12 - pickedMcqs.size)
        }
        val mcqs = pickedMcqs.take(12).shuffled(rnd)

        fun shortsByCounts(counts: Map<Int, Int>, total: Int): List<WrittenQuestion> {
            val out = mutableListOf<WrittenQuestion>()
            for ((ch, n) in counts) {
                out += pick(shortAll.filter { wqChapter(it) == ch }, n)
            }
            if (out.size < total) {
                val rest = shortAll.filter { wqChapter(it) in counts.keys } - out.toSet()
                out += pick(rest, total - out.size)
            }
            return out.take(total)
        }
        val q2 = shortsByCounts(mapOf(14 to 2, 15 to 1, 16 to 1, 17 to 2, 18 to 2), 8)
        if (q2.size < 8) {
            Toast.makeText(
                this,
                "Not enough Short Questions from Chapters 14-18 loaded yet (${q2.size} found, 8 needed for Q.2).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val q3 = shortsByCounts(mapOf(19 to 2, 20 to 2, 21 to 2, 22 to 2), 8)
        if (q3.size < 8) {
            Toast.makeText(
                this,
                "Not enough Short Questions from Chapters 19-22 loaded yet (${q3.size} found, 8 needed for Q.3).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val q4 = shortsByCounts(mapOf(23 to 2, 24 to 2, 25 to 2, 26 to 2), 8)
        if (q4.size < 8) {
            Toast.makeText(
                this,
                "Not enough Short Questions from Chapters 23-26 loaded yet (${q4.size} found, 8 needed for Q.4).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val pairGroups = listOf(listOf(14, 15), listOf(20, 22), listOf(23, 25))
        val detailed = mutableListOf<WrittenQuestion>()
        for (g in pairGroups) {
            val pool = longAll.filter { wqChapter(it) in g }
            if (pool.isNotEmpty()) detailed += pick(pool, 1)
        }
        if (detailed.size < 3) {
            detailed += pick(longAll - detailed.toSet(), 3 - detailed.size)
        }
        if (detailed.size < 3) {
            Toast.makeText(
                this,
                "Not enough Long Questions loaded yet (${longAll.size} found, 3 needed for Q.5-Q.7).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.Chem10BoardPaperData(
            testTitle = title,
            classLabel = "Class 10th",
            subject = "Chemistry",
            header = currentHeader(),
            mcqs = mcqs,
            q2Shorts = q2,
            q3Shorts = q3,
            q4Shorts = q4,
            detailed = detailed.take(3),
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_Chemistry10_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPatternChem10(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPatternChem10(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, "Class 10th", "Chemistry", "Full Book (All Chapters)", 60, 12, 24, 3, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Q.1: 12 MCQs, Q.2-Q.7 complete) • ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 10 Mathematics, official PCTB pairing scheme):
     *  75 marks, 2:30 hours - Objective (20 min): Q.1 15 MCQs (1 each from
     *  Chapters 1-8 and 10; 2 each from Chapters 9, 11, 12). Subjective (2:10):
     *  Part-I Q.2 shorts Chapters 1-4, Q.3 Chapters 5-8, Q.4 Chapters 9-12
     *  (any 6 of 9 each); Part-II any 2 of Q.5 (Ch 1+2), Q.6 (Ch 3+4),
     *  Q.7 (Ch 5+7) with (a)/(b) parts of 4 marks; Part-III any 1 of
     *  Q.8 (Ch 6 + Ch 8 or 11), Q.9 (Ch 10 + Ch 9 or 12). */
    private fun generateBoardPatternMath10() {
        fun mcqChapter(q: Question): Int =
            Regex("^Chapter\\s+(\\d+)").find(q.chapter.trim())?.groupValues?.get(1)?.toIntOrNull() ?: -1
        fun wqChapter(q: WrittenQuestion): Int =
            q.chapterNumber.filter { it.isDigit() }.toIntOrNull() ?: -1
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)

        // Q.1 - chapter-exact MCQ spread from the pairing scheme
        if (mcqAll.size < 15) {
            Toast.makeText(
                this,
                "Not enough MCQs loaded yet (${mcqAll.size} found, 15 needed). Check your internet connection.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val spread = linkedMapOf(1 to 1, 2 to 1, 3 to 1, 4 to 1, 5 to 1, 6 to 1, 7 to 1, 8 to 1, 9 to 2, 10 to 1, 11 to 2, 12 to 2)
        val mcqByCh = mcqAll.groupBy { mcqChapter(it) }
        val pickedMcqs = mutableListOf<Question>()
        for ((ch, n) in spread) pickedMcqs += pick(mcqByCh[ch] ?: emptyList(), n)
        if (pickedMcqs.size < 15) {
            pickedMcqs += pick(mcqAll - pickedMcqs.toSet(), 15 - pickedMcqs.size)
        }
        val mcqs = pickedMcqs.take(15).shuffled(rnd)

        // Q.2-Q.4 - nine shorts per chapter group (any 6 attempted by students)
        fun groupShorts(chapters: List<Int>, preferred: Map<Int, Int>, label: String): List<WrittenQuestion>? {
            val out = mutableListOf<WrittenQuestion>()
            for ((ch, n) in preferred) {
                out += pick(shortAll.filter { wqChapter(it) == ch }, n)
            }
            if (out.size < 9) {
                val rest = shortAll.filter { wqChapter(it) in chapters } - out.toSet()
                out += pick(rest, 9 - out.size)
            }
            if (out.size < 9) {
                Toast.makeText(
                    this,
                    "Not enough Short Questions from Chapters ${chapters.first()}-${chapters.last()} loaded yet (${out.size} found, 9 needed for $label).",
                    Toast.LENGTH_LONG
                ).show()
                return null
            }
            return out.take(9)
        }
        val q2 = groupShorts(listOf(1, 2, 3, 4), mapOf(1 to 3, 2 to 2, 3 to 2, 4 to 2), "Q.2") ?: return
        val q3 = groupShorts(listOf(5, 6, 7, 8), mapOf(5 to 3, 6 to 2, 7 to 2, 8 to 2), "Q.3") ?: return
        val q4 = groupShorts(listOf(9, 10, 11, 12), mapOf(9 to 3, 10 to 2, 11 to 2, 12 to 2), "Q.4") ?: return

        // Part-II / Part-III long questions with (a) + (b) parts
        fun longFrom(ch: Int): WrittenQuestion? = pick(longAll.filter { wqChapter(it) == ch }, 1).firstOrNull()
        fun longPair(aCh: Int, bCh: Int, label: String): Pair<WrittenQuestion, WrittenQuestion>? {
            val a = longFrom(aCh)
            val b = longFrom(bCh)
            if (a == null || b == null) {
                val missing = if (a == null) aCh else bCh
                Toast.makeText(
                    this,
                    "Long Questions for Chapter $missing are not available yet (needed for $label).",
                    Toast.LENGTH_LONG
                ).show()
                return null
            }
            return a to b
        }
        fun longPairAlt(aCh: Int, bFirst: Int, bAlt: Int, label: String): Pair<WrittenQuestion, WrittenQuestion>? {
            val a = longFrom(aCh)
            val b = longFrom(bFirst) ?: longFrom(bAlt)
            if (a == null || b == null) {
                Toast.makeText(
                    this,
                    "Long Questions for Chapter ${if (a == null) aCh else bFirst} are not available yet (needed for $label).",
                    Toast.LENGTH_LONG
                ).show()
                return null
            }
            return a to b
        }
        val p5 = longPair(1, 2, "Q.5") ?: return
        val p6 = longPair(3, 4, "Q.6") ?: return
        val p7 = longPair(5, 7, "Q.7") ?: return
        val p8 = longPairAlt(6, 8, 11, "Q.8") ?: return
        val p9 = longPairAlt(10, 9, 12, "Q.9") ?: return

        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.Math10BoardPaperData(
            testTitle = title,
            classLabel = "Class 10th",
            subject = "Mathematics",
            header = currentHeader(),
            mcqs = mcqs,
            q2Shorts = q2,
            q3Shorts = q3,
            q4Shorts = q4,
            partII = listOf(p5, p6, p7),
            partIII = listOf(p8, p9),
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_Math10_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPatternMath10(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPatternMath10(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, "Class 10th", "Mathematics", "Full Book (All Chapters)", 75, 15, 27, 10, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Q.1: 15 MCQs, Q.2-Q.9 complete) \u2022 ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 9 Computer Science): fixed BISE structure —
     *  Q.1 10 MCQs, Q.2-Q.4 shorts (any 4 of 6 each), Q.5-Q.7 longs (any 2 of 3). */
    private fun generateBoardPatternCs() {
        if (mcqAll.size < 10) {
            Toast.makeText(
                this,
                "Not enough MCQs loaded yet (${mcqAll.size} found, 10 needed). Check your internet connection.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (shortAll.size < 18) {
            Toast.makeText(
                this,
                "Not enough Short Questions loaded yet (${shortAll.size} found, 18 needed for Q.2-Q.4).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (longAll.size < 3) {
            Toast.makeText(
                this,
                "Not enough Long Questions loaded yet (${longAll.size} found, 3 needed for Q.5-Q.7).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)
        val shortPool = pick(shortAll, 18)
        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val csClass = classSheets[spinnerClass.selectedItemPosition.coerceIn(0, classSheets.lastIndex)]
        val data = PaperPdfGenerator.CsBoardPaperData(
            testTitle = title,
            classLabel = if (csClass == "Class_10th") "Class 10th" else "Class 9th",
            subject = "Computer Science",
            header = currentHeader(),
            mcqs = pick(mcqAll, 10),
            shortSections = listOf(shortPool.take(6), shortPool.drop(6).take(6), shortPool.drop(12).take(6)),
            longs = pick(longAll, 3),
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_CS" + (if (csClass == "Class_10th") "10" else "9") + "_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPatternCs(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPatternCs(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, data.classLabel, "Computer Science", "Full Book (All Chapters)", 50, 10, 18, 3, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Q.1: 10 MCQs, Q.2-Q.4 Shorts, Q.5-Q.7 Longs) • ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (60 marks — Physics/Biology Class 9 & 10, Pak Studies
     *  Class 10, Chemistry Class 9): Q.1 12 MCQs spread round-robin across the
     *  subject's chapters; Q.2-Q.4 shorts (any 5 of 8 each) drawn from three
     *  contiguous chapter groups (shortfalls filled from the whole pool);
     *  Q.5-Q.7 one long each from the three groups (any 2 of 3). */
    private fun generateBoardPattern60() {
        val subject = currentSubject()
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)

        fun mcqChapter(q: Question): Int =
            Regex("""Chapter\s*(\d+)""").find(q.chapter)?.groupValues?.get(1)?.toIntOrNull() ?: -1
        fun wqChapter(q: WrittenQuestion): Int =
            q.chapterNumber.filter { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE

        if (mcqAll.size < 12) {
            Toast.makeText(
                this,
                "Not enough MCQs loaded yet (${mcqAll.size} found, 12 needed). Note: Class 9 Chemistry has no MCQs in the source book, so its board pattern paper cannot be generated yet.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (shortAll.size < 24) {
            Toast.makeText(
                this,
                "Not enough Short Questions loaded yet (${shortAll.size} found, 24 needed for Q.2-Q.4).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (longAll.size < 3) {
            Toast.makeText(
                this,
                "Not enough Long Questions loaded yet (${longAll.size} found, 3 needed for Q.5-Q.7).",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Q.1 — 12 MCQs, round-robin across chapters so every chapter is covered.
        val perChapter = mcqAll.filter { mcqChapter(it) > 0 }
            .groupBy { mcqChapter(it) }.toSortedMap()
            .mapValues { (_, v) -> v.shuffled(rnd).toMutableList() }
        val mcqs = mutableListOf<Question>()
        while (mcqs.size < 12 && perChapter.values.any { it.isNotEmpty() }) {
            for (list in perChapter.values) {
                if (mcqs.size < 12 && list.isNotEmpty()) mcqs += list.removeAt(0)
            }
        }
        if (mcqs.size < 12) {
            Toast.makeText(
                this,
                "Could not spread 12 MCQs across chapters (only ${mcqs.size} chapter-tagged MCQs found).",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Q.2-Q.4 — chapters (sorted) split into three contiguous groups.
        val chapters = shortAll.map { wqChapter(it) }.filter { it != Int.MAX_VALUE }.distinct().sorted()
        val groupSize = ((chapters.size + 2) / 3).coerceAtLeast(1)
        val groups = chapters.chunked(groupSize).toMutableList()
        while (groups.size < 3) groups += emptyList<Int>()
        fun pickShorts(chaps: List<Int>, n: Int): List<WrittenQuestion> {
            val inGroup = shortAll.filter { wqChapter(it) in chaps }.shuffled(rnd)
            if (inGroup.size >= n) return inGroup.take(n)
            val rest = shortAll.filter { it !in inGroup }.shuffled(rnd)
            return (inGroup + rest).take(n)
        }
        val shortSections = groups.take(3).map { pickShorts(it, 8) }
        fun pickLong(chaps: List<Int>): WrittenQuestion? {
            val inGroup = longAll.filter { wqChapter(it) in chaps }.shuffled(rnd)
            return (if (inGroup.isNotEmpty()) inGroup else longAll.shuffled(rnd)).firstOrNull()
        }
        val longs = groups.take(3).mapNotNull { pickLong(it) }

        val classLabel = classLabels[spinnerClass.selectedItemPosition.coerceIn(0, classLabels.lastIndex)]
        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.SixtyBoardPaperData(
            testTitle = title,
            classLabel = classLabel,
            subject = subject,
            header = currentHeader(),
            mcqs = mcqs,
            shortSections = shortSections,
            longs = longs,
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_60_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPattern60(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPattern60(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, classLabel, subject, "Full Book (All Chapters)", 60, 12, 24, 3, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Q.1: 12 MCQs, Q.2-Q.4 Shorts, Q.5-Q.7 Longs) • ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 9 English, Pairing Scheme 2027): 75 marks —
     *  Q.1 19 MCQs (verbs 5, spelling 4, meanings 5, grammar 5); Q.2 shorts
     *  (attempt 3 of 5 + 1 of 2); Q.3 translate into Urdu (any 2 of 3);
     *  Q.4 poem summary; Q.5 sentences (any 5 of 8); Q.6 letter/story/dialogue
     *  (any 1 of 3); Q.7 comprehension (passage + 5 questions from its
     *  chapter); Q.8 translate into English (any 5 of 8); Q.9 voice (5). */
    private fun generateBoardPatternEng9() {
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)

        val pack = BoardPatternPack.loadEnglish9(applicationContext)
        if (pack == null || pack.translations.size < 3 || pack.summaries.isEmpty() ||
            pack.words.size < 8 || pack.prompts.size < 3 || pack.urduToEnglish.size < 8 ||
            pack.passages.isEmpty()
        ) {
            Toast.makeText(this, "Board pattern content is missing in this build", Toast.LENGTH_LONG).show()
            return
        }

        // Q.1 pools — classify the live Class_9th English MCQs by question text,
        // topping up from the content pack if a live pool runs short.
        fun poolOf(t: String): String {
            val l = t.lowercase()
            return when {
                l.contains("correct spelling") -> "spelling"
                l.contains("means") || l.contains("synonym") || l.contains("antonym") || l.contains("meaning of") -> "meanings"
                l.contains("passive") || l.contains(" voice") -> "voice"
                l.contains("verb") || l.contains("form of") || l.contains("correct form") -> "verbs"
                else -> "grammar"
            }
        }
        val live = mcqAll.groupBy { poolOf(it.questionText) }
        fun pool(key: String, packPool: List<BoardPatternPack.Eng9Mcq>, quota: Int): List<Question> {
            val out = (live[key] ?: emptyList()).shuffled(rnd).toMutableList()
            if (out.size < quota) {
                val used = out.map { it.id }.toSet()
                val extra = packPool.filter { it.id !in used }.map {
                    Question(it.id, "9", "English", "Grammar", it.question, it.options, it.correct, it.answer)
                }
                out += extra.shuffled(rnd).take(quota - out.size)
            }
            return out.shuffled(rnd).take(quota)
        }
        // NOTE: verbs and voice use live-sheet items ONLY — no verb-form or
        // voice MCQs exist in the English-9 sources yet, and topping these two
        // pools up from grammar would print mislabeled questions. The guards
        // below will honestly report the missing pools until such MCQs arrive.
        val verbs = (live["verbs"] ?: emptyList()).shuffled(rnd).take(5)
        val spelling = pool("spelling", pack.spelling, 4)
        val meanings = pool("meanings", pack.meanings, 5)
        val grammar = pool("grammar", pack.grammar, 5)
        val voice = (live["voice"] ?: emptyList()).shuffled(rnd).take(5)
        val poolChecks = listOf(
            Triple("Form of Verbs", verbs, 5), Triple("Correct Spelling", spelling, 4),
            Triple("Correct Meanings", meanings, 5), Triple("Grammar", grammar, 5),
            Triple("Active/Passive Voice", voice, 5)
        )
        for ((name, list, need) in poolChecks) {
            if (list.size < need) {
                val hint = if (list.isEmpty())
                    "Questions for this section are not available in the question bank yet."
                else "Check your internet connection."
                Toast.makeText(
                    this,
                    "Not enough '$name' MCQs loaded yet (${list.size} found, $need needed). $hint",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        if (shortAll.size < 7) {
            Toast.makeText(
                this,
                "Not enough Short Questions loaded yet (${shortAll.size} found, 7 needed for Q.2).",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Q.7 — a passage whose chapter has at least 5 short questions.
        fun chapNum(wq: WrittenQuestion): Int? = wq.chapterNumber.filter { it.isDigit() }.toIntOrNull()
        val viable = pack.passages.filter { p -> shortAll.count { chapNum(it) == p.chapter } >= 5 }
        if (viable.isEmpty()) {
            Toast.makeText(
                this,
                "Not enough short questions in any passage chapter for the Q.7 comprehension section.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val passage = viable.random(rnd)
        val q7Questions = pick(shortAll.filter { chapNum(it) == passage.chapter }, 5)

        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.Eng9BoardPaperData(
            testTitle = title,
            classLabel = "Class 9th",
            subject = "English",
            header = currentHeader(),
            verbs = verbs,
            spelling = spelling,
            meanings = meanings,
            grammar = grammar,
            voice = voice,
            q2Shorts = pick(shortAll, 7),
            q3Translations = pick(pack.translations, 3),
            q4Summary = pack.summaries.random(rnd),
            q5Words = pick(pack.words, 8),
            q6Prompts = pick(pack.prompts, 3),
            q7Passage = passage,
            q7Questions = q7Questions,
            q8Options = pick(pack.urduToEnglish, 8),
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_English9_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPatternEng9(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPatternEng9(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, "Class 9th", "English", "Full Book (All Chapters)", 75, 19, 12, 0, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Q.1: 19 MCQs, Q.2-Q.9 complete) • ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 10 Tarjuma-tul-Quran): 50 marks —
     *  Q.1 10 MCQs; Q.2 shorts (any 5 of 8); Q.3 word meanings (any 5 of 8);
     *  Q.4 ayat translation (any 3 of 5); Q.5 detailed (any 1 of 2). */
    private fun generateBoardPatternTq() {
        val tqPrefix = "درج ذیل آیت کا بامحاورہ ترجمہ کریں:"
        val ayatPool = longAll.filter { it.question.startsWith(tqPrefix) }
            .map { it.copy(question = it.question.removePrefix(tqPrefix).trim()) }
        val qaLongPool = longAll.filterNot { it.question.startsWith(tqPrefix) }
        if (mcqAll.size < 10) {
            Toast.makeText(
                this,
                "Not enough MCQs loaded yet (${mcqAll.size} found, 10 needed). Check your internet connection.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (shortAll.size < 8) {
            Toast.makeText(
                this,
                "Not enough Short Questions loaded yet (${shortAll.size} found, 8 needed for Q.2).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (ayatPool.size < 5) {
            Toast.makeText(
                this,
                "Not enough Ayat Translation questions loaded yet (${ayatPool.size} found, 5 needed for Q.4).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (qaLongPool.size < 2) {
            Toast.makeText(
                this,
                "Not enough Long Questions loaded yet (${qaLongPool.size} found, 2 needed for Q.5).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val meanings = BoardPatternPack.loadTarjuma(applicationContext)
        if (meanings.size < 8) {
            Toast.makeText(
                this,
                "Not enough Word Meanings loaded yet (${meanings.size} found, 8 needed for Q.3).",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)
        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.TqBoardPaperData(
            testTitle = title,
            classLabel = "Class 10th",
            subject = currentSubject(),
            header = currentHeader(),
            mcqs = pick(mcqAll, 10),
            shorts = pick(shortAll, 8),
            meanings = pick(meanings, 8),
            ayat = pick(ayatPool, 5),
            longs = pick(qaLongPool, 2),
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_TQ10_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPatternTq(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPatternTq(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, data.classLabel, data.subject, "Full Book (All Chapters)", 50, 10, 8, 7, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Tarjuma: 10 MCQs, Q.2 Shorts, Q.3 Meanings, Q.4 Ayat Translation, Q.5 Detailed) • ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Board Pattern paper (Class 9/10 Urdu) — the real BISE structure from the
     *  board paper the user photographed: Q.1 15 MCQs; Q.2 ashaar tashreeh
     *  (Nazm 3 + Ghazal 2, 10=2x5); Q.3 ibarat tashreeh (10=5+5); Q.4 short
     *  answers (any 5 of 8, 10=2x5); Q.5 khulasa (any 1 of 2, 5); Q.6 markazi
     *  khayal (5=1+4); Q.7 khat / darkhwast (10) — or mazmoon where the book
     *  files essays instead; Q.8 kahani / mukalma (5); Q.9 muhawaray (5).
     *  Every pool comes from the sheet; nothing is invented. */
    private fun generateBoardPatternUrdu() {
        val sheet = classSheets[spinnerClass.selectedItemPosition.coerceIn(0, classSheets.lastIndex)]
        val rnd = kotlin.random.Random.Default
        fun <T> pick(list: List<T>, n: Int): List<T> = list.shuffled(rnd).take(n)
        fun fail(msg: String): Boolean {
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            return true
        }
        fun portion(wq: WrittenQuestion) = PaperSections.urduPortion(wq.chapterName)

        if (mcqAll.size < 15) { fail("Not enough MCQs loaded yet (${mcqAll.size} found, 15 needed). Check your internet connection."); return }
        val nazmAny = longAll.filter { portion(it) == PaperSections.NAZM }
        val nazmT = nazmAny.filter { it.question.contains("تشریح") }
        val ghazalAny = longAll.filter { portion(it) == PaperSections.GHAZAL }
        val ghazalT = ghazalAny.filter { it.question.contains("تشریح") }
        val q2a = pick(if (nazmT.size >= 3) nazmT else nazmAny, 3)
        val q2bPool = if (ghazalT.isNotEmpty()) ghazalT else ghazalAny
        val q2b = pick(if (q2bPool.isNotEmpty()) q2bPool else nazmAny.filter { it !in q2a }, 2)
        if (q2a.size < 3 || q2b.size < 2) { fail("Not enough Tashreeh questions loaded yet for Q.2."); return }
        val tafheem = longAll.filter { it.chapterNumber == "21" }
        val asbaqAny = longAll.filter { portion(it) == PaperSections.ASBAQ }
        val asbaqT = asbaqAny.filter { it.question.contains("تشریح") }
        val q3 = pick(if (tafheem.size >= 2) tafheem else if (asbaqT.size >= 2) asbaqT else asbaqAny, 2)
        if (q3.size < 2) { fail("Not enough Ibarat Tashreeh questions loaded yet for Q.3."); return }
        val asbaqShorts = shortAll.filter { portion(it) == PaperSections.ASBAQ }
        val q4 = pick(if (asbaqShorts.size >= 8) asbaqShorts else shortAll, 8)
        if (q4.size < 8) { fail("Not enough Short Questions loaded yet (${q4.size} found, 8 needed for Q.4)."); return }
        val khulasa = asbaqAny.filter { it.question.contains("خلاصہ") }
        val q5 = pick(if (khulasa.isNotEmpty()) khulasa else asbaqAny, 2)
        if (q5.isEmpty()) { fail("No Khulasa question loaded yet for Q.5."); return }
        val markazi = (longAll + shortAll).filter { it.question.contains("مرکزی خیال") }.distinctBy { it.question }
        var q6 = pick(markazi, 2)
        var q6Fallback = false
        if (q6.isEmpty()) {
            q6 = pick(nazmAny, 1)
            q6Fallback = true
        }
        if (q6.isEmpty()) { fail("No Markazi Khayal question loaded yet for Q.6."); return }
        val khatPool = (longAll + shortAll).filter {
            it.question.contains("خط") || it.question.contains("درخواست")
        }.distinctBy { it.question }
        val mazPool = longAll.filter { it.chapterNumber == "23" }
        val q7Kind: String
        val q7: List<WrittenQuestion>
        if (khatPool.size >= 2) { q7 = pick(khatPool, 2); q7Kind = "KHAT" }
        else if (mazPool.size >= 3) { q7 = pick(mazPool, 3); q7Kind = "MAZMOON" }
        else { fail("Not enough Khat / Darkhwast questions loaded yet for Q.7."); return }
        val kahaniPool = (longAll + shortAll).filter {
            it.question.contains("کہانی") || it.question.contains("مکالم")
        }.distinctBy { it.question }
        val q8 = pick(kahaniPool, 2)
        if (q8.isEmpty()) { fail("No Kahani / Mukalma question loaded yet for Q.8."); return }
        val idiomPool = shortAll.filter { it.question.contains("محاور") || it.question.contains("ضرب المثل") }
        val q9 = pick(idiomPool, 7)
        if (q9.size < 5) { fail("Not enough Muhawaray questions loaded yet (${q9.size} found, 5 needed for Q.9)."); return }

        val classLabel = classLabels[spinnerClass.selectedItemPosition.coerceIn(0, classLabels.lastIndex)]
        val typedTitle = etTitle.text.toString().trim()
        val title = if (typedTitle.isBlank() || typedTitle == "Question Paper") {
            "Board Pattern Paper"
        } else typedTitle
        val data = PaperPdfGenerator.UrduBoardPaperData(
            testTitle = title,
            classLabel = classLabel,
            subject = currentSubject(),
            header = currentHeader(),
            mcqs = pick(mcqAll, 15),
            q2a = q2a, q2aLabel = portion(q2a.first()),
            q2b = q2b, q2bLabel = portion(q2b.first()),
            q3 = q3, q4 = q4, q5 = q5,
            q6 = q6, q6Fallback = q6Fallback,
            q7 = q7, q7Kind = q7Kind,
            q8 = q8, q9 = q9, q9Attempt = if (q9.size >= 7) 5 else q9.size,
            includeAnswers = radioSolved.isChecked
        )
        btnGenerate.isEnabled = false
        tvStatus.text = "Generating paper..."
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val docx = isDocx()
                    val out = File(papersDir(), "BoardPattern_Urdu_$ts." + if (docx) "docx" else "pdf")
                    if (docx) PaperDocxGenerator.generateBoardPatternUrdu(applicationContext, data, out)
                    else PaperPdfGenerator.generateBoardPatternUrdu(applicationContext, data, out)
                }
            } catch (e: Exception) {
                null
            }
            btnGenerate.isEnabled = true
            if (file != null && file.exists()) {
                lastFile = file
                recordGeneratedPaper(file, data.classLabel, data.subject, "Full Book (All Chapters)", 75, 15, 15, 15, "Board Pattern")
                layoutActions.visibility = View.VISIBLE
                tvStatus.text = "Paper ready: Board Pattern Paper (Urdu: 15 MCQs, Q.2 Tashreeh, Q.3 Ibarat, Q.4 Shorts, Q.5 Khulasa, Q.6 Markazi Khayal, Q.7 Khat/Darkhwast, Q.8 Kahani/Mukalma, Q.9 Muhawaray) \u2022 ${file.name}"
                Toast.makeText(this@PaperGeneratorActivity, "Board Pattern paper generated", Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "Paper generation failed. Please try again."
            }
        }
    }

    /** Generated papers live in the app-specific external folder (not the
     *  internal cache): external viewers such as MS Word open them reliably
     *  through the FileProvider external-files path. */
    private fun papersDir(): File {
        val base = getExternalFilesDir(null) ?: cacheDir
        return File(base, "papers").apply { mkdirs() }
    }

    private fun pdfUri(file: File) =
        FileProvider.getUriForFile(this, "$packageName.fileprovider", file)

    private fun isDocx(): Boolean = radioFormatDocx.isChecked

    private fun mimeFor(file: File): String =
        if (file.extension.equals("docx", ignoreCase = true)) {
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        } else {
            "application/pdf"
        }

    private fun previewPdf() {
        val file = lastFile ?: return
        try {
            val uri = pdfUri(file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeFor(file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = android.content.ClipData.newRawUri(null, uri)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "No viewer app found for this file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sharePdf() {
        val file = lastFile ?: return
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeFor(file)
                putExtra(Intent.EXTRA_STREAM, pdfUri(file))
                putExtra(Intent.EXTRA_SUBJECT, "StudyPoint Question Paper")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share Paper"))
        } catch (e: Exception) {
            Toast.makeText(this, "Sharing failed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun savePdf() {
        val file = lastFile ?: return
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeFor(file)
            putExtra(Intent.EXTRA_TITLE, file.name)
        }
        saveLauncher.launch(intent)
    }

    // --- Matching helpers (same logic as the practice quiz / test generator) ---

    private fun subjectsMatch(questionSubject: String, selectedSubject: String): Boolean {
        val q = questionSubject.lowercase().trim()
        val s = selectedSubject.lowercase().trim()
        if (q == s) return true
        val aliases = mapOf(
            "mathematics" to listOf("math", "mathematics"),
            "math" to listOf("math", "mathematics"),
            "computer science" to listOf("computer", "computer science", "cs"),
            "computer" to listOf("computer", "computer science", "cs"),
            "tarjuma-tul-quran" to listOf("tarjuma", "quran", "tarjuma-tul-quran"),
            "tarjumatulquran" to listOf("tarjuma", "quran", "tarjuma-tul-quran"),
            "pak studies" to listOf("pak studies", "pakistan studies", "pak study"),
            "pakistan studies" to listOf("pak studies", "pakistan studies")
        )
        val terms = aliases[s] ?: listOf(s)
        fun words(text: String): List<String> =
            text.split(Regex("[^a-z]+")).filter { it.isNotBlank() }
        val qWords = words(q)
        return terms.any { term ->
            q == term || qWords.contains(term) || (q.length >= 3 && words(term).contains(q))
        }
    }

    private fun chapterNumber(text: String): Int? =
        Regex("""chapter\s*(\d+)""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""\d+""").find(text)?.value?.toIntOrNull()
}
