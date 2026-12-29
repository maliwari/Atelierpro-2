package com.atelierpro.couture.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.atelierpro.couture.data.AtelierConstants
import com.atelierpro.couture.data.WorkshopSettingsEntity
import com.atelierpro.couture.ui.components.PhotoPickerCard
import com.atelierpro.couture.ui.theme.*

@Composable
fun WorkshopProfileDialog(
    settings: WorkshopSettingsEntity,
    onDismiss: () -> Unit,
    onSave: (
        workshopName: String,
        workshopPhone: String,
        workshopAddress: String,
        workshopLogoPath: String,
        currency: String
    ) -> Unit,
    onOpenSecurityAndBackup: () -> Unit
) {
    var name by remember(settings.workshopName) { mutableStateOf(settings.workshopName) }
    var phone by remember(settings.workshopPhone) { mutableStateOf(settings.workshopPhone) }
    var address by remember(settings.workshopAddress) { mutableStateOf(settings.workshopAddress) }
    var logoPath by remember(settings.workshopLogoPath) { mutableStateOf(settings.workshopLogoPath) }
    var currency by remember(settings.currency) { mutableStateOf(settings.currency) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 680.dp),
            shape = RoundedCornerShape(22.dp),
            color = Color.White
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Store, contentDescription = null, tint = IndigoAtelier)
                        Text("Mon atelier", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fermer")
                    }
                }
                HorizontalDivider(color = StoneBorder)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PhotoPickerCard("Logo officiel de l’atelier (reçus PDF)", logoPath) { logoPath = it }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nom de l’atelier *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Téléphone / WhatsApp") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Adresse / Quartier") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Devise", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AtelierConstants.CURRENCIES.forEach { c ->
                            FilterChip(
                                selected = currency == c,
                                onClick = { currency = c },
                                label = { Text(c) }
                            )
                        }
                    }

                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            onSave(name.trim(), phone.trim(), address.trim(), logoPath, currency)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoAtelier),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Enregistrer le profil", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenSecurityAndBackup()
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndigoAtelier)
                        Spacer(Modifier.width(6.dp))
                        Text("Code PIN, sauvegarde & Cloud")
                    }
                }
            }
        }
    }
}
