package com.example.studypoint

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.studypoint.practicetest.PaperGeneratorActivity
import com.example.studypoint.practicetest.QuizSelectionActivity
import com.example.studypoint.practicetest.BookmarksActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class HomeActivity : ComponentActivity() {

    private lateinit var auth: FirebaseAuth
    private var appliedThemeMode: String = ""

    override fun onResume() {
        super.onResume()
        // If the theme was changed in Profile settings, recreate so the
        // whole Home UI picks it up on return.
        if (appliedThemeMode.isNotEmpty() &&
            AppSettings.getThemeMode(this) != appliedThemeMode
        ) {
            recreate()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            LanguageManager.applySavedLanguage(this)
        } catch (_: Throwable) {
            // Language must never block the dashboard.
        }
        auth = FirebaseAuth.getInstance()
        appliedThemeMode = AppSettings.getThemeMode(this)
        try {
            setupNotifications()
        } catch (_: Throwable) {
            // Notifications must never block the dashboard.
        }

        if (auth.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        // Safe mode: if the dashboard itself throws while loading (the
        // "keeps stopping" crash), do NOT let the app die. Show a minimal
        // screen instead, WITH the real error printed on it, so a
        // screenshot of that screen finally reveals the root cause.
        try {
            setContent {
                StudyPointThemeWithSettings {
                    if (!TextbookBoard.isPunjab(this@HomeActivity)) {
                        // Content today is Punjab PCTB only — other boards
                        // get a clear Coming Soon screen, never Punjab
                        // content under another board's name.
                        BoardComingSoonScreen(
                            boardName = TextbookBoard.displayName(
                                TextbookBoard.getBoard(this@HomeActivity)
                            ),
                            onChangeBoard = {
                                TextbookBoard.showBoardPicker(
                                    this@HomeActivity,
                                    onChosen = { recreate() },
                                    onCancel = {}
                                )
                            },
                            onContinuePunjab = {
                                TextbookBoard.setBoard(this@HomeActivity, TextbookBoard.PUNJAB)
                                recreate()
                            }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                        HomeScreen(
                            userName = auth.currentUser?.displayName?.ifBlank { "Student" } ?: "Student",
                            userEmail = auth.currentUser?.email ?: "",
                            onLogout = { logout() },
                            onFeedback = { sendFeedback() },
                            onWhatsApp = { openWhatsApp() },
                            onShare = { shareApp() },
                            onClassClick = { grade ->
                                val intent = Intent(this, JazzBrowseActivity::class.java)
                                intent.putExtra("grade", grade)
                                startActivity(intent)
                            }
                        )
                        WhatsAppChannelPopup(onFollow = { openWhatsApp() })
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            showSafeMode(t)
        }
    }

    private fun showSafeMode(error: Throwable) {
        try {
            setContent {
                StudyPointThemeWithSettings {
                    SafeDashboardScreen(
                        errorText = error.javaClass.simpleName +
                            ": " + (error.message ?: "unknown error"),
                        onRetry = { recreate() },
                        onOpenSubjects = { grade ->
                            startActivity(
                                Intent(this, JazzBrowseActivity::class.java)
                                    .putExtra("grade", grade)
                            )
                        },
                        onLogout = { logout() }
                    )
                }
            }
        } catch (ignored: Throwable) {
        }
    }

    private fun setupNotifications() {
        // Request notification permission on Android 13+
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
        // Subscribe to FCM topics for daily MCQs and announcements
        StudyPointMessagingService.subscribeToTopics()
    }

    private fun logout() {
        auth.signOut()
        Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    private fun sendFeedback() {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf("alsamadacadmey6844@gmail.com"))
            putExtra(Intent.EXTRA_SUBJECT, "StudyPoint Feedback")
        }
        startActivity(intent)
    }

    private fun openWhatsApp() {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://whatsapp.com/channel/0029Vah4pV3Au3aVHGzJL805")))
    }

    private fun shareApp() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Download StudyPoint App for PCTB Notes, Past Papers & AI Tutor! https://studypointbwp.web.app/")
        }
        startActivity(Intent.createChooser(intent, "Share StudyPoint"))
    }
}


// WhatsApp Channel popup (2 Jan 2027 order): shown on app open, at most
// once every 3 days; Follow Now snoozes it for 30 days. Close X always.
@Composable
fun WhatsAppChannelPopup(onFollow: () -> Unit) {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("whatsapp_popup", Context.MODE_PRIVATE)
        val last = prefs.getLong("last_shown_ms", 0L)
        val snoozeDays = prefs.getLong("snooze_days", 3L)
        if (System.currentTimeMillis() - last >= snoozeDays * 24L * 60L * 60L * 1000L) {
            delay(1200)
            show = true
        }
    }
    if (!show) return
    fun dismiss(days: Long) {
        context.getSharedPreferences("whatsapp_popup", Context.MODE_PRIVATE)
            .edit()
            .putLong("last_shown_ms", System.currentTimeMillis())
            .putLong("snooze_days", days)
            .apply()
        show = false
    }
    AlertDialog(
        onDismissRequest = { dismiss(3L) },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Follow Our WhatsApp Channel",
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { dismiss(3L) }) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column {
                Text(
                    "StudyPoint — Al Samad Academy Bwp",
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF128C7E)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("Join our WhatsApp channel and get daily study updates:")
                Spacer(modifier = Modifier.height(8.dp))
                listOf("Notes", "Model Papers", "Guess Papers", "Exam Updates").forEach {
                    Text("\u2713  $it", fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { dismiss(30L); onFollow() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
            ) {
                Text("Follow Now", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = { dismiss(3L) }) { Text("Later") }
        }
    )
}

// Data Models
data class AiChatMessage(val isUser: Boolean, val text: String, val time: String, val imageUrl: String? = null, val sourceLabel: String? = null)
data class QuickActionItem(val title: String, val subtitle: String, val icon: ImageVector, val containerColor: Color, val iconColor: Color, val onClick: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    userName: String,
    userEmail: String,
    onLogout: () -> Unit,
    onFeedback: () -> Unit,
    onWhatsApp: () -> Unit,
    onShare: () -> Unit,
    onClassClick: (String) -> Unit
) {
    val context = LocalContext.current
    val recentItems = remember { RecentReadManager.getRecent(context) }
    val bookmarks = remember { RecentReadManager.getBookmarks(context) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    // Dark mode is REMOVED (v2.0-125): the app is always Light, like
    // before v2.0-123. darkModeOn stays false so every `if (darkModeOn)`
    // branch below takes the Light colours. (The PDF Reading view keeps
    // its own Default/Night/Sepia themes — this is the app-wide mode.)
    val darkModeOn = false

    // Navigation and interactive sheets state
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAiChatSheet by remember { mutableStateOf(false) }
    var appUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var dismissedUpdateCode by remember { mutableIntStateOf(0) }
    var showNotificationDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Profile picture (persisted by ProfileManager); refreshed live whenever
    // the screen resumes, e.g. after returning from Edit Profile.
    var profileImagePath by remember { mutableStateOf(ProfileManager.getProfile(context).imagePath) }
    val hostActivity = context as? androidx.activity.ComponentActivity
    DisposableEffect(hostActivity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                profileImagePath = ProfileManager.getProfile(context).imagePath
                // Re-check for an app update every time Home resumes.
                // The launch-only check missed updates published while
                // the app was already open on another screen.
                checkForAppUpdate(context, userEmail) { info ->
                    if (info != null && info.latestVersionCode != dismissedUpdateCode) {
                        appUpdateInfo = info
                    }
                }
            }
        }
        hostActivity?.lifecycle?.addObserver(observer)
        onDispose { hostActivity?.lifecycle?.removeObserver(observer) }
    }

    // Dynamic YouTube Feed State
    var youTubeVideos by remember { mutableStateOf<List<YouTubeVideo>>(YouTubeRepository.sampleLectures) }
    var isYouTubeLoading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Dashboard must never die on a feed failure: keep the sample
        // lectures and let the user refresh manually instead of crashing.
        try {
            youTubeVideos = YouTubeRepository.fetchLatestVideos()
        } catch (_: Exception) {
            // keep the existing sample list
        }
    }

    // First app run only: ask "Select Your Board" HERE, on the dashboard,
    // so the dashboard is visible behind the dialog (v2.0-125). Cancel
    // keeps Punjab for this session without saving, so it asks again
    // next launch. Shown once per composition.
    var boardDialogShown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!boardDialogShown && !TextbookBoard.isBoardSaved(context)) {
            boardDialogShown = true
            val activity = context as? android.app.Activity
            if (activity != null) {
                try {
                    TextbookBoard.showBoardPicker(
                        activity,
                        onChosen = { },
                        onCancel = { }
                    )
                } catch (_: Exception) {
                    // Dashboard stays usable even if the dialog fails.
                }
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(300.dp),
                drawerContainerColor = if (darkModeOn) Color(0xFF0F172A) else Color.White,
                drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
            ) {
                DrawerHeader(userName, userEmail)
                Spacer(modifier = Modifier.height(12.dp))

                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Home, null, tint = Color(0xFF2563EB)) },
                        label = { Text("Home Dashboard") },
                        selected = selectedTab == 0,
                        onClick = {
                            selectedTab = 0
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.School, null, tint = Color(0xFF2563EB)) },
                        label = { Text("All Subjects & Classes") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            context.startActivity(Intent(context, GradeSelectionActivity::class.java))
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Quiz, null, tint = Color(0xFF2563EB)) },
                        label = { Text("Practice Tests / MCQs") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            context.startActivity(Intent(context, QuizSelectionActivity::class.java))
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Bookmark, null, tint = Color(0xFFFFB300)) },
                        label = { Text("Saved Questions") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            context.startActivity(Intent(context, BookmarksActivity::class.java))
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Language, null, tint = Color(0xFF38BDF8)) },
                        label = { Text(if (LanguageManager.isUrdu(context)) "English کریں" else "اردو کریں") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            val ctx = context as android.app.Activity
                            LanguageManager.toggle(ctx)
                            ctx.recreate()
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF7C3AED)) },
                        label = { Text("Ask AI Assistant") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            showAiChatSheet = true
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Public, null, tint = Color(0xFF2563EB)) },
                        label = { Text("Punjab Board Portals") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            context.startActivity(Intent(context, BoardsActivity::class.java))
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp))

                    // Expandable Classes (PCTB Curriculum)
                    ExpandableClassItem("Class 9th", listOf("English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology", "Computer Science", "Islamiyat", "Tarjuma-tul-Quran"), onClassClick)
                    ExpandableClassItem("Class 10th", listOf("English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology", "Computer Science", "Pak Studies", "Tarjuma-tul-Quran"), onClassClick)
                    ExpandableClassItem("Class 11th (1st Year)", listOf("English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology", "Computer Science", "Islamiyat", "Tarjuma-tul-Quran"), onClassClick)
                    ExpandableClassItem("Class 12th (2nd Year)", listOf("English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology", "Computer Science", "Pak Studies", "Tarjuma-tul-Quran"), onClassClick)

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp))

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Share, null, tint = Color(0xFF2563EB)) },
                        label = { Text("Share StudyPoint App") },
                        selected = false,
                        onClick = onShare,
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.Chat, null, tint = Color(0xFF10B981)) },
                        label = { Text("Join WhatsApp Channel") },
                        selected = false,
                        onClick = onWhatsApp,
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = Color(0xFFEF4444)) },
                        label = { Text("Logout") },
                        selected = false,
                        onClick = onLogout,
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        shape = DrawerRowShape,
                        colors = drawerRowColors(darkModeOn)
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = if (darkModeOn) Color(0xFF0F172A) else Color.White,
            // AI Assistant floating button (small, like common chat FABs)
            floatingActionButton = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF7C3AED), Color(0xFF4F46E5))
                            ),
                            CircleShape
                        )
                        .clickable { showAiChatSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = "Ask AI Assistant",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            },
            // 6. Fixed Bottom Navigation Bar
            bottomBar = {
                Surface(
                    color = if (darkModeOn) Color(0xFF0F172A) else Color.White,
                    shadowElevation = 10.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (darkModeOn) Color(0xFF334155) else Color(0xFFE2E8F0)
                    )
                ) {
                    NavigationBar(
                        containerColor = if (darkModeOn) Color(0xFF0F172A) else Color.White,
                        tonalElevation = 0.dp,
                        modifier = Modifier.height(60.dp)
                    ) {
                        // 1. Home Tab
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                            label = { Text("Home", fontSize = 10.sp, fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = if (darkModeOn) Color(0xFF93C5FD) else Color(0xFF4F46E5),
                                selectedTextColor = if (darkModeOn) Color(0xFF93C5FD) else Color(0xFF4F46E5),
                                indicatorColor = if (darkModeOn) Color(0xFF1E3A8A) else Color(0xFFEEF2FF),
                                unselectedIconColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B),
                                unselectedTextColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B)
                            )
                        )

                        // 2. Subjects Tab
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                context.startActivity(Intent(context, GradeSelectionActivity::class.java))
                            },
                            icon = { Icon(Icons.Default.School, contentDescription = "Subjects") },
                            label = { Text("Subjects", fontSize = 10.sp, fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = if (darkModeOn) Color(0xFF93C5FD) else Color(0xFF4F46E5),
                                selectedTextColor = if (darkModeOn) Color(0xFF93C5FD) else Color(0xFF4F46E5),
                                indicatorColor = if (darkModeOn) Color(0xFF1E3A8A) else Color(0xFFEEF2FF),
                                unselectedIconColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B),
                                unselectedTextColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B)
                            )
                        )

                        // 3. AI Chat Tab
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = {
                                selectedTab = 2
                                showAiChatSheet = true
                            },
                            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "AI Chat") },
                            label = { Text("AI Chat", fontSize = 10.sp, fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = if (darkModeOn) Color(0xFFC4B5FD) else Color(0xFF7C3AED),
                                selectedTextColor = if (darkModeOn) Color(0xFFC4B5FD) else Color(0xFF7C3AED),
                                indicatorColor = if (darkModeOn) Color(0xFF312E81) else Color(0xFFF5F3FF),
                                unselectedIconColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B),
                                unselectedTextColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B)
                            )
                        )

                        // 4. MCQs Tab
                        NavigationBarItem(
                            selected = selectedTab == 3,
                            onClick = {
                                selectedTab = 3
                                context.startActivity(Intent(context, QuizSelectionActivity::class.java))
                            },
                            icon = { Icon(Icons.Default.Quiz, contentDescription = "MCQs") },
                            label = { Text("MCQs", fontSize = 10.sp, fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = if (darkModeOn) Color(0xFF6EE7B7) else Color(0xFF10B981),
                                selectedTextColor = if (darkModeOn) Color(0xFF6EE7B7) else Color(0xFF10B981),
                                indicatorColor = if (darkModeOn) Color(0xFF064E3B) else Color(0xFFECFDF5),
                                unselectedIconColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B),
                                unselectedTextColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B)
                            )
                        )

                        // 5. Profile / More Tab
                        NavigationBarItem(
                            selected = selectedTab == 4,
                            onClick = {
                                selectedTab = 4
                                showProfileDialog = true
                            },
                            icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                            label = { Text("Profile", fontSize = 10.sp, fontWeight = if (selectedTab == 4) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = if (darkModeOn) Color(0xFF93C5FD) else Color(0xFF4F46E5),
                                selectedTextColor = if (darkModeOn) Color(0xFF93C5FD) else Color(0xFF4F46E5),
                                indicatorColor = if (darkModeOn) Color(0xFF1E3A8A) else Color(0xFFEEF2FF),
                                unselectedIconColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B),
                                unselectedTextColor = if (darkModeOn) Color(0xFF94A3B8) else Color(0xFF64748B)
                            )
                        )
                    }
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(Color.White)
                    .verticalScroll(scrollState)
            ) {
                // ZARR-style white panel header (approved preview 2026-12-27)
                ZarrPanelHeader(
                    onSearchClick = { isSearchExpanded = true },
                    onClassClick = onClassClick
                )
                // Bell + refresh only (Hello header and duplicate search removed;
                // logo + search pill at top is the single search entry)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        scope.launch {
                            isYouTubeLoading = true
                            try { youTubeVideos = YouTubeRepository.fetchLatestVideos() } catch (_: Exception) { }
                            isYouTubeLoading = false
                        }
                    }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color(0xFF475569))
                    }
                    IconButton(onClick = { showNotificationDialog = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = Color(0xFF475569))
                    }
                }

                // Expandable Search Bar
                AnimatedVisibility(visible = isSearchExpanded || searchQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        placeholder = { Text("Search Class 9/10/11/12, Physics, Pak Studies, MCQs...") },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF4F46E5)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, null)
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = Color(0xFF4F46E5),
                            unfocusedBorderColor = Color(0xFFE2E8F0)
                        ),
                        singleLine = true
                    )
                }

                // If Search Active: Display Results
                if (searchQuery.isNotEmpty()) {
                    SectionTitle("Search Results")
                    SearchResultsList(searchQuery, onClassClick)
                } else {
                    // Date / Time / Hijri header bar
                    DateTimeHeader()

                    // 3. Quick Action Feature Grid (Textbooks, Notes, MCQs, AI Tutor, Past Papers)
                    SectionTitle("Quick Actions")
                    QuickActionsGrid(
                        onTextbooksClick = {
                            val intent = Intent(context, GradeSelectionActivity::class.java)
                            context.startActivity(intent)
                        },
                        onNotesClick = {
                            val intent = Intent(context, GradeSelectionActivity::class.java)
                            context.startActivity(intent)
                        },
                        onMcqsClick = {
                            context.startActivity(Intent(context, QuizSelectionActivity::class.java))
                        },
                        onAiTutorClick = {
                            showAiChatSheet = true
                        },
                        onPastPapersClick = {
                            val intent = Intent(context, GradeSelectionActivity::class.java)
                            context.startActivity(intent)
                        },
                        onPaperGeneratorClick = {
                            context.startActivity(Intent(context, PaperGeneratorActivity::class.java))
                        }
                    )

                    // Inspirational Quotes Carousel
                    SectionTitle("Daily Educational Inspiration")
                    QuotesCarousel()

                    // Dynamic Announcements Banner
                    AnnouncementCarousel()

                    // Important Questions — 2027 Guess / Pairing cards (same moving-card style)
                    SectionTitle("Important Questions (Tap a card to view)")
                    ImportantQuestionsCard()

                    // Continue Reading (if any)
                    if (recentItems.isNotEmpty()) {
                        SectionTitle("Continue Reading")
                        RecentReadList(recentItems) { item ->
                            val intent = Intent(context, PdfViewActivity::class.java).apply {
                                putExtra("pdfUrl", item.fileName)
                                putExtra("grade", item.grade)
                                putExtra("subject", item.subject)
                                putExtra("title", item.title)
                            }
                            context.startActivity(intent)
                        }
                    }

                    // Bookmarks (if any)
                    if (bookmarks.isNotEmpty()) {
                        SectionTitle("Your Saved Bookmarks")
                        RecentReadList(bookmarks) { item ->
                            val intent = Intent(context, PdfViewActivity::class.java).apply {
                                putExtra("pdfUrl", item.fileName)
                                putExtra("grade", item.grade)
                                putExtra("subject", item.subject)
                                putExtra("title", item.title)
                            }
                            context.startActivity(intent)
                        }
                    }

                    // Punjab Educational Boards Section
                    SectionTitle("Punjab Educational Boards")
                    BoardResultsCard {
                        context.startActivity(Intent(context, BoardsActivity::class.java))
                    }

                    // Connect with Us & Social Hub (Main Dashboard Only)
                    SectionTitle("Connect with Us & Social Hub")
                    SocialMediaHubSection(
                        onWhatsAppClick = { SocialMediaManager.openWhatsApp(context) },
                        onYouTubeClick = { SocialMediaManager.openYouTubeChannel(context) }
                    )
                }

                Spacer(modifier = Modifier.height(88.dp))
            }
        }
    }

    // In-app update check (Firestore: app_config/android_update)
    LaunchedEffect(Unit) {
        checkForAppUpdate(context, userEmail) { info -> appUpdateInfo = info }
    }

    // Update available dialog
    val update = appUpdateInfo
    if (update != null) {
        AppUpdateDialog(info = update, onDismiss = {
            dismissedUpdateCode = update.latestVersionCode
            appUpdateInfo = null
        })
    }

    FeedbackAndRatingPrompts(userName = userName, userEmail = userEmail)

    // AI Assistant Interactive BottomSheet
    if (showAiChatSheet) {
        AiChatBottomSheet(
            onDismiss = { showAiChatSheet = false }
        )
    }

    // Notifications Dialog
    if (showNotificationDialog) {
        NotificationsDialog(
            onDismiss = { showNotificationDialog = false }
        )
    }

    // Profile Dialog
    if (showProfileDialog) {
        ProfileDialog(
            userName = userName,
            userEmail = userEmail,
            imagePath = profileImagePath,
            onDismiss = { showProfileDialog = false },
            onLogout = onLogout,
            onShare = onShare,
            onWhatsApp = onWhatsApp,
            onFeedback = onFeedback,
            onProfileClick = {
                try {
                    context.startActivity(Intent(context, ProfileActivity::class.java))
                } catch (e: Exception) {
                    android.widget.Toast.makeText(context, "Profile screen unavailable", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

// ==========================================
// PROFILE AVATAR (photo if uploaded, else initial letter)
// ==========================================
@Composable
fun ProfileAvatar(
    userName: String,
    imagePath: String,
    size: Dp,
    onClick: (() -> Unit)? = null
) {
    val avatarFile = if (imagePath.isBlank()) null else java.io.File(imagePath)
    // Keyed on lastModified too: a new photo overwrites the same file path.
    val bitmap = remember(imagePath, avatarFile?.lastModified()) {
        try {
            if (avatarFile != null && avatarFile.exists()) {
                // Downsample: a gallery photo can be tens of MB at full size,
                // but the avatar is displayed small — decode at most ~256px
                // on the long edge to avoid jank / OOM on low-end phones.
                val bounds = android.graphics.BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                android.graphics.BitmapFactory.decodeFile(avatarFile.absolutePath, bounds)
                var sample = 1
                val largest = maxOf(bounds.outWidth, bounds.outHeight)
                while (largest / (sample * 2) >= 256) sample *= 2
                val opts = android.graphics.BitmapFactory.Options().apply {
                    inSampleSize = sample
                }
                android.graphics.BitmapFactory.decodeFile(avatarFile.absolutePath, opts)
            } else null
        } catch (e: Exception) { null }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF4F46E5), Color(0xFF7C3AED))
                )
            )
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Profile picture",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = userName.take(1).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }
    }
}

// ==========================================
// 1. TOP GREETING HEADER COMPONENT
// ==========================================
@Composable
fun TopGreetingHeader(
    userName: String,
    imagePath: String,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onNotificationClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Clickable Profile/Drawer Avatar (photo if uploaded, else initial letter)
            ProfileAvatar(
                userName = userName,
                imagePath = imagePath,
                size = 40.dp,
                onClick = onMenuClick
            )

            Spacer(modifier = Modifier.width(10.dp))

            // Greeting & Subtitle
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Hello, $userName!",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1433),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Let's study smart today • PCTB 2026",
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color(0xFF64748B),
                    fontWeight = FontWeight.Medium
                )
            }

            // Right Action Icons
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Search Action Icon
                IconButton(onClick = onSearchClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "Search",
                        tint = Color(0xFF475569)
                    )
                }

                // Refresh Action Icon
                IconButton(onClick = onRefreshClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        tint = Color(0xFF475569)
                    )
                }

                // Notification Bell with Badge Count (3)
                IconButton(onClick = onNotificationClick, modifier = Modifier.size(34.dp)) {
                    BadgedBox(
                        badge = {
                            Badge(
                                containerColor = Color(0xFFEF4444),
                                contentColor = Color.White
                            ) {
                                Text("3", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Notifications,
                            contentDescription = "Notifications",
                            tint = Color(0xFF475569)
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// DATE / TIME / HIJRI HEADER BAR
// ==========================================
@Composable
fun DateTimeHeader() {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }

    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val hijriStr = remember(nowMs) {
        try {
            // Pakistan (Ruet-e-Hilal) runs one day behind the Umalqura
            // calendar, and the Islamic date changes at Maghrib (sunset),
            // not midnight: after sunset in Pakistan (Bahawalpur
            // 29.4N, 71.68E) show the next Hijri date.
            val zone = java.time.ZoneId.of("Asia/Karachi")
            val nowPk = java.time.ZonedDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(nowMs), zone)
            val dayOfYear = nowPk.dayOfYear.toDouble()
            val decl = Math.toRadians(-23.44) *
                kotlin.math.cos(2 * Math.PI * (dayOfYear + 10) / 365.0)
            val lat = Math.toRadians(29.4)
            val cosH = -kotlin.math.tan(lat) * kotlin.math.tan(decl)
            val hourAngleDeg = Math.toDegrees(kotlin.math.acos(cosH.coerceIn(-1.0, 1.0)))
            // Solar noon in PKT ~ 12:00 + (75 - longitude) * 4 minutes
            val sunsetMinutes = 12 * 60 + (75.0 - 71.68) * 4 + hourAngleDeg * 4
            val nowMinutes = nowPk.hour * 60 + nowPk.minute
            val afterMaghrib = nowMinutes >= sunsetMinutes
            var hd = java.time.chrono.HijrahDate.from(nowPk.toLocalDate())
                .minus(1, java.time.temporal.ChronoUnit.DAYS)
            if (afterMaghrib) hd = hd.plus(1, java.time.temporal.ChronoUnit.DAYS)
            val months = listOf(
                "", "Muharram", "Safar", "Rabi-ul-Awwal", "Rabi-us-Sani",
                "Jumada-ul-Awwal", "Jumada-us-Sani", "Rajab", "Sha'ban",
                "Ramadan", "Shawwal", "Zil-Qa'dah", "Zil-Hajjah"
            )
            val m = hd.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)
            val d = hd.get(java.time.temporal.ChronoField.DAY_OF_MONTH)
            val y = hd.get(java.time.temporal.ChronoField.YEAR)
            "$d ${months[m]} $y AH"
        } catch (_: Throwable) { "" }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA7F3D0))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, null, tint = Color(0xFF059669), modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(timeFmt.format(java.util.Date(nowMs)), fontSize = 11.5.sp, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold, color = Color(0xFF065F46))
            }
            Box(modifier = Modifier.width(1.dp).height(16.dp).background(Color(0xFFA7F3D0)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarMonth, null, tint = Color(0xFF059669), modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(dateFmt.format(java.util.Date(nowMs)), fontSize = 11.5.sp, maxLines = 1, softWrap = false, fontWeight = FontWeight.Medium, color = Color(0xFF065F46))
            }
            if (hijriStr.isNotBlank()) {
                Box(modifier = Modifier.width(1.dp).height(16.dp).background(Color(0xFFA7F3D0)))
                Text("$hijriStr", fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = Color(0xFF047857), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
        }
    }
}

// ==========================================
// 3. QUICK ACTION FEATURE GRID COMPONENT
// ==========================================

@Composable
fun ZarrPanelHeader(onSearchClick: () -> Unit, onClassClick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White).padding(top = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Study", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF2A2140))
            Text("Point", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFC99700))
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50))
                    .border(1.dp, Color(0xFFD8D8E0), RoundedCornerShape(50))
                    .clickable { onSearchClick() }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Search subjects, notes...", fontSize = 13.sp, color = Color(0xFF8A8A96), modifier = Modifier.weight(1f), maxLines = 1)
                Icon(Icons.Default.Search, null, tint = Color(0xFF2A2140), modifier = Modifier.size(20.dp))
            }
        }
        HorizontalDivider(color = Color(0xFFE5E5EC), modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun QuickActionsGrid(
    onTextbooksClick: () -> Unit,
    onNotesClick: () -> Unit,
    onMcqsClick: () -> Unit,
    onAiTutorClick: () -> Unit,
    onPastPapersClick: () -> Unit,
    onPaperGeneratorClick: () -> Unit
) {
    var sortNew by remember { mutableStateOf(true) }
    val base = listOf(
        QuickActionItem("Textbooks", "Class 9-12 Books", Icons.Default.MenuBook, Color(0xFFDBEAFE), Color(0xFF2A2140), onTextbooksClick),
        QuickActionItem("Solved Notes", "Chapter-wise Notes", Icons.Default.Description, Color(0xFFEDE9FE), Color(0xFF2A2140), onNotesClick),
        QuickActionItem("MCQs Practice", "Board Exam MCQs", Icons.Default.Quiz, Color(0xFFD1FAE5), Color(0xFF2A2140), onMcqsClick),
        QuickActionItem("AI Tutor", "Ask any question", Icons.Default.AutoAwesome, Color(0xFFF3E8FF), Color(0xFF2A2140), onAiTutorClick),
        QuickActionItem("Past Papers", "2022-2026 Papers", Icons.Default.Assignment, Color(0xFFFEF3C7), Color(0xFF2A2140), onPastPapersClick),
    )
    val actions = if (sortNew) base else base.sortedBy { it.title }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Color(0xFFD8D8E0), RoundedCornerShape(8.dp))
            .clickable { sortNew = true }.padding(horizontal = 14.dp, vertical = 7.dp)) {
            Text("Filter", fontSize = 12.sp, color = Color(0xFF1E1433))
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Color(0xFFD8D8E0), RoundedCornerShape(8.dp))
            .clickable { sortNew = !sortNew }.padding(horizontal = 14.dp, vertical = 7.dp)) {
            Text(if (sortNew) "Sort: New" else "Sort: A-Z", fontSize = 12.sp, color = Color(0xFF1E1433))
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        actions.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { action ->
                    Card(
                        modifier = Modifier.weight(1f).heightIn(min = 118.dp).clickable { action.onClick() },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAFAFC)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE3E3EA))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Box(Modifier.size(44.dp).background(action.containerColor, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(action.icon, null, tint = action.iconColor, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(action.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF14141F), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(action.subtitle, fontSize = 12.sp, color = Color(0xFF7A7A88), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun StatCard(
    count: String,
    label: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.height(88.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(iconBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp))
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = count,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )

            Text(
                text = label,
                fontSize = 10.sp,
                color = Color(0xFF64748B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ==========================================
// AI ASSISTANT BOTTOM SHEET
// ==========================================
// ==========================================
// AI ASSISTANT BOTTOM SHEET
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatBottomSheet(onDismiss: () -> Unit) {
    var prompt by remember { mutableStateOf("") }
    var isTyping by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val messages = remember {
        mutableStateListOf(
            AiChatMessage(false, "Assalam-o-Alaikum! I'm your StudyPoint AI Tutor. Ask me any concept, formula or definition \u2014 or a topic picture, e.g. \"Diagram of a plant cell\"!", "Just now")
        )
    }

    val samplePrompts = listOf(
        "Explain Newton's 2nd Law (Physics)",
        "What is Chemical Equilibrium?",
        "What is photosynthesis?",
        "Quadratic formula in Maths"
    )

    // Auto-scroll to newest message / typing indicator
    LaunchedEffect(messages.size, isTyping) {
        val target = messages.size - 1 + if (isTyping) 1 else 0
        if (target >= 0) listState.animateScrollToItem(target)
    }

    fun sendMessage(text: String) {
        val userQ = text.trim()
        if (userQ.isBlank() || isTyping) return
        messages.add(AiChatMessage(true, userQ, "Now"))
        prompt = ""
        isTyping = true
        scope.launch {
            val result = try {
                AiTutorService.getAnswerRich(userQ)
            } catch (e: Exception) {
                null
            }
            if (result != null) {
                messages.add(AiChatMessage(false, result.text, "Now", result.imageUrl, result.sourceLabel))
            } else {
                messages.add(AiChatMessage(false, "Sorry, I couldn't fetch an answer right now. Please check your internet connection and try again.", "Now"))
            }
            isTyping = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        dragHandle = null
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Gradient header (emerald -> navy, like splash)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF059669), Color(0xFF047857), Color(0xFF0F172A))
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(Color.White.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("StudyPoint AI Tutor", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                            Text("Smart Tutor \u2022 Powered by Web Search", fontSize = 11.sp, color = Color(0xFFA7F3D0))
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, null, tint = Color.White)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // Quick Prompt Chips
                Text("Suggested Topics:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                LazyRow(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(samplePrompts) { p ->
                        SuggestionChip(
                            onClick = { sendMessage(p) },
                            label = { Text(p, fontSize = 11.sp) }
                        )
                    }
                }

                // Chat Messages Container
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages) { msg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                            ) {
                                Card(
                                    shape = RoundedCornerShape(
                                        topStart = 14.dp, topEnd = 14.dp,
                                        bottomStart = if (msg.isUser) 14.dp else 4.dp,
                                        bottomEnd = if (msg.isUser) 4.dp else 14.dp
                                    ),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (msg.isUser) Color(0xFF4F46E5) else Color.White
                                    ),
                                    border = if (msg.isUser) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                    modifier = Modifier.widthIn(max = 280.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        if (!msg.isUser && msg.imageUrl != null) {
                                            AsyncImage(
                                                model = msg.imageUrl,
                                                contentDescription = "Topic image",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(170.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFFF1F5F9))
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                        }
                                        Text(
                                            text = msg.text,
                                            fontSize = AppSettings.chatTextSizeSp(LocalContext.current).sp,
                                            color = if (msg.isUser) Color.White else Color(0xFF0F172A),
                                            lineHeight = AppSettings.chatLineHeightSp(LocalContext.current).sp
                                        )
                                        if (!msg.isUser && msg.sourceLabel != null) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Source: ${msg.sourceLabel}",
                                                fontSize = 9.sp,
                                                color = Color(0xFF059669),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = msg.time,
                                            fontSize = 9.sp,
                                            color = if (msg.isUser) Color.White.copy(0.7f) else Color(0xFF94A3B8),
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                        if (isTyping) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    TypingIndicatorBubble()
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Input Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = { Text("Ask any formula, concept or question...", fontSize = 12.sp, color = Color(0xFF64748B)) },
                        textStyle = TextStyle(color = Color.Black, fontSize = 14.sp),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.Black,
                            unfocusedTextColor = Color.Black,
                            disabledTextColor = Color.Black,
                            focusedContainerColor = Color(0xFFF8FAFC),
                            unfocusedContainerColor = Color(0xFFF8FAFC),
                            focusedBorderColor = Color(0xFF059669),
                            unfocusedBorderColor = Color(0xFFE2E8F0),
                            cursorColor = Color.Black
                        ),
                        maxLines = 3,
                        enabled = !isTyping
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = { sendMessage(prompt) },
                        enabled = !isTyping,
                        modifier = Modifier
                            .size(52.dp)
                            .background(
                                Brush.linearGradient(
                                    colors = if (isTyping)
                                        listOf(Color(0xFF94A3B8), Color(0xFF64748B))
                                    else
                                        listOf(Color(0xFF059669), Color(0xFF4F46E5))
                                ),
                                RoundedCornerShape(18.dp)
                            )
                    ) {
                        if (isTyping) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Send, null, tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TypingIndicatorBubble() {
    Row(
        modifier = Modifier
            .background(Color.White, RoundedCornerShape(16.dp))
            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(Color(0xFF059669), CircleShape)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "AI is typing...",
            fontSize = 12.sp,
            color = Color(0xFF64748B)
        )
    }
}

// ==========================================
// NOTIFICATIONS DIALOG
// ==========================================

/** Keep board news short: max [max] items. Admission / last-date / fee
 *  news stays pinned; other news rotates (3-day window) and old items
 *  drop off as new ones arrive. */
fun limitBoardNews(items: List<BoardAnnouncement>, max: Int): List<BoardAnnouncement> {
    val sorted = AnnouncementExpiry.sortNewestFirst(AnnouncementExpiry.filterUnexpired(items))
    val pinnedWords = listOf("admission", "last date", "deadline", "fee", "registration")
    val pinned = sorted.filter { item ->
        pinnedWords.any { (item.title + " " + item.description + " " + item.category).contains(it, true) }
    }
    val rest = sorted.filter { it !in pinned }
    val epochDay = System.currentTimeMillis() / 86_400_000L
    val rotated = if (rest.isEmpty()) rest else {
        val start = ((epochDay / 3) % rest.size).toInt()
        rest.drop(start) + rest.take(start)
    }
    return (pinned + rotated).take(max)
}


@Composable
fun FeedbackAndRatingPrompts(userName: String, userEmail: String) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("app_settings", Context.MODE_PRIVATE) }
    val now = System.currentTimeMillis()
    val firstSeen = remember {
        val v = prefs.getLong("first_seen_ms", 0L)
        if (v == 0L) { prefs.edit().putLong("first_seen_ms", now).apply(); now } else v
    }
    var showFeedback by remember { mutableStateOf(!prefs.getBoolean("feedback_done_$userEmail", false)) }
    var showRating by remember {
        mutableStateOf(
            !showFeedback && now - firstSeen >= 4L * 86_400_000L &&
                !prefs.getBoolean("rating_done", false) &&
                now >= prefs.getLong("rating_snooze_until", 0L)
        )
    }
    if (showFeedback) {
        var source by remember { mutableStateOf("") }
        var userClass by remember { mutableStateOf("") }
        var useful by remember { mutableStateOf("") }
        var suggestion by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Welcome to StudyPoint!", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Please answer 4 quick questions.", fontSize = 13.sp, color = Color(0xFF64748B))
                    Text("1. Where did you hear about this app?", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    listOf("YouTube", "WhatsApp", "Facebook", "Friend / Teacher", "Google Search", "Other").forEach { opt ->
                        Row(Modifier.fillMaxWidth().clickable { source = opt }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = source == opt, onClick = { source = opt })
                            Text(opt, fontSize = 14.sp)
                        }
                    }
                    Text("2. Which class are you in?", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("9", "10", "11", "12").forEach { c ->
                            FilterChip(selected = userClass == c, onClick = { userClass = c },
                                label = { Text("Class $c") })
                        }
                    }
                    Text("3. What is most useful for you?", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    listOf("Notes", "MCQs", "Guess Papers", "AI Tutor").forEach { opt ->
                        Row(Modifier.fillMaxWidth().clickable { useful = opt }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = useful == opt, onClick = { useful = opt })
                            Text(opt, fontSize = 14.sp)
                        }
                    }
                    Text("4. Any suggestion for us? (optional)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    OutlinedTextField(value = suggestion, onValueChange = { suggestion = it },
                        placeholder = { Text("Write here...") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = source.isNotBlank(), onClick = {
                    FirebaseFirestore.getInstance().collection("feedback").add(
                        mapOf("type" to "first_login", "name" to userName, "email" to userEmail,
                            "heard_from" to source, "class" to userClass, "most_useful" to useful,
                            "suggestion" to suggestion, "created_at" to System.currentTimeMillis())
                    )
                    prefs.edit().putBoolean("feedback_done_$userEmail", true).apply()
                    showFeedback = false
                    Toast.makeText(context, "Thank you for your feedback!", Toast.LENGTH_SHORT).show()
                }) { Text("Submit", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = {
                    prefs.edit().putBoolean("feedback_done_$userEmail", true).apply()
                    showFeedback = false
                }) { Text("Skip") }
            }
        )
    } else if (showRating) {
        var stars by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { showRating = false },
            title = { Text("Enjoying StudyPoint?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Please rate the app. Your rating helps us improve.", fontSize = 14.sp)
                    Row {
                        (1..5).forEach { i ->
                            Icon(if (i <= stars) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "$i stars",
                                tint = Color(0xFFF2B705),
                                modifier = Modifier.size(36.dp).clickable { stars = i })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = stars > 0, onClick = {
                    FirebaseFirestore.getInstance().collection("feedback").add(
                        mapOf("type" to "rating", "name" to userName, "email" to userEmail,
                            "stars" to stars, "created_at" to System.currentTimeMillis())
                    )
                    prefs.edit().putBoolean("rating_done", true).apply()
                    showRating = false
                    Toast.makeText(context, "Thank you for rating!", Toast.LENGTH_SHORT).show()
                }) { Text("Rate", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = {
                    prefs.edit().putLong("rating_snooze_until", now + 3L * 86_400_000L).apply()
                    showRating = false
                }) { Text("Later") }
            }
        )
    }
}

@Composable
fun NotificationsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Notifications, null, tint = Color(0xFF4F46E5))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Board Announcements", fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            val announcements = remember { mutableStateOf<List<BoardAnnouncement>>(emptyList()) }
            DisposableEffect(Unit) {
                val db = FirebaseFirestore.getInstance()
                val listener = db.collection("Announcements")
                    .whereEqualTo("is_active", true)
                    .addSnapshotListener { snapshot, _ ->
                        if (snapshot != null && !snapshot.isEmpty) {
                            announcements.value = limitBoardNews(
                                snapshot.documents.mapNotNull { doc ->
                                    doc.toObject(BoardAnnouncement::class.java)
                                }, max = 6
                            )
                        }
                    }
                onDispose { listener.remove() }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())
            ) {
                if (announcements.value.isNotEmpty()) {
                    announcements.value.forEach { item ->
                        NotificationItem(item.title, item.description, item.date)
                    }
                } else {
                    NotificationItem("PCTB Curriculum 2026", "Tarjuma-tul-Quran is active across 9th-12th. Pakistan Studies added for 10th & 12th.", "Info")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Dismiss", fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
            }
        }
    )
}

