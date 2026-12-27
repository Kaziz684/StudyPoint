package com.example.studypoint

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Subjects tab — ZARR-style white panel (approved preview 2026-12-27):
 * logo + search, class tabs, Board Exam banner, Filter/Sort,
 * 2-column class cards, Popular Subjects chips. No free badges.
 * Selecting a class opens JazzBrowseActivity for that grade.
 */
class GradeSelectionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!TextbookBoard.isPunjab(this)) {
            TextbookBoard.showComingSoon(this) { finish() }
            return
        }
        setContent {
            StudyPointThemeWithSettings {
                SubjectsPanelScreen(
                    onBack = { finish() },
                    onSelect = { grade ->
                        startActivity(
                            Intent(this, JazzBrowseActivity::class.java)
                                .putExtra("grade", grade)
                        )
                    },
                    onSubject = { grade, subject ->
                        // Seedha us subject ke Notes page par, darmiyani page nahi
                        if (SubjectStructure.hasChapterNotes(subject)) {
                            startActivity(
                                Intent(this, SectionsActivity::class.java)
                                    .putExtra("grade", grade)
                                    .putExtra("class", grade)
                                    .putExtra("subject", subject)
                                    .putExtra("mode", "chapters")
                            )
                        } else {
                            startActivity(
                                Intent(this, NotesActivity::class.java)
                                    .putExtra("grade", grade)
                                    .putExtra("class", grade)
                                    .putExtra("subject", subject)
                                    .putExtra("material", "Notes")
                            )
                        }
                    }
                )
            }
        }
    }
}

private val PanelInk = Color(0xFF1E1433)
private val PanelMuted = Color(0xFF7A7A88)
private val PanelLine = Color(0xFFD8D8E0)
private val PanelGold = Color(0xFFC99700)

private data class PanelClass(
    val grade: String, val title: String, val subtitle: String, val color: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectsPanelScreen(onBack: () -> Unit, onSelect: (String) -> Unit, onSubject: (String, String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var selectedGrade by remember { mutableStateOf("9") }
    var sortAsc by remember { mutableStateOf(true) }

    val classes = listOf(
        PanelClass("9", "CLASS 9", "Notes + MCQs", Color(0xFF3B3263)),
        PanelClass("10", "CLASS 10", "Board Pattern", Color(0xFF147A5E)),
        PanelClass("11", "CLASS 11", "Notes + MCQs", Color(0xFFB8860B)),
        PanelClass("12", "CLASS 12", "Guess Papers", Color(0xFF5B3FA8))
    )
    val subjects = if (selectedGrade == "10" || selectedGrade == "12") listOf(
        "Physics", "Chemistry", "Mathematics", "Biology", "English", "Urdu",
        "Computer Science", "Pak Studies", "Tarjuma-tul-Quran"
    ) else listOf(
        "Physics", "Chemistry", "Mathematics", "Biology", "English", "Urdu",
        "Computer Science", "Islamiyat", "Tarjuma-tul-Quran"
    )
    val shownClasses = classes
        .filter { query.isBlank() || it.title.contains(query, true) || it.subtitle.contains(query, true) }
        .let { if (sortAsc) it else it.reversed() }
    val shownSubjects = subjects.filter { query.isBlank() || it.contains(query, true) }
    val chipGrade = selectedGrade

    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            // Logo + search
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.ArrowBack, "Back", tint = PanelInk,
                    modifier = Modifier.size(20.dp).clickable { onBack() })
                Spacer(Modifier.width(8.dp))
                Text("Study", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF2A2140))
                Text("Point", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = PanelGold)
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50))
                        .border(1.dp, PanelLine, RoundedCornerShape(50))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search subjects...", fontSize = 13.sp, color = Color(0xFF8A8A96))
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp, color = PanelInk),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Icon(Icons.Default.Search, null, tint = PanelInk, modifier = Modifier.size(20.dp))
                }
            }
            // Banner
            Column(
                Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF2A2140)).padding(20.dp)
            ) {
                Text("Board Exam 2027", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text("Notes • MCQs • Guess Papers", fontSize = 14.sp, color = Color(0xFFF2D06B))
                Text("Punjab Board — Class 9 to 12", fontSize = 13.sp, color = Color(0xFFD8D3E8))
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF2D06B))
                        .clickable { onSelect(chipGrade) }.padding(horizontal = 18.dp, vertical = 9.dp)
                ) {
                    Text("Start Studying", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PanelInk)
                }
            }

            // Filter / Sort
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Choose Your Class", fontSize = 19.sp, fontWeight = FontWeight.Bold,
                    color = Color(0xFF14141F), modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, PanelLine, RoundedCornerShape(8.dp))
                    .clickable { query = ""; selectedGrade = "9" }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Text("Filter", fontSize = 12.sp, color = PanelInk)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, PanelLine, RoundedCornerShape(8.dp))
                    .clickable { sortAsc = !sortAsc }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Text(if (sortAsc) "Sort: New" else "Sort: Old", fontSize = 12.sp, color = PanelInk)
                }
            }
            Spacer(Modifier.height(12.dp))

            // 2-column class cards
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                shownClasses.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { c ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .border(if (selectedGrade == c.grade) 2.dp else 0.dp,
                                    if (selectedGrade == c.grade) PanelGold else Color.Transparent,
                                    RoundedCornerShape(12.dp))
                                .clickable {
                                    if (selectedGrade == c.grade) onSelect(c.grade)
                                    else selectedGrade = c.grade
                                }.padding(4.dp)) {
                                Box(
                                    Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(12.dp))
                                        .background(c.color),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier.size(64.dp).border(3.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(c.grade, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                    }
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).padding(10.dp)
                                            .clip(RoundedCornerShape(8.dp)).background(Color(0xFF555555))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(c.title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF14141F))
                                Text(c.subtitle, fontSize = 12.sp, color = PanelMuted)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (shownClasses.isEmpty()) {
                    Text("No class found. Clear search or filter.", fontSize = 13.sp, color = PanelMuted)
                }
            }

            // Popular Subjects
            Spacer(Modifier.height(22.dp))
            Text("Popular Subjects — Class $selectedGrade", fontSize = 19.sp, fontWeight = FontWeight.Bold,
                color = Color(0xFF14141F), modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(12.dp))
            Text("Subject par tap karein, usi class ka page khulega (Notes, Books, Guess).",
                fontSize = 12.sp, color = PanelMuted, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(10.dp))
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                shownSubjects.forEach { subject ->
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).border(1.dp, PanelLine, RoundedCornerShape(50))
                            .clickable { onSubject(selectedGrade, subject) }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text(subject, fontSize = 13.sp, color = PanelInk, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}
