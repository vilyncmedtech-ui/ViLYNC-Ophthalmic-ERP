package com.vilync.ophthalmicerp.feature.sales.challan.presentation

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vilync.ophthalmicerp.feature.master.product.model.ProductMaster
import com.vilync.ophthalmicerp.ui.components.PartySearchField
import java.util.Calendar
import java.util.Locale
import kotlin.math.round

private val ChallanNavy = Color(0xFF071B33)
private val ChallanGold = Color(0xFFD4AF37)
private val ChallanSoftGreen = Color(0xFFEAF7EE)
private val ChallanSoftBlue = Color(0xFFEAF2FF)

@Composable
fun NewChallanScreen(
    viewModel: NewChallanViewModel,
    onBack: () -> Unit = {},
    onSavedToDetail: (Long) -> Unit = {}
) {

    val state by
    viewModel.uiState.collectAsState()

    val context =
        LocalContext.current

    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            CircularProgressIndicator(color = ChallanNavy)
        }
        return
    }

    androidx.compose.runtime.LaunchedEffect(state.savedChallanId) {
        if (state.savedChallanId != null) {
            onSavedToDetail(state.savedChallanId!!)
            viewModel.clearMessages()
        }
    }

    val calendar =
        Calendar.getInstance()

    val datePicker =
        DatePickerDialog(
            context,
            { _, year, month, day ->
                viewModel.updateChallanDate(
                    String.format(
                        Locale.getDefault(),
                        "%02d-%02d-%04d",
                        day,
                        month + 1,
                        year
                    )
                )
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color(0xFFF7F9FC))
                .verticalScroll(
                    rememberScrollState()
                )
                .padding(20.dp),
        verticalArrangement =
            Arrangement.spacedBy(14.dp)
    ) {

        Row(
            modifier =
                Modifier.fillMaxWidth(),
            horizontalArrangement =
                Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = if (state.isEditMode) "Edit Challan" else "New Challan",
                    style =
                        MaterialTheme
                            .typography
                            .headlineMedium,
                    color = ChallanNavy,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text =
                        if (state.isEditMode) "Update existing physical stock issue"
                        else "Physical stock issue without invoice",
                    color = Color.DarkGray
                )
            }

            OutlinedButton(
                onClick = onBack
            ) {
                Text("Back")
            }
        }

        Card(
            modifier =
                Modifier.fillMaxWidth(),
            colors =
                CardDefaults.cardColors(
                    containerColor =
                        ChallanSoftBlue
                ),
            shape =
                RoundedCornerShape(18.dp)
        ) {

            Column(
                modifier =
                    Modifier.padding(16.dp),
                verticalArrangement =
                    Arrangement.spacedBy(12.dp)
            ) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "Challan Details",
                        fontWeight = FontWeight.Bold,
                        color = ChallanNavy
                    )

                    Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        modifier = Modifier.clickable { viewModel.updateAsLibrary(!state.asLibrary) }
                    ) {
                        Checkbox(
                            checked = state.asLibrary,
                            onCheckedChange = { viewModel.updateAsLibrary(it) }
                        )

                        Text(
                            text = "AS LIBRARY",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFC62828)
                        )
                    }
                }

                PartySearchField(
                    label = "Customer / Hospital *",
                    selectedParty = state.selectedCustomer,
                    allParties = state.customers,
                    onPartySelected = { viewModel.selectCustomer(it) },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier =
                        Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(12.dp)
                ) {

                    OutlinedTextField(
                        value = if (state.challanNumber.isNotBlank()) "Auto-generated | ${state.challanNumber}" else "Auto-generated",
                        onValueChange = {},
                        readOnly = true,
                        label = {
                            Text("Challan No. *")
                        },
                        modifier =
                            Modifier.weight(1f),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value =
                            state.challanDate,
                        onValueChange = {},
                        readOnly = true,
                        label = {
                            Text("Challan Date *")
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    datePicker.show()
                                }
                            ) {
                                Text(
                                    text = "📅"
                                )
                            }
                        },
                        modifier =
                            Modifier.weight(1f),
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value =
                        state.remarks,
                    onValueChange =
                        viewModel::updateRemarks,
                    label = {
                        Text("Remarks")
                    },
                    modifier =
                        Modifier.fillMaxWidth()
                )
            }
        }

        Card(
            modifier =
                Modifier.fillMaxWidth(),
            colors =
                CardDefaults.cardColors(
                    containerColor =
                        ChallanSoftGreen
                ),
            shape =
                RoundedCornerShape(18.dp)
        ) {

            Column(
                modifier =
                    Modifier.padding(16.dp),
                verticalArrangement =
                    Arrangement.spacedBy(12.dp)
            ) {

                Text(
                    text = "Add Physical Stock",
                    fontWeight = FontWeight.Bold,
                    color = ChallanNavy
                )

                Row(
                    modifier =
                        Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    OutlinedTextField(
                        value =
                            state.serialQuery,
                        onValueChange =
                            viewModel::updateSerialQuery,
                        label = {
                            Text(
                                "Serial / Unique ID"
                            )
                        },
                        modifier =
                            Modifier.weight(1.2f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { viewModel.searchSerial() })
                    )

                    Button(
                        onClick =
                        viewModel::searchSerial,
                        enabled =
                        !state.isSearchingSerial,
                        modifier = Modifier.height(52.dp),
                        colors =
                        ButtonDefaults.buttonColors(
                            containerColor =
                            ChallanNavy
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (state.isSearchingSerial) "..." else "FIND", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Text("or", fontSize = 11.sp, color = Color.Gray)

                    ChallanProductDropdown(
                        selected = state.selectedProduct,
                        products = state.products,
                        onSelected = { viewModel.selectProduct(it) },
                        modifier = Modifier.weight(1.5f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isManual = state.selectedProduct != null && !state.isSerialApplicable

                    if (isManual) {
                        OutlinedTextField(
                            value = state.manualQuantity,
                            onValueChange = viewModel::updateManualQuantity,
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.5f),
                            singleLine = true
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(0.5f))
                    }

                    OutlinedTextField(
                        value =
                            state.rate,
                        onValueChange =
                            viewModel::updateRate,
                        label = {
                            Text("Rate")
                        },
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType =
                                    KeyboardType.Decimal
                            ),
                        modifier =
                            Modifier.weight(0.75f),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value =
                            state.gstPercent,
                        onValueChange =
                            viewModel::updateGstPercent,
                        label = {
                            Text("GST %")
                        },
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType =
                                    KeyboardType.Decimal
                            ),
                        modifier =
                            Modifier.weight(0.65f),
                        singleLine = true
                    )

                    if (isManual) {
                        Button(
                            onClick = viewModel::addCurrentItem,
                            modifier = Modifier.height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ChallanNavy),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("ADD", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Box(modifier = Modifier.weight(0.6f)) // Match ADD button area
                    }
                }

                if (state.selectedProduct != null && state.isSerialApplicable) {
                    Text(
                        "Serialized product selected. Enter serial above to add.",
                        fontSize = 11.sp,
                        color = Color.DarkGray,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }

                if (
                    state.serialMatches.isNotEmpty()
                ) {

                    Text(
                        text =
                            "Multiple serials matched. Select the correct physical unit:",
                        fontWeight =
                            FontWeight.SemiBold
                    )

                    state.serialMatches
                        .forEach { unit ->

                            Card(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel
                                                .chooseSerialMatch(
                                                    unit
                                                )
                                        }
                            ) {

                                Text(
                                    text =
                                        "${unit.serialNumber}   |   ${unit.power}   |   Batch ${unit.batchNumber}",
                                    modifier =
                                        Modifier.padding(12.dp)
                                )
                            }
                        }
                }
            }
        }

        Text(
            text =
                "Selected Items (${state.items.size})",
            fontWeight = FontWeight.Bold,
            color = ChallanNavy
        )

        state.items
            .forEachIndexed { index, item ->

                Card(
                    modifier =
                        Modifier.fillMaxWidth(),
                    shape =
                        RoundedCornerShape(14.dp)
                ) {

                    Column(
                        modifier =
                            Modifier.padding(14.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(4.dp)
                    ) {

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text =
                                    "${index + 1}. ${item.productName}",
                                fontWeight =
                                    FontWeight.Bold,
                                color = ChallanNavy,
                                modifier = Modifier.weight(1f)
                            )

                            val itemAmount = item.quantity * item.rate * (1 + item.gstPercent / 100.0)
                            Text(
                                text = "₹${String.format(Locale.US, "%.2f", itemAmount)}",
                                fontWeight = FontWeight.Bold,
                                color = ChallanNavy
                            )
                        }

                        if (item.isSerialApplicable) {
                            Text(
                                "Serial: ${item.serialNumber}"
                            )
                        } else {
                            Text(
                                "Quantity: ${item.quantity}"
                            )
                        }

                        Text(
                            "Power: ${item.power.ifBlank { "NA" }}   •   Batch: ${item.batchNumber.ifBlank { "-" }}"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.isEditingRate) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = item.tempRate,
                                        onValueChange = { viewModel.updateItemTempRate(item.localId, it) },
                                        label = { Text("New Rate") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(130.dp),
                                        singleLine = true
                                    )
                                    Button(
                                        onClick = { viewModel.saveItemRate(item.localId) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ChallanNavy),
                                        modifier = Modifier.height(40.dp)
                                    ) {
                                        Text("Save", fontSize = 11.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.cancelEditingRate(item.localId) },
                                        modifier = Modifier.height(40.dp)
                                    ) {
                                        Text("Cancel", fontSize = 11.sp)
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        "Rate: ₹${String.format(Locale.US, "%.2f", item.rate)}   •   GST: ${item.gstPercent}%"
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.startEditingRate(item.localId) },
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("Edit Rate", fontSize = 10.sp)
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.removeItem(
                                        item.localId
                                    )
                                },
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Remove", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

        if (state.items.isNotEmpty()) {
            val totalQty = state.items.sumOf { it.quantity }
            val subTotal = state.items.sumOf { it.quantity * it.rate * (1 + it.gstPercent / 100.0) }
            val grandTotal = round(subTotal)

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = ChallanSoftBlue),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Items: ${state.items.size}   |   Total Qty: $totalQty", fontWeight = FontWeight.SemiBold, color = ChallanNavy)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal / Total:", fontWeight = FontWeight.Bold, color = ChallanNavy)
                        Text("₹${String.format(Locale.US, "%.2f", grandTotal)}", fontWeight = FontWeight.Bold, color = ChallanNavy, fontSize = 15.sp)
                    }
                }
            }
        }

        state.errorMessage
            ?.let { message ->

                Text(
                    text = message,
                    color =
                        MaterialTheme
                            .colorScheme
                            .error,
                    fontWeight =
                        FontWeight.SemiBold
                )
            }

        state.successMessage
            ?.let { message ->

                Text(
                    text = message,
                    color = Color(0xFF1B5E20),
                    fontWeight =
                        FontWeight.Bold
                )
            }

        Spacer(
            modifier =
                Modifier.height(4.dp)
        )

        Button(
            onClick =
                viewModel::saveChallan,
            enabled =
                !state.isSaving,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor =
                        ChallanGold,
                    contentColor =
                        ChallanNavy
                ),
            modifier =
                Modifier.fillMaxWidth()
        ) {

            Text(
                text =
                    when {
                        state.isSaving -> "SAVING..."
                        state.isEditMode -> "UPDATE CHALLAN"
                        else -> "SAVE CHALLAN"
                    },
                fontWeight =
                    FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ChallanProductDropdown(
    selected: ProductMaster?,
    products: List<ProductMaster>,
    onSelected: (ProductMaster) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(9.dp)
        ) {
            Text(selected?.productName ?: "Select Product", modifier = Modifier.weight(1f), maxLines = 1, fontSize = 12.sp)
            Text("▼", fontSize = 10.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            products.forEach { product ->
                DropdownMenuItem(
                    text = { Text(product.productName) },
                    onClick = {
                        onSelected(product)
                        expanded = false
                    }
                )
            }
        }
    }
}