@Composable
fun NotificationItem(title: String, desc: String, time: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color(0xFF0F172A),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(time, fontSize = 11.sp, color = Color(0xFF64748B), maxLines = 1, softWrap = false)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(desc, fontSize = 11.sp, color = Color(0xFF64748B), lineHeight = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ==========================================
// PROFILE DIALOG
// ==========================================
@Composable
fun ProfileDialog(
    userName: String,
    userEmail: String,
    imagePath: String,
    onDismiss: () -> Unit,
    onLogout: () -> Unit,
    onShare: () -> Unit,
    onWhatsApp: () -> Unit,
    onFeedback: () -> Unit,
    onProfileClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onDismiss(); onProfileClick() }
            ) {
                ProfileAvatar(
                    userName = userName,
                    imagePath = imagePath,
                    size = 44.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(userName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(userEmail.ifBlank { "Registered Student" }, fontSize = 11.sp, color = Color(0xFF64748B))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ListItem(
                    headlineContent = { Text("Edit Profile", fontWeight = FontWeight.Bold) },
                    leadingContent = { Icon(Icons.Default.Edit, null, tint = Color(0xFF7C3AED)) },
                    modifier = Modifier.clickable { onDismiss(); onProfileClick() }
                )
                ListItem(
                    headlineContent = { Text("Share StudyPoint") },
                    leadingContent = { Icon(Icons.Default.Share, null, tint = Color(0xFF4F46E5)) },
                    modifier = Modifier.clickable { onDismiss(); onShare() }
                )
                ListItem(
                    headlineContent = { Text("WhatsApp Community") },
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Chat, null, tint = Color(0xFF10B981)) },
                    modifier = Modifier.clickable { onDismiss(); onWhatsApp() }
                )
                ListItem(
                    headlineContent = { Text("Help & Feedback") },
                    leadingContent = { Icon(Icons.Default.Email, null, tint = Color(0xFF3B82F6)) },
                    modifier = Modifier.clickable { onDismiss(); onFeedback() }
                )
                if (userEmail.equals(DeveloperAccess.OWNER_EMAIL, ignoreCase = true)) {
                    val devContext = androidx.compose.ui.platform.LocalContext.current
                    ListItem(
                        headlineContent = { Text("Developer Mode", fontWeight = FontWeight.Bold) },
                        leadingContent = { Icon(Icons.Default.Settings, null, tint = Color(0xFFF2D06B)) },
                        modifier = Modifier.clickable {
                            onDismiss()
                            devContext.startActivity(Intent(devContext, DeveloperActivity::class.java))
                        }
                    )
                }
                ListItem(
                    headlineContent = { Text("Logout", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold) },
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = Color(0xFFEF4444)) },
                    modifier = Modifier.clickable { onDismiss(); onLogout() }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF64748B))
            }
        }
    )
}

