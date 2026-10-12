package com.vilync.ophthalmicerp.feature.payment.presentation

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vilync.ophthalmicerp.feature.payment.domain.VoucherType
import java.util.*

import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarToday

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.vilync.ophthalmicerp.feature.payment.domain.ExpenseCategory
import com.vilync.ophthalmicerp.feature.payment.domain.ExpenseCategoryRegistry

@Composable
fun VoucherEntryScreen(
    viewModel: VoucherViewModel,
    fyStart: Int,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val calendar = Calendar.getInstance()

    // Handle back press if picker is open
    BackHandler(enabled = uiState.showExpenseCategoryPicker) {
        if (uiState.selectedExpenseCategory != null) {
            viewModel.clearExpenseCategory()
        } else {
            viewModel.setShowExpenseCategoryPicker(false)
        }
    }

    val datePickerDialog = DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val formattedDate = String.format(Locale.getDefault(), "%02d-%02d-%04d", dayOfMonth, month + 1, year)
            viewModel.updateDate(formattedDate)
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )

    if (uiState.saveSuccess) {
        LaunchedEffect(Unit) {
            Toast.makeText(context, uiState.successMessage ?: "Voucher saved successfully", Toast.LENGTH_LONG).show()
            viewModel.clearSuccess()
            onBack()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F9FD))
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onBack) {
                Text("← Back")
            }
            Text(
                if (uiState.isEditMode) "Edit Voucher" else "New Voucher",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF14233C)
            )
            Spacer(modifier = Modifier.width(48.dp))
        }

        if (uiState.isLoading) {
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            // 1. Voucher Type
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("VOUCHER CATEGORY", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF667085))
                    
                    var typeExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = uiState.selectedType.displayName,
                            onValueChange = {},
                            label = { Text("Transaction Type") },
                            modifier = Modifier.fillMaxWidth().clickable { if (!uiState.isEditMode) typeExpanded = true },
                            readOnly = true,
                            enabled = false,
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledTextColor = Color.Black,
                                disabledBorderColor = Color(0xFFE4EEFF)
                            ),
                            trailingIcon = { 
                                if (!uiState.isEditMode) {
                                    Icon(Icons.Default.ArrowDropDown, null, Modifier.clickable { typeExpanded = true })
                                }
                            }
                        )
                        if (!uiState.isEditMode) {
                            DropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                                VoucherType.entries.forEach { type ->
                                    DropdownMenuItem(
                                        text = { Text(type.displayName) },
                                        onClick = {
                                            viewModel.updateType(type)
                                            typeExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Main Details
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("VOUCHER DETAILS", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF667085))

                    if (uiState.isEditMode && uiState.documentNumber != null) {
                        Text(
                            text = "Reference: ${uiState.documentNumber}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF345FA8)
                        )
                    }

                    // Date & Amount
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = uiState.date,
                            onValueChange = {},
                            label = { Text("Date") },
                            modifier = Modifier.weight(1f),
                            readOnly = true,
                            trailingIcon = {
                                IconButton(onClick = { datePickerDialog.show() }) {
                                    Icon(Icons.Default.CalendarToday, null, Modifier.size(18.dp))
                                }
                            }
                        )
                        OutlinedTextField(
                            value = uiState.amount,
                            onValueChange = viewModel::updateAmount,
                            label = { Text("Amount (₹)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    // Account Selection
                    val sourceLabel = when(uiState.selectedType) {
                        VoucherType.GENERAL_EXPENSE, VoucherType.LOAN_REPAYMENT -> "Paid From (Cash/Bank)"
                        VoucherType.CAPITAL_CONTRIBUTION, VoucherType.LOAN_RECEIVED -> "Received Into (Cash/Bank)"
                        VoucherType.BANK_TRANSFER -> "Transfer From"
                    }

                    val targetLabel = when(uiState.selectedType) {
                        VoucherType.GENERAL_EXPENSE -> "Expense Head"
                        VoucherType.CAPITAL_CONTRIBUTION -> "Capital Account"
                        VoucherType.LOAN_RECEIVED, VoucherType.LOAN_REPAYMENT -> "Loan Liability Account"
                        VoucherType.BANK_TRANSFER -> "Transfer To"
                    }

                    // Source Account
                    var sourceExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val sel = uiState.paymentAccounts.find { it.id == uiState.sourceAccountId }
                        OutlinedTextField(
                            value = sel?.name ?: "Select Source Account",
                            onValueChange = {},
                            label = { Text(sourceLabel) },
                            modifier = Modifier.fillMaxWidth().clickable { sourceExpanded = true },
                            readOnly = true,
                            enabled = false,
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledTextColor = Color.Black,
                                disabledBorderColor = Color(0xFFE4EEFF)
                            )
                        )
                        DropdownMenu(expanded = sourceExpanded, onDismissRequest = { sourceExpanded = false }) {
                            uiState.paymentAccounts.forEach { acc ->
                                DropdownMenuItem(text = { Text(acc.name) }, onClick = {
                                    viewModel.updateSourceAccount(acc.id)
                                    sourceExpanded = false
                                })
                            }
                        }
                    }

                    // Target Account
                    var targetExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val sel = uiState.targetAccounts.find { it.id == uiState.targetAccountId }
                        OutlinedTextField(
                            value = sel?.name ?: "Select Target Account",
                            onValueChange = {},
                            label = { Text(targetLabel) },
                            modifier = Modifier.fillMaxWidth().clickable { 
                                if (uiState.selectedType == VoucherType.GENERAL_EXPENSE) {
                                    viewModel.setShowExpenseCategoryPicker(true)
                                } else {
                                    targetExpanded = true 
                                }
                            },
                            readOnly = true,
                            enabled = false,
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledTextColor = Color.Black,
                                disabledBorderColor = Color(0xFFE4EEFF)
                            )
                        )
                        if (uiState.selectedType != VoucherType.GENERAL_EXPENSE) {
                            DropdownMenu(expanded = targetExpanded, onDismissRequest = { targetExpanded = false }) {
                                uiState.targetAccounts.forEach { acc ->
                                    DropdownMenuItem(text = { Text(acc.name) }, onClick = {
                                        viewModel.updateTargetAccount(acc.id)
                                        targetExpanded = false
                                    })
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.reference,
                        onValueChange = viewModel::updateReference,
                        label = { Text("Reference (Cheque No / UTR / Remarks)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = uiState.remarks,
                        onValueChange = viewModel::updateRemarks,
                        label = { Text("Additional Narration") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            }

            if (uiState.errorMessage != null) {
                Text(uiState.errorMessage!!, color = Color.Red, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (uiState.isEditMode) {
                    OutlinedButton(
                        onClick = { viewModel.setShowDeleteConfirmation(true) },
                        modifier = Modifier.weight(1f).height(56.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB42318)),
                        border = BorderStroke(1.dp, Color(0xFFB42318))
                    ) {
                        Text("DELETE", fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = { viewModel.save(fyStart) },
                    modifier = Modifier.weight(2f).height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14233C)),
                    enabled = !uiState.isSaving
                ) {
                    if (uiState.isSaving) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                    } else {
                        Text(if (uiState.isEditMode) "UPDATE VOUCHER" else "SAVE VOUCHER", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(40.dp))
    }

    if (uiState.showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { viewModel.setShowDeleteConfirmation(false) },
            title = { Text("Delete Voucher?", fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently remove this voucher (${uiState.documentNumber}) and its complete accounting effect. This action cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteVoucher() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB42318))
                ) {
                    Text("DELETE")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setShowDeleteConfirmation(false) }) {
                    Text("CANCEL")
                }
            },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White
        )
    }

    if (uiState.showExpenseCategoryPicker) {
        ExpenseCategoryPicker(
            uiState = uiState,
            onCategorySelect = { viewModel.selectExpenseCategory(it) },
            onAccountSelect = { 
                viewModel.updateTargetAccount(it)
                viewModel.setShowExpenseCategoryPicker(false)
            },
            onDismiss = { viewModel.setShowExpenseCategoryPicker(false) }
        )
    }
}

@Composable
private fun ExpenseCategoryPicker(
    uiState: VoucherUiState,
    onCategorySelect: (ExpenseCategory) -> Unit,
    onAccountSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.8f)
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF7F9FD))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (uiState.selectedExpenseCategory == null) "Select Expense Category" else uiState.selectedExpenseCategory.name,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF14233C)
                    )
                    IconButton(onClick = onDismiss) {
                        Text("✕", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.selectedExpenseCategory == null) {
                    // Step 1: Categories
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(ExpenseCategoryRegistry.Categories) { category ->
                            CategoryCard(category = category, onClick = { onCategorySelect(category) })
                        }
                    }
                } else {
                    // Step 2: Sub-categories
                    val categoryAccounts = uiState.targetAccounts.filter { acc ->
                        uiState.selectedExpenseCategory.subheads.any { it.equals(acc.name, ignoreCase = true) }
                    }

                    if (categoryAccounts.isEmpty()) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text("No expense accounts available for this category.", color = Color.Gray)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(categoryAccounts) { account ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onAccountSelect(account.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE4EEFF))
                                ) {
                                    Text(
                                        text = account.name,
                                        modifier = Modifier.padding(16.dp),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF14233C)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: ExpenseCategory,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = category.color)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = category.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF14233C)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = category.description,
                fontSize = 12.sp,
                color = Color(0xFF667085)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${category.subheads.size} expense heads",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF14233C).copy(alpha = 0.6f)
            )
        }
    }
}
