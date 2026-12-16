package mk.rapportino.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.data.SampleData
import mk.rapportino.app.ui.AppIcons
import mk.rapportino.app.ui.SectionLabel
import mk.rapportino.app.ui.hoursText
import mk.rapportino.app.ui.theme.Palette
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun TodayScreen(
    vm: AppViewModel,
    onRecord: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenCustomer: (String) -> Unit,
) {
    val report by vm.report.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column {
            Text(
                LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Muted,
            )
            Text(stringResource(greeting(), SampleData.ELECTRICIAN), style = MaterialTheme.typography.headlineMedium)
        }

        report?.let { r ->
            ReportCard(
                title = stringResource(if (r.confirmed) R.string.report_confirmed else R.string.report_ready),
                subtitle = if (r.question != null) stringResource(R.string.report_question_waiting) else stringResource(R.string.report_tap_to_open),
                warn = r.question != null,
                onClick = onOpenReport,
            )
        }

        if (pending.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().background(Palette.Chip, RoundedCornerShape(14.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    pluralStringResource(R.plurals.outbox_waiting, pending.size, pending.size),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(R.string.outbox_hint), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
        }

        RecordButton(onRecord)

        val jobs = report?.jobs.orEmpty()
        if (jobs.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(stringResource(R.string.today_section))
            jobs.forEach { job ->
                JobRow(
                    time = null,
                    title = job.customer,
                    subtitle = "${job.location.orEmpty()} · ${hoursText(job.workers.sumOf { it.hours ?: 0.0 })}",
                    onClick = { onOpenCustomer(job.customerId) },
                )
            }
        }
    }
}

private fun greeting(): Int = when (LocalTime.now().hour) {
    in 4..11 -> R.string.greeting_morning
    in 12..17 -> R.string.greeting_day
    else -> R.string.greeting_evening
}

@Composable
private fun ReportCard(title: String, subtitle: String, warn: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Palette.Card,
        border = BorderStroke(2.dp, Palette.Ink),
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.ReportDone, contentDescription = null, tint = Palette.Ok, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (warn) Palette.WarnText else Palette.Muted,
                )
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun RecordButton(onRecord: () -> Unit) {
    val a11y = stringResource(R.string.record_cta_a11y)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(212.dp)
                .clip(CircleShape)
                .background(Palette.AccentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(184.dp)
                    .clip(CircleShape)
                    .background(Palette.Accent)
                    .clickable(role = Role.Button, onClick = onRecord)
                    .semantics { contentDescription = a11y },
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Mic, contentDescription = null, tint = Palette.Card, modifier = Modifier.size(76.dp))
            }
        }
        Text(stringResource(R.string.record_cta), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            stringResource(R.string.record_cta_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
fun JobRow(time: String?, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Palette.Card,
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (time != null) {
                Text(time, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.width(60.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}
