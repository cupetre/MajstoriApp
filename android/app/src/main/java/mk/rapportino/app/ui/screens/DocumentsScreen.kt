package mk.rapportino.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mk.rapportino.app.AppViewModel
import mk.rapportino.app.R
import mk.rapportino.app.data.Format
import mk.rapportino.app.data.SampleData
import mk.rapportino.app.ui.BottomActions
import mk.rapportino.app.ui.Card
import mk.rapportino.app.ui.PrimaryButton
import mk.rapportino.app.ui.SecondaryButton
import mk.rapportino.app.ui.SectionLabel
import mk.rapportino.app.ui.ValueRow
import mk.rapportino.app.ui.hoursText
import mk.rapportino.app.ui.theme.Palette
import java.time.format.DateTimeFormatter

private enum class Doc(val label: Int, val sign: Int) {
    Quote(R.string.doc_quote, R.string.doc_sign_quote),
    Handover(R.string.doc_handover, R.string.doc_sign_handover),
    Warranty(R.string.doc_warranty, R.string.doc_sign_warranty),
}

/** Light paperwork a мајстор already uses: quote, handover sheet, warranty. Invoices/contracts come later (tax rules). */
@Composable
fun DocumentsScreen(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val doc = Doc.entries[tab]
    val context = LocalContext.current
    val soon = stringResource(R.string.coming_soon)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.documents_title), style = MaterialTheme.typography.headlineMedium)

            Row(
                Modifier.fillMaxWidth().background(Palette.Chip, RoundedCornerShape(14.dp)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Doc.entries.forEachIndexed { i, d ->
                    val sel = i == tab
                    Surface(
                        onClick = { tab = i },
                        shape = RoundedCornerShape(11.dp),
                        color = if (sel) Palette.Card else Palette.Chip,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(d.label),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            when (doc) {
                Doc.Quote -> QuoteCard()
                Doc.Handover -> HandoverCard(vm)
                Doc.Warranty -> WarrantyCard()
            }

            SectionLabel(stringResource(doc.sign))
            SignaturePad()
        }

        BottomActions {
            SecondaryButton(stringResource(R.string.doc_save), { Toast.makeText(context, soon, Toast.LENGTH_SHORT).show() }, Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.doc_send_pdf), { Toast.makeText(context, soon, Toast.LENGTH_SHORT).show() }, Modifier.weight(1.7f))
        }
    }
}

@Composable
private fun QuoteCard() {
    val q = SampleData.quote
    Card {
        Column {
            Text("${stringResource(R.string.doc_quote)} · ${q.customer}", style = MaterialTheme.typography.titleLarge)
            Text(q.job, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
        Text(
            stringResource(R.string.doc_from_voice, q.voiceNote),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Muted,
            modifier = Modifier.fillMaxWidth().background(Palette.Paper, RoundedCornerShape(10.dp)).padding(10.dp),
        )
        ValueRow(q.labourLine, hoursText(q.labourHours.toDouble()))
        ValueRow("${hoursText(q.labourHours.toDouble())} × ${Format.money(q.hourlyRate)} MKD", "${Format.money(q.labourTotal)} MKD")
        ValueRow(q.materialLine, "${Format.money(q.materialEstimate)} MKD")
        Divider()
        ValueRow(stringResource(R.string.doc_total), "${Format.money(q.total)} MKD")
        Text(stringResource(R.string.doc_sample_prices), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
    }
}

@Composable
private fun HandoverCard(vm: AppViewModel) {
    val c = SampleData.customers.first()
    val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    Card {
        Column {
            Text("${stringResource(R.string.doc_handover)} · ${c.name}", style = MaterialTheme.typography.titleLarge)
            val first = c.days.minOf { it.date }.format(fmt)
            val last = c.days.maxOf { it.date }.format(fmt)
            Text("${c.address} · $first – $last", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
        ValueRow(stringResource(R.string.doc_total_hours), hoursText(c.totalHours))
        ValueRow(stringResource(R.string.doc_material), stringResource(R.string.doc_items, c.materials.size))
        Text(stringResource(R.string.doc_filled_from_reports), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
    }
}

@Composable
private fun WarrantyCard() {
    val months = 24
    val until = SampleData.today.plusMonths(months.toLong()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    Card {
        Text("${stringResource(R.string.doc_warranty)} · ${SampleData.customers.first().name}", style = MaterialTheme.typography.titleLarge)
        ValueRow(stringResource(R.string.doc_period), stringResource(R.string.doc_months, months))
        ValueRow(stringResource(R.string.doc_valid_until), until)
        Text(stringResource(R.string.doc_reminder), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Palette.OkText)
    }
}

/** Finger signature. Kept in memory only for now; saving it into the PDF comes with PDF export. */
@Composable
private fun SignaturePad() {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }

    Box(Modifier.fillMaxWidth().height(140.dp)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .background(Palette.Card, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { current = listOf(it) },
                        onDragEnd = {
                            strokes.add(current)
                            current = emptyList()
                        },
                        onDrag = { change, _ -> current = current + change.position },
                    )
                },
        ) {
            drawRoundRect(
                color = Palette.Muted,
                cornerRadius = CornerRadius(16.dp.toPx()),
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
            )
            (strokes + listOf(current)).filter { it.size > 1 }.forEach { pts ->
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(path, Palette.Link, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        if (strokes.isEmpty() && current.isEmpty()) {
            Text(
                stringResource(R.string.doc_sign_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Muted,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            TextButton(onClick = { strokes.clear() }, modifier = Modifier.align(Alignment.TopEnd)) {
                Text(stringResource(R.string.doc_sign_clear), color = Palette.Link, fontWeight = FontWeight.Bold)
            }
        }
    }
}
