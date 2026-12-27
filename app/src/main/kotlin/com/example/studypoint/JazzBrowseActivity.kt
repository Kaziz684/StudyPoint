package com.example.studypoint

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.studypoint.practicetest.PaperGeneratorActivity
import com.example.studypoint.practicetest.QuizActivity

/**
 * Jazz Packages style browse flow (approved template 2026-12-25):
 * Class -> Dashboard (Recommended/Notes/Guess/Books/MCQs chips + cards)
 * -> Subjects cards -> subject chips on top + chapter cards
 * -> chapter chips on top + chapter content cards.
 * White background, dark navy-blue cards, yellow accents, small font,
 * pill Search + Favourites, Filters panel. All cards wire to the real
 * existing screens/data (NotesActivity, QuizActivity, PaperGenerator).
 */
class JazzBrowseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!TextbookBoard.isPunjab(this)) {
            TextbookBoard.showComingSoon(this) { finish() }
            return
        }
        val grade = (intent.getStringExtra("grade") ?: intent.getStringExtra("class") ?: "9")
            .filter { it.isDigit() }.ifBlank { "9" }
        val directSubject = intent.getStringExtra("subject")
        val directChapters = intent.getBooleanExtra("openChapters", false)
        setContent {
            StudyPointThemeWithSettings {
                JazzBrowseScreen(
                    grade = grade,
                    directSubject = if (directChapters) directSubject else null,
                    onExit = { finish() }
                )
            }
        }
    }
}

// Jazz dark navy-blue palette
private val JazzCard = Color(0xFF1E1433)
private val JazzTile = Color(0xFF2E2347)
private val JazzYellow = Color(0xFFFFC400)
private val JazzInk = Color(0xFF1E1433)
private val JazzMuted = Color(0xFF8E8AA8)
private val JazzChipBg = Color(0xFFF3F1F7)

private enum class Level { DASHBOARD, SUBJECTS, CHAPTERS, CHAPTER }

private data class BrowseCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val rightTop: String,
    val rightSub: String,
    val tiles: List<Pair<String, String>>,
    val primaryLabel: String = "Open",
    val secondaryLabel: String = "View"
)

private data class FilterState(
    val subject: String = "All Subjects",
    val chapter: String = "",
    val medium: String = "English",
    val type: String = "All Types",
    val favouritesOnly: Boolean = false,
    val sort: String = "Chapter Order"
)

private fun subjectsForGrade(grade: String): List<String> {
    val base = mutableListOf(
        "English", "Urdu", "Mathematics", "Physics", "Chemistry",
        "Biology", "Computer Science", "Statistics"
    )
    if (grade == "10" || grade == "12") base.add("Pak Studies") else base.add("Islamiyat")
    base.add("Tarjuma-tul-Quran")
    return base
}

private fun chaptersFor(grade: String, subject: String): List<StudySection> {
    val science = SubjectStructure.getScienceChapters(grade, subject)
    if (science.isNotEmpty()) return science
    // English / Urdu: sections act as the chapter-level list
    return SubjectStructure.getSections(grade, subject)
}

private fun isSectionSubject(subject: String): Boolean =
    SubjectStructure.hasSections(subject) &&
        SubjectStructure.getScienceChapters("9", subject).isEmpty()

