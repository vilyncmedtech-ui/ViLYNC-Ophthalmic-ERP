package com.vilync.ophthalmicerp.feature.inventory.opening.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.vilync.ophthalmicerp.feature.master.product.data.ProductMasterRepository
import com.vilync.ophthalmicerp.feature.master.product.model.ProductMaster
import com.vilync.ophthalmicerp.core.util.SerialFormatter
import com.vilync.ophthalmicerp.ui.components.CategoryDropdown
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.round

/**
 * Local state for a single physical serialized unit.
 */
data class OpeningStockUnitEntry(
    val rawSerial: String = "",
    val serialNumber: String = "",
    val expiryDate: String = "",
    val serialApplicable: Boolean = true
)

@Composable
fun AddOpeningStockItemScreen(
    viewModel: OpeningStockViewModel,
    productRepository: ProductMasterRepository,
    onAddItem: (List<OpeningStockUiItem>) -> Unit,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var productName by remember { mutableStateOf("") }
    var selectedProduct by remember { mutableStateOf<ProductMaster?>(null) }
    var model by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var power by remember { mutableStateOf("") }
    var batchNumber by remember { mutableStateOf("") }
    var expiryDate by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var rate by remember { mutableStateOf("0") }
    var gstPercent by remember { mutableStateOf("0") }
    
    var batchApplicable by remember { mutableStateOf(true) }
    var expiryApplicable by remember { mutableStateOf(true) }

    // For IOL tracked products, we manage multiple physical units.
    var unitDetails by remember { mutableStateOf(listOf(OpeningStockUnitEntry())) }
    var editingUnitIndex by remember { mutableStateOf<Int?>(0) }
    
    var suggestions by remember { mutableStateOf<List<ProductMaster>>(emptyList()) }
    var expanded by remember { mutableStateOf(false) }

    val isIol = category.equals("IOL", ignoreCase = true)

    // New logic for product search with proper job management and debounce
    LaunchedEffect(productName) {
        if (productName.isBlank()) {
            suggestions = emptyList()
        } else {
            // Debounce: Wait for user to stop typing/backspacing
            delay(300)
            productRepository.searchProducts(productName).collect { 
                // Limit to 10 suggestions to reduce UI overhead
                suggestions = it.take(10) 
            }
        }
    }

    // Synchronize unitDetails with quantity for IOL items
    LaunchedEffect(quantity, isIol) {
        if (isIol) {
            val q = quantity.toIntOrNull() ?: 0
            if (q > 0 && q <= 100) {
                if (unitDetails.size < q) {
                    unitDetails = unitDetails + List(q - unitDetails.size) { OpeningStockUnitEntry() }
                } else if (unitDetails.size > q) {
                    unitDetails = unitDetails.take(q)
                }
            }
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
                "Add Stock",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF14233C)
            )
            Spacer(modifier = Modifier.width(48.dp))
        }

        // =====================================================
        // PRODUCT
        // =====================================================
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE5E9F2))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "PRODUCT",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color(0xFF476EA8)
                )
                
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = productName,
                        onValueChange = { 
                            productName = it
                            // Clear selection identity for validation safety,
                            // but keep category/model/ui-details state stable during typing
                            // to prevent layout jumps that disrupt IME on tablet.
                            selectedProduct = null
                            expanded = true
                        },
                        label = { Text("Search Product") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Next
                        )
                    )
                    DropdownMenu(
                        expanded = expanded && suggestions.isNotEmpty(),
                        onDismissRequest = { expanded = false },
                        properties = PopupProperties(focusable = false),
                        modifier = Modifier.fillMaxWidth(0.8f)
                    ) {
                        suggestions.forEach { product ->
                            DropdownMenuItem(
                                text = { Text("${product.productName} (${product.model})") },
                                onClick = {
                                    selectedProduct = product
                                    productName = product.productName
                                    model = product.model
                                    category = product.category
                                    rate = product.purchasePrice.toString()
                                    gstPercent = product.gstPercent.toString()
                                    
                                    batchApplicable = product.batchApplicable
                                    expiryApplicable = product.expiryApplicable
                                    
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model") },
                        modifier = Modifier.weight(1f),
                        readOnly = true
                    )
                    CategoryDropdown(
                        selectedCategory = category,
                        onCategorySelected = { 
                            category = it 
                            if (!it.equals("IOL", ignoreCase = true)) {
                                power = ""
                            }
                        },
                        categories = uiState.categories,
                        onAddNewCategory = { viewModel.addNewCategory(it) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // =====================================================
        // STOCK DETAILS
        // =====================================================
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE5E9F2))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "STOCK DETAILS",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color(0xFF476EA8)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { if (it.all { c -> c.isDigit() }) quantity = it },
                        label = { Text("Quantity") },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )

                    if (isIol) {
                        OutlinedTextField(
                            value = power,
                            onValueChange = { power = it },
                            label = { Text("Power") },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // =====================================================
        // TRACKING DETAILS
        // =====================================================
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE5E9F2))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "TRACKING DETAILS",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color(0xFF476EA8)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        val isEditingUnit = isIol && editingUnitIndex != null && editingUnitIndex!! < unitDetails.size
                        val currentSerialApplicable = if (isEditingUnit) unitDetails[editingUnitIndex!!].serialApplicable else false
                        
                        Checkbox(
                            checked = currentSerialApplicable,
                            onCheckedChange = { isChecked ->
                                if (isEditingUnit) {
                                    val index = editingUnitIndex!!
                                    val list = unitDetails.toMutableList()
                                    list[index] = list[index].copy(serialApplicable = isChecked)
                                    unitDetails = list
                                }
                            },
                            enabled = isEditingUnit
                        )
                        Text("Track Serial", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = batchApplicable,
                            onCheckedChange = { batchApplicable = it }
                        )
                        Text("Track Batch", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = expiryApplicable,
                            onCheckedChange = { expiryApplicable = it }
                        )
                        Text("Track Expiry", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (batchApplicable) {
                            OutlinedTextField(
                                value = batchNumber,
                                onValueChange = { batchNumber = it.uppercase(Locale.getDefault()) },
                                label = { Text("Batch Number") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        if (expiryApplicable && !isIol) {
                            OutlinedTextField(
                                value = expiryDate,
                                onValueChange = { expiryDate = it },
                                label = { Text("EXP (MMYY)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // =====================================================
        // PRICING & TAX
        // =====================================================
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE5E9F2))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "PRICING & TAX",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color(0xFF476EA8)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rate,
                        onValueChange = { if (it.isEmpty() || it.toDoubleOrNull() != null) rate = it },
                        label = { Text("Rate (Excl. GST)") },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )

                    OutlinedTextField(
                        value = gstPercent,
                        onValueChange = { },
                        label = { Text("GST %") },
                        modifier = Modifier.weight(1f),
                        readOnly = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFFF2F4F7),
                            unfocusedContainerColor = Color(0xFFF2F4F7)
                        )
                    )
                }
            }
        }

        // =====================================================
        // PHYSICAL UNIT DETAILS (MULTI-UNIT ENTRY)
        // =====================================================
        if (isIol && unitDetails.isNotEmpty()) {
            Text(
                text = "PHYSICAL UNIT DETAILS", 
                fontWeight = FontWeight.Bold, 
                fontSize = 12.sp, 
                color = Color(0xFF476EA8),
                modifier = Modifier.padding(top = 8.dp)
            )
            
            unitDetails.forEachIndexed { index, unit ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFF)),
                    border = BorderStroke(1.dp, Color(0xFFDDE9FA))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val isEditing = editingUnitIndex == index
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Unit ${index + 1}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            OutlinedButton(
                                onClick = {
                                    editingUnitIndex = if (isEditing) null else index
                                },
                                modifier = Modifier.height(36.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) {
                                Text(if (isEditing) "Done" else "Edit", fontSize = 12.sp)
                            }
                        }
                        
                        if (isEditing) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (unit.serialApplicable) {
                                        OutlinedTextField(
                                            value = unit.rawSerial,
                                            onValueChange = { value ->
                                                val list = unitDetails.toMutableList()
                                                val prefix = selectedProduct?.serialPrefix ?: ""
                                                list[index] = unit.copy(
                                                    rawSerial = value,
                                                    serialNumber = SerialFormatter.format(prefix, value)
                                                )
                                                unitDetails = list
                                            },
                                            label = { Text("Numeric SN") },
                                            modifier = Modifier.fillMaxWidth(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true
                                        )
                                    }
                                }
                                
                                Column(modifier = Modifier.weight(0.7f)) {
                                    if (expiryApplicable) {
                                        Spacer(Modifier.height(24.dp))
                                        OutlinedTextField(
                                            value = unit.expiryDate,
                                            onValueChange = { value ->
                                                val list = unitDetails.toMutableList()
                                                list[index] = unit.copy(expiryDate = value)
                                            },
                                            label = { Text("EXP (MMYY)") },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true
                                        )
                                    }
                                }
                            }
                            
                            if (unit.serialApplicable) {
                                Text(
                                    text = "Full Serial: ${unit.serialNumber.ifBlank { "—" }}",
                                    fontSize = 11.sp,
                                    color = Color(0xFF667085)
                                )
                            }
                        } else {
                            val summaryText = buildString {
                                if (unit.serialApplicable) {
                                    append("SN: ${unit.serialNumber.ifBlank { "—" }}")
                                } else {
                                    append("SN: N/A")
                                }
                                if (expiryApplicable) {
                                    append("  |  EXP: ${unit.expiryDate.ifBlank { "—" }}")
                                }
                            }
                            Text(
                                text = summaryText,
                                fontSize = 13.sp,
                                color = Color(0xFF476EA8)
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                val product = selectedProduct ?: return@Button
                val qty = quantity.toIntOrNull() ?: 1
                val r = rate.toDoubleOrNull() ?: 0.0
                val g = gstPercent.toDoubleOrNull() ?: 0.0
                
                val items = if (isIol) {
                    unitDetails.map { unit ->
                        OpeningStockUiItem(
                            productId = product.id,
                            productName = product.productName,
                            model = product.model,
                            power = power,
                            batchNumber = if (batchApplicable) batchNumber else "",
                            rawSerial = if (unit.serialApplicable) unit.rawSerial else "",
                            serialNumber = if (unit.serialApplicable) unit.serialNumber else null,
                            expiryDate = if (expiryApplicable) unit.expiryDate else "",
                            quantity = 1,
                            unitCost = r,
                            gstPercent = g,
                            totalCost = money(1 * r * (1 + g / 100.0)),
                            trackingType = if (unit.serialApplicable) "SERIAL" else "QUANTITY",
                            serialApplicable = unit.serialApplicable,
                            batchApplicable = batchApplicable,
                            expiryApplicable = expiryApplicable
                        )
                    }
                } else {
                    listOf(
                        OpeningStockUiItem(
                            productId = product.id,
                            productName = product.productName,
                            model = product.model,
                            power = power,
                            batchNumber = if (batchApplicable) batchNumber else "",
                            rawSerial = "",
                            serialNumber = null,
                            expiryDate = if (expiryApplicable) expiryDate else "",
                            quantity = qty,
                            unitCost = r,
                            gstPercent = g,
                            totalCost = money(qty * r * (1 + g / 100.0)),
                            trackingType = "QUANTITY",
                            serialApplicable = false,
                            batchApplicable = batchApplicable,
                            expiryApplicable = expiryApplicable
                        )
                    )
                }
                
                onAddItem(items)
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF476EA8)),
            enabled = selectedProduct != null
        ) {
            Text("Add to List", fontWeight = FontWeight.Bold)
        }
    }
}


private fun money(value: Double): Double {
    return round(value * 100.0) / 100.0
}