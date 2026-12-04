package com.anthony.huitheures

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anthony.huitheures.alerts.WorkAlarmScheduler
import com.anthony.huitheures.alerts.WorkAlertReceiver
import com.anthony.huitheures.model.TimerAction
import com.anthony.huitheures.model.TimerSettings
import com.anthony.huitheures.model.WorkStatus
import com.anthony.huitheures.model.nextLocalMidnightMs
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        requestExactAlarmPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { ShiftLimitScreen() } }
        requestAlertPermissions()
    }

    override fun onResume() {
        super.onResume()
        WorkTimerController(this).refresh()
        WorkAlertReceiver().catchUp(this)
    }

    private fun requestAlertPermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else requestExactAlarmPermission()
    }

    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ) startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
    }
}

@Composable
private fun ShiftLimitScreen(viewModel: WorkTimerViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showPause by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showFinish by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            viewModel.refresh()
            delay(1_000L)
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ShiftLimit", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = { showSettings = true }) { Text("Réglages") }
            }
            Spacer(Modifier.height(32.dp))
            Text(statusLabel(state.status), color = Color(0xFFADB4C2))
            Spacer(Modifier.height(8.dp))
            Text(formatDuration(state.workedMs(nowMs)), fontSize = 48.sp, fontWeight = FontWeight.Bold)
            Text("de travail", color = Color(0xFFADB4C2))
            Spacer(Modifier.height(22.dp))
            if (state.overtimeMs(nowMs, settings) > 0) {
                Text("Dépassement + ${formatDuration(state.overtimeMs(nowMs, settings))}",
                    color = Color(0xFFFFB86C), fontWeight = FontWeight.SemiBold)
            } else {
                Text("${formatDuration(state.remainingMs(nowMs, settings))} restantes",
                    fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            }
            state.expectedEndAtMs(nowMs, settings)?.takeIf { state.overtimeMs(nowMs, settings) == 0L }?.let {
                Spacer(Modifier.height(10.dp))
                if (it < nextLocalMidnightMs(nowMs))
                    Text("Départ prévu à ${formatTime(it)}", fontSize = 20.sp)
                else Text("La journée sera remise à zéro à minuit", color = Color(0xFFFFB86C))
            }
            Spacer(Modifier.height(10.dp))
            Text("Objectif : ${settings.goalMinutes / 60} h ${"%02d".format(settings.goalMinutes % 60)}",
                color = Color(0xFFADB4C2))

            if (state.status == WorkStatus.SHORT_BREAK) {
                Spacer(Modifier.height(28.dp))
                Text("Pause courte : ${formatDuration(state.remainingShortBreakMs(nowMs))} restantes")
                Text("Le travail reste comptabilisé", color = Color(0xFFADB4C2))
            }
            if (state.status == WorkStatus.LUNCH_BREAK || state.status == WorkStatus.LUNCH_INTERRUPTED) {
                Spacer(Modifier.height(28.dp))
                Text("Déjeuner : ${formatDuration(state.lunchMs(nowMs))} de pause réelle")
                if (state.lunchMs(nowMs) < settings.lunchMinimumMs)
                    Text("Encore ${formatDuration(settings.lunchMinimumMs - state.lunchMs(nowMs))} avant la reprise",
                        color = Color(0xFFADB4C2))
            }

            val notificationGranted = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (settings.notificationsEnabled && !notificationGranted) {
                Spacer(Modifier.height(16.dp))
                Text("Notifications désactivées : les alertes ne seront pas affichées.", color = Color(0xFFFFB86C))
            }
            if (settings.notificationsEnabled && !WorkAlarmScheduler(context).canScheduleExact()) {
                Spacer(Modifier.height(8.dp))
                Text("Alarmes exactes désactivées : les alertes peuvent être retardées.", color = Color(0xFFFFB86C))
            }
            if (settings.notificationsEnabled && Build.VERSION.SDK_INT >= 34 &&
                !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            ) {
                Spacer(Modifier.height(8.dp))
                Text("Écran d’alerte désactivé : autorise les alertes plein écran pour réveiller le téléphone verrouillé.",
                    color = Color(0xFFFFB86C))
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:${context.packageName}")))
                }) { Text("Autoriser l’écran d’alerte") }
            }

            Spacer(Modifier.height(38.dp))
            when (state.status) {
                WorkStatus.NOT_STARTED -> PrimaryButton("DÉMARRER") { viewModel.act(TimerAction.START) }
                WorkStatus.RUNNING -> PrimaryButton("PAUSE") { showPause = true }
                WorkStatus.SHORT_BREAK -> PrimaryButton("REPRENDRE LE TRAVAIL") { viewModel.act(TimerAction.RESUME_WORK) }
                WorkStatus.LUNCH_BREAK -> {
                    PrimaryButton("REPRENDRE LE TRAVAIL", enabled = state.lunchMs(nowMs) >= settings.lunchMinimumMs) {
                        viewModel.act(TimerAction.RESUME_WORK)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { viewModel.act(TimerAction.INTERRUPT_LUNCH) },
                        modifier = Modifier.fillMaxWidth()) { Text("INTERRUPTION DE TRAVAIL") }
                }
                WorkStatus.LUNCH_INTERRUPTED -> PrimaryButton("REPRENDRE LA PAUSE") {
                    viewModel.act(TimerAction.RESUME_LUNCH)
                }
            }
            if (state.status != WorkStatus.NOT_STARTED) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { showFinish = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("TERMINER LA JOURNÉE")
                }
            }
            Spacer(Modifier.height(24.dp))
            TextButton(onClick = { showPrivacy = true }) { Text("Confidentialité") }
        }
    }

    if (showPause) AlertDialog(
        onDismissRequest = { showPause = false },
        title = { Text("Choisir une pause") },
        text = {
            Column {
                Text("Pause courte — temps de travail maintenu", fontWeight = FontWeight.SemiBold)
                listOf(listOf(5, 10), listOf(15, 20)).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { minutes ->
                            TextButton(onClick = {
                                viewModel.act(TimerAction.SHORT_BREAK, minutes)
                                showPause = false
                            }, modifier = Modifier.weight(1f)) { Text("$minutes min") }
                        }
                    }
                }
                if (!state.lunchFinished) {
                    Spacer(Modifier.height(12.dp))
                    Text("Pause déjeuner — temps de travail suspendu", fontWeight = FontWeight.SemiBold)
                    Text("Minimum ${settings.lunchMinimumMinutes} min · rappel ${settings.lunchReminderMinutes} min")
                    TextButton(onClick = {
                        viewModel.act(TimerAction.LUNCH_BREAK)
                        showPause = false
                    }) { Text("Commencer le déjeuner") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showPause = false }) { Text("Annuler") } }
    )
    if (showFinish) AlertDialog(
        onDismissRequest = { showFinish = false }, title = { Text("Terminer la journée ?") },
        text = { Text("Le compteur de cette journée sera effacé.") },
        confirmButton = { TextButton(onClick = {
            viewModel.act(TimerAction.FINISH)
            showFinish = false
        }) { Text("Terminer") } },
        dismissButton = { TextButton(onClick = { showFinish = false }) { Text("Annuler") } }
    )
    if (showSettings) SettingsDialog(settings, onSave = {
        viewModel.saveSettings(it)
        showSettings = false
    }, onDismiss = { showSettings = false })
    if (showPrivacy) AlertDialog(
        onDismissRequest = { showPrivacy = false }, title = { Text("Confidentialité") },
        text = { Text("ShiftLimit fonctionne hors ligne. Les réglages et la journée en cours restent sur cet appareil. Aucune donnée n’est collectée, transmise ou synchronisée.") },
        confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("Fermer") } }
    )
}

