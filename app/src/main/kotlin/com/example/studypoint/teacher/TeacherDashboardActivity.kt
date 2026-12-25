package com.example.studypoint.teacher

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.studypoint.AppUpdateInfo
import com.example.studypoint.ProfileActivity
import com.example.studypoint.checkForAppUpdate
import com.example.studypoint.downloadAndInstallApk
import com.example.studypoint.R
import com.example.studypoint.RoleSelectionActivity
import com.example.studypoint.practicetest.PaperGeneratorActivity
import com.example.studypoint.practicetest.QuestionBankStats
import com.google.firebase.auth.FirebaseAuth
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Teacher Dashboard — exactly four primary cards:
 * Paper Generator, Student Data, Award List, Award List Create.
 */
class TeacherDashboardActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var quoteIndex = 0

    private val quotes = listOf(
        "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ وَعَلَى آلِ مُحَمَّدٍ" to
            "Allahumma Salli 'Ala Muhammadin Wa 'Ala Aali Muhammad",
        "رَبِّ زِدْنِي عِلْمًا" to
            "My Lord, increase me in knowledge. (Surah Taha 20:114)",
        "الْعِلْمُ خَيْرٌ مِنَ الْمَالِ" to
            "Knowledge is better than wealth. (Hazrat Ali RA)",
        "طَلَبُ الْعِلْمِ فَرِيضَةٌ عَلَى كُلِّ مُسْلِمٍ" to
            "Seeking knowledge is an obligation upon every Muslim."
    )

    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, 20_000)
        }
    }

    private val quoteTick = object : Runnable {
        override fun run() {
            quoteIndex = (quoteIndex + 1) % quotes.size
            showQuote()
            handler.postDelayed(this, 5_000)
        }
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_teacher_dashboard)
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        title = "Teacher Dashboard"
        checkForAppUpdatePrompt()

        // First app run only: ask "Select Your Board" HERE, on the
        // dashboard, so the dashboard is visible behind the dialog
        // (v2.0-125). Cancel keeps Punjab for this session without
        // saving, so it asks again next launch.
        if (!com.example.studypoint.TextbookBoard.isBoardSaved(this)) {
            try {
                com.example.studypoint.TextbookBoard.showBoardPicker(
                    this,
                    onChosen = { },
                    onCancel = { }
                )
            } catch (_: Exception) {
                // Dashboard stays usable even if the dialog fails.
            }
        }

        val user = FirebaseAuth.getInstance().currentUser
        val name = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Teacher"
        findViewById<TextView>(R.id.txtWelcome).text = "Welcome, $name!"

        findViewById<LinearLayout>(R.id.cardPaper).setOnClickListener {
            startActivity(Intent(this, PaperGeneratorActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardTeacherTools).setOnClickListener {
            startActivity(Intent(this, TeacherToolsActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardStudents).setOnClickListener {
            startActivity(Intent(this, StudentDataActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardAwardView).setOnClickListener {
            startActivity(Intent(this, AwardListsActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardAwardCreate).setOnClickListener {
            startActivity(Intent(this, CreateAwardListActivity::class.java))
        }
        findViewById<Button>(R.id.btnProfile).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardBoards).setOnClickListener {
            startActivity(Intent(this, com.example.studypoint.BoardsActivity::class.java))
        }
        findViewById<Button>(R.id.btnWhatsApp).setOnClickListener {
            com.example.studypoint.SocialMediaManager.openWhatsApp(this)
        }
        findViewById<Button>(R.id.btnYouTube).setOnClickListener {
            com.example.studypoint.SocialMediaManager.openYouTubeChannel(this)
        }
        findViewById<LinearLayout>(R.id.cardQuote).setOnClickListener {
            handler.removeCallbacks(quoteTick)
            quoteIndex = (quoteIndex + 1) % quotes.size
            showQuote()
            handler.postDelayed(quoteTick, 5_000)
        }
        showQuote()
        handler.post(clockTick)
        handler.postDelayed(quoteTick, 5_000)

        findViewById<TextView>(R.id.btnSwitchRole).setOnClickListener {
            startActivity(
                Intent(this, RoleSelectionActivity::class.java)
                    .putExtra(RoleSelectionActivity.EXTRA_CHANGE_MODE, true)
            )
        }
        findViewById<LinearLayout>(R.id.cardPapers).setOnClickListener {
            startActivity(Intent(this, MyPapersActivity::class.java))
        }
        TeacherBottomNav.setup(this, TeacherBottomNav.Tab.HOME)
        loadTeacherStats()
    }

    // --- Question Bank stats + Past Activities (live) ---

    private fun loadTeacherStats() {
        // Instant paint from the last saved snapshot, then refresh live.
        QuestionBankStats.loadCached(this)?.let { applyBankSnapshot(it) }
        lifecycleScope.launch {
            val snap = try {
                QuestionBankStats.load(this@TeacherDashboardActivity)
            } catch (e: Exception) {
                null
            }
            if (snap != null) applyBankSnapshot(snap)
        }
        TeacherRepository.loadGeneratedPapers(
            onOk = { list -> applyPastActivities(list) },
            onErr = { /* keep the zero state */ }
        )
    }

    private fun applyBankSnapshot(snap: QuestionBankStats.BankSnapshot) {
        findViewById<TextView>(R.id.txtStatTotalQuestions).text =
            QuestionBankStats.formatCount(snap.total.total)
        findViewById<TextView>(R.id.txtStatMcqs).text =
            QuestionBankStats.formatCount(snap.total.mcqs)
        findViewById<TextView>(R.id.txtStatSubjects).text =
            QuestionBankStats.SUBJECT_COMBOS.toString()
        findViewById<DonutChartView>(R.id.donutQuestions).setCounts(
            snap.total.mcqs, snap.total.shorts, snap.total.longs
        )
        findViewById<TextView>(R.id.txtDonutMcqs).text =
            "● MCQs — ${QuestionBankStats.formatCount(snap.total.mcqs)}"
        findViewById<TextView>(R.id.txtDonutShort).text =
            "● Short — ${QuestionBankStats.formatCount(snap.total.shorts)}"
        findViewById<TextView>(R.id.txtDonutLong).text =
            "● Long — ${QuestionBankStats.formatCount(snap.total.longs)}"
    }

    private fun applyPastActivities(papers: List<SavedPaper>) {
        val totalQuestions = papers.sumOf { it.totalQuestions }
        findViewById<TextView>(R.id.txtPapersGenerated).text = papers.size.toString()
        findViewById<TextView>(R.id.txtQuestionsUsed).text =
            QuestionBankStats.formatCount(totalQuestions)
        findViewById<TextView>(R.id.txtNoPapersHint).visibility =
            if (papers.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        handler.removeCallbacks(clockTick)
        handler.removeCallbacks(quoteTick)
        super.onDestroy()
    }

    private fun showQuote() {
        val (arabic, meaning) = quotes[quoteIndex]
        findViewById<TextView>(R.id.txtQuoteArabic).text = arabic
        findViewById<TextView>(R.id.txtQuoteMeaning).text = meaning
    }

    private fun updateClock() {
        val now = Date()
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
        val date = SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault()).format(now)
        var hijri = ""
        try {
            // Pakistan (Ruet-e-Hilal) runs one day behind the Umalqura calendar.
            val hd = java.time.chrono.HijrahDate.now()
                .minus(1, java.time.temporal.ChronoUnit.DAYS)
            val months = listOf(
                "", "Muharram", "Safar", "Rabi-ul-Awwal", "Rabi-us-Sani",
                "Jumada-ul-Awwal", "Jumada-us-Sani", "Rajab", "Sha'ban",
                "Ramadan", "Shawwal", "Zil-Qa'dah", "Zil-Hajjah"
            )
            val m = hd.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)
            val dd = hd.get(java.time.temporal.ChronoField.DAY_OF_MONTH)
            val y = hd.get(java.time.temporal.ChronoField.YEAR)
            hijri = "$dd ${months[m]} $y AH"
        } catch (t: Throwable) {
            hijri = ""
        }
        findViewById<TextView>(R.id.txtTime).text = "$time"
        findViewById<TextView>(R.id.txtDateHijri).text =
            if (hijri.isNotEmpty()) "$date  ·  $hijri" else date
    }

    // Same Firestore-driven in-app update prompt as the student dashboard,
    // so the teacher side also offers updates when a new version is out.
    private fun checkForAppUpdatePrompt() {
        checkForAppUpdate(this) { info ->
            if (info != null && !isFinishing && !isDestroyed) {
                showAppUpdateDialog(info)
            }
        }
    }

    private fun showAppUpdateDialog(info: AppUpdateInfo) {
        val message = StringBuilder(
            "A new version of StudyPoint is available. Update now for the latest features & fixes."
        )
        if (info.changelog.isNotBlank()) {
            message.append("\n\n").append(info.changelog)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Update Available")
            .setMessage(message.toString())
            .setCancelable(!info.forceUpdate)
            .setPositiveButton("Update Now", null)
            .apply {
                if (!info.forceUpdate) setNegativeButton("Later", null)
            }
            .create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (info.apkUrl.isNotBlank()) {
                downloadAndInstallApk(this, info.apkUrl)
                if (info.forceUpdate) {
                    dialog.setMessage("Downloading update... please wait.")
                } else {
                    dialog.dismiss()
                }
            } else {
                dialog.dismiss()
            }
        }
    }
}
