package com.example.studypoint

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Owner-only developer dashboard. This build is never published publicly. */
object DeveloperMode {
    const val OWNER_EMAIL = "alsamadacadmey6844@gmail.com"
    fun isOwner(): Boolean =
        FirebaseAuth.getInstance().currentUser?.email?.equals(OWNER_EMAIL, true) == true
}

class DeveloperActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!DeveloperMode.isOwner()) { finish(); return }
        setContent { DeveloperScreen { finish() } }
    }
}

data class DevUser(val name: String, val email: String, val role: String, val date: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperScreen(onBack: () -> Unit) {
    val plum = Color(0xFF403763); val tile = Color(0xFF50477A)
    val yellow = Color(0xFFF2D06B); val bg = Color(0xFF1E1433)
    var users by remember { mutableStateOf<List<DevUser>>(emptyList()) }
    var announcements by remember { mutableStateOf(-1) }
    var version by remember { mutableStateOf("-") }
    var changelog by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Loading...") }

    LaunchedEffect(Unit) {
        val db = FirebaseFirestore.getInstance()
        db.collection("users").get()
            .addOnSuccessListener { snap ->
                users = snap.documents.map { d ->
                    val ts = d.getLong("updatedAt") ?: d.getLong("createdAt") ?: 0L
                    DevUser(
                        d.getString("name") ?: "",
                        d.getString("email") ?: "",
                        d.getString("user_role") ?: "",
                        if (ts > 0) SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(ts)) else "-"
                    )
                }.sortedBy { it.email }
                status = ""
            }
            .addOnFailureListener { status = "Users load failed: ${it.message}" }
        db.collection("board_announcements").get()
            .addOnSuccessListener { announcements = it.size() }
        db.collection("app_config").document("android_update").get()
            .addOnSuccessListener { d ->
                version = (d.getLong("latest_version_code") ?: d.getLong("versionCode"))?.toString() ?: "-"
                changelog = d.getString("changelog") ?: d.getString("message") ?: ""
            }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = yellow, surface = plum, background = bg)) {
        Scaffold(
            containerColor = bg,
            topBar = {
                TopAppBar(
                    title = { Text("Developer Mode", fontWeight = FontWeight.Bold, color = yellow) },
                    navigationIcon = { IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = bg)
                )
            }
        ) { pad ->
            Column(
                Modifier.padding(pad).padding(14.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Owner only — ${DeveloperMode.OWNER_EMAIL}", color = Color(0xFFCFC8E8), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Registered Users", if (status.isEmpty()) users.size.toString() else "...", tile, yellow, Modifier.weight(1f))
                    StatCard("Announcements", if (announcements >= 0) announcements.toString() else "...", tile, yellow, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Questions", "52,000+", tile, yellow, Modifier.weight(1f))
                    StatCard("Live Version", "2.0-$version", tile, yellow, Modifier.weight(1f))
                }
                if (changelog.isNotBlank()) DevCard(tile) {
                    Text("Latest Update", color = yellow, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(changelog, color = Color.White, fontSize = 13.sp)
                }
                DevCard(tile) {
                    Text("Active Users & Website Visitors", color = yellow, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("See Firebase Analytics console (daily report is sent to you).", color = Color.White, fontSize = 13.sp)
                }
                Text("Registered Users", color = yellow, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (status.isNotBlank()) Text(status, color = Color.White, fontSize = 13.sp)
                users.forEach { u ->
                    DevCard(tile) {
                        Text(u.name.ifBlank { "(no name)" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(u.email, color = Color(0xFFF2D06B), fontSize = 13.sp)
                        Text("${u.role}  •  ${u.date}", color = Color(0xFFCFC8E8), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun StatCard(label: String, value: String, bg: Color, accent: Color, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = bg)) {
        Column(Modifier.padding(14.dp)) {
            Text(value, color = accent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(label, color = Color.White, fontSize = 12.sp)
        }
    }
}

@Composable
fun DevCard(bg: Color, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bg)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
    }
}
