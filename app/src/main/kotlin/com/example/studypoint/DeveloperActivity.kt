package com.example.studypoint

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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

/** Owner-only Developer Mode. Visible only for the owner account; the
 *  activity itself re-checks the signed-in email and refuses others.
 *  Firestore rules must also restrict users-list reads to the owner. */
object DeveloperAccess {
    const val OWNER_EMAIL = "alsamadacadmey6844@gmail.com"
    fun isOwner(): Boolean =
        FirebaseAuth.getInstance().currentUser?.email?.equals(OWNER_EMAIL, ignoreCase = true) == true
}

private data class DevUser(val name: String, val email: String, val role: String, val date: String)

class DeveloperActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!DeveloperAccess.isOwner()) { finish(); return }
        setContent { DeveloperScreen() }
    }
}

@Composable
private fun DeveloperScreen() {
    var users by remember { mutableStateOf<List<DevUser>>(emptyList()) }
    var status by remember { mutableStateOf("Loading users...") }
    var announcements by remember { mutableStateOf(-1) }
    LaunchedEffect(Unit) {
        val db = FirebaseFirestore.getInstance()
        db.collection("users").get()
            .addOnSuccessListener { snap ->
                val fmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
                users = snap.documents.map { d ->
                    val ts = d.getTimestamp("createdAt")?.toDate()
                        ?: d.getLong("createdAt")?.let { Date(it) }
                        ?: d.getLong("updatedAt")?.let { Date(it) }
                    DevUser(
                        name = d.getString("name")?.ifBlank { "Student" } ?: "Student",
                        email = d.getString("email") ?: "",
                        role = d.getString("user_role") ?: "student",
                        date = ts?.let { fmt.format(it) } ?: "-"
                    )
                }.sortedBy { it.name.lowercase() }
                status = ""
            }
            .addOnFailureListener { status = "Could not load users: ${it.message}" }
        db.collection("announcements").get()
            .addOnSuccessListener { announcements = it.size() }
            .addOnFailureListener { announcements = -1 }
    }
    val version = try {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName + "-" +
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode
    } catch (e: Exception) { "2.0" }
    Column(Modifier.fillMaxSize().background(Color(0xFF1E1433)).padding(16.dp)) {
        Text("Developer Mode", color = Color(0xFFF2D06B), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Owner dashboard - only visible to you", color = Color.White, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Registered Users", if (status.isEmpty()) users.size.toString() else "...", Modifier.weight(1f))
            StatCard("App Version", version, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Questions", "52,000+", Modifier.weight(1f))
            StatCard("Announcements", if (announcements >= 0) announcements.toString() else "-", Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        Text("Registered Users", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (status.isNotEmpty()) Text(status, color = Color(0xFFF2D06B), fontSize = 12.sp)
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(users) { u ->
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF403763)),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(u.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(u.email, color = Color(0xFFF2D06B), fontSize = 12.sp)
                        Text("${u.role}  -  ${u.date}", color = Color(0xFFCFC8E8), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF50477A)),
        shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(value, color = Color(0xFFF2D06B), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Color.White, fontSize = 11.sp)
        }
    }
}