// ==========================================
// PRE-EXISTING WIDGETS (MAINTAINED)
// ==========================================
// Drawer template (blue theme) — visual only. The drawer item set is unchanged:
// no items added, none removed.
private val DrawerRowShape = RoundedCornerShape(16.dp)

@Composable
private fun drawerRowColors(dark: Boolean) = NavigationDrawerItemDefaults.colors(
    selectedContainerColor = if (dark) Color(0xFF1E3A8A) else Color(0xFFDBEAFE),
    selectedIconColor = if (dark) Color(0xFFBFDBFE) else Color(0xFF1D4ED8),
    selectedTextColor = if (dark) Color(0xFFDBEAFE) else Color(0xFF1E3A8A),
    unselectedIconColor = if (dark) Color(0xFF60A5FA) else Color(0xFF2563EB),
    unselectedTextColor = if (dark) Color(0xFFF1F5F9) else Color(0xFF1E293B)
)

@Composable
fun DrawerHeader(userName: String = "Student", userEmail: String = "") {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1D4ED8), Color(0xFF2563EB))
                )
            )
            .padding(20.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // NEVER load the launcher icon via painterResource() here:
            // since v93 R.mipmap.ic_logo_studypoint is an <adaptive-icon>
            // on API 26+, and Compose's painterResource() only accepts
            // VectorDrawables and raster images (PNG/JPG/WEBP) — loading
            // the adaptive icon throws IllegalArgumentException and
            // crashes the whole student dashboard on open (the drawer
            // content composes even while the drawer is closed). The
            // launcher icon itself stays an adaptive icon (correct
            // there). This header shows the previous icon's own
            // artwork instead: ic_sp_foreground is a pure <vector>
            // (white SP + gold bar), which painterResource() accepts,
            // over a navy gradient drawn with Brush (the matching
            // <shape> background is deliberately NOT loaded here —
            // shapes are not accepted either).
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1E3A8A), Color(0xFF1D4ED8))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_sp_foreground),
                    contentDescription = null,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("StudyPoint", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(userName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("PCTB Official Curriculum", color = Color(0xFFDBEAFE), fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun QuotesCarousel() {
    val quotes = remember {
        listOf(
            QuoteItem("اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ وَعَلَى آلِ مُحَمَّدٍ", "Allahumma Salli 'Ala Muhammadin Wa 'Ala Aali Muhammad"),
            QuoteItem("رَبِّ زِدْنِي عِلْمًا", "My Lord, increase me in knowledge. (Surah Taha 20:114)"),
            QuoteItem("الْعِلْمُ خَيْرٌ مِنَ الْمَالِ", "Knowledge is better than wealth. (Hazrat Ali RA)"),
            QuoteItem("طَلَبُ الْعِلْمِ فَرِيضَةٌ عَلَى كُلِّ مُسْلِمٍ", "Seeking knowledge is an obligation upon every Muslim.")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
    ) {
        AndroidView(
            factory = { ctx ->
                val view = LayoutInflater.from(ctx).inflate(R.layout.layout_quotes_carousel, null, false)
                val viewPager = view.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPagerQuotes)
                val tabLayout = view.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabLayoutQuoteDots)

                viewPager.isUserInputEnabled = true
                val adapter = QuotesCarouselAdapter(quotes)
                viewPager.adapter = adapter

                com.google.android.material.tabs.TabLayoutMediator(tabLayout, viewPager) { _, _ -> }.attach()

                val handler = android.os.Handler(android.os.Looper.getMainLooper())
                val runnable = object : Runnable {
                    override fun run() {
                        val count = viewPager.adapter?.itemCount ?: 0
                        if (count > 0) {
                            val nextItem = (viewPager.currentItem + 1) % count
                            viewPager.currentItem = nextItem
                        }
                        handler.postDelayed(this, 4000)
                    }
                }
                handler.postDelayed(runnable, 4000)

                viewPager.setOnTouchListener { _, event ->
                    when (event.action) {
                        android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_MOVE -> {
                            handler.removeCallbacks(runnable)
                        }
                        android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                            handler.removeCallbacks(runnable)
                            handler.postDelayed(runnable, 4000)
                        }
                    }
                    false
                }

                view.tag = Triple(handler, runnable, viewPager)
                view
            },
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        )
    }
}

@Composable
fun AnnouncementCarousel() {
    // Board news from Firestore only. The news video (10th Class Annual
    // Exams 2027) no longer rides the top slider (v2.0-125) — it lives in
    // the Live Lecture section below (YouTubeRepository.sampleLectures).
    val announcements = remember { mutableStateOf<List<BoardAnnouncement>>(emptyList()) }

    DisposableEffect(Unit) {
        val db = FirebaseFirestore.getInstance()
        val listener = db.collection("Announcements")
            .whereEqualTo("is_active", true)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null && !snapshot.isEmpty) {
                    val list = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(BoardAnnouncement::class.java)
                    }
                    // The latest 3 still-valid news items (max 3 cards);
                    // expired news drops off on its own, the rest lives
                    // in the bell.
                    announcements.value = limitBoardNews(list, max = 4)
                } else {
                    db.collection("board_announcements")
                        .whereEqualTo("is_active", true)
                        .addSnapshotListener { snap2, _ ->
                            if (snap2 != null) {
                                val list2 = snap2.documents.mapNotNull { doc ->
                                    doc.toObject(BoardAnnouncement::class.java)
                                }
                                announcements.value = limitBoardNews(list2, max = 4)
                            }
                        }
                }
            }
        onDispose {
            listener.remove()
        }
    }

    if (announcements.value.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            AndroidView(
                factory = { ctx ->
                    val view = LayoutInflater.from(ctx).inflate(R.layout.layout_announcement_slider, null, false)
                    val viewPager = view.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPagerAnnouncements)
                    val tabLayout = view.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabLayoutDots)

                    val adapter = AnnouncementAdapter(announcements.value)
                    viewPager.adapter = adapter

                    com.google.android.material.tabs.TabLayoutMediator(tabLayout, viewPager) { _, _ -> }.attach()

                    viewPager.setPageTransformer { page, position ->
                        val r = 1 - kotlin.math.abs(position)
                        page.scaleY = (0.85f + r * 0.15f)
                        page.alpha = (0.5f + r * 0.5f)
                    }

                    val handler = android.os.Handler(android.os.Looper.getMainLooper())
                    val runnable = object : Runnable {
                        override fun run() {
                            val count = viewPager.adapter?.itemCount ?: 0
                            if (count > 0) {
                                val nextItem = (viewPager.currentItem + 1) % count
                                viewPager.currentItem = nextItem
                            }
                            handler.postDelayed(this, 4000)
                        }
                    }
                    handler.postDelayed(runnable, 4000)

                    view.tag = Triple(handler, runnable, viewPager)
                    view
                },
                update = { view ->
                    val viewPager = view.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPagerAnnouncements)
                    (viewPager.adapter as? AnnouncementAdapter)?.updateData(announcements.value)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            )
        }
    }
}

