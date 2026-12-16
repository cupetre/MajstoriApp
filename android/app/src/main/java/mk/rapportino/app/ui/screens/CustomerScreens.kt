package mk.rapportino.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.data.CustomerFile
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

/** The server's limit for a name, address or number. */
private const val MAX_TEXT = 200

@Composable
fun CustomersScreen(vm: AppViewModel, onOpen: (String) -> Unit, onNew: () -> Unit) {
    val customers by vm.customers.collectAsStateWithLifecycle()
    CustomerList(
        customers = customers,
        onPick = onOpen,
        onNew = onNew,
        modifier = Modifier.padding(top = 12.dp),
        header = { Text(stringResource(R.string.customers_title), style = MaterialTheme.typography.headlineMedium) },
    )
}

/** Before every recording: who is it for? One tap for a client he already has. */
@Composable
fun PickCustomerScreen(vm: AppViewModel, onPick: (String) -> Unit, onNew: () -> Unit, onBack: () -> Unit) {
    val customers by vm.customers.collectAsStateWithLifecycle()
    CustomerList(
        customers = customers,
        onPick = onPick,
        onNew = onNew,
        header = { BackHeader(stringResource(R.string.pick_customer_title), stringResource(R.string.pick_customer_hint), onBack) },
    )
}

/** "+ New client" on top, then the clients, the one used last first. */
@Composable
private fun CustomerList(
    customers: List<CustomerFile>,
    onPick: (String) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { header() }
        item { SecondaryButton(stringResource(R.string.customer_new), onNew, Modifier.fillMaxWidth().padding(vertical = 4.dp), AppIcons.Plus) }
        if (customers.isEmpty()) {
            item { Text(stringResource(R.string.customers_empty), style = MaterialTheme.typography.bodyLarge, color = Palette.Muted) }
        }
        items(customers, key = { it.id }) { c ->
            JobRow(
                time = null,
                title = c.name,
                subtitle = listOfNotNull(c.address, c.totalHours.takeIf { it > 0 }?.let { hoursText(it) }).joinToString(" · "),
                onClick = { onPick(c.id) },
            )
        }
    }
}

/** Typed once per client. Only the name is needed; the rest can be added later. */
@Composable
fun CustomerFormScreen(
    title: String,
    saveText: String,
    customer: CustomerFile?,
    onBack: () -> Unit,
    onSave: (name: String, address: String, phone: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(customer?.name.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(customer?.address.orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(customer?.phone.orEmpty()) }
    var nameMissing by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) } // a double tap must not add the client twice
    val save = {
        nameMissing = name.isBlank()
        if (!nameMissing && !saved) {
            saved = true
            onSave(name, address, phone)
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BackHeader(title, null, onBack)
            Field(
                label = stringResource(R.string.field_client_name),
                value = name,
                onChange = { name = it.take(MAX_TEXT) },
                capitalization = KeyboardCapitalization.Words,
                hint = stringResource(R.string.field_client_name_hint),
                error = if (nameMissing && name.isBlank()) "client_name_missing" else null,
            )
            Field(
                label = stringResource(R.string.field_client_address),
                value = address,
                onChange = { address = it.take(MAX_TEXT) },
                capitalization = KeyboardCapitalization.Sentences,
            )
            Field(
                label = stringResource(R.string.field_client_phone),
                value = phone,
                onChange = { phone = it.take(MAX_TEXT) },
                keyboard = KeyboardType.Phone,
                onDone = save,
            )
        }
        BottomActions { PrimaryButton(saveText, save, Modifier.weight(1f)) }
    }
}

/** One client's file: running totals of hours and material, built from the confirmed daily reports. */
@Composable
fun CustomerScreen(vm: AppViewModel, customerId: String?, onBack: () -> Unit, onEdit: () -> Unit, onRecord: () -> Unit) {
    val customers by vm.customers.collectAsStateWithLifecycle()
    val c = customers.firstOrNull { it.id == customerId }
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
                subtitle = listOfNotNull(c.address, c.since?.let { stringResource(R.string.customer_since, it.format(dateFmt)) })
                    .joinToString(" · ").ifEmpty { null },
                onBack = onBack,
                action = {
                    TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.customer_edit), style = MaterialTheme.typography.labelLarge, color = Palette.Ink)
                    }
                },
            )

            if (c.phone == null && c.address == null) {
                SecondaryButton(stringResource(R.string.customer_add_details), onEdit, Modifier.fillMaxWidth())
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                c.phone?.let { SecondaryButton(stringResource(R.string.customer_call), { openDialer(context, it) }, Modifier.weight(1f), AppIcons.Phone) }
                c.address?.let { SecondaryButton(stringResource(R.string.customer_map), { openMap(context, it) }, Modifier.weight(1f), AppIcons.Pin) }
            }

            if (c.days.isEmpty()) {
                Text(stringResource(R.string.customer_no_history), style = MaterialTheme.typography.bodyLarge, color = Palette.Muted)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Format.number(c.totalHours).orEmpty(), stringResource(R.string.customer_hours), dark = true, modifier = Modifier.weight(1f))
                    Tile("${c.days.size}", stringResource(R.string.customer_days), modifier = Modifier.weight(1f))
                    Tile("${c.workerCount}", stringResource(R.string.customer_workers), modifier = Modifier.weight(1f))
                }
            }

            if (c.materials.isNotEmpty()) Card {
                SectionLabel(stringResource(R.string.customer_material))
                c.materials.forEach { ValueRow(it.item, qtyText(it)) }
            }

            if (c.days.isNotEmpty()) Card {
                SectionLabel(stringResource(R.string.customer_days_section))
                c.days.sortedByDescending { it.date }.forEach { d ->
                    val day = d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    ValueRow("$day ${d.date.format(dateFmt)} · ${d.workers.joinToString()}", hoursText(d.hours))
                }
            }
        }

        BottomActions { PrimaryButton(stringResource(R.string.customer_record), onRecord, Modifier.weight(1f), AppIcons.Mic) }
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
