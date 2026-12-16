package mk.rapportino.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.recording.VoiceRecorder
import mk.rapportino.app.ui.AppIcons
import mk.rapportino.app.ui.theme.Palette
import kotlin.math.sqrt

private const val BAR_COUNT = 28

/** Shorter than this is a slip of the finger, and Whisper invents words for it. */
private const val MIN_RECORDING_MS = 3_000L

@Composable
fun RecordScreen(vm: AppViewModel, customerId: String, onDone: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }
    val customer = remember(customerId) { vm.customer(customerId) }
    val recorder = remember { VoiceRecorder(context.applicationContext, vm.outbox) }
    var failed by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var tooShort by remember { mutableStateOf(false) }
    val levels = remember { mutableStateListOf<Float>() }

    LaunchedEffect(Unit) { if (!hasMic) askMic.launch(Manifest.permission.RECORD_AUDIO) }

    LaunchedEffect(hasMic) {
        if (!hasMic) return@LaunchedEffect
        if (!recorder.start(customerId)) {
            failed = true
            return@LaunchedEffect
        }
        recording = true
        val start = SystemClock.elapsedRealtime()
        while (isActive) {
            elapsedMs = SystemClock.elapsedRealtime() - start
            if (elapsedMs >= MIN_RECORDING_MS) tooShort = false
            levels.add(sqrt(recorder.level()))
            if (levels.size > BAR_COUNT) levels.removeAt(0)
            delay(100)
        }
    }

    // Light status-bar icons on the dark screen; restored when leaving.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as Activity).window
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        onDispose {
            bars.isAppearanceLightStatusBars = true
            bars.isAppearanceLightNavigationBars = true
        }
    }

    // Leaving the screen any other way than "Done" throws the recording away.
    DisposableEffect(Unit) { onDispose { if (recorder.isRecording) recorder.cancel() } }

    Column(
        Modifier.fillMaxSize().background(Palette.Ink).systemBarsPadding().padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).background(if (recording) Palette.RecDot else Palette.NightMuted, CircleShape))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.recording_for), color = Palette.NightMuted, style = MaterialTheme.typography.bodyMedium)
                Text(
                    customer?.name.orEmpty(),
                    color = Palette.Paper,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(clock(elapsedMs), color = Palette.Paper, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        }

        LevelBars(levels)

        when {
            !hasMic -> Notice(stringResource(R.string.record_need_mic), stringResource(R.string.record_allow_mic)) {
                askMic.launch(Manifest.permission.RECORD_AUDIO)
            }
            failed -> Notice(stringResource(R.string.record_failed), null) {}
            else -> SayTheseCard()
        }

        Spacer(Modifier.weight(1f))

        Text(
            stringResource(if (tooShort) R.string.record_too_short else R.string.record_offline),
            color = if (tooShort) Palette.Paper else Palette.NightText,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                if (elapsedMs < MIN_RECORDING_MS) {
                    tooShort = true // keep recording, nothing is lost
                } else {
                    recording = false
                    if (recorder.finish() != null) {
                        vm.onRecordingSaved(customerId)
                        onDone()
                    } else {
                        failed = true
                    }
                }
            },
            enabled = recording,
            modifier = Modifier.fillMaxWidth().height(68.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Palette.Card),
        ) {
            Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.record_done), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        }
        OutlinedButton(
            onClick = {
                recording = false
                recorder.cancel()
                onCancel()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(2.dp, Palette.Muted),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Paper),
        ) {
            Text(stringResource(R.string.record_cancel), style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun clock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun LevelBars(levels: List<Float>) {
    Row(
        Modifier.fillMaxWidth().height(96.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(BAR_COUNT) { i ->
            val level = levels.getOrNull(i - (BAR_COUNT - levels.size)) ?: 0f
            Box(
                Modifier
                    .width(6.dp)
                    .height((10 + level * 86).dp)
                    .background(Palette.Level, RoundedCornerShape(3.dp)),
            )
        }
    }
}

/** Reminder of what a good message contains. Ticking items off live needs on-phone speech recognition: later. */
@Composable
private fun SayTheseCard() {
    Column(
        Modifier.fillMaxWidth().background(Palette.Night, RoundedCornerShape(18.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.record_say_these), color = Palette.NightMuted, style = MaterialTheme.typography.labelMedium)
        listOf(R.string.record_item_what, R.string.record_item_who, R.string.record_item_material, R.string.record_item_next)
            .forEachIndexed { i, res ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(30.dp).background(Palette.Ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${i + 1}", color = Palette.Level, fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(res), color = Palette.Paper, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        Text(stringResource(R.string.record_any_order), color = Palette.NightMuted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Notice(text: String, action: String?, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Palette.Night, RoundedCornerShape(18.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text, color = Palette.Paper, style = MaterialTheme.typography.bodyLarge)
        if (action != null) {
            Button(
                onClick = onAction,
                modifier = Modifier.height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent),
            ) { Text(action, style = MaterialTheme.typography.labelLarge) }
        }
    }
}