@Composable
fun ImportantQuestionsCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        AndroidView(
            factory = { ctx ->
                val view = LayoutInflater.from(ctx).inflate(R.layout.layout_study_card_slider, null, false)
                val viewPager = view.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPagerStudyCards)
                val tabLayout = view.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabLayoutDotsStudy)

                // 2027 Guess / Pairing cards, hosted on Drive like all other materials.
                // Physics-11 Important Questions covers added 26 Nov 2026 (MCQs / Shorts / Longs).
                val allCards = listOf(
                        "https://drive.google.com/uc?export=download&id=1bG32paQrHCQIJSCMmHLlCsNnOisgODwa",
                        "https://drive.google.com/uc?export=download&id=1AkZdOxaaGJ0KkA3UwfFmEsKuepPPXYuL",
                        "https://drive.google.com/uc?export=download&id=1zMcfOpnbkOpvNbdpDP4KWtdJgP-kMOsg",
                        "https://drive.google.com/uc?export=download&id=1OFKI3Bqg_eIK4LIcNXIblt3y7lxwqpSw",
                        "https://drive.google.com/uc?export=download&id=1l_Jhe3r5Fuet9MEX3nfiXqQPtsBFXG4q",
                        "https://drive.google.com/uc?export=download&id=1urZZ790L-llYvi_zr5vAnDjfM2ZUJX3g",
                        "https://drive.google.com/uc?export=download&id=1DP3CGeVjZSpAz00fvoiu_Xq_oaQwRJf1",
                        "https://drive.google.com/uc?export=download&id=1U7ZgCkY2CiJFf1vZY4UYyzRsbQjw1XdQ",
                        "https://drive.google.com/uc?export=download&id=16GOqFofP7x5PZqXaIynBZoyLZDrPWsks",
                        "https://drive.google.com/uc?export=download&id=1W8EhtTIkVQakKbseasXFFTP-NpXXfNKP"
                    )
                // Max 4 questions at a time; the set rotates every 3 days.
                val epochDay = System.currentTimeMillis() / 86_400_000L
                val start = ((epochDay / 3) * 4 % allCards.size).toInt()
                val shownCards = List(minOf(4, allCards.size)) { allCards[(start + it) % allCards.size] }
                viewPager.adapter = StudyCardAdapter(shownCards)

                com.google.android.material.tabs.TabLayoutMediator(tabLayout, viewPager) { _, _ -> }.attach()

                viewPager.setPageTransformer { page, position ->
                    val r = 1 - kotlin.math.abs(position)
                    page.scaleY = (0.85f + r * 0.15f)
                    page.alpha = (0.5f + r * 0.5f)
                }

                val handler = android.os.Handler(android.os.Looper.getMainLooper())
                val runnable = object : Runnable {
                    override fun run() {
                        val count = viewPager.adapter?.itemCount ?: 0
                        if (count > 0) {
                            val nextItem = (viewPager.currentItem + 1) % count
                            viewPager.currentItem = nextItem
                        }
                        handler.postDelayed(this, 4000)
                    }
                }
                handler.postDelayed(runnable, 4000)

                view
            },
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        )
        val daysLeft = 3 - (System.currentTimeMillis() / 86_400_000L % 3).toInt()
        Text(
            "New important questions in $daysLeft day" + if (daysLeft == 1) "" else "s",
            fontSize = 12.sp, color = Color(0xFF7A7A88),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ExpandableClassItem(title: String, subjects: List<String>, onClassClick: (String) -> Unit) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val rotationState by animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "")

    Column {
        NavigationDrawerItem(
            icon = { Icon(Icons.Default.School, null, tint = Color(0xFF2563EB)) },
            label = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, modifier = Modifier.weight(1f))
                    Icon(
                        Icons.Default.ArrowDropDown,
                        null,
                        modifier = Modifier.rotate(rotationState)
                    )
                }
            },
            selected = false,
            onClick = { expanded = !expanded },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
            shape = DrawerRowShape,
            // Top-level composable (outside HomeScreen), so it reads the
            // persisted mode itself instead of the HomeScreen state.
            colors = drawerRowColors(AppSettings.isDarkTheme(LocalContext.current))
        )

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(start = 48.dp)) {
                subjects.forEach { subject ->
                    Text(
                        text = subject,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val gradeNum = title.filter { it.isDigit() }.ifBlank { "9" }
                                val intent = Intent(context, MaterialSelectionActivity::class.java).apply {
                                    putExtra("grade", gradeNum)
                                    putExtra("class", gradeNum)
                                    putExtra("subject", subject)
                                }
                                context.startActivity(intent)
                            }
                            .padding(vertical = 12.dp, horizontal = 16.dp),
                        fontSize = 14.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }
        }
    }
}

