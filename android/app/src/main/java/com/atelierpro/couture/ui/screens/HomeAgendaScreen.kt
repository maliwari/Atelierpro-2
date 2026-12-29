package com.atelierpro.couture.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.atelierpro.couture.data.OrderEntity
import com.atelierpro.couture.data.OrderStatus
import com.atelierpro.couture.ui.AtelierUiState
import com.atelierpro.couture.ui.theme.*
import com.atelierpro.couture.util.PdfReceiptGenerator
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeAgendaScreen(
    state: AtelierUiState,
    onOpenOrder: (String) -> Unit,
    onOpenOrdersFiltered: (String) -> Unit,
    onNavigateMercerie: () -> Unit,
    onNavigateClients: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    var selectedDate by remember { mutableStateOf(today) }
    var showDatePicker by remember { mutableStateOf(false) }
    var activeSection by remember { mutableIntStateOf(0) } // 0=Agenda, 1=Urgences, 2=Stocks

    val activeOrders = state.orders.filter { it.status != OrderStatus.LIVRE.label }
    val readyCount = activeOrders.count { it.status == OrderStatus.PRET.label }
    val urgentOrders = activeOrders.mapNotNull { ord ->
        val daysLeft = runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(ord.deliveryDate)) }.getOrNull()
        if (daysLeft != null && daysLeft <= 2L) ord to daysLeft else null
    }.sortedBy { it.second }
    val overdueCount = urgentOrders.count { it.second < 0L }

    val lowStock = state.inventory.filter { it.quantityInStock <= it.criticalThreshold }

    val eventsOnSelected = state.orders.flatMap { ord ->
        val list = mutableListOf<Pair<OrderEntity, String>>()
        if (ord.fittingDate == selectedDate.toString()) list.add(ord to "Essayage")
        if (ord.deliveryDate == selectedDate.toString()) list.add(ord to "Livraison")
        list
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).clickable(onClick = onOpenProfile),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.settings.workshopLogoPath.isNotBlank() && File(state.settings.workshopLogoPath).exists()) {
                        AsyncImage(
                            model = File(state.settings.workshopLogoPath),
                            contentDescription = state.settings.workshopName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.settings.workshopName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("$today · Modifier profil", style = MaterialTheme.typography.labelSmall, color = StoneMuted)
                    }
                }
                TextButton(onClick = { onOpenOrdersFiltered("En cours") }) {
                    Text("Tout voir →", maxLines = 1)
                }
            }
        }

        // Compact 2x2 shortcut KPI grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeKpiCard(
                        label = "En cours",
                        value = "${activeOrders.size}",
                        meta = "$readyCount prête(s)",
                        valueColor = IndigoAtelier,
                        borderColor = StoneBorder,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenOrdersFiltered("En cours") }
                    )
                    HomeKpiCard(
                        label = "Urgences",
                        value = "${urgentOrders.size}",
                        meta = "$overdueCount retard",
                        valueColor = if (urgentOrders.isNotEmpty()) CrimsonAlert else StoneInk,
                        borderColor = if (urgentOrders.isNotEmpty()) CrimsonAlert.copy(alpha = 0.35f) else StoneBorder,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenOrdersFiltered("Urgentes") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeKpiCard(
                        label = "Stock bas",
                        value = "${lowStock.size}",
                        meta = "Mercerie",
                        valueColor = if (lowStock.isNotEmpty()) AmberAlert else StoneInk,
                        borderColor = if (lowStock.isNotEmpty()) AmberAlert.copy(alpha = 0.35f) else StoneBorder,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateMercerie
                    )
                    HomeKpiCard(
                        label = "Clients",
                        value = "${state.clients.size}",
                        meta = "${state.models.size} mod.",
                        valueColor = IndigoAtelier,
                        borderColor = StoneBorder,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateClients
                    )
                }
            }
        }

        // Compact 3-segment switcher (avoids long scrolling)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Agenda (${eventsOnSelected.size})",
                    "Urgences (${urgentOrders.size})",
                    "Stocks (${lowStock.size})"
                ).forEachIndexed { idx, tabTitle ->
                    FilterChip(
                        selected = activeSection == idx,
                        onClick = { activeSection = idx },
                        label = { Text(tabTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        when (activeSection) {
            0 -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, StoneBorder),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = IndigoAtelier,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            "Prévu le $selectedDate",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        "${eventsOnSelected.size} échéance(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StoneMuted,
                                        modifier = Modifier.padding(start = 22.dp)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (selectedDate != today) {
                                        TextButton(
                                            onClick = { selectedDate = today },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Aujourd’hui", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { showDatePicker = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Choisir", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }
                            }

                            HorizontalDivider(color = StoneBorder)

                            if (eventsOnSelected.isEmpty()) {
                                Text("Aucun essayage ni livraison prévu.", style = MaterialTheme.typography.bodySmall, color = StoneMuted)
                            } else {
                                eventsOnSelected.forEach { (ord, type) ->
                                    val client = state.clients.find { it.id == ord.clientId }
                                    val model = state.models.find { it.id == ord.modelId }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenOrder(ord.id) }
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "${client?.fullName ?: "Client"} — ${model?.name ?: ""}",
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text("$type · ${ord.status}", style = MaterialTheme.typography.bodySmall, color = StoneMuted)
                                        }
                                        Text(ord.reference, style = MaterialTheme.typography.labelMedium, color = IndigoAtelier, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (urgentOrders.isEmpty()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, StoneBorder)) {
                            Text(
                                "Toutes les commandes sont dans les délais.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StoneMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(urgentOrders, key = { it.first.id }) { (ord, daysLeft) ->
                        val client = state.clients.find { it.id == ord.clientId }
                        val model = state.models.find { it.id == ord.modelId }
                        val balance = (ord.totalPrice - ord.advancePaid).coerceAtLeast(0L)
                        val color = if (daysLeft < 0) CrimsonAlert else AmberAlert
                        val shortLabel = when {
                            daysLeft < 0 -> "Retard ${-daysLeft}j"
                            daysLeft == 0L -> "Aujourd’hui"
                            else -> "Sous ${daysLeft * 24}h"
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenOrder(ord.id) },
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Default.Warning, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
                                            Text(shortLabel, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            Text("· ${ord.status}", style = MaterialTheme.typography.labelSmall, color = StoneMuted, maxLines = 1)
                                        }
                                        Text(ord.deliveryDate, style = MaterialTheme.typography.labelSmall, color = StoneMuted, maxLines = 1)
                                    }
                                    Text(
                                        "${client?.fullName ?: "Client"} — ${model?.name ?: ""}",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (balance > 0L) {
                                        Text("Reste $balance ${state.settings.currency}", style = MaterialTheme.typography.labelSmall, color = StoneMuted)
                                    }
                                }
                                if (!client?.phone.isNullOrBlank()) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            val msg = "Bonjour ${client?.fullName ?: ""}, point rapide sur votre tenue ${model?.name ?: ""} (${ord.reference}), livraison prévue le ${ord.deliveryDate}. Solde restant : $balance ${state.settings.currency}."
                                            val ok = PdfReceiptGenerator.openWhatsAppMessage(context, client?.phone ?: "", msg)
                                            if (!ok) {
                                                Toast.makeText(context, "WhatsApp introuvable sur l’appareil.", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.size(44.dp),
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = EmeraldSuccess.copy(alpha = 0.12f),
                                            contentColor = EmeraldSuccess
                                        )
                                    ) {
                                        Icon(Icons.Default.Chat, contentDescription = "Rappel WhatsApp", modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                if (lowStock.isEmpty()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, StoneBorder)) {
                            Text(
                                "Tous les articles sont au-dessus du seuil critique.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StoneMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(lowStock, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onNavigateMercerie() },
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, AmberAlert.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Seuil critique : ${item.criticalThreshold} ${item.unit}", style = MaterialTheme.typography.labelSmall, color = StoneMuted)
                                }
                                Text("${item.quantityInStock} ${item.unit}", fontWeight = FontWeight.Bold, color = AmberAlert)
                            }
                        }
                    }
                }
                item {
                    OutlinedButton(onClick = onNavigateMercerie, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                        Text("Gérer la mercerie")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Valider")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Annuler")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun HomeKpiCard(
    label: String,
    value: String,
    meta: String,
    valueColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = StoneMuted, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = valueColor)
                Text(meta, style = MaterialTheme.typography.labelSmall, color = StoneMuted, maxLines = 1)
            }
        }
    }
}
