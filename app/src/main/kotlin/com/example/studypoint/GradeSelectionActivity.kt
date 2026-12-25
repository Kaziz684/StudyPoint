package com.example.studypoint

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Select Your Class — same Jazz dark navy-blue / yellow design as the
 * class dashboard (approved template 2026-12-25). Selecting a class
 * opens JazzBrowseActivity for that grade.
 */
class GradeSelectionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Backstop: content is Punjab PCTB only — other boards show
        // Coming Soon instead of Punjab content.
        if (!TextbookBoard.isPunjab(this)) {
            TextbookBoard.showComingSoon(this) { finish() }
            return
        }
        setContent {
            StudyPointThemeWithSettings {
                GradeSelectionScreen(
                    onBack = { finish() },
                    onSelect = { grade ->
                        startActivity(
                            Intent(this, JazzBrowseActivity::class.java)
                                .putExtra("grade", grade)
                        )
                    }
                )
            }
        }
    }
}

private val GradeCard = Color(0xFF1E1433)
private val GradeTile = Color(0xFF2E2347)
private val GradeYellow = Color(0xFFFFC400)
private val GradeInk = Color(0xFF1E1433)
private val GradeMuted = Color(0xFFC9C4D6)

private data class GradeOption(
    val grade: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

@Composable
private fun GradeSelectionScreen(onBack: () -> Unit, onSelect: (String) -> Unit) {
    val grades = listOf(
        GradeOption("9", "9th Class", "(Matric)", Icons.Default.MenuBook),
        GradeOption("10", "10th Class", "(Board)", Icons.Default.Edit),
        GradeOption("11", "11th Class", "(Inter)", Icons.Default.Science),
        GradeOption("12", "12th Class", "(Pre-U)", Icons.Default.School)
    )
    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
        Column(
            modifier = Modifier.fillMaxSize()
                .statusBarsPadding().navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.ArrowBack, contentDescription = "Back",
                    tint = GradeInk,
                    modifier = Modifier.size(20.dp).clickable { onBack() }
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Select Your Class", fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, color = GradeInk,
                    maxLines = 1, softWrap = false
                )
            }
            // Scroll-down class cards, same style as the Subjects screen
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(grades, key = { it.grade }) { option ->
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(GradeCard)
                            .clickable { onSelect(option.grade) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier.size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(GradeTile),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    option.icon, contentDescription = option.title,
                                    tint = GradeYellow, modifier = Modifier.size(23.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1.3f)) {
                                Text(
                                    option.title, fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold, color = GradeYellow,
                                    maxLines = 1, softWrap = false
                                )
                                Text(
                                    option.subtitle, fontSize = 11.sp, color = GradeMuted,
                                    maxLines = 1, softWrap = false
                                )
                            }
                            Text(
                                "All Subjects", fontSize = 13.sp,
                                fontWeight = FontWeight.Bold, color = Color.White,
                                maxLines = 1, softWrap = false
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "Notes" to "CHAPTERS",
                                "MCQs" to "PRACTICE",
                                "Guess" to "PAPERS"
                            ).forEach { (value, label) ->
                                Column(
                                    modifier = Modifier.weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GradeTile)
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        value, fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold, color = Color.White,
                                        maxLines = 1, softWrap = false
                                    )
                                    Text(
                                        label, fontSize = 9.sp, color = Color(0xFFA79FB8),
                                        maxLines = 1, softWrap = false
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GradePillButton("View", Color.White) { onSelect(option.grade) }
                            Spacer(Modifier.width(8.dp))
                            GradePillButton("Open", GradeYellow) { onSelect(option.grade) }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun GradePillButton(label: String, background: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.height(34.dp).widthIn(min = 88.dp)
            .clip(RoundedCornerShape(50)).background(background)
            .clickable { onClick() }.padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = GradeInk,
            maxLines = 1, softWrap = false
        )
    }
}
