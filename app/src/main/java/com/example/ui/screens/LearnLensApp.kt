package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.HistoryItem
import com.example.data.local.SavedExplanation
import com.example.data.network.VideoDetails
import com.example.ui.theme.*
import com.example.ui.viewmodel.LearnLensViewModel
import com.example.ui.viewmodel.LearnLensViewModel.AppScreen

@Composable
fun LearnLensApp(viewModel: LearnLensViewModel) {
    val context = LocalContext.current
    val currentScreen by viewModel.currentScreen.collectAsState()
    val eventFlow = viewModel.eventFlow

    // Listen to ViewModel Events to trigger short Snackbar alerts
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(key1 = true) {
        eventFlow.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // System Image Uri Pickers
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bitmap = loadUriAsBitmap(context, uri)
            if (bitmap != null) {
                viewModel.setCapturedImage(bitmap)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            viewModel.setCapturedImage(bitmap)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (currentScreen != AppScreen.Loading && currentScreen != AppScreen.CropEnhance) {
                LearnLensBottomBar(
                    currentScreen = currentScreen,
                    onNavigate = { viewModel.navigateTo(it) }
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    fadeIn() togetherWith fadeOut()
                },
                label = "ScreenTransition"
            ) { target ->
                when (target) {
                    is AppScreen.Home -> HomeScreen(
                        viewModel = viewModel,
                        onLaunchCamera = { cameraLauncher.launch() },
                        onLaunchGallery = { galleryLauncher.launch("image/*") }
                    )
                    is AppScreen.CropEnhance -> CropEnhanceScreen(
                        viewModel = viewModel
                    )
                    is AppScreen.Loading -> LoadingScreen(
                        viewModel = viewModel
                    )
                    is AppScreen.Results -> ResultsScreen(
                        viewModel = viewModel
                    )
                    is AppScreen.Bookmarks -> BookmarksScreen(
                        viewModel = viewModel
                    )
                    is AppScreen.History -> HistoryScreen(
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@Composable
fun LearnLensBottomBar(currentScreen: AppScreen, onNavigate: (AppScreen) -> Unit) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp
    ) {
        NavigationBarItem(
            selected = currentScreen == AppScreen.Home,
            onClick = { onNavigate(AppScreen.Home) },
            icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
            label = { Text("Scanner") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = TextSecondaryDark,
                unselectedTextColor = TextSecondaryDark
            )
        )
        NavigationBarItem(
            selected = currentScreen == AppScreen.Bookmarks,
            onClick = { onNavigate(AppScreen.Bookmarks) },
            icon = { Icon(Icons.Default.Bookmark, contentDescription = "Bookmarks") },
            label = { Text("Saved") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = TextSecondaryDark,
                unselectedTextColor = TextSecondaryDark
            )
        )
        NavigationBarItem(
            selected = currentScreen == AppScreen.History,
            onClick = { onNavigate(AppScreen.History) },
            icon = { Icon(Icons.Default.History, contentDescription = "History") },
            label = { Text("Scans") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = TextSecondaryDark,
                unselectedTextColor = TextSecondaryDark
            )
        )
    }
}

@Composable
fun HomeScreen(
    viewModel: LearnLensViewModel,
    onLaunchCamera: () -> Unit,
    onLaunchGallery: () -> Unit
) {
    var textInput by remember { mutableStateOf("") }
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsState()

    val quickExamples = listOf(
        Pair("Math: Quadratic", "Solve the quadratic formula x^2 - 5x + 6 = 0 step-by-step"),
        Pair("Force: Newton", "Find the acceleration of a 12kg cart under a net horizontal force of 48 Newtons"),
        Pair("Bio: Mitosis", "Explain the primary differences between cellular mitosis and meiosis stages"),
        Pair("Chemistry: H2O", "Write the balanced combustion reaction of hydrogen gas forming water molecular binds")
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            // Header Hero Branding block
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(PrimIndigo, SecTeal)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Camera,
                        contentDescription = "Logo Lens",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "LearnLens",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Instant video explainers with dynamic concept chapters",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryDark,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }

        item {
            // Camera & Gallery Grid launcher layout
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Scan Homework Question",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onLaunchCamera,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .testTag("camera_launch_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimIndigo)
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Camera Scan", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = onLaunchGallery,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .testTag("gallery_launch_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SecTeal)
                        ) {
                            Icon(Icons.Default.Photo, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Upload File", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item {
            // Text Solver & Dictation card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Or Enter Question",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        // Voice dictate button
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isRecordingVoice) TriCoral.copy(alpha = 0.2f) else SoftBgLight.copy(alpha = 0.1f))
                                .clickable { viewModel.triggerVoiceInputMock() }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (isRecordingVoice) Icons.Default.Mic else Icons.Default.MicNone,
                                contentDescription = "Voice dictation",
                                tint = if (isRecordingVoice) TriCoral else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isRecordingVoice) "Listening..." else "Vocal Search",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isRecordingVoice) TriCoral else MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = { Text("Paste equation, problem text, or science term...", color = TextSecondaryDark) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .testTag("text_query_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimIndigo,
                            unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )

                    Button(
                        onClick = {
                            if (textInput.isNotBlank()) {
                                viewModel.solveTextQuestion(textInput)
                                textInput = ""
                            }
                        },
                        enabled = textInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("solve_text_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimIndigo)
                    ) {
                        Text("Search Video Explanations", fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        item {
            // Quick example chips section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    text = "Quick Topic Templates",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondaryDark,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickExamples.take(2).forEach { (label, value) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                                .clickable { textInput = value }
                                .padding(10.dp)
                        ) {
                            Column {
                                Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = SecTeal)
                                Text(value, fontSize = 11.sp, color = TextPrimaryDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickExamples.drop(2).take(2).forEach { (label, value) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                                .clickable { textInput = value }
                                .padding(10.dp)
                        ) {
                            Column {
                                Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TriCoral)
                                Text(value, fontSize = 11.sp, color = TextPrimaryDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CropEnhanceScreen(viewModel: LearnLensViewModel) {
    val processedBitmap by viewModel.processedBitmap.collectAsState()
    val contrast by viewModel.contrastValue.collectAsState()
    val brightness by viewModel.brightnessValue.collectAsState()
    val rotation by viewModel.rotationDegrees.collectAsState()

    var activeCropScale by remember { mutableStateOf(1.0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Fine Tune OCR Capture",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        // Centered picture viewing box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (processedBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(activeCropScale)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = processedBitmap!!.asImageBitmap(),
                        contentDescription = "Preprocessed file",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Green cropping bounds overlay representer
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(3.dp, SecTeal, RoundedCornerShape(4.dp))
                    ) {
                        Text(
                            text = "OCR Scan Focus Field",
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(SecTeal)
                                .align(Alignment.TopStart)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            } else {
                CircularProgressIndicator()
            }
        }

        // Tweak panel controls
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Adjust Scale
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Crop, contentDescription = null, tint = SecTeal)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Focus Crop Scale", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimaryDark)
                    Slider(
                        value = activeCropScale,
                        onValueChange = { activeCropScale = it },
                        valueRange = 0.5f..1.0f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(activeCropScale * 100).toInt()}%", fontSize = 11.sp, color = TextSecondaryDark)
                }

                // Adjust contrast
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Contrast, contentDescription = null, tint = PrimIndigo)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("OCR Contrast", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimaryDark)
                    Slider(
                        value = contrast,
                        onValueChange = {
                            viewModel.contrastValue.value = it
                            viewModel.applyImageTuning()
                        },
                        valueRange = 0.8f..2.2f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(String.format("%.1fx", contrast), fontSize = 11.sp, color = TextSecondaryDark)
                }

                // Brightness Slider
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.BrightnessMedium, contentDescription = null, tint = AccentAmber)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Brightness", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimaryDark)
                    Slider(
                        value = brightness,
                        onValueChange = {
                            viewModel.brightnessValue.value = it
                            viewModel.applyImageTuning()
                        },
                        valueRange = -50f..50f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${brightness.toInt()}", fontSize = 11.sp, color = TextSecondaryDark)
                }

                // Action controls buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            var nextDeg = rotation + 90f
                            if (nextDeg >= 360f) nextDeg = 0f
                            viewModel.rotationDegrees.value = nextDeg
                            viewModel.applyImageTuning()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.RotateRight, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Rotate 90°")
                    }

                    Button(
                        onClick = { viewModel.solveCroppedImage() },
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("submit_crop_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimIndigo),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Analyze & Solve", fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingScreen(viewModel: LearnLensViewModel) {
    val progressMessage by viewModel.pipelineProgress.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(150.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(120.dp),
                strokeWidth = 6.dp,
                color = PrimIndigo
            )

            Icon(
                imageVector = Icons.Default.School,
                contentDescription = null,
                tint = SecTeal,
                modifier = Modifier.size(48.dp)
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "AI Educational Solver Pipeline",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = progressMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Beautiful technical pipeline timeline trackers representation
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PipelineTrackItem(label = "Extracting math/text via OCR", finished = "OCR" in progressMessage || "YouTube" in progressMessage || "ranking" in progressMessage)
                    PipelineTrackItem(label = "Formulating optimized study query", finished = "YouTube" in progressMessage || "ranking" in progressMessage)
                    PipelineTrackItem(label = "Connecting to YouTube Data API for tutorials", finished = "ranking" in progressMessage)
                    PipelineTrackItem(label = "Semantic relevance timestamp ranking", finished = false)
                }
            }
        }
    }
}

@Composable
fun PipelineTrackItem(label: String, finished: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (finished) Icons.Default.CheckCircle else Icons.Default.Circle,
            contentDescription = null,
            tint = if (finished) GreenSuccess else TextSecondaryDark,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (finished) TextPrimaryDark else TextSecondaryDark
        )
    }
}

@Composable
fun ResultsScreen(viewModel: LearnLensViewModel) {
    val context = LocalContext.current
    val recognizedText by viewModel.solvedQuestionText.collectAsState()
    val subject by viewModel.solvedSubject.collectAsState()
    val queryUsed by viewModel.optimizedQueryUsed.collectAsState()
    val videos by viewModel.videoResults.collectAsState()
    val bookmarksList by viewModel.bookmarks.collectAsState()

    val categoryColor = when (subject) {
        "Mathematics" -> PrimIndigo
        "Physics" -> SecTeal
        "Chemistry" -> TriCoral
        "Biology" -> GreenSuccess
        "Computer Science" -> AccentAmber
        else -> MaterialTheme.colorScheme.primary
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            // Results header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.navigateTo(AppScreen.Home) }
                ) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Return home", tint = TextPrimaryDark)
                }

                Text(
                    text = "AI Resolution Cards",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Box(modifier = Modifier.size(48.dp)) // Anchor balance spacer
            }
        }

        item {
            // Extracted information overview card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = categoryColor.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = subject,
                                color = categoryColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Text(
                            text = "Top Answers found",
                            fontSize = 11.sp,
                            color = TextSecondaryDark,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Cleaned OCR Text:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondaryDark
                    )

                    Text(
                        text = recognizedText,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant, thickness = 1.dp)

                    Text(
                        text = "Refined search tag: \"$queryUsed\"",
                        fontSize = 11.sp,
                        color = TextSecondaryDark,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        item {
            Text(
                text = "Most Relevant Tutorials",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )
        }

        if (videos.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.SentimentDissatisfied, contentDescription = null, modifier = Modifier.size(48.dp), tint = TextSecondaryDark)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No explanation videos matched yet.",
                            color = TextSecondaryDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            items(videos) { video ->
                val isSaved = bookmarksList.any { it.videoId == video.videoId }

                VideoExplanationCard(
                    video = video,
                    isSaved = isSaved,
                    onToggleSave = { viewModel.toggleBookmark(video) },
                    onOpenVideo = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(video.videoUrl))
                        context.startActivity(intent)
                    },
                    onShare = {
                        val shareText = "Educational explainer on ${video.title} starting at ${video.timestampStr}: ${video.videoUrl}"
                        val sIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(sIntent, "Share timestamped link"))
                    }
                )
            }
        }
    }
}

