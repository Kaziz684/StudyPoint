package com.example.studypoint

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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

private val GradeCard = Color(0xFF241547)
private val GradeTile = Color(0xFF3B2F63)
private val GradeYellow = Color(0xFFFFC400)
private val GradeInk = Color(0xFF241547)
private val GradeMuted = Color(0xFFCFCBE8)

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
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(grades, key = { it.grade }) { option ->
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(GradeCard)
                            .clickable { onSelect(option.grade) }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(GradeTile),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                option.icon, contentDescription = option.title,
                                tint = GradeYellow, modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            option.title, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, color = GradeYellow,
                            maxLines = 1, softWrap = false
                        )
                        Text(
                            option.subtitle, fontSize = 11.sp, color = GradeMuted,
                            maxLines = 1, softWrap = false
                        )
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier.height(34.dp).widthIn(min = 88.dp)
                                .clip(RoundedCornerShape(50))
                                .background(GradeYellow)
                                .clickable { onSelect(option.grade) }
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Open", fontSize = 13.sp,
                                fontWeight = FontWeight.Bold, color = GradeInk,
                                maxLines = 1, softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