@Composable
private fun JazzBrowseScreen(grade: String, directSubject: String? = null, onExit: () -> Unit) {
    val context = LocalContext.current
    var level by remember { mutableStateOf(Level.DASHBOARD) }
    var category by remember { mutableStateOf("Recommended") }
    var material by remember { mutableStateOf("Notes") }
    var subject by remember { mutableStateOf(directSubject ?: subjectsForGrade(grade).first()) }
    var chapter by remember { mutableStateOf<StudySection?>(null) }
    var query by remember { mutableStateOf("") }
    var favouritesOnly by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var filters by remember {
        mutableStateOf(
            FilterState(
                medium = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
                    .getString("notes_medium", "English") ?: "English"
            )
        )
    }
    var favourites by remember { mutableStateOf(loadFavourites(context)) }

    fun toggleFavourite(key: String) {
        favourites = if (key in favourites) favourites - key else favourites + key
        saveFavourites(context, favourites)
    }

    BackHandler {
        when (level) {
            Level.CHAPTER -> level = Level.CHAPTERS
            Level.CHAPTERS -> if (directSubject != null) level = Level.DASHBOARD else level = Level.SUBJECTS
            Level.SUBJECTS -> level = Level.DASHBOARD
            Level.DASHBOARD -> onExit()
        }
    }

    val title = when (level) {
        Level.DASHBOARD -> if (directSubject != null) "$directSubject - Class ${grade}th" else "Class ${grade}th Dashboard"
        Level.SUBJECTS -> when (material) {
            "Notes" -> "Notes - Subjects"
            "Guess Papers" -> "Guess - Subjects"
            "Textbook" -> "Books - Subjects"
            "MCQs" -> "MCQs - Subjects"
            else -> "$material - Subjects"
        }
        Level.CHAPTERS -> "$subject ${materialLabel(material)}"
        Level.CHAPTER -> chapter?.title?.substringBefore(":")?.ifBlank { subject } ?: subject
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
        Column(
            modifier = Modifier.fillMaxSize()
                .statusBarsPadding().navigationBarsPadding()
        ) {
            // Header: back + title + Filters
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.ArrowBack, contentDescription = "Back", tint = JazzInk,
                    modifier = Modifier.size(20.dp).clickable {
                        when (level) {
                            Level.CHAPTER -> level = Level.CHAPTERS
                            Level.CHAPTERS -> if (directSubject != null) level = Level.DASHBOARD else level = Level.SUBJECTS
                            Level.SUBJECTS -> level = Level.DASHBOARD
                            Level.DASHBOARD -> onExit()
                        }
                    }
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = JazzInk,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(36.dp).clip(RoundedCornerShape(50))
                        .clickable { showFilters = true }
                        .padding(start = 10.dp, end = 4.dp)
                ) {
                    Text(
                        "Filters", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = JazzInk, maxLines = 1, softWrap = false
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        Icons.Default.Tune, contentDescription = "Filters", tint = JazzInk,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Top chips row
            val chips: List<Pair<String, ImageVector>> = when (level) {
                Level.DASHBOARD, Level.SUBJECTS -> listOf(
                    "Recommended" to Icons.Default.Star,
                    "Notes" to Icons.Default.Description,
                    "Guess" to Icons.Default.TrackChanges,
                    "Books" to Icons.Default.MenuBook,
                    "MCQs" to Icons.Default.CheckCircle
                )
                Level.CHAPTERS -> subjectsForGrade(grade).map { it to subjectIcon(it) }
                Level.CHAPTER -> chaptersFor(grade, subject).map {
                    chapterChipLabel(it) to Icons.Default.Description
                }
            }
            val selectedChip = when (level) {
                Level.DASHBOARD -> category
                Level.SUBJECTS -> when (material) {
                    "Guess Papers" -> "Guess"; "Textbook" -> "Books"; else -> material
                }
                Level.CHAPTERS -> subject
                Level.CHAPTER -> chapter?.let { chapterChipLabel(it) } ?: ""
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                chips.forEach { (label, icon) ->
                    val selected = label == selectedChip
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(68.dp).clickable {
                            when (level) {
                                Level.DASHBOARD -> category = label
                                Level.SUBJECTS -> {
                                    if (label != "Recommended") {
                                        material = materialForCategory(label)
                                    } else level = Level.DASHBOARD
                                }
                                Level.CHAPTERS -> subject = label
                                Level.CHAPTER -> {
                                    chapter = chaptersFor(grade, subject)
                                        .firstOrNull { chapterChipLabel(it) == label } ?: chapter
                                }
                            }
                            query = ""
                        }
                    ) {
                        Box(
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Color.White else JazzChipBg)
                                .then(
                                    if (selected) Modifier.border(2.dp, JazzInk, RoundedCornerShape(14.dp))
                                    else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, contentDescription = label, tint = chipTint(label), modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            label, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) JazzInk else JazzMuted
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Search + Favourites
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Custom pill search field: OutlinedTextField's default minimum
                // height clipped the placeholder at 46.dp, so the field is
                // built directly with a fixed 48.dp height and centred text.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1.4f).height(48.dp)
                        .clip(RoundedCornerShape(50)).background(Color.White)
                        .border(1.5.dp, JazzInk, RoundedCornerShape(50))
                        .padding(start = 16.dp, end = 12.dp)
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "Search", fontSize = 13.sp, color = JazzMuted,
                                maxLines = 1, softWrap = false
                            )
                        }
                        BasicTextField(
                            value = query, onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp, color = JazzInk),
                            cursorBrush = SolidColor(JazzInk),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Default.Search, contentDescription = "Search",
                        tint = JazzInk, modifier = Modifier.size(18.dp)
                    )
                }
                val favActive = favouritesOnly || filters.favouritesOnly
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(48.dp).clip(RoundedCornerShape(50))
                        .background(if (favActive) JazzYellow else Color.White)
                        .border(1.5.dp, JazzInk, RoundedCornerShape(50))
                        .clickable {
                            if (favActive) {
                                favouritesOnly = false
                                filters = filters.copy(favouritesOnly = false)
                            } else favouritesOnly = true
                        }
                        .padding(horizontal = 14.dp)
                ) {
                    Icon(Icons.Default.Favorite, null, tint = JazzInk, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "Favourites", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = JazzInk, maxLines = 1, softWrap = false
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Cards
            val cards = buildCards(grade, level, category, material, subject, chapter, directSubject)
            val favOnly = favouritesOnly || filters.favouritesOnly
            val visible = cards.filter { card ->
                val key = favKey(grade, level, material, subject, chapter?.id ?: "", card.id)
                (query.isBlank() || card.title.contains(query, true) || card.subtitle.contains(query, true) ||
                        card.rightTop.contains(query, true)) &&
                    (!favOnly || key in favourites) &&
                    (filters.chapter.isBlank() || level != Level.CHAPTERS ||
                        card.title.contains(filters.chapter, true))
            }.let { list ->
                if (filters.sort == "Name") list.sortedBy { it.title.lowercase() } else list
            }

            if (visible.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (favOnly) "No favourites yet. Tap the heart on any card."
                        else "Nothing found. Try a different search or filter.",
                        fontSize = 13.sp, color = JazzMuted,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible, key = { it.id }) { card ->
                        val key = favKey(grade, level, material, subject, chapter?.id ?: "", card.id)
                        JazzCardView(
                            card = card,
                            isFavourite = key in favourites,
                            onFavourite = { toggleFavourite(key) },
                            onOpen = {
                                openCard(
                                    context, grade, level, card,
                                    onCategory = { cat ->
                                        material = materialForCategory(cat)
                                        if (directSubject != null) {
                                            subject = directSubject
                                            if (material == "Notes" && chaptersFor(grade, directSubject).isNotEmpty())
                                                level = Level.CHAPTERS
                                            else if (material == "MCQs") startQuiz(context, grade, directSubject, "")
                                            else startNotes(context, grade, directSubject, material, null)
                                        } else level = Level.SUBJECTS
                                    },
                                    onSubject = { sub ->
                                        subject = sub
                                        when {
                                            material == "MCQs" -> startQuiz(context, grade, sub, "")
                                            material == "Notes" && chaptersFor(grade, sub).isNotEmpty() ->
                                                level = Level.CHAPTERS
                                            else -> startNotes(context, grade, sub, material, null)
                                        }
                                    },
                                    onChapter = { ch ->
                                        chapter = ch
                                        if (isSectionSubject(subject)) {
                                            // Urdu/English section -> its content list
                                            level = Level.CHAPTER
                                        } else level = Level.CHAPTER
                                    },
                                    material = material, subject = subject, chapter = chapter
                                )
                            }
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showFilters) {
        FiltersDialog(
            grade = grade, initial = filters,
            onDismiss = { showFilters = false },
            onApply = { applied ->
                filters = applied
                // Medium filter drives the real Notes medium preference
                context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
                    .edit().putString("notes_medium", applied.medium).apply()
                if (applied.subject != "All Subjects") {
                    subject = applied.subject
                    if (level == Level.DASHBOARD || level == Level.SUBJECTS) level = Level.CHAPTERS
                }
                if (applied.type != "All Types") {
                    material = materialForCategory(applied.type)
                    if (level == Level.DASHBOARD) level = Level.SUBJECTS
                }
                showFilters = false
            }
        )
    }
}

private fun favKey(
    grade: String, level: Level, material: String, subject: String,
    chapterId: String, id: String
) = "$grade|${level.name}|$material|$subject|$chapterId|$id"

private fun loadFavourites(context: Context): Set<String> =
    context.getSharedPreferences("jazz_favourites", Context.MODE_PRIVATE)
        .getStringSet("keys", emptySet()) ?: emptySet()

private fun saveFavourites(context: Context, keys: Set<String>) {
    context.getSharedPreferences("jazz_favourites", Context.MODE_PRIVATE)
        .edit().putStringSet("keys", keys).apply()
}

private fun materialForCategory(category: String): String = when (category) {
    "Guess" -> "Guess Papers"
    "Books" -> "Textbook"
    else -> category // Notes, MCQs
}

private fun subjectIcon(subject: String): ImageVector = when {
    subject.contains("Math") -> Icons.Default.Calculate
    subject.contains("Physics") -> Icons.Default.Science
    subject.contains("Chemistry") -> Icons.Default.Biotech
    subject.contains("Biology") -> Icons.Default.Eco
    subject.contains("Computer") -> Icons.Default.Computer
    subject.contains("English") -> Icons.Default.Translate
    subject.contains("Statistics") -> Icons.Default.BarChart
    else -> Icons.Default.MenuBook
}

private fun chipTint(label: String): Color = when (label) {
    "Recommended" -> JazzYellow
    "Guess" -> Color(0xFFB85450)
    "Books" -> Color(0xFFC98A2D)
    "MCQs" -> Color(0xFF4E9A6B)
    else -> JazzInk
}

private fun chapterChipLabel(section: StudySection): String {
    val num = section.title.filter { it.isDigit() }.take(2)
    return if (num.isNotBlank() && section.title.contains("hapter", true)) "Chapter $num"
    else section.title.take(14)
}

private fun buildCards(
    grade: String, level: Level, category: String, material: String,
    subject: String, chapter: StudySection?, directSubject: String? = null
): List<BrowseCard> = when (level) {
    Level.DASHBOARD -> {
        val all = if (directSubject != null) listOf(
            BrowseCard(
                "cat_Notes", "Chapter Notes", directSubject,
                "${chaptersFor(grade, directSubject).size} Chapters", "Chapter-wise PDF",
                listOf("${chaptersFor(grade, directSubject).size}" to "CHAPTERS", directSubject.take(12) to "SUBJECT", "PDF" to "FORMAT")
            ),
            BrowseCard(
                "cat_Guess", "Guess Papers", directSubject, "Board Exam 2027",
                "Important Questions",
                listOf(directSubject.take(12) to "SUBJECT", "2027" to "BOARD", "PDF" to "FORMAT")
            ),
            BrowseCard(
                "cat_Books", "Text Books", directSubject, "Punjab Board",
                "New Syllabus",
                listOf(directSubject.take(12) to "SUBJECT", "PCTB" to "BOARD", "PDF" to "FORMAT")
            ),
            BrowseCard(
                "cat_MCQs", "MCQs Practice", directSubject, "Chapter-wise tests",
                "With Answer Key",
                listOf(directSubject.take(12) to "SUBJECT", "10" to "PER TEST", "Key" to "INCLUDED")
            ),
            BrowseCard(
                "cat_Past", "Past Papers", directSubject, "Board papers 2022-2026",
                "Solved Papers",
                listOf("2022-26" to "YEARS", directSubject.take(12) to "SUBJECT", "PDF" to "FORMAT")
            )
        ) else listOf(
            BrowseCard(
                "cat_Notes", "Chapter Notes", "All subjects", "${subjectsForGrade(grade).size} Subjects",
                "Chapter-wise PDF",
                listOf("${subjectsForGrade(grade).size}" to "SUBJECTS", "120+" to "CHAPTERS", "PDF" to "FORMAT")
            ),
            BrowseCard(
                "cat_Guess", "Guess Papers", "Board Exam 2027", "All Subjects",
                "Important Questions",
                listOf("${subjectsForGrade(grade).size}" to "SUBJECTS", "2027" to "BOARD", "PDF" to "FORMAT")
            ),
            BrowseCard(
                "cat_Books", "Text Books", "Punjab Board", "${subjectsForGrade(grade).size} Books",
                "New Syllabus",
                listOf("${subjectsForGrade(grade).size}" to "BOOKS", "PCTB" to "BOARD", "PDF" to "FORMAT")
            ),
            BrowseCard(
                "cat_MCQs", "MCQs Practice", "Chapter-wise tests", "52,000+ Questions",
                "With Answer Key",
                listOf("${subjectsForGrade(grade).size}" to "SUBJECTS", "10" to "PER TEST", "Key" to "INCLUDED")
            ),
            BrowseCard(
                "cat_Past", "Past Papers", "Board papers 2022-2026", "All Subjects",
                "Solved Papers",
                listOf("2022-26" to "YEARS", "${subjectsForGrade(grade).size}" to "SUBJECTS", "PDF" to "FORMAT")
            )
        )
        when (category) {
            "Recommended" -> all
            "Notes" -> all.filter { it.id == "cat_Notes" }
            "Guess" -> all.filter { it.id == "cat_Guess" }
            "Books" -> all.filter { it.id == "cat_Books" }
            "MCQs" -> all.filter { it.id == "cat_MCQs" }
            else -> all
        }
    }
    Level.SUBJECTS -> subjectsForGrade(grade).map { sub ->
        val chapterCount = chaptersFor(grade, sub).size
        BrowseCard(
            id = "sub_$sub",
            title = "$sub ${materialLabel(material)}",
            subtitle = "Class ${grade}th",
            rightTop = if (chapterCount > 0) "$chapterCount Chapters" else "Full Course",
            rightSub = materialLabel(material),
            tiles = listOf(
                (if (chapterCount > 0) "$chapterCount" else "All") to "CHAPTERS",
                "Class $grade" to "GRADE",
                when (material) { "MCQs" -> "Test"; else -> "PDF" } to "FORMAT"
            ),
            primaryLabel = if (material == "MCQs") "Start" else "Open"
        )
    }
    Level.CHAPTERS -> chaptersFor(grade, subject).map { ch ->
        BrowseCard(
            id = "ch_${ch.id}",
            title = ch.title,
            subtitle = ch.titleUrdu.ifBlank { subject },
            rightTop = "Notes",
            rightSub = "Solved Examples",
            tiles = listOf(
                chapterChipLabel(ch).removePrefix("Chapter ").ifBlank { "-" } to "CHAPTER",
                subject.take(12) to "SUBJECT",
                "PDF" to "FORMAT"
            ),
            primaryLabel = "Read", secondaryLabel = "Preview"
        )
    }
    Level.CHAPTER -> {
        if (isSectionSubject(subject) && chapter != null) {
            val content = SubjectStructure.getSectionContent(grade, subject, chapter.id)
            if (content.isNotEmpty()) {
                content.map { item ->
                    BrowseCard(
                        id = "unit_${item.id}", title = item.title,
                        subtitle = item.titleUrdu.ifBlank { chapter.title },
                        rightTop = "Notes", rightSub = "Solved Examples",
                        tiles = listOf(
                            subject.take(12) to "SUBJECT", "Class $grade" to "GRADE", "PDF" to "FORMAT"
                        ),
                        primaryLabel = "Read", secondaryLabel = "Preview"
                    )
                }
            } else chapterActionCards(grade, subject, chapter)
        } else chapterActionCards(grade, subject, chapter)
    }
}

private fun materialLabel(material: String): String = when (material) {
    "Textbook" -> "Books"
    "Guess Papers" -> "Guess"
    "Past Papers" -> "Past Papers"
    else -> material
}

private fun chapterActionCards(grade: String, subject: String, chapter: StudySection?): List<BrowseCard> {
    val chTitle = chapter?.title ?: subject
    val chNum = chapter?.title?.filter { it.isDigit() }?.take(2) ?: ""
    return listOf(
        BrowseCard(
            "act_notes", "Chapter Notes", chTitle, "Solved Notes", "Diagrams Included",
            listOf(
                (chNum.ifBlank { "-" }) to "CHAPTER", subject.take(12) to "SUBJECT", "PDF" to "FORMAT"
            ),
            primaryLabel = "Read", secondaryLabel = "Preview"
        ),
        BrowseCard(
            "act_mcqs", "MCQs Practice", chTitle, "Chapter Test", "With Answer Key",
            listOf(
                (chNum.ifBlank { "-" }) to "CHAPTER", "10" to "QUESTIONS", "Key" to "INCLUDED"
            ),
            primaryLabel = "Start", secondaryLabel = "View"
        ),
        BrowseCard(
            "act_paper", "Paper Generator", chTitle, "Make Your Paper", "ALP / Exercise / Mixed",
            listOf(
                "Class $grade" to "GRADE", subject.take(12) to "SUBJECT", "PDF" to "EXPORT"
            ),
            primaryLabel = "Create", secondaryLabel = "View"
        )
    )
}

private fun openCard(
    context: Context, grade: String, level: Level, card: BrowseCard,
    material: String, subject: String, chapter: StudySection?,
    onCategory: (String) -> Unit, onSubject: (String) -> Unit,
    onChapter: (StudySection) -> Unit
) {
    when (level) {
        Level.DASHBOARD -> {
            if (card.id == "cat_Past") {
                // Past Papers goes through subjects with its material
                onCategory("Past Papers")
            } else onCategory(card.id.removePrefix("cat_"))
        }
        Level.SUBJECTS -> onSubject(card.id.removePrefix("sub_"))
        Level.CHAPTERS -> {
            val ch = chaptersFor(grade, subject)
                .firstOrNull { "ch_${it.id}" == card.id } ?: return
            onChapter(ch)
        }
        Level.CHAPTER -> {
            when {
                card.id.startsWith("unit_") -> {
                    val item = chapter?.let {
                        SubjectStructure.getSectionContent(grade, subject, it.id)
                            .firstOrNull { s -> "unit_${s.id}" == card.id }
                    }
                    startNotes(context, grade, subject, "Notes", item)
                }
                card.id == "act_notes" -> startNotes(
                        context, grade, subject,
                        if (material == "MCQs") "Notes" else material, chapter
                    )
                card.id == "act_mcqs" -> {
                    val num = chapter?.title?.filter { it.isDigit() }?.take(2) ?: ""
                    startQuiz(context, grade, subject, if (num.isBlank()) "" else "Chapter $num")
                }
                card.id == "act_paper" -> {
                    context.startActivity(Intent(context, PaperGeneratorActivity::class.java).apply {
                        putExtra("grade", grade); putExtra("class", grade)
                        putExtra("subject", subject)
                    })
                }
            }
        }
    }
}

private fun startNotes(
    context: Context, grade: String, subject: String,
    material: String, chapter: StudySection?
) {
    context.startActivity(Intent(context, NotesActivity::class.java).apply {
        putExtra("grade", grade); putExtra("class", grade)
        putExtra("subject", subject); putExtra("material", material)
        if (chapter != null) {
            putExtra("chapter", chapter.id)
            putExtra("chapterTitle", chapter.title)
        }
    })
}

private fun startQuiz(context: Context, grade: String, subject: String, chapter: String) {
    context.startActivity(Intent(context, QuizActivity::class.java).apply {
        putExtra("sheetName", "Class_${grade}th")
        putExtra("subject", subject)
        putExtra("chapter", chapter)
    })
}

@Composable
private fun JazzCardView(
    card: BrowseCard, isFavourite: Boolean,
    onFavourite: () -> Unit, onOpen: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(JazzCard).clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1.3f)) {
                Text(
                    card.title, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    color = JazzYellow, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(card.subtitle, fontSize = 11.sp, color = Color(0xFFC9C4D6), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        card.rightTop, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        if (isFavourite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Favourite",
                        tint = if (isFavourite) JazzYellow else Color.White,
                        modifier = Modifier.size(16.dp).clickable { onFavourite() }
                    )
                }
                Text(card.rightSub, fontSize = 10.sp, color = Color(0xFFC9C4D6), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            card.tiles.forEach { (value, label) ->
                Column(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(JazzTile).padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(label, fontSize = 9.sp, color = Color(0xFFA79FB8), maxLines = 1, softWrap = false)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            JazzPillButton(card.secondaryLabel, Color.White, onOpen)
            Spacer(Modifier.width(8.dp))
            JazzPillButton(card.primaryLabel, JazzYellow, onOpen)
        }
    }
}

/**
 * Card action pill (View/Open pattern). Fixed height + minimum width and
 * single-line, non-wrapping text keep it a proper pill on every screen and
 * font scale — without these the white button collapsed into a circle with
 * the label wrapping ("Vie / w").
 */
@Composable
private fun JazzPillButton(label: String, background: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.height(34.dp).widthIn(min = 88.dp)
            .clip(RoundedCornerShape(50)).background(background)
            .clickable { onClick() }.padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = JazzInk,
            maxLines = 1, softWrap = false
        )
    }
}

@Composable
private fun FiltersDialog(
    grade: String, initial: FilterState,
    onDismiss: () -> Unit, onApply: (FilterState) -> Unit
) {
    var subject by remember { mutableStateOf(initial.subject) }
    var chapter by remember { mutableStateOf(initial.chapter) }
    var medium by remember { mutableStateOf(initial.medium) }
    var type by remember { mutableStateOf(initial.type) }
    var favouritesOnly by remember { mutableStateOf(initial.favouritesOnly) }
    var sort by remember { mutableStateOf(initial.sort) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text("Filters", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = JazzInk) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                FilterGroup("Subject", listOf("All Subjects") + subjectsForGrade(grade), subject) { subject = it }
                Spacer(Modifier.height(10.dp))
                Text("Chapter", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = JazzInk)
                Spacer(Modifier.height(5.dp))
                OutlinedTextField(
                    value = chapter, onValueChange = { chapter = it },
                    placeholder = { Text("e.g. Chapter 9", fontSize = 12.sp, color = JazzMuted) },
                    singleLine = true, shape = RoundedCornerShape(50),
                    textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, color = JazzInk),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                )
                Spacer(Modifier.height(10.dp))
                FilterGroup("Medium", listOf("English", "Urdu"), medium) { medium = it }
                Spacer(Modifier.height(10.dp))
                FilterGroup(
                    "Type", listOf("All Types", "Notes", "Guess", "Books", "MCQs"), type
                ) { type = it }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Favorite, null, tint = JazzInk, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Favourites only", fontSize = 12.sp, color = JazzInk, modifier = Modifier.weight(1f))
                    Switch(
                        checked = favouritesOnly, onCheckedChange = { favouritesOnly = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = JazzInk, checkedTrackColor = JazzYellow
                        )
                    )
                }
                Spacer(Modifier.height(6.dp))
                FilterGroup("Sort", listOf("Chapter Order", "Name"), sort) { sort = it }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = {
                    subject = "All Subjects"; chapter = ""; medium = "English"
                    type = "All Types"; favouritesOnly = false; sort = "Chapter Order"
                }) { Text("Clear", fontSize = 13.sp, color = JazzMuted) }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = {
                        onApply(FilterState(subject, chapter, medium, type, favouritesOnly, sort))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JazzYellow, contentColor = JazzInk),
                    shape = RoundedCornerShape(50)
                ) { Text("Apply", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", fontSize = 13.sp, color = JazzInk) }
        }
    )
}

@Composable
private fun FilterGroup(
    label: String, options: List<String>, selected: String, onSelect: (String) -> Unit
) {
    Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = JazzInk)
    Spacer(Modifier.height(5.dp))
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (isSelected) JazzCard else JazzChipBg)
                    .clickable { onSelect(option) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    option, fontSize = 11.sp, maxLines = 1, softWrap = false,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) JazzYellow else JazzInk
                )
            }
        }
    }
}
