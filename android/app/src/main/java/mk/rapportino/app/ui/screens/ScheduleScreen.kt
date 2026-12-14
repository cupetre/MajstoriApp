package mk.rapportino.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.data.SampleData
import mk.rapportino.app.data.ScheduleItem
import mk.rapportino.app.ui.AppIcons
import mk.rapportino.app.ui.SectionLabel
import mk.rapportino.app.ui.openMap
import mk.rapportino.app.ui.theme.Palette
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ScheduleScreen(vm: AppViewModel, onRecord: () -> Unit, onQuote: () -> Unit) {
    val days = (0L..5L).map { SampleData.today.plusDays(it) }
    var selected by rememberSaveable { mutableIntStateOf(1) }
    val day = days[selected]
    val items = vm.schedule.filter { it.date == day }
    val locale = Locale.getDefault()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.schedule_title), style = MaterialTheme.typography.headlineMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            days.forEachIndexed { i, d ->
                val sel = i == selected
                Surface(
                    onClick = { selected = i },
                    shape = RoundedCornerShape(12.dp),
                    color = if (sel) Palette.Ink else Palette.Card,
                    contentColor = if (sel) Palette.Card else Palette.Ink,
                    border = BorderStroke(2.dp, if (sel) Palette.Ink else Palette.Line),
                    modifier = Modifier.weight(1f).height(64.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("${d.dayOfMonth}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().background(Palette.Ink, RoundedCornerShape(16.dp)).padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.schedule_add_voice), color = Palette.Paper, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.schedule_add_voice_example), color = Palette.NightText, style = MaterialTheme.typography.bodyMedium)
            }
            FilledIconButton(
                onClick = onRecord,
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Palette.Accent, contentColor = Palette.Card),
            ) { Icon(AppIcons.Mic, contentDescription = stringResource(R.string.schedule_add_voice)) }
        }

        if (selected == 1 && SampleData.dontForget.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().background(Palette.WarnBg, RoundedCornerShape(14.dp)).padding(14.dp)) {
                SectionLabel(stringResource(R.string.schedule_dont_forget), Palette.WarnText)
                SampleData.dontForget.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        }

        SectionLabel(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)).uppercase(locale))

        if (items.isEmpty()) {
            Text(stringResource(R.string.schedule_empty), style = MaterialTheme.typography.bodyLarge, color = Palette.Muted)
        }
        items.forEach { ScheduleRow(it, onQuote) }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.schedule_notify), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.schedule_notify_hint), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = false, onCheckedChange = null, enabled = false)
        }
    }
}

@Composable
private fun ScheduleRow(item: ScheduleItem, onQuote: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().background(Palette.Card, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(item.time, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(62.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            if (item.suggestQuote) {
                TextButton(onClick = onQuote, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.schedule_make_quote), color = Palette.Link, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (item.address != null) {
            OutlinedIconButton(
                onClick = { openMap(context, item.address) },
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(2.dp, Palette.Ink),
            ) { Icon(AppIcons.Pin, contentDescription = stringResource(R.string.schedule_open_map, item.title)) }
        }
    }
}
