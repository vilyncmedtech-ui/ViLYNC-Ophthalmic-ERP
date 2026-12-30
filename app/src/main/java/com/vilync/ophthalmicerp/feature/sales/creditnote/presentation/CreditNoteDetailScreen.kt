package com.vilync.ophthalmicerp.feature.sales.creditnote.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vilync.ophthalmicerp.feature.sales.creditnote.export.CreditNoteExportSuite
import com.vilync.ophthalmicerp.ui.components.StandardDetailHeader
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreditNoteDetailScreen(
    viewModel: CreditNoteDetailViewModel,
    onBack: () -> Unit,
    onDashboard: () -> Unit,
    onEdit: (Long) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showCancelDialog by remember { mutableStateOf(false) }
    var cancelReason by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            StandardDetailHeader(
                title = "Credit Note",
                onBack = onBack,
                onDashboard = onDashboard,
                onPrint = { uiState.creditNote?.let { cn ->
                    val items = uiState.lines.map { it.item }
                    val lenses = uiState.lines.flatMap { it.lenses }
                    CreditNoteExportSuite.print(context, cn, items, lenses, uiState.companyProfile)
                } },
                onPdf = { uiState.creditNote?.let { cn ->
                    val items = uiState.lines.map { it.item }
                    val lenses = uiState.lines.flatMap { it.lenses }
                    CreditNoteExportSuite.sharePdf(context, cn, items, lenses, uiState.companyProfile)
                } },
                onExcel = {
                    uiState.creditNote?.let { cn ->
                        val items = uiState.lines.map { it.item }
                        val lenses = uiState.lines.flatMap { it.lenses }
                        CreditNoteExportSuite.exportExcelAndShare(context, cn, items, lenses)
                    }
                },
                onShare = null,
                onEdit = { uiState.creditNote?.let { onEdit(it.id) } },
                isEditable = uiState.creditNote?.status != "CANCELLED"
            )
        }
    ) { padding ->
        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (uiState.errorMessage != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(uiState.errorMessage!!, color = MaterialTheme.colorScheme.error) }
        } else {
            val cn = uiState.creditNote!!
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Status Banner if Cancelled
                if (cn.status.equals("CANCELLED", true)) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEEBEE))
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Status: CANCELLED", fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                                if (cn.cancelledAt != null && cn.cancelledAt > 0) {
                                    val dateStr = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date(cn.cancelledAt))
                                    Text("Cancelled On: $dateStr", fontSize = 12.sp, color = Color(0xFF667085))
                                }
                                if (cn.cancellationReason.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Reason: ${cn.cancellationReason}", fontSize = 13.sp, color = Color(0xFF344054))
                                }
                            }
                        }
                    }
                }

                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Credit Note: ${cn.creditNoteNumber}", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                if (cn.status.equals("POSTED", true)) {
                                    OutlinedButton(
                                        onClick = { showCancelDialog = true },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828)),
                                        border = BorderStroke(1.dp, Color(0xFFC62828))
                                    ) {
                                        Text("Cancel")
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Date: ${cn.creditNoteDate}")
                            Text("Type: ${cn.creditNoteType}")
                            Text("Against Invoice: ${cn.originalInvoiceNumber}")
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Customer: ${cn.customerName}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                item {
                    Text("ITEMS", fontWeight = FontWeight.Bold)
                }
                items(uiState.lines) { line ->
                    val item = line.item
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.productName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                if (line.hsn.isNotBlank()) {
                                    Text("HSN: ${line.hsn}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text("Power: ${item.power} • Qty: ${item.quantity}")
                            Text("Rate: ₹${item.rate} • Total: ₹${item.totalAmount}")
                            
                            if (line.lenses.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("Serials", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    line.lenses.forEach { lens ->
                                        SuggestionChip(
                                            onClick = { },
                                            label = { 
                                                Text(
                                                    "${formatSerial(lens.serialNumber.orEmpty())} ${formatExp(lens.expiryDate)}",
                                                    fontSize = 11.sp
                                                ) 
                                            },
                                            colors = SuggestionChipDefaults.suggestionChipColors(
                                                containerColor = Color(0xFFF4F9FF)
                                            ),
                                            border = BorderStroke(1.dp, Color(0xFFDDEAF5))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("GRAND TOTAL", fontWeight = FontWeight.Bold)
                            Text("₹ %.2f".format(cn.totalAmount), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (cn.reason.isNotBlank()) {
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Reason", fontWeight = FontWeight.Bold)
                                Text(cn.reason)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel Credit Note") },
            text = {
                Column {
                    Text("Are you sure you want to cancel this Credit Note? This will reverse associated stock returns and financial entries.")
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cancelReason,
                        onValueChange = { cancelReason = it },
                        label = { Text("Cancellation Reason *") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelCreditNote(cancelReason) {
                            showCancelDialog = false
                            cancelReason = ""
                        }
                    },
                    enabled = cancelReason.trim().isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Cancel Credit Note")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Dismiss")
                }
            }
        )
    }
}

private fun formatSerial(sn: String?): String {
    val t = sn?.trim().orEmpty()
    return if (t.isEmpty() || t.startsWith("LMDE", ignoreCase = true)) t else "LMDE$t"
}

private fun formatExp(v: String): String {
    val t = v.trim()
    return if (t.length == 4 && t.all { it.isDigit() }) "${t.substring(0, 2)}/${t.substring(2, 4)}" else t
}
