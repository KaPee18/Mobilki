package com.example.mobilki.feature.teamqr

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.mobilki.domain.FootballFailure
import com.example.mobilki.domain.Team
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun TeamQrDialog(team: Team, onDismiss: () -> Unit) {
    val matrix = remember(team.id) { TeamQrCode.image(team.id) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(team.name) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Canvas(Modifier.size(200.dp).background(Color.White).testTag("shared-team-qr").semantics {
                    contentDescription = "Kod QR drużyny ${team.name}"
                }) {
                    val module = (size.minDimension / matrix.width).toInt().toFloat()
                    val left = ((size.width - matrix.width * module) / 2).toInt()
                    val top = ((size.height - matrix.height * module) / 2).toInt()
                    for (y in 0 until matrix.height) {
                        for (x in 0 until matrix.width) {
                            if (matrix[x, y]) drawRect(Color.Black, Offset(left + x * module, top + y * module), Size(module, module))
                        }
                    }
                }
                Text("Na drugim telefonie wybierz Wyszukaj → Skanuj kod QR i skieruj aparat na ten kod.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } },
    )
}

@Composable
internal fun ScanTeamScreen(
    favorites: List<Team>,
    findTeam: suspend (Int) -> Team,
    saveFavorite: suspend (Team) -> Unit,
    onBack: () -> Unit,
    onFavorites: () -> Unit,
) {
    val context = LocalContext.current
    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var permissionGranted by remember { mutableStateOf(hasPermission()) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        permissionDenied = !granted
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permissionGranted = hasPermission() }
    val hasCamera = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val scope = rememberCoroutineScope()
    var cameraError by remember { mutableStateOf(false) }
    var invalidCode by rememberSaveable { mutableStateOf(false) }
    var teamId by rememberSaveable { mutableStateOf<Int?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var team by remember { mutableStateOf<Team?>(null) }
    var lookupError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(teamId, attempt) {
        val id = teamId ?: return@LaunchedEffect
        lookupError = null
        try {
            team = findTeam(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: FootballFailure.Http) {
            lookupError = if (failure.code == 404) "Nie znaleziono drużyny z tego kodu." else failure.message
        } catch (failure: FootballFailure) {
            lookupError = failure.message
        } catch (_: Exception) {
            lookupError = "Nie udało się odczytać danych drużyny. Spróbuj ponownie."
        }
    }

    fun scanAgain() {
        team = null
        teamId = null
        lookupError = null
        saveError = false
        cameraError = false
        invalidCode = false
        saved = false
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onBack) { Text("‹ Wróć") }
        Text("Skanuj kod QR", style = MaterialTheme.typography.headlineLarge)
        val selected = team
        when {
            selected != null -> {
                Text(selected.name, style = MaterialTheme.typography.titleLarge)
                selected.country?.let { Text(it) }
                if (saved || favorites.any { it.id == selected.id }) {
                    Text(if (saved) "Drużyna dodana do ulubionych." else "Ta drużyna jest już w ulubionych.")
                    Button(onClick = onFavorites) { Text("Pokaż ulubione") }
                } else {
                    Button(enabled = !saving, onClick = {
                        saving = true
                        saveError = false
                        scope.launch {
                            try {
                                saveFavorite(selected)
                                saved = true
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                saveError = true
                            } finally {
                                saving = false
                            }
                        }
                    }) { Text(if (saving) "Zapisuję…" else "Dodaj do ulubionych") }
                    if (saveError) Text("Nie udało się zapisać drużyny. Spróbuj ponownie.", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = ::scanAgain, enabled = !saving) { Text("Zeskanuj inny kod") }
            }
            teamId != null -> {
                val error = lookupError
                if (error == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Wczytuję dane drużyny…")
                } else {
                    Text(error, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { attempt++ }) { Text("Spróbuj ponownie") }
                }
                TextButton(onClick = ::scanAgain) { Text("Zeskanuj inny kod") }
            }
            invalidCode || cameraError -> {
                Text(if (invalidCode) "Ten kod nie zawiera drużyny udostępnionej z aplikacji Moja piłka."
                    else "Nie udało się uruchomić aparatu. Spróbuj ponownie.", color = MaterialTheme.colorScheme.error)
                Button(onClick = ::scanAgain) { Text("Skanuj ponownie") }
            }
            !hasCamera -> Text("Skanowanie wymaga aparatu w telefonie.")
            !permissionGranted -> {
                Text("Zezwól na dostęp do aparatu, aby odczytać kod drużyny.")
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Zezwól na aparat") }
                if (permissionDenied) {
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)))
                    }) { Text("Otwórz ustawienia aplikacji") }
                }
            }
            else -> {
                Text("Skieruj aparat na kod QR drużyny.")
                QrCameraPreview(Modifier.fillMaxWidth().height(300.dp).background(Color.Black),
                    onCode = { raw ->
                        teamId = TeamQrCode.teamId(raw)
                        invalidCode = teamId == null
                    },
                    onError = { cameraError = true })
            }
        }
    }
}
