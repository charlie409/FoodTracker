package com.charlie409.foodtracker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier as ComposeModifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.health.connect.client.PermissionController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.charlie409.foodtracker.data.FoodItem
import com.charlie409.foodtracker.data.LoggedPortion
import com.charlie409.foodtracker.data.MealKind
import com.charlie409.foodtracker.data.MealParser
import com.charlie409.foodtracker.data.scale
import com.charlie409.foodtracker.health.WriteResult
import com.charlie409.foodtracker.ui.BarcodeCamera
import com.charlie409.foodtracker.ui.AppButton
import com.charlie409.foodtracker.ui.AppChip
import com.charlie409.foodtracker.ui.AppField
import com.charlie409.foodtracker.ui.FoodTrackerTheme
import com.charlie409.foodtracker.ui.Routes
import com.charlie409.foodtracker.ui.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = startRoute(intent)
        setContent {
            FoodTrackerTheme {
                FoodTrackerRoot(startRoute = start)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    private fun startRoute(intent: Intent?): String = when (intent?.action) {
        "com.charlie409.foodtracker.LOG_PHOTO" -> Routes.PHOTO
        "com.charlie409.foodtracker.LOG_BARCODE" -> Routes.BARCODE
        "com.charlie409.foodtracker.LOG_VOICE" -> Routes.VOICE
        "com.charlie409.foodtracker.LOG_SEARCH" -> Routes.SEARCH
        else -> Routes.HOME
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoodTrackerRoot(startRoute: String) {
    val nav = rememberNavController()
    val app = LocalContext.current.applicationContext as FoodTrackerApp
    val pending = remember { mutableStateListOf<LoggedPortion>() }
    var meal by remember { mutableStateOf(defaultMeal()) }

    NavHost(navController = nav, startDestination = startRoute) {
        composable(Routes.HOME) {
            HomeScreen(
                recents = app.recents.load(),
                onPhoto = { nav.navigate(Routes.PHOTO) },
                onBarcode = { nav.navigate(Routes.BARCODE) },
                onVoice = { nav.navigate(Routes.VOICE) },
                onSearch = { nav.navigate(Routes.SEARCH) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onRecent = { recent ->
                    pending.clear()
                    pending += LoggedPortion(recent.food, recent.grams, meal)
                    nav.navigate(Routes.CONFIRM)
                },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(
                onBack = { nav.popBackStack() },
                onPicked = { food ->
                    pending.clear()
                    pending += LoggedPortion(food, food.servingGrams ?: 100.0, meal)
                    nav.navigate(Routes.CONFIRM)
                },
            )
        }
        composable(Routes.BARCODE) {
            BarcodeScreen(
                onBack = { nav.popBackStack() },
                onFound = { food ->
                    pending.clear()
                    pending += LoggedPortion(food, food.servingGrams ?: 100.0, meal)
                    nav.navigate(Routes.CONFIRM)
                },
            )
        }
        composable(Routes.PHOTO) {
            PhotoScreen(
                onBack = { nav.popBackStack() },
                onIdentified = { portions ->
                    pending.clear()
                    pending.addAll(portions.map { it.copy(mealType = meal) })
                    nav.navigate(Routes.CONFIRM)
                },
            )
        }
        composable(Routes.VOICE) {
            VoiceScreen(
                onBack = { nav.popBackStack() },
                onIdentified = { portions ->
                    pending.clear()
                    pending.addAll(portions.map { it.copy(mealType = meal) })
                    nav.navigate(Routes.CONFIRM)
                },
            )
        }
        composable(Routes.CONFIRM) {
            ConfirmScreen(
                portions = pending,
                meal = meal,
                onMeal = { meal = it },
                onBack = { nav.popBackStack() },
                onLogged = {
                    nav.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { nav.popBackStack() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    recents: List<com.charlie409.foodtracker.data.RecentFood>,
    onPhoto: () -> Unit,
    onBarcode: () -> Unit,
    onVoice: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onRecent: (com.charlie409.foodtracker.data.RecentFood) -> Unit,
) {
    val haptics = rememberHaptics()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FoodTracker", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            ComposeModifier
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Log a meal", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Photo, barcode, voice, or search. Confirm the portion, then it is written to Health Connect.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = ComposeModifier.fillMaxWidth()) {
                ActionTile("Photo", "Meal photo", Icons.Outlined.CameraAlt, ComposeModifier.weight(1f)) {
                    haptics.tap(); onPhoto()
                }
                ActionTile("Barcode", "Scan a pack", Icons.Outlined.QrCodeScanner, ComposeModifier.weight(1f)) {
                    haptics.tap(); onBarcode()
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = ComposeModifier.fillMaxWidth()) {
                ActionTile("Voice", "Say the meal", Icons.Outlined.Mic, ComposeModifier.weight(1f)) {
                    haptics.tap(); onVoice()
                }
                ActionTile("Search", "UK foods", Icons.Outlined.Search, ComposeModifier.weight(1f)) {
                    haptics.tap(); onSearch()
                }
            }
            if (recents.isNotEmpty()) {
                Spacer(ComposeModifier.height(4.dp))
                Text("Log again", style = MaterialTheme.typography.titleMedium)
                recents.take(6).forEach { recent ->
                    Card(
                        onClick = { haptics.tap(); onRecent(recent) },
                        modifier = ComposeModifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Text(
                            "${recent.food.name}  ·  ${recent.grams.toInt()} g",
                            modifier = ComposeModifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            Spacer(ComposeModifier.height(12.dp))
        }
    }
}

@Composable
private fun ActionTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: ComposeModifier = ComposeModifier,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = modifier.height(132.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            ComposeModifier.padding(16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = ComposeModifier.padding(10.dp).size(22.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchScreen(onBack: () -> Unit, onPicked: (FoodItem) -> Unit) {
    val app = LocalContext.current.applicationContext as FoodTrackerApp
    val haptics = rememberHaptics()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        loading = true
        error = null
        scope.launch {
            results = withContext(Dispatchers.IO) {
                runCatching { app.search.search(query) }.getOrElse {
                    error = it.message
                    emptyList()
                }
            }
            loading = false
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Search foods") }, navigationIcon = {
            TextButton(onClick = onBack) { Text("Back") }
        })
    }) { padding ->
        Column(ComposeModifier.padding(padding).padding(16.dp).fillMaxSize()) {
            AppField(
                value = query,
                onValueChange = { query = it },
                label = "Food or brand",
            )
            Spacer(ComposeModifier.height(8.dp))
            AppButton("Search", onClick = { haptics.tap(); runSearch() }, enabled = query.isNotBlank() && !loading)
            if (loading) CircularProgressIndicator(ComposeModifier.padding(16.dp))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(results, key = { it.id }) { food ->
                    FoodRow(food) { haptics.tap(); onPicked(food) }
                }
            }
        }
    }
}

@Composable
private fun FoodRow(food: FoodItem, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = ComposeModifier.fillMaxWidth().padding(vertical = 5.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(ComposeModifier.padding(16.dp)) {
            Text(food.name, fontWeight = FontWeight.Medium)
            val meta = listOfNotNull(
                food.brand,
                food.per100g.kcal?.let { "${it.toInt()} kcal / 100 g" },
                when (food.source) {
                    com.charlie409.foodtracker.data.FoodSource.COFID -> "UK CoFID"
                    com.charlie409.foodtracker.data.FoodSource.OPEN_FOOD_FACTS -> "Open Food Facts"
                    com.charlie409.foodtracker.data.FoodSource.CUSTOM -> "Unmatched"
                },
            ).joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarcodeScreen(onBack: () -> Unit, onFound: (FoodItem) -> Unit) {
    val app = LocalContext.current.applicationContext as FoodTrackerApp
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var status by remember { mutableStateOf("Point the camera at a barcode") }
    var manual by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }
    LaunchedEffect(Unit) {
        if (!granted) permission.launch(Manifest.permission.CAMERA)
    }

    fun lookup(code: String) {
        status = "Looking up $code…"
        scope.launch {
            val food = withContext(Dispatchers.IO) { runCatching { app.search.byBarcode(code) }.getOrNull() }
            if (food == null) {
                haptics.reject()
                status = "No product found for $code. Try search, or scan again."
            } else {
                haptics.confirm()
                onFound(food)
            }
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Scan barcode") }, navigationIcon = {
            TextButton(onClick = onBack) { Text("Back") }
        })
    }) { padding ->
        Column(ComposeModifier.padding(padding).fillMaxSize()) {
            if (granted) {
                BarcodeCamera(modifier = ComposeModifier.fillMaxWidth().weight(1f), onBarcode = { lookup(it) })
            } else {
                Text("Camera permission is needed to scan barcodes.", ComposeModifier.padding(16.dp))
            }
            Column(ComposeModifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(status)
                AppField(
                    value = manual,
                    onValueChange = { manual = it.filter { ch -> ch.isDigit() } },
                    label = "Or type barcode",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                AppButton("Look up", onClick = { lookup(manual) }, enabled = manual.length >= 8, modifier = ComposeModifier.fillMaxWidth())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoScreen(onBack: () -> Unit, onIdentified: (List<LoggedPortion>) -> Unit) {
    val app = LocalContext.current.applicationContext as FoodTrackerApp
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var hint by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val photoFile = remember { File(context.cacheDir, "captures/meal.jpg").apply { parentFile?.mkdirs() } }
    val photoUri = remember {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok) return@rememberLauncherForActivityResult
        loading = true
        status = "Analysing photo…"
        scope.launch {
            val result = runCatching {
                kotlinx.coroutines.withTimeout(25_000) {
                    withContext(Dispatchers.IO) {
                        val vision = app.vision()
                        val bytes = compressJpeg(photoFile)
                        val identified = vision.analysePhoto(bytes, hint)
                        app.search.resolveIdentified(identified)
                    }
                }
            }
            loading = false
            result.onSuccess {
                haptics.confirm()
                onIdentified(it)
            }.onFailure {
                haptics.reject()
                status = it.message
            }
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePicture.launch(photoUri)
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Photo log") }, navigationIcon = {
            TextButton(onClick = onBack) { Text("Back") }
        })
    }) { padding ->
        Column(
            ComposeModifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Take a clear photo from about 45°. Include a fork or your hand if you can, to help portion size.")
            AppField(
                value = hint,
                onValueChange = { hint = it },
                label = "Optional description",
                singleLine = false,
            )
            AppButton(
                "Take photo",
                onClick = {
                    haptics.tap()
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) takePicture.launch(photoUri) else cameraPermission.launch(Manifest.permission.CAMERA)
                },
                modifier = ComposeModifier.fillMaxWidth(),
            )
            Text("Uses a cloud key if you saved one. Otherwise it tries on-device Gemini Nano, then free ML Kit labels.")
            if (loading) CircularProgressIndicator()
            status?.let { Text(it) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceScreen(onBack: () -> Unit, onIdentified: (List<LoggedPortion>) -> Unit) {
    val app = LocalContext.current.applicationContext as FoodTrackerApp
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var transcript by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) transcript = spoken
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) speech.launch(speechIntent())
    }

    fun analyse() {
        loading = true
        status = "Matching foods…"
        scope.launch {
            val result = runCatching {
                kotlinx.coroutines.withTimeout(15_000) {
                    withContext(Dispatchers.IO) {
                        val vision = app.vision()
                        val identified = runCatching { vision.parseMealText(transcript) }
                            .getOrElse { emptyList() }
                            .ifEmpty { MealParser.parse(transcript) }
                        app.search.resolveIdentified(identified.ifEmpty { MealParser.parse(transcript) })
                    }
                }
            }
            loading = false
            result.onSuccess { portions ->
                if (portions.isEmpty()) {
                    haptics.reject()
                    status = "Could not parse that meal. Try search instead."
                } else {
                    haptics.confirm()
                    onIdentified(portions)
                }
            }.onFailure {
                haptics.reject()
                status = it.message ?: "Matching timed out. Try again, or use search."
            }
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Voice log") }, navigationIcon = {
            TextButton(onClick = onBack) { Text("Back") }
        })
    }) { padding ->
        Column(
            ComposeModifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Say something like “150 grams porridge with a banana”. Speech stays on the device recogniser.")
            AppButton(
                "Start listening",
                onClick = {
                    haptics.tap()
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) speech.launch(speechIntent()) else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                },
                modifier = ComposeModifier.fillMaxWidth(),
            )
            AppField(
                value = transcript,
                onValueChange = { transcript = it },
                label = "Meal description",
                singleLine = false,
            )
            AppButton(
                "Match foods",
                onClick = { analyse() },
                enabled = transcript.isNotBlank() && !loading,
                modifier = ComposeModifier.fillMaxWidth(),
            )
            if (loading) CircularProgressIndicator()
            status?.let { Text(it) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmScreen(
    portions: MutableList<LoggedPortion>,
    meal: MealKind,
    onMeal: (MealKind) -> Unit,
    onBack: () -> Unit,
    onLogged: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as FoodTrackerApp
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var logging by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.containsAll(app.health.permissions)) {
            message = "Health Connect permission granted. Tap Log again."
        } else {
            message = "Health Connect write permission is required to save this log."
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Confirm log") }, navigationIcon = {
            TextButton(onClick = onBack) { Text("Back") }
        })
    }) { padding ->
        Column(
            ComposeModifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Check portions, then write them to Health Connect.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MealKind.entries.forEach { kind ->
                    AppChip(kind.label, selected = meal == kind, onClick = { haptics.tap(); onMeal(kind) })
                }
            }
            portions.forEachIndexed { index, portion ->
                var gramsText by remember(portion.food.id, index) { mutableStateOf(portion.grams.toInt().toString()) }
                val grams = gramsText.toDoubleOrNull() ?: portion.grams
                val scaled = portion.food.per100g.scale(grams)
                Card(
                    ComposeModifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(ComposeModifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(portion.food.name, fontWeight = FontWeight.SemiBold)
                        portion.food.brand?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Text(
                            "Estimated portion: ${MealParser.portionHint(grams, portion.food.name)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AppField(
                            value = gramsText,
                            onValueChange = {
                                gramsText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                gramsText.toDoubleOrNull()?.let { g ->
                                    portions[index] = portion.copy(grams = g, mealType = meal)
                                }
                            },
                            label = "Grams",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        Text(
                            listOfNotNull(
                                scaled.kcal?.let { "${it.toInt()} kcal" },
                                scaled.proteinG?.let { "P ${"%.1f".format(it)} g" },
                                scaled.carbG?.let { "C ${"%.1f".format(it)} g" },
                                scaled.fatG?.let { "F ${"%.1f".format(it)} g" },
                            ).joinToString(" · ").ifBlank { "Nutrients unavailable for this unmatched item." },
                        )
                    }
                }
            }
            AppButton(
                if (logging) "Writing…" else "Log to Health Connect",
                onClick = {
                    logging = true
                    scope.launch {
                        val withMeal = portions.map { it.copy(mealType = meal) }
                        val result = withContext(Dispatchers.IO) {
                            runCatching { app.health.write(withMeal) }.getOrElse {
                                WriteResult.Failed(it.message ?: "Write failed")
                            }
                        }
                        logging = false
                        when (result) {
                            is WriteResult.Ok -> {
                                haptics.confirm()
                                withMeal.forEach { app.recents.remember(it.food, it.grams) }
                                message = "Logged ${withMeal.size} item(s) to Health Connect."
                                onLogged()
                            }
                            WriteResult.NeedsPermission -> {
                                permissionLauncher.launch(app.health.permissions)
                            }
                            is WriteResult.Unavailable -> {
                                haptics.reject()
                                message = result.reason
                            }
                            is WriteResult.Failed -> {
                                haptics.reject()
                                message = result.reason
                            }
                        }
                    }
                },
                enabled = portions.isNotEmpty() && !logging,
                modifier = ComposeModifier.fillMaxWidth(),
            )
            message?.let { Text(it) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as FoodTrackerApp
    var gemini by remember { mutableStateOf(app.keys.gemini()) }
    var openai by remember { mutableStateOf(app.keys.openAi()) }
    var xai by remember { mutableStateOf(app.keys.xai()) }
    var openRouter by remember { mutableStateOf(app.keys.openRouter()) }
    var openRouterModel by remember { mutableStateOf(app.keys.openRouterModel()) }
    var provider by remember { mutableStateOf(app.keys.preferredProvider()) }
    var saved by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Settings") }, navigationIcon = {
            TextButton(onClick = onBack) { Text("Back") }
        })
    }) { padding ->
        Column(
            ComposeModifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Health Connect", style = MaterialTheme.typography.titleMedium)
            Text("This logger writes NutritionRecord data, plus HydrationRecord for drinks, so another app can read them.")
            AppButton(
                "Grant Health Connect access",
                onClick = { permissionLauncher.launch(app.health.permissions) },
                modifier = ComposeModifier.fillMaxWidth(),
            )
            Text("AI keys", style = MaterialTheme.typography.titleMedium)
            Text("Cloud keys are optional. On-device Gemini Nano and ML Kit labels work without a key. Keys stay on this device.")
            Text("Preferred provider", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    com.charlie409.foodtracker.ai.ApiKeyStore.PROVIDER_AUTO to "Auto",
                    com.charlie409.foodtracker.ai.ApiKeyStore.PROVIDER_GEMINI to "Gemini",
                    com.charlie409.foodtracker.ai.ApiKeyStore.PROVIDER_OPENAI to "OpenAI",
                ).forEach { (id, label) ->
                    AppChip(label, selected = provider == id, onClick = { provider = id })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    com.charlie409.foodtracker.ai.ApiKeyStore.PROVIDER_XAI to "xAI",
                    com.charlie409.foodtracker.ai.ApiKeyStore.PROVIDER_OPENROUTER to "OpenRouter",
                ).forEach { (id, label) ->
                    AppChip(label, selected = provider == id, onClick = { provider = id })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    com.charlie409.foodtracker.ai.ApiKeyStore.PROVIDER_NANO to "On-device Gemini",
                    com.charlie409.foodtracker.ai.ApiKeyStore.PROVIDER_LABELS to "Free labels",
                ).forEach { (id, label) ->
                    AppChip(label, selected = provider == id, onClick = { provider = id })
                }
            }
            AppField(gemini, { gemini = it }, "GEMINI_API_KEY")
            AppField(openai, { openai = it }, "OPENAI_API_KEY")
            AppField(xai, { xai = it }, "XAI_API_KEY")
            AppField(openRouter, { openRouter = it }, "OPENROUTER_API_KEY")
            AppField(openRouterModel, { openRouterModel = it }, "OpenRouter model")
            AppButton(
                "Save keys",
                onClick = {
                    app.keys.save(gemini, openai, xai, openRouter, openRouterModel, provider)
                    saved = true
                },
                modifier = ComposeModifier.fillMaxWidth(),
            )
            if (saved) Text("Saved.")
            Text("Data sources", style = MaterialTheme.typography.titleMedium)
            Text("Generic UK foods: McCance and Widdowson CoFID 2021, Open Government Licence v3.0. Contains public sector information licensed under the Open Government Licence v3.0.")
            Text("Packaged foods: Open Food Facts, Open Database License. https://openfoodfacts.org")
        }
    }
}

private fun defaultMeal(): MealKind {
    val hour = java.time.LocalTime.now().hour
    return when (hour) {
        in 5..10 -> MealKind.BREAKFAST
        in 11..15 -> MealKind.LUNCH
        in 16..21 -> MealKind.DINNER
        else -> MealKind.SNACK
    }
}

private fun speechIntent(): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.UK)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "What did you eat?")
    }

private fun compressJpeg(file: File): ByteArray {
    val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return file.readBytes()
    val scaled = if (bitmap.width > 1280) {
        val ratio = 1280f / bitmap.width
        Bitmap.createScaledBitmap(bitmap, 1280, (bitmap.height * ratio).toInt(), true)
    } else bitmap
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
    return out.toByteArray()
}
