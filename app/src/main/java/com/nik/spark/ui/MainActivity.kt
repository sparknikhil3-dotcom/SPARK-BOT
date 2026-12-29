package com.nik.spark.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.nik.spark.brain.SparkBrain
import com.nik.spark.core.Prefs
import com.nik.spark.service.SparkListenerService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val brain = SparkBrain(this)
        setContent { SparkTheme { SparkRoot(brain) } }
    }
}

private val RUNTIME_PERMS: Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    add(Manifest.permission.CALL_PHONE)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.SEND_SMS)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private data class Page(val title: String, val icon: ImageVector, val group: String)

private val PAGES = listOf(
    Page("Assistant", Icons.Filled.AutoAwesome, "WORKSPACE"),
    Page("New creation", Icons.Filled.Edit, "STUDIO"),
    Page("Production flow", Icons.Filled.Timeline, "STUDIO"),
    Page("My projects", Icons.Filled.Folder, "STUDIO"),
    Page("Reminders", Icons.Filled.Alarm, "DAILY"),
    Page("Punch log", Icons.Filled.Work, "DAILY"),
    Page("Downloads", Icons.Filled.CloudDownload, "SYSTEM"),
    Page("Problem log", Icons.Filled.BugReport, "SYSTEM"),
    Page("Settings", Icons.Filled.Settings, "SYSTEM")
)

private val GROUPS = listOf("STUDIO" to "🎬  Studio", "DAILY" to "📅  Daily", "SYSTEM" to "⚙  System")

@Composable
private fun DrawerPage(p: Page, selected: Boolean, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(p.title) },
        icon = { Icon(p.icon, contentDescription = p.title) },
        selected = selected,
        onClick = onClick,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = Color(0xFF14334B), selectedTextColor = Color.White,
            selectedIconColor = SparkCyan, unselectedTextColor = Color(0xFFAAB9D0), unselectedIconColor = Muted,
            unselectedContainerColor = Color.Transparent),
        modifier = Modifier.padding(vertical = 1.dp)
    )
}

@Composable
fun SparkRoot(brain: SparkBrain) {
    val ctx = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
            !SparkListenerService.running) SparkListenerService.start(ctx)
    }
    LaunchedEffect(Unit) { permLauncher.launch(RUNTIME_PERMS) }

    var openGroups by remember {
        mutableStateOf(Prefs.getString(ctx, "drawer_groups", "STUDIO").split(",").filter { it.isNotBlank() }.toSet())
    }
    fun saveGroups(s: Set<String>) { openGroups = s; Prefs.putString(ctx, "drawer_groups", s.joinToString(",")) }
    fun toggle(g: String) = saveGroups(if (g in openGroups) openGroups - g else openGroups + g)
    fun go(i: Int) {
        page = i
        val g = PAGES[i].group
        if (g != "WORKSPACE" && g !in openGroups) saveGroups(openGroups + g)
        scope.launch { drawer.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = Color(0xF2070C1C), modifier = Modifier.width(290.dp)) {
                Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
                        Box(Modifier.size(40.dp).background(Brush.linearGradient(listOf(SparkCyan, SparkPurple)), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center) { Text("S", color = Color(0xFF06101E), fontWeight = FontWeight.Black, fontSize = 21.sp) }
                        Column(Modifier.padding(start = 12.dp)) {
                            Text("SPARK BOT", fontWeight = FontWeight.Bold, letterSpacing = 2.sp, color = SparkText)
                            Text("AI CREATIVE ENGINE", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    DrawerPage(PAGES[0], page == 0) { go(0) }
                    GROUPS.forEach { (key, label) ->
                        val isOpen = key in openGroups
                        Row(Modifier.fillMaxWidth().clickable { toggle(key) }.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(label, color = SparkText, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text(if (isOpen) "▴" else "▾", color = SparkCyan, fontSize = 16.sp)
                        }
                        AnimatedVisibility(isOpen) {
                            Column(Modifier.padding(start = 12.dp)) {
                                PAGES.forEachIndexed { i, p -> if (p.group == key) DrawerPage(p, page == i) { go(i) } }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = Line)
                    Text("✦ Spark Core · offline first", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(12.dp))
                }
            }
        }
    ) {
        Column(Modifier.fillMaxSize().sparkBackground().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Filled.Menu, "Menu", tint = SparkText) }
                Column(Modifier.weight(1f)) {
                    Text("SPARK BOT / " + PAGES[page].title.uppercase(), color = Muted, fontSize = 11.sp, letterSpacing = 1.sp)
                }
                IconButton(onClick = { SparkBus.toggleSound(ctx) }) {
                    Icon(if (SparkBus.soundOn) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                        contentDescription = "Sound", tint = if (SparkBus.soundOn) SparkCyan else Muted)
                }
            }
            Box(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                when (page) {
                    0 -> AssistantScreen(brain, onOpenDownloads = { page = 6 }, onOpenSettings = { page = 8 })
                    1 -> StudioScreen(0) { page = 1 + it }
                    2 -> StudioScreen(1) { page = 1 + it }
                    3 -> StudioScreen(2) { page = 1 + it }
                    4 -> RemindersScreen()
                    5 -> PunchScreen()
                    6 -> DownloadsScreen()
                    7 -> ProblemLogScreen()
                    else -> SettingsScreen(onOpenDownloads = { page = 6 })
                }
            }
        }
    }
}