@Composable
private fun SettingsDialog(initial: TimerSettings, onSave: (TimerSettings) -> Unit, onDismiss: () -> Unit) {
    var hours by remember(initial) { mutableStateOf((initial.goalMinutes / 60).toString()) }
    var minutes by remember(initial) { mutableStateOf((initial.goalMinutes % 60).toString()) }
    var warning by remember(initial) { mutableStateOf(initial.warningMinutes.toString()) }
    var lunchMin by remember(initial) { mutableStateOf(initial.lunchMinimumMinutes.toString()) }
    var lunchReminder by remember(initial) { mutableStateOf(initial.lunchReminderMinutes.toString()) }
    var notifications by remember(initial) { mutableStateOf(initial.notificationsEnabled) }
    var vibration by remember(initial) { mutableStateOf(initial.vibrationEnabled) }
    var maxReminders by remember(initial) { mutableStateOf(initial.maxReminderCount.toString()) }
    val h = hours.toIntOrNull()
    val m = minutes.toIntOrNull()
    val w = warning.toIntOrNull()
    val lMin = lunchMin.toIntOrNull()
    val lReminder = lunchReminder.toIntOrNull()
    val reminderLimit = maxReminders.toIntOrNull()
    val valid = h != null && h in 0..23 && m != null && m in 0..59 && h * 60 + m > 0 &&
        w != null && w in 0..120 && w < h * 60 + m && lMin != null && lMin in 1..240 &&
        lReminder != null && lReminder in lMin..480 && reminderLimit != null && reminderLimit in 0..5
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Réglages") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Objectif journalier")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(hours, { hours = it }, "Heures", Modifier.weight(1f))
                    NumberField(minutes, { minutes = it }, "Minutes", Modifier.weight(1f))
                }
                NumberField(warning, { warning = it }, "Rappel avant la fin (min)")
                NumberField(lunchMin, { lunchMin = it }, "Déjeuner minimum (min)")
                NumberField(lunchReminder, { lunchReminder = it }, "Rappel déjeuner (min)")
                NumberField(maxReminders, { maxReminders = it }, "Rappels si non acquittée (0 à 5)")
                Text("Un rappel toutes les 2 minutes. 0 désactive les rappels.", color = Color(0xFFADB4C2))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(notifications, { notifications = it })
                    Text("Notifications")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(vibration, { vibration = it })
                    Text("Vibrations")
                }
                if (!valid) Text("Vérifie les durées saisies.", color = Color(0xFFFFB86C))
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(initial.copy(goalMinutes = h!! * 60 + m!!, warningMinutes = w!!,
                    lunchMinimumMinutes = lMin!!, lunchReminderMinutes = lReminder!!,
                    notificationsEnabled = notifications, vibrationEnabled = vibration,
                    maxReminderCount = reminderLimit!!))
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value = value, onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) onChange(it) },
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.fillMaxWidth())
}

@Composable
private fun PrimaryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(58.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2F5BFF), contentColor = Color.White)) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}

private fun statusLabel(status: WorkStatus): String = when (status) {
    WorkStatus.NOT_STARTED -> "Prêt pour ta journée ?"
    WorkStatus.RUNNING -> "Journée en cours"
    WorkStatus.SHORT_BREAK -> "Pause courte"
    WorkStatus.LUNCH_BREAK -> "Pause déjeuner"
    WorkStatus.LUNCH_INTERRUPTED -> "Déjeuner interrompu"
}

internal fun formatDuration(durationMs: Long): String {
    val seconds = durationMs.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60)
}

private fun formatTime(epochMs: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