@Composable
fun SearchResultsList(query: String, onClassClick: (String) -> Unit) {
    val context = LocalContext.current
    val classes = listOf("9th Class", "10th Class", "11th Class", "12th Class")
    val subjects = listOf("English", "Urdu", "Mathematics", "Physics", "Chemistry", "Biology", "Computer Science", "Islamiyat", "Pak Studies", "Tarjuma-tul-Quran")

    val filteredClasses = classes.filter { it.contains(query, ignoreCase = true) }
    val filteredSubjects = subjects.filter { it.contains(query, ignoreCase = true) }

    // R-3 fix: a searched subject must NOT hardcode grade "9". Tapping a
    // subject now asks which class, then opens that class's material.
    var pickedSubject by remember { mutableStateOf<String?>(null) }
    pickedSubject?.let { sub ->
        AlertDialog(
            onDismissRequest = { pickedSubject = null },
            title = { Text("Select Class", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Which class's $sub do you want?", color = Color(0xFF64748B))
                    Spacer(modifier = Modifier.height(12.dp))
                    listOf("9", "10", "11", "12").forEach { grade ->
                        Text(
                            text = "Class $grade",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val intent = Intent(context, MaterialSelectionActivity::class.java).apply {
                                        putExtra("grade", grade)
                                        putExtra("class", grade)
                                        putExtra("subject", sub)
                                    }
                                    context.startActivity(intent)
                                    pickedSubject = null
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF0F172A)
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickedSubject = null }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        filteredClasses.forEach { cls ->
            SearchResultItem(cls, Icons.Default.School) {
                onClassClick(cls.filter { it.isDigit() })
            }
        }
        filteredSubjects.forEach { sub ->
            SearchResultItem(sub, Icons.Default.Book) {
                pickedSubject = sub
            }
        }

        if (filteredClasses.isEmpty() && filteredSubjects.isEmpty()) {
            Text(
                "No results found for \"$query\"",
                modifier = Modifier.padding(vertical = 20.dp),
                color = Color.Gray
            )
        }
    }
}

@Composable
fun SearchResultItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = Color(0xFF4F46E5))
            Spacer(modifier = Modifier.width(16.dp))
            Text(text, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
            Spacer(modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color.LightGray, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF1E1433)
    )
}

@Composable
fun RecentReadList(items: List<RecentItem>, onItemClick: (RecentItem) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items) { item ->
            Card(
                modifier = Modifier
                    .width(190.dp)
                    .wrapContentHeight()
                    .clickable { onItemClick(item) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Book,
                            null,
                            tint = Color(0xFF4F46E5),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = item.title,
                                maxLines = 1,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "${item.grade}th • ${item.subject}",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClassCategoriesGrid(onClassClick: (String) -> Unit) {
    val classes = listOf("9th Class", "10th Class", "11th Class", "12th Class")

    Column(modifier = Modifier.padding(horizontal = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClassItem(classes[0], "ترجمۃ القرآن + اسلامیات", Modifier.weight(1f)) { onClassClick("9") }
            ClassItem(classes[1], "ترجمۃ القرآن + مطالعہ پاکستان", Modifier.weight(1f)) { onClassClick("10") }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClassItem(classes[2], "ترجمۃ القرآن + اسلامیات", Modifier.weight(1f)) { onClassClick("11") }
            ClassItem(classes[3], "ترجمۃ القرآن + مطالعہ پاکستان", Modifier.weight(1f)) { onClassClick("12") }
        }
    }
}

@Composable
fun ClassItem(title: String, urduTag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier
            .heightIn(min = 84.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E1433)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                color = Color(0xFFEEF2FF),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = urduTag,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    fontSize = 9.sp,
                    maxLines = 1,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = Color(0xFF4F46E5),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun BoardResultsCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(Color(0xFF4F46E5).copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Public, null, tint = Color(0xFF4F46E5), modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text("Punjab Board Results & Gazette", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), fontSize = 14.sp)
                Text("BISE Lahore, Gujranwala, Rawalpindi, Multan...", fontSize = 11.sp, color = Color(0xFF64748B))
            }
            Spacer(modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
        }
    }
}

// ==========================================
// YouTube Videos Carousel Composable
// ==========================================

@Composable
fun YouTubeVideosSection(
    videos: List<YouTubeVideo>,
    isLoading: Boolean,
    onVideoClick: (YouTubeVideo) -> Unit,
    onViewAllClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_youtube),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Live Channel Lectures",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B)
                )
            }
            TextButton(
                onClick = onViewAllClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "View Channel →",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFEF4444)
                )
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(36.dp),
                    color = Color(0xFFEF4444)
                )
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(videos) { video ->
                    YouTubeVideoCard(video = video, onClick = { onVideoClick(video) })
                }
            }
        }
    }
}

