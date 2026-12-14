package mk.rapportino.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.data.Format
import mk.rapportino.app.ui.AppIcons
import mk.rapportino.app.ui.BackHeader
import mk.rapportino.app.ui.BottomActions
import mk.rapportino.app.ui.Card
import mk.rapportino.app.ui.PrimaryButton
import mk.rapportino.app.ui.SecondaryButton
import mk.rapportino.app.ui.SectionLabel
import mk.rapportino.app.ui.ValueRow
import mk.rapportino.app.ui.hoursText
import mk.rapportino.app.ui.openDialer
import mk.rapportino.app.ui.openMap
import mk.rapportino.app.ui.qtyText
import mk.rapportino.app.ui.theme.Palette
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CustomersScreen(vm: AppViewModel, onOpen: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.customers_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.size(4.dp))
        vm.customers.forEach { c ->
            JobRow(
                time = null,
                title = c.name,
                subtitle = "${c.address} · ${hoursText(c.totalHours)}",
                onClick = { onOpen(c.id) },
            )
        }
    }
}

/** One customer's file: running totals of hours and material, built from the confirmed daily reports. */
@Composable
fun CustomerScreen(
    vm: AppViewModel,
    customerId: String?,
    onBack: () -> Unit,
    onDocuments: () -> Unit,
    onRecord: () -> Unit,
) {
    val c = vm.customer(customerId)
    if (c == null) {
        LaunchedEffect(customerId) { onBack() }
        return
    }
    val context = LocalContext.current
    val dateFmt = DateTimeFormatter.ofPattern("dd.MM")

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BackHeader(
                title = c.name,
                subtitle = c.since?.let { stringResource(R.string.customer_since, c.address, it.format(dateFmt)) } ?: c.address,
                onBack = onBack,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(stringResource(R.string.customer_call), { openDialer(context, c.phone) }, Modifier.weight(1f), AppIcons.Phone)
                SecondaryButton(stringResource(R.string.customer_map), { openMap(context, c.address) }, Modifier.weight(1f), AppIcons.Pin)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Format.number(c.totalHours).orEmpty(), stringResource(R.string.customer_hours), dark = true, modifier = Modifier.weight(1f))
                Tile("${c.days.size}", stringResource(R.string.customer_days), modifier = Modifier.weight(1f))
                Tile("${c.workerCount}", stringResource(R.string.customer_workers), modifier = Modifier.weight(1f))
            }

            Card {
                SectionLabel(stringResource(R.string.customer_material))
                c.materials.forEach { ValueRow(it.item, qtyText(it)) }
            }

            Card {
                SectionLabel(stringResource(R.string.customer_days_section))
                c.days.sortedByDescending { it.date }.forEach { d ->
                    val day = d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    ValueRow("$day ${d.date.format(dateFmt)} · ${d.workers.joinToString()}", hoursText(d.hours))
                }
            }

            Surface(onClick = onRecord, shape = RoundedCornerShape(14.dp), color = Palette.Chip) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Mic, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.customer_ask_voice, c.name), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        BottomActions {
            SecondaryButton(stringResource(R.string.customer_handover), onDocuments, Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.customer_bill), onDocuments, Modifier.weight(1.4f))
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier = Modifier, dark: Boolean = false) {
    val bg = if (dark) Palette.Ink else Palette.Card
    val fg = if (dark) Palette.Paper else Palette.Ink
    val sub: Color = if (dark) Palette.NightText else Palette.Muted
    Column(modifier.background(bg, RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(value, color = fg, fontSize = 26.sp, style = MaterialTheme.typography.titleLarge)
        Text(label, color = sub, style = MaterialTheme.typography.bodyMedium)
    }
}
