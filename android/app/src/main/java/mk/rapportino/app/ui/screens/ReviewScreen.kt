package mk.rapportino.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.data.FollowUpQuestion
import mk.rapportino.app.data.Job
import mk.rapportino.app.ui.AppIcons
import mk.rapportino.app.ui.BackHeader
import mk.rapportino.app.ui.BottomActions
import mk.rapportino.app.ui.Card
import mk.rapportino.app.ui.PrimaryButton
import mk.rapportino.app.ui.SecondaryButton
import mk.rapportino.app.ui.SectionLabel
import mk.rapportino.app.ui.ValueRow
import mk.rapportino.app.ui.hoursText
import mk.rapportino.app.ui.qtyText
import mk.rapportino.app.ui.theme.Palette
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The morning read-back: what we understood, at most one question, then Correct / Fix. */
@Composable
fun ReviewScreen(vm: AppViewModel, onBack: () -> Unit, onFix: () -> Unit, onConfirmed: (customerId: String) -> Unit) {
    val current by vm.report.collectAsStateWithLifecycle()
    val report = current ?: run {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val day = report.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)) {
            BackHeader(
                title = stringResource(R.string.review_title, day),
                subtitle = stringResource(
                    R.string.review_ready_at,
                    report.date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                    report.readyAt,
                ),
                onBack = onBack,
            )
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            report.question?.let { QuestionCard(it, vm::answer) }
            report.jobs.forEachIndexed { i, job ->
                val asked = report.question?.takeIf { it.jobIndex == i && it.materialIndex >= 0 }?.materialIndex
                JobCard(number = i + 1, job = job, askedMaterial = asked)
            }
            Text(
                stringResource(R.string.review_total, hoursText(report.totalHours)),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }

        BottomActions {
            SecondaryButton(stringResource(R.string.review_fix), onFix, Modifier.weight(1f), icon = AppIcons.Mic)
            PrimaryButton(
                text = stringResource(R.string.review_correct),
                onClick = {
                    vm.confirm()
                    onConfirmed(report.jobs.first().customerId)
                },
                modifier = Modifier.weight(1.3f),
                icon = AppIcons.Check,
                // Dimmed while a question is open, but still allowed: the мајстор may not know the answer.
                container = if (report.question == null) Palette.Accent else Palette.AccentDim,
            )
        }
    }
}

@Composable
private fun QuestionCard(q: FollowUpQuestion, onAnswer: (Int) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Palette.WarnBg, RoundedCornerShape(16.dp))
            .border(2.dp, Palette.WarnBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionLabel(stringResource(R.string.review_one_question), Palette.WarnText)
        Text(q.text, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            q.options.forEach { n ->
                OutlinedButton(
                    onClick = { onAnswer(n) },
                    modifier = Modifier.weight(1f).height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(2.dp, Palette.Ink),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Palette.Card, contentColor = Palette.Ink),
                ) { Text("$n", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) }
            }
            FilledIconButton(
                onClick = { /* Voice answers come with the backend. */ },
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(12.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Palette.Ink, contentColor = Palette.Card),
            ) { Icon(AppIcons.Mic, contentDescription = stringResource(R.string.review_answer_voice)) }
        }
    }
}

@Composable
private fun JobCard(number: Int, job: Job, askedMaterial: Int?) {
    Card {
        Column {
            Text("$number. ${job.customer}", style = MaterialTheme.typography.titleLarge)
            val sub = listOfNotNull(job.location, job.notes).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
        job.workers.forEach { ValueRow(it.name, hoursText(it.hours)) }
        Divider()
        job.materials.forEachIndexed { i, m ->
            val missing = m.qty == null || i == askedMaterial
            ValueRow(
                m.item,
                qtyText(m),
                valueModifier = if (missing) {
                    Modifier.background(Palette.WarnBg, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 2.dp)
                } else {
                    Modifier
                },
            )
        }
        job.nextTime?.let {
            Text(
                stringResource(R.string.review_next_time, it),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Palette.WarnText,
            )
        }
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Divider))
}