@Composable
fun YouTubeVideoCard(
    video: YouTubeVideo,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(260.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            // Video Thumbnail Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(146.dp)
                    .background(Color(0xFF0F172A))
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(video.thumbnailUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Translucent Gradient Overlay for depth
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0x99000000)),
                                startY = 100f
                            )
                        )
                )

                // YouTube Play Button in Center
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .align(Alignment.Center)
                        .background(Color(0xCC000000), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_youtube),
                        contentDescription = "Play",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Subject / Duration tag in bottom right
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xCC000000)
                ) {
                    Text(
                        text = video.durationLabel,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // "PCTB 2026" Badge in bottom left
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xCCEF4444)
                ) {
                    Text(
                        text = "PCTB 2026",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Video Info
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Text(
                    text = video.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = Color(0xFF1E293B),
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFFEF4444), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = video.channelTitle,
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "▶ Watch Now",
                        fontSize = 11.sp,
                        color = Color(0xFF4F46E5),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

// ==========================================
// Social Media Hub Composable
// ==========================================

@Composable
fun SocialMediaHubSection(
    onWhatsAppClick: () -> Unit,
    onYouTubeClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Title Header
            Text(
                text = "Join Our Learning Community",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Connect with students & teachers across Punjab for syllabus alerts & study support.",
                fontSize = 12.sp,
                color = Color(0xFF64748B),
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // One row: WhatsApp and YouTube together.
            // Each chip takes half of the width so the title and the
            // subtitle each fit on a single line.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SocialActionChip(
                    modifier = Modifier.weight(1f),
                    title = "WhatsApp",
                    subtitle = "24/7 Support",
                    iconRes = R.drawable.ic_whatsapp,
                    bgColor = Color(0xFFECFDF5),
                    textColor = Color(0xFF065F46),
                    onClick = onWhatsAppClick
                )

                SocialActionChip(
                    modifier = Modifier.weight(1f),
                    title = "YouTube",
                    subtitle = "Free Lectures",
                    iconRes = R.drawable.ic_youtube,
                    bgColor = Color(0xFFFEF2F2),
                    textColor = Color(0xFF991B1B),
                    onClick = onYouTubeClick
                )

            }
        }
    }
}

