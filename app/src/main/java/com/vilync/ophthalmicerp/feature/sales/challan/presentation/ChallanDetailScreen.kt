package com.vilync.ophthalmicerp.feature.sales.challan.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vilync.ophthalmicerp.feature.sales.challan.export.ChallanExportSuite
import com.vilync.ophthalmicerp.ui.components.StandardDetailHeader

@Composable
fun ChallanDetailScreen(
    viewModel: ChallanDetailViewModel,
    onBack: () -> Unit,
    onDashboard: () -> Unit,
    onEdit: (Long) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            StandardDetailHeader(
                title = "Delivery Challan",
                onBack = onBack,
                onDashboard = onDashboard,
                onPrint = { uiState.challan?.let { 
                    ChallanExportSuite.print(context, it, uiState.lines, uiState.companyProfile, uiState.customer) 
                } },
                onPdf = { uiState.challan?.let { challan ->
                    ChallanExportSuite.sharePdf(context, challan, uiState.lines, uiState.companyProfile, uiState.customer)
                } },
                onExcel = {
                    uiState.challan?.let { challan ->
                        val rawItems = uiState.lines.flatMap { it.items }
                        ChallanExportSuite.exportExcelAndShare(context, challan, rawItems)
                    }
                },
                onEdit = { uiState.challan?.let { onEdit(it.id) } },
                isEditable = uiState.challan?.status == "OPEN" || uiState.challan?.status == "PARTIALLY_SETTLED"
            )
        }
    ) { padding ->
        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (uiState.errorMessage != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(uiState.errorMessage!!, color = MaterialTheme.colorScheme.error) }
        } else {
            val challan = uiState.challan!!
            val statusBgColor = when (challan.status.uppercase()) {
                "OPEN" -> Color(0xFFE8F5E9)
                "SETTLED" -> Color(0xFFE3F2FD)
                "PARTIALLY_SETTLED" -> Color(0xFFFFF3E0)
                else -> Color(0xFFF5F5F5)
            }
            val statusTextColor = when (challan.status.uppercase()) {
                "OPEN" -> Color(0xFF2E7D32)
                "SETTLED" -> Color(0xFF1565C0)
                "PARTIALLY_SETTLED" -> Color(0xFFEF6C00)
                else -> Color(0xFF616161)
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE5E9F2)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            // Line 1: No, Date, Status
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = challan.challanNumber,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF14233C)
                                    )
                                    Spacer(modifier = Modifier.width(20.dp))
                                    Text(
                                        text = challan.challanDate,
                                        fontSize = 14.sp,
                                        color = Color(0xFF667085)
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = statusBgColor
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(statusTextColor, RoundedCornerShape(50))
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = challan.status,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = statusTextColor
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Line 2: Customer • Summary
                            val summaryText = buildString {
                                append(challan.customerName)
                                if (uiState.lines.isNotEmpty()) {
                                    append("  •  ")
                                    append("${uiState.lines.size} Item${if (uiState.lines.size > 1) "s" else ""}")
                                    append("  •  ")
                                    if (uiState.lines.size == 1) {
                                        val first = uiState.lines.first()
                                        append("${first.item.productName} • Qty ${first.totalQty}")
                                        if (first.hsn.isNotBlank()) append(" • HSN ${first.hsn}")
                                        append(" • Power ${first.item.power.ifBlank { "NA" }}")
                                    } else {
                                        append(uiState.lines.joinToString(" • ") { "${it.item.productName} ×${it.totalQty}" })
                                    }
                                }
                            }

                            Text(
                                text = summaryText,
                                fontSize = 14.sp,
                                color = Color(0xFF475467),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                
                val hasAnySerials = uiState.lines.any { line -> line.items.any { !it.serialNumber.isNullOrBlank() } }
                if (uiState.lines.size > 1 || hasAnySerials) {
                    item {
                        Text("ITEM DETAILS", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF667085), modifier = Modifier.padding(top = 8.dp))
                    }
                    items(uiState.lines) { line ->
                        if (uiState.lines.size == 1) {
                            // Single item: Product info is already in the top summary.
                            // Only show serials if they exist.
                            val lensesWithSerial = line.items.filter { !it.serialNumber.isNullOrBlank() }
                            if (lensesWithSerial.isNotEmpty()) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE5E9F2)),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
                                ) {
                                    Column(Modifier.padding(16.dp)) {
                                        Text("Serials", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF475467))
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            lensesWithSerial.forEach { lens ->
                                                SuggestionChip(
                                                    onClick = { },
                                                    label = { 
                                                        Text(
                                                            "${lens.serialNumber} ${formatExp(lens.expiryDate)}".trim(),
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
                        } else {
                            // Multiple items: Show compact card for each item to show HSN/Power/Serials
                            val item = line.item
                            val qty = line.totalQty
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE5E9F2)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(item.productName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), fontSize = 14.sp, color = Color(0xFF14233C))
                                        if (line.hsn.isNotBlank()) {
                                            Text("HSN: ${line.hsn}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF667085))
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text("Power: ${item.power.ifBlank { "NA" }} • Qty: $qty", fontSize = 13.sp, color = Color(0xFF475467))
                                    
                                    val lensesWithSerial = line.items.filter { !it.serialNumber.isNullOrBlank() }
                                    if (lensesWithSerial.isNotEmpty()) {
                                        Spacer(Modifier.height(10.dp))
                                        Text("Serials", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF475467))
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            lensesWithSerial.forEach { lens ->
                                                SuggestionChip(
                                                    onClick = { },
                                                    label = { 
                                                        Text(
                                                            "${lens.serialNumber} ${formatExp(lens.expiryDate)}".trim(),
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
                    }
                }
                
                if (challan.remarks.isNotBlank()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE5E9F2)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Remarks", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF667085))
                                Spacer(Modifier.height(4.dp))
                                Text(challan.remarks, fontSize = 14.sp, color = Color(0xFF14233C))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatExp(v: String): String {
    val t = v.trim()
    return if (t.length == 4 && t.all { it.isDigit() }) "${t.substring(0, 2)}/${t.substring(2, 4)}" else t
}
