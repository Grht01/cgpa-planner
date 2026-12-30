package com.ahmedimrankabir.cgpaplanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PlannerTheme { PlannerApp() } }
    }
}

private val Light = lightColorScheme(
    primary = Color(0xFF006B60), onPrimary = Color.White,
    primaryContainer = Color(0xFFB9F2E2), onPrimaryContainer = Color(0xFF00201B),
    inversePrimary = Color(0xFF93D8CA),
    secondary = Color(0xFF45645E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE8E0), onSecondaryContainer = Color(0xFF06201B),
    tertiary = Color(0xFF97550C), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCBF), onTertiaryContainer = Color(0xFF311300),
    background = Color(0xFFF7FAF8), onBackground = Color(0xFF172521),
    surface = Color(0xFFF7FAF8), onSurface = Color(0xFF172521),
    surfaceVariant = Color(0xFFDBE7E3), onSurfaceVariant = Color(0xFF40514C),
    surfaceTint = Color(0xFF006B60),
    inverseSurface = Color(0xFF2B3532), inverseOnSurface = Color(0xFFECF2EF),
    outline = Color(0xFF6F7F7A), outlineVariant = Color(0xFFBFCBC7),
    surfaceBright = Color(0xFFF7FAF8), surfaceDim = Color(0xFFD6DCD9),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F5F3),
    surfaceContainer = Color(0xFFEAF0ED), surfaceContainerHigh = Color(0xFFE5EBE8),
    surfaceContainerHighest = Color(0xFFDFE6E2)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF93D8CA), onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005047), onPrimaryContainer = Color(0xFFB9F2E2),
    inversePrimary = Color(0xFF006B60),
    secondary = Color(0xFFA9CCC4), onSecondary = Color(0xFF15352F),
    secondaryContainer = Color(0xFF2D4C46), onSecondaryContainer = Color(0xFFCDE8E0),
    tertiary = Color(0xFFFFB96C), onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6A3C00), onTertiaryContainer = Color(0xFFFFDCBF),
    background = Color(0xFF0F1513), onBackground = Color(0xFFDEE4E1),
    surface = Color(0xFF0F1513), onSurface = Color(0xFFDEE4E1),
    surfaceVariant = Color(0xFF3F4946), onSurfaceVariant = Color(0xFFBFC9C5),
    surfaceTint = Color(0xFF93D8CA),
    inverseSurface = Color(0xFFDEE4E1), inverseOnSurface = Color(0xFF2B3230),
    outline = Color(0xFF89938F), outlineVariant = Color(0xFF3F4946),
    surfaceBright = Color(0xFF353B39), surfaceDim = Color(0xFF0F1513),
    surfaceContainerLowest = Color(0xFF0A0F0E), surfaceContainerLow = Color(0xFF171D1B),
    surfaceContainer = Color(0xFF1B211F), surfaceContainerHigh = Color(0xFF252B29),
    surfaceContainerHighest = Color(0xFF303634)
)

@Composable
fun PlannerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

private enum class Destination(val label: String, val icon: Int) {
    HOME("Home", R.drawable.ic_home), RECORDS("Records", R.drawable.ic_records), PLAN("Plan", R.drawable.ic_plan),
    COURSES("Courses", R.drawable.ic_courses), PROFILE("Profile", R.drawable.ic_profile)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerApp(vm: PlannerViewModel = viewModel()) {
    var destination by rememberSaveable { mutableStateOf(Destination.HOME.name) }
    val selected = Destination.valueOf(destination)
    var confirmRecovery by rememberSaveable { mutableStateOf(false) }
    // Back returns to Home first, then leaves the app.
    BackHandler(enabled = selected != Destination.HOME) { destination = Destination.HOME.name }
    val snackbar = remember { SnackbarHostState() }
    val screens = rememberSaveableStateHolder()
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::backup) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::restore) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::exportCsv) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { it?.let(vm::exportPdf) }
    val importCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::importCurriculum) }
    LaunchedEffect(vm.notice) {
        vm.notice?.let {
            snackbar.showSnackbar(it, duration = SnackbarDuration.Short)
            vm.clearNotice()
        }
    }
    if (confirmRecovery) ConfirmDialog("Restore backup?", "A valid backup will replace the unreadable local records. Continue only if you have selected the backup you want to keep.", "Choose backup", { confirmRecovery = false }) {
        restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    }
    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("CGPA Planner", fontWeight = FontWeight.Bold)
                    Text("For UIU Students", style = MaterialTheme.typography.labelMedium)
                }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface))
        },
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { dest ->
                    NavigationBarItem(
                        selected = selected == dest,
                        onClick = { destination = dest.name },
                        icon = { Icon(painterResource(dest.icon), contentDescription = null) },
                        label = { Text(dest.label) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            vm.loadError?.let { error ->
                ElevatedCard(Modifier.fillMaxWidth().padding(12.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = vm::load, enabled = !vm.busy) { Text("Retry") }
                            OutlinedButton(onClick = { confirmRecovery = true }, enabled = !vm.busy) { Text("Restore backup") }
                        }
                    }
                }
            }
            if (vm.loadError == null && vm.loaded) {
                val canEdit = !vm.busy
                Box(Modifier.weight(1f)) {
                    // Keeps each screen's unsaved input and scroll position while another tab is open.
                    screens.SaveableStateProvider(selected.name) {
                        when (selected) {
                            Destination.HOME -> Dashboard(
                                vm.data, canEdit, vm::update, vm.backupDue,
                                backup = { backup.launch("cgpa-planner-backup.json") },
                                postponeBackup = vm::postponeBackup,
                                goRecords = { destination = Destination.RECORDS.name }
                            )
                            Destination.RECORDS -> RecordsScreen(vm.data, canEdit, vm::update)
                            Destination.PLAN -> PlanningScreen(vm.data, vm.expected, canEdit, vm::updateExpected)
                            Destination.COURSES -> CurriculumScreen(vm.data, canEdit, vm::update) {
                                importCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "application/octet-stream"))
                            }
                            Destination.PROFILE -> ProfileScreen(
                                vm.data, canEdit, vm::update,
                                backup = { backup.launch("cgpa-planner-backup.json") },
                                restore = { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                                csv = { csv.launch("cgpa-course-history.csv") },
                                pdf = { pdf.launch("cgpa-academic-report.pdf") }
                            )
                        }
                    }
                }
            }
        }
    }
}