@Composable
fun SocialActionChip(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    iconRes: Int,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = title,
                tint = Color.Unspecified,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = textColor
                )
                Text(
                    text = subtitle,
                    fontSize = 9.sp,
                    maxLines = 1,
                    color = textColor.copy(alpha = 0.8f)
                )
            }
        }
    }
}

// ==========================================
// IN-APP UPDATE (Firestore driven)
// Create Firestore doc: app_config/android_update with fields:
//   latest_version_code (number), apk_url (string),
//   force_update (boolean), changelog (string)
// ==========================================
data class AppUpdateInfo(
    val latestVersionCode: Int,
    val apkUrl: String,
    val forceUpdate: Boolean,
    val changelog: String
)

fun checkForAppUpdate(context: Context, userEmail: String = "", onResult: (AppUpdateInfo?) -> Unit) {
    try {
        @Suppress("DEPRECATION")
        val currentCode = context.packageManager.getPackageInfo(context.packageName, 0).versionCode
        val isOwner = userEmail.equals(DeveloperAccess.OWNER_EMAIL, ignoreCase = true)
        val docRef = FirebaseFirestore.getInstance()
            .collection("app_config")
            .document("android_update")
        fun handle(doc: com.google.firebase.firestore.DocumentSnapshot) {
            // Developer channel: test builds prompt ONLY the owner
            // account; everyone else sees the public prompt below.
            val devLatest = doc.getLong("developer_version_code")?.toInt() ?: 0
            if (isOwner && devLatest > currentCode) {
                onResult(AppUpdateInfo(devLatest,
                    doc.getString("developer_apk_url").orEmpty(), false,
                    doc.getString("developer_changelog").orEmpty()
                        .ifBlank { "Developer test build" }))
                return
            }
            val latest = doc.getLong("latest_version_code")?.toInt() ?: 0
            if (latest > currentCode) {
                onResult(AppUpdateInfo(latest,
                    doc.getString("apk_url").orEmpty(),
                    doc.getBoolean("force_update") ?: false,
                    doc.getString("changelog").orEmpty()))
            } else onResult(null)
        }
        docRef.get(Source.SERVER)
            .addOnSuccessListener { doc -> handle(doc) }
            .addOnFailureListener {
                docRef.get().addOnSuccessListener { doc -> handle(doc) }
                    .addOnFailureListener { onResult(null) }
            }
    } catch (e: Exception) { onResult(null) }
}