@Composable
fun VideoExplanationCard(
    video: VideoDetails,
    isSaved: Boolean,
    onToggleSave: () -> Unit,
    onOpenVideo: () -> Unit,
    onShare: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            // Thumbnail with custom labels layered on top representation
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .background(Color.Black)
            ) {
                if (video.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = "Thumbnail for " + video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.radialGradient(colors = listOf(NavySurfaceVariant, NavyDarkBg))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.School, contentDescription = null, tint = PrimIndigo.copy(alpha = 0.5f), modifier = Modifier.size(54.dp))
                    }
                }

                // Verify overlay tags
                Surface(
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = video.duration,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Recommended Timestamp Badge
                Surface(
                    color = AccentAmber,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Starts @ " + video.timestampStr,
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = video.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = video.channelName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SecTeal
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Share, contentDescription = "Share item", tint = TextSecondaryDark, modifier = Modifier.size(18.dp))
                        }

                        IconButton(onClick = onToggleSave, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Save item",
                                tint = if (isSaved) TriCoral else TextSecondaryDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // AI Explanation summary card bubble
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("AI EXPLANATION GUIDE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AccentAmber)
                        }
                        Text(
                            text = video.summary,
                            fontSize = 12.sp,
                            color = TextPrimaryDark
                        )
                    }
                }

                Button(
                    onClick = onOpenVideo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimIndigo)
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Watch section in YouTube", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun BookmarksScreen(viewModel: LearnLensViewModel) {
    val bookmarksList by viewModel.bookmarks.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Saved Video Chapters",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        if (bookmarksList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = TextSecondaryDark
                    )
                    Text(
                        text = "Your bookmarks look dry!",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark
                    )
                    Text(
                        text = "Solve a homework problem to bookmark its corresponding video concept chapters.",
                        fontSize = 13.sp,
                        color = TextSecondaryDark,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(bookmarksList) { item ->
                    BookmarkListItem(
                        item = item,
                        onDelete = { viewModel.removeSavedExplanation(item.videoId) },
                        onOpen = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.videoUrl))
                            context.startActivity(intent)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun BookmarkListItem(
    item: SavedExplanation,
    onDelete: () -> Unit,
    onOpen: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Video Thumbnail representer
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black)
            ) {
                if (item.thumbnail.isNotBlank()) {
                    AsyncImage(
                        model = item.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.School, contentDescription = null, tint = PrimIndigo.copy(alpha = 0.5f))
                    }
                }

                Surface(
                    color = AccentAmber,
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp)
                ) {
                    Text(
                        text = "@${item.timestampStr}",
                        color = Color.Black,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = item.channelName,
                    fontSize = 11.sp,
                    color = SecTeal,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Explanations saved",
                        fontSize = 10.sp,
                        color = TextSecondaryDark
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete item", tint = TriCoral, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onOpen, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.PlayCircle, contentDescription = "Play item", tint = PrimIndigo, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(viewModel: LearnLensViewModel) {
    val historyList by viewModel.searchHistory.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Extracted Questions History",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (historyList.isNotEmpty()) {
                TextButton(onClick = { viewModel.clearAllHistory() }) {
                    Text("Clear All", color = TriCoral, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        if (historyList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = TextSecondaryDark
                    )
                    Text(
                        text = "No recorded history yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark
                    )
                    Text(
                        text = "Take picture scans or type questions on the scanner page to save historic items.",
                        fontSize = 13.sp,
                        color = TextSecondaryDark,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(historyList) { item ->
                    HistoryItemCard(
                        item = item,
                        onClick = { viewModel.selectHistoryItem(item) },
                        onDelete = { viewModel.deleteHistoryItem(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryItemCard(
    item: HistoryItem,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val categoryColor = when (item.subject) {
        "Mathematics" -> PrimIndigo
        "Physics" -> SecTeal
        "Chemistry" -> TriCoral
        "Biology" -> GreenSuccess
        "Computer Science" -> AccentAmber
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = categoryColor.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = item.subject,
                        color = categoryColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Delete item", tint = TextSecondaryDark, modifier = Modifier.size(16.dp))
                }
            }

            Text(
                text = item.recognizedText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimaryDark,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Refined query: \"${item.queryUsed}\"",
                    fontSize = 10.sp,
                    color = TextSecondaryDark,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = TextSecondaryDark,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// Utility: Safely load a Bitmap from URI on all versions
private fun loadUriAsBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    } catch (e: Exception) {
        null
    }
}
