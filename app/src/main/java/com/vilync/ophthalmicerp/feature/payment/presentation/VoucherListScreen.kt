package com.vilync.ophthalmicerp.feature.payment.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vilync.ophthalmicerp.data.dao.FinancialTransactionRow

@Composable
fun VoucherListScreen(
    viewModel: VoucherViewModel,
    onBack: () -> Unit,
    onNewVoucher: () -> Unit,
    onEditVoucher: (Long) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var searchQuery by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            Surface(color = Color.White, shadowElevation = 2.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = onBack) { Text("← Back") }
                        Text("Financial Transactions", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(48.dp))
                    }
                    
                    Spacer(Modifier.height(16.dp))
                    
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search vouchers...") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewVoucher,
                containerColor = Color(0xFF14233C),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, "New Voucher")
            }
        }
    ) { padding ->
        val filtered = uiState.vouchers.filter { row ->
            row.transaction.remarks.contains(searchQuery, ignoreCase = true) ||
            row.transaction.referenceNumber.contains(searchQuery, ignoreCase = true) ||
            row.transaction.documentNumber?.contains(searchQuery, ignoreCase = true) == true ||
            row.accountName?.contains(searchQuery, ignoreCase = true) == true ||
            row.targetAccountName?.contains(searchQuery, ignoreCase = true) == true
        }

        Column(modifier = Modifier.fillMaxSize().background(Color(0xFFF7F9FD)).padding(padding)) {
            // Table Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("DATE", Modifier.weight(1f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Text("VOUCHER", Modifier.weight(1.2f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Text("TYPE", Modifier.weight(1.5f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Text("PARTICULARS (FROM → TO)", Modifier.weight(4f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Text("AMOUNT", Modifier.weight(1.5f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray, textAlign = TextAlign.Right)
            }

            HorizontalDivider(color = Color(0xFFE4EEFF))

            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No transactions found", color = Color.Gray)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(filtered) { row ->
                        VoucherRow(row) {
                            onEditVoucher(it)
                        }
                        HorizontalDivider(color = Color(0xFFE4EEFF), modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun VoucherRow(
    row: FinancialTransactionRow,
    onClick: (Long) -> Unit
) {
    val tx = row.transaction
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(tx.id) }
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Date
        Text(tx.transactionDate, Modifier.weight(1f), fontSize = 13.sp, color = Color(0xFF252A33))
        
        // Voucher Number
        Text(tx.documentNumber ?: "-", Modifier.weight(1.2f), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF345FA8))
        
        // Type Tag
        Box(Modifier.weight(1.5f)) {
            val typeLabel = tx.type.replace("_IN", "").replace("_OUT", "").replace("_", " ")
            Surface(
                color = when {
                    tx.type.contains("CONTRA") -> Color(0xFFEFF8FF)
                    tx.type.contains("CAPITAL") -> Color(0xFFDDF6E8)
                    tx.type.contains("EXPENSE") -> Color(0xFFFEF3F2)
                    else -> Color(0xFFF2F4F7)
                },
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    typeLabel, 
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), 
                    fontSize = 10.sp, 
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Particulars (From -> To)
        Row(Modifier.weight(4f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                row.accountName ?: "Unknown",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF14233C),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(" → ", fontSize = 13.sp, color = Color.Gray)
            Text(
                row.targetAccountName ?: "Unknown",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF14233C),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        
        // Amount
        Text(
            "₹ %.2f".format(tx.amount),
            Modifier.weight(1.5f),
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF14233C),
            textAlign = TextAlign.Right
        )
    }
}