/**
 * Minimal fallback dashboard shown only when HomeScreen itself throws
 * during load. Deliberately plain (no carousel, no feed, no avatar) so
 * it cannot trip over the same failure, and it prints the real error
 * so a screenshot of this screen diagnoses the crash.
 */
@Composable
fun SafeDashboardScreen(
    errorText: String,
    onRetry: () -> Unit,
    onOpenSubjects: (String) -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("StudyPoint Safe Mode", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Spacer(modifier = Modifier.height(12.dp))
        Text("The dashboard could not load, but your account is safe.")
        Spacer(modifier = Modifier.height(8.dp))
        Text("Is screen ka screenshot bhej dein taake asal error fix ho sake.")
        Spacer(modifier = Modifier.height(12.dp))
        Text("Error: $errorText", fontSize = 13.sp, color = Color(0xFFDC2626))
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text("Retry Dashboard")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { onOpenSubjects("9") },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Class 9 Subjects")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { onOpenSubjects("10") },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Class 10 Subjects")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
            Text("Logout")
        }
    }
}

/**
 * Shown when the saved textbook board is Federal, Sindh or KP.
 * The app's content is Punjab PCTB only, so those boards get a clear
 * Coming Soon state — never Punjab content under another board's name.
 */
@Composable
fun BoardComingSoonScreen(
    boardName: String,
    onChangeBoard: () -> Unit,
    onContinuePunjab: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            boardName,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Content for this board is coming soon. StudyPoint currently offers the Punjab Text Book Board syllabus only.",
            fontSize = 14.sp,
            color = Color(0xFF64748B),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onContinuePunjab,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Continue with Punjab Board", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onChangeBoard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Change Board")
        }
    }
}

@Composable
fun AppUpdateDialog(info: AppUpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var isDownloading by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!info.forceUpdate && !isDownloading) onDismiss() },
        title = { Text("Update Available \uD83C\uDF89", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text("A new version of StudyPoint is available. Update now for the latest features & fixes.")
                if (info.changelog.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(info.changelog, fontSize = 13.sp, color = Color(0xFF64748B))
                }
                if (isDownloading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Downloading update... please wait.", fontSize = 13.sp, color = Color(0xFF10B981))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (info.apkUrl.isNotBlank() && !isDownloading) {
                        isDownloading = true
                        downloadAndInstallApk(context, info.apkUrl)
                    }
                    if (!info.forceUpdate) onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text(if (isDownloading) "Downloading..." else "Update Now", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            if (!info.forceUpdate && !isDownloading) {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        }
    )
}

/**
 * Downloads the APK inside the app using DownloadManager (no browser),
 * then opens the install prompt automatically when done.
 */
fun downloadAndInstallApk(context: Context, url: String) {
    try {
        val fileName = "StudyPoint-update.apk"
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setTitle("StudyPoint Update")
            setDescription("Downloading update...")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            setMimeType("application/vnd.android.package-archive")
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = dm.enqueue(request)
        Toast.makeText(context, "Downloading update...", Toast.LENGTH_SHORT).show()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id == downloadId) {
                    try { ctx.unregisterReceiver(this) } catch (_: Exception) {}
                    val file = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        fileName
                    )
                    if (file.exists()) {
                        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                        } else {
                            Uri.fromFile(file)
                        }
                        val installIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                        }
                        ctx.startActivity(installIntent)
                    } else {
                        Toast.makeText(ctx, "Download failed. Try again.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
