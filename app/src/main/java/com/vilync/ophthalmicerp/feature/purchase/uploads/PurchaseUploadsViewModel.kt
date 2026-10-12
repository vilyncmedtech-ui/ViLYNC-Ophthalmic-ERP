package com.vilync.ophthalmicerp.feature.purchase.uploads

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vilync.ophthalmicerp.core.financialyear.FinancialYearManager
import com.vilync.ophthalmicerp.data.entity.PurchaseEntity
import com.vilync.ophthalmicerp.data.entity.PurchaseItemEntity
import com.vilync.ophthalmicerp.data.entity.PurchaseLensEntity
import com.vilync.ophthalmicerp.data.repository.PurchaseRepository
import com.vilync.ophthalmicerp.feature.master.party.data.PartyRepository
import com.vilync.ophthalmicerp.feature.master.party.model.PartyType
import com.vilync.ophthalmicerp.feature.master.product.data.ProductMasterRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PurchaseUploadsUiState(
    val isUploading: Boolean = false,
    val previewState: UploadPreviewState? = null,
    val isImporting: Boolean = false,
    val importSuccess: Boolean = false,
    val importSummary: String = "",
    val errorMessage: String? = null
)

class PurchaseUploadsViewModel(
    private val purchaseRepository: PurchaseRepository,
    private val partyRepository: PartyRepository,
    private val productRepository: ProductMasterRepository,
    private val currentFinancialYear: Int
) : ViewModel() {

    private val _uiState = MutableStateFlow(PurchaseUploadsUiState())
    val uiState: StateFlow<PurchaseUploadsUiState> = _uiState.asStateFlow()

    private val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearSuccess() {
        _uiState.update { it.copy(importSuccess = false, importSummary = "", previewState = null) }
    }

    fun resetPreview() {
        _uiState.update { it.copy(previewState = null, errorMessage = null) }
    }

    fun processExcelFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, errorMessage = null, previewState = null) }
            try {
                // Auto-cleanup any orphaned inventory left over from faulty legacy deletions
                purchaseRepository.cleanupOrphanedPurchaseInventory()

                val rows = withContext(Dispatchers.IO) {
                    parseCsv(context, uri)
                }

                if (rows.isEmpty()) {
                    throw Exception("The uploaded file is empty or missing required columns.")
                }

                val preview = validateAndGroupRows(rows)
                _uiState.update { it.copy(isUploading = false, previewState = preview) }

            } catch (e: Exception) {
                _uiState.update { it.copy(isUploading = false, errorMessage = e.message ?: "Failed to process file") }
            }
        }
    }

    private suspend fun validateAndGroupRows(rows: List<ParsedPurchaseRow>): UploadPreviewState {
        val errors = mutableListOf<String>()
        val validatedGroups = mutableListOf<ValidatedPurchaseGroup>()

        // 1. Fetch Masters
        val allParties = partyRepository.getAllActiveParties().first()
        val suppliers = allParties.filter { it.partyType == PartyType.VENDOR || it.partyType == PartyType.BOTH }
        val allProducts = productRepository.getAllActiveProducts().first()
        
        // 2. Group by Invoice No
        val invoiceGroups = rows.groupBy { it.invoiceNo }

        var totalPurchaseLines = 0
        var totalSerialized = 0
        var totalNonSerialized = 0
        var validInvoicesCount = 0
        var errorInvoicesCount = 0

        val existingDbInvoicesCache = mutableSetOf<String>() // supplierId + invoiceNo

        for ((invoiceNo, invRows) in invoiceGroups) {
            val invoiceErrors = mutableListOf<String>()
            
            // Header level validation
            val firstRow = invRows.first()
            val supplierName = firstRow.supplier.trim()
            val invoiceDate = firstRow.invoiceDate.trim()
            
            if (supplierName.isEmpty()) invoiceErrors.add("Invoice $invoiceNo: Supplier is empty.")
            
            val supplier = suppliers.find { it.partyName.equals(supplierName, ignoreCase = true) }
            if (supplier == null && supplierName.isNotEmpty()) {
                invoiceErrors.add("Invoice $invoiceNo: Supplier '$supplierName' not found in Supplier Master.")
            }

            // Date validation
            val fyStart = if (invoiceDate.isNotBlank()) {
                try {
                    val d = sdf.parse(invoiceDate)
                    val cal = Calendar.getInstance()
                    cal.time = d!!
                    val year = cal.get(Calendar.YEAR)
                    val month = cal.get(Calendar.MONTH) // 0-indexed, April = 3
                    if (month >= Calendar.APRIL) year else year - 1
                } catch (e: Exception) {
                    invoiceErrors.add("Invoice $invoiceNo: Invalid Invoice Date '$invoiceDate'. Expected dd-MM-yyyy.")
                    currentFinancialYear
                }
            } else {
                invoiceErrors.add("Invoice $invoiceNo: Invoice Date is required.")
                currentFinancialYear
            }

            // DB Duplicate check
            if (supplier != null && invoiceNo.isNotBlank()) {
                val isDuplicate = purchaseRepository.purchaseInvoiceExists(supplier.id, invoiceNo)
                if (isDuplicate) {
                    invoiceErrors.add("Invoice $invoiceNo: Duplicate Invoice No. already exists for supplier '${supplier.partyName}'.")
                }
            }

            // Line items validation
            val itemEntities = mutableListOf<Pair<PurchaseItemEntity, List<PurchaseLensEntity>>>()
            var invoiceGross = 0.0
            var invoiceDiscount = 0.0
            var invoiceTaxable = 0.0
            var invoiceGst = 0.0

            // Group lines by Product + Model No + HSN + Power + Purchase + Discount + GST to form PurchaseItemEntity
            val itemGroups = invRows.groupBy { "${it.productName}_${it.modelNo}_${it.hsn}_${it.power}_${it.purchase}_${it.discountPercent}_${it.gstPercent}" }
            
            for ((_, lines) in itemGroups) {
                val repLine = lines.first()
                val productName = repLine.productName.trim()
                
                // 1. Resolve Product
                // First try by Name
                var product = allProducts.find { it.productName.equals(productName, ignoreCase = true) }
                
                // If Name is blank, try to resolve from Serial No Prefix
                if (product == null && productName.isBlank()) {
                    val serialNo = lines.map { it.serialNo.trim() }.find { it.isNotBlank() }
                    if (serialNo != null) {
                        val productsWithPrefix = allProducts.filter { it.serialPrefix.isNotBlank() }
                        val matches = productsWithPrefix.filter { serialNo.contains(it.serialPrefix, ignoreCase = true) }
                        if (matches.size == 1) {
                            product = matches.first()
                        } else if (matches.size > 1) {
                            invoiceErrors.add("Invoice $invoiceNo: Ambiguous prefix in Serial No '$serialNo'. Multiple products match.")
                        }
                    }
                }

                if (product == null) {
                    invoiceErrors.add("Invoice $invoiceNo: Product '$productName' not found in Product Master.")
                    continue
                }

                val isSerialized = product.serialNumberRequired
                
                // Determine declared quantity for this purchase line group
                val sumQty = lines.sumOf { it.qty.toIntOrNull() ?: 0 }
                val firstQty = repLine.qty.toIntOrNull() ?: 0
                val allSameQty = lines.all { (it.qty.toIntOrNull() ?: 0) == firstQty }
                
                val declaredQty = if (isSerialized) {
                    if (sumQty == lines.size) sumQty // Qty = 1 on each row
                    else if (allSameQty) firstQty // Qty = Total on each row
                    else sumQty // Mixed quantities, sum them up
                } else {
                    sumQty
                }
                
                if (declaredQty <= 0) {
                    invoiceErrors.add("Invoice $invoiceNo: Invalid or missing Qty for product '${product.productName}'.")
                    continue
                }

                val rate = repLine.purchase.toDoubleOrNull()
                if (rate == null) {
                    invoiceErrors.add("Invoice $invoiceNo: Purchase Rate is required for product '${product.productName}'.")
                    continue
                }

                val discPct = repLine.discountPercent.toDoubleOrNull() ?: 0.0
                val gstPct = repLine.gstPercent.toDoubleOrNull() ?: 0.0
                
                val grossAmt = rate * declaredQty
                val discAmt = grossAmt * (discPct / 100.0)
                val taxableAmt = grossAmt - discAmt
                val gstAmt = taxableAmt * (gstPct / 100.0)
                val totalAmt = taxableAmt + gstAmt

                invoiceGross += grossAmt
                invoiceDiscount += discAmt
                invoiceTaxable += taxableAmt
                invoiceGst += gstAmt

                // 2. Resolve Unique IDs (for Serialized)
                val lensEntities = mutableListOf<PurchaseLensEntity>()
                if (isSerialized) {
                    // Extract unique IDs
                    for (line in lines) {
                        val serialNo = line.serialNo.trim()
                        if (serialNo.isBlank()) {
                            invoiceErrors.add("Invoice $invoiceNo: Serial No missing for serialized product '${product.productName}'.")
                            continue
                        }
                        
                        val prefixIndex = serialNo.indexOf("LMDE", ignoreCase = true)
                        if (prefixIndex == -1) {
                            invoiceErrors.add("Invoice $invoiceNo: Required prefix 'LMDE' not found in Serial No '$serialNo'.")
                            continue
                        }
                        
                        val uniqueId = serialNo.substring(prefixIndex).uppercase()
                        
                        // Check DB duplicates
                        if (purchaseRepository.purchaseLensSerialExists(uniqueId)) {
                            invoiceErrors.add("Invoice $invoiceNo: Unique ID '$uniqueId' already exists in inventory.")
                        }

                        lensEntities.add(
                            PurchaseLensEntity(
                                purchaseItemId = 0L,
                                serialNumber = uniqueId,
                                expiryDate = formatExpiryDate(line.expDate)
                            )
                        )
                    }

                    // Reconcile Qty
                    if (declaredQty != lensEntities.size) {
                        invoiceErrors.add("Invoice $invoiceNo: Invoice quantity ($declaredQty) does not match IOL dispatch quantity (${lensEntities.size}) for product '${product.productName}'.")
                    }

                    totalSerialized += lensEntities.size
                } else {
                    // Non-serialized
                    totalNonSerialized += declaredQty
                }

                itemEntities.add(
                    Pair(
                        PurchaseItemEntity(
                            purchaseId = 0L,
                            productId = product.id,
                            hsnCode = repLine.hsn.trim().ifBlank { product.hsnCode },
                            power = repLine.power.trim(),
                            quantity = declaredQty,
                            purchaseRate = rate,
                            discountPercent = discPct,
                            grossAmount = grossAmt,
                            discountAmount = discAmt,
                            taxableAmount = taxableAmt,
                            gstPercent = gstPct,
                            gstAmount = gstAmt,
                            lineTotal = totalAmt,
                            batchNumber = ""
                        ),
                        lensEntities
                    )
                )
                totalPurchaseLines++
            }

            if (invoiceErrors.isNotEmpty()) {
                errors.addAll(invoiceErrors)
                errorInvoicesCount++
            } else if (supplier != null && invoiceNo.isNotBlank()) {
                validInvoicesCount++
                
                // Finalize Purchase Entity
                val subTotal = invoiceGross - invoiceDiscount
                val totalAmount = subTotal + invoiceGst
                
                val purchaseEntity = PurchaseEntity(
                    supplierId = supplier.id,
                    supplierName = supplier.partyName,
                    invoiceNumber = invoiceNo,
                    normalizedInvoiceNumber = invoiceNo.trim().uppercase(),
                    invoiceDate = invoiceDate,
                    receivedDate = invoiceDate, // same for import
                    financialYearStart = fyStart,
                    subtotal = subTotal,
                    discountAmount = invoiceDiscount,
                    taxableAmount = invoiceTaxable,
                    cgstAmount = invoiceGst / 2, // Assuming intra-state for simplicity, or handle based on state
                    sgstAmount = invoiceGst / 2,
                    igstAmount = 0.0,
                    grandTotal = totalAmount,
                    status = "POSTED" // Directly posting
                )
                
                validatedGroups.add(ValidatedPurchaseGroup(
                    invoiceNo = invoiceNo,
                    supplierId = supplier.id,
                    supplierName = supplier.partyName,
                    purchaseEntity = purchaseEntity,
                    items = itemEntities,
                    rowNumbers = invRows.map { it.rowNumber }
                ))
            }
        }

        // Intra-file duplicate Unique ID validation
        val allParsedSerials = validatedGroups.flatMap { g -> g.items.flatMap { it.second.mapNotNull { l -> l.serialNumber } } }
        val duplicatesInFile = allParsedSerials.groupingBy { it }.eachCount().filter { it.value > 1 }
        for ((dupSerial, count) in duplicatesInFile) {
            errors.add("Duplicate Unique ID in uploaded file: '$dupSerial' appears $count times.")
            // invalidate affected invoices
            val affectedInvoices = validatedGroups.filter { g -> g.items.any { i -> i.second.any { l -> l.serialNumber == dupSerial } } }
            affectedInvoices.forEach { g ->
                validatedGroups.remove(g)
                if (!errors.contains("Invoice ${g.invoiceNo} invalidated due to duplicate serial.")) {
                    errors.add("Invoice ${g.invoiceNo} invalidated due to duplicate serial.")
                    validInvoicesCount--
                    errorInvoicesCount++
                }
            }
        }

        return UploadPreviewState(
            invoicesFound = invoiceGroups.size,
            purchaseLines = totalPurchaseLines,
            serializedUnits = totalSerialized,
            nonSerializedUnits = totalNonSerialized,
            validInvoices = validInvoicesCount,
            errorInvoices = errorInvoicesCount,
            errors = errors,
            validatedGroups = validatedGroups
        )
    }

    fun confirmImport() {
        val preview = _uiState.value.previewState ?: return
        if (preview.validatedGroups.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No valid invoices to import.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessage = null) }
            try {
                var importedInvoices = 0
                var importedLines = 0
                var importedSerial = 0
                var importedNonSerial = 0

                // Save sequentially inside existing business logic pipeline
                for (group in preview.validatedGroups) {
                    val purchaseId = purchaseRepository.saveCompletePurchase(
                        purchase = group.purchaseEntity,
                        itemsWithLenses = group.items
                    )
                    if (purchaseId > 0) {
                        importedInvoices++
                        importedLines += group.items.size
                        group.items.forEach { (item, lenses) ->
                            if (lenses.isNotEmpty()) {
                                importedSerial += lenses.size
                            } else {
                                importedNonSerial += item.quantity
                            }
                        }
                    }
                }

                val summary = "Invoices Imported: $importedInvoices\n" +
                              "Purchase Lines Imported: $importedLines\n" +
                              "Serialized IOL Units Added: $importedSerial\n" +
                              "Non-Serialized Quantity Added: $importedNonSerial"

                _uiState.update { it.copy(isImporting = false, importSuccess = true, importSummary = summary, previewState = null) }

            } catch (e: Exception) {
                _uiState.update { it.copy(isImporting = false, errorMessage = "Import Failed: ${e.message}") }
            }
        }
    }

    private fun parseCsv(context: Context, uri: Uri): List<ParsedPurchaseRow> {
        val result = mutableListOf<ParsedPurchaseRow>()
        val inputStream = context.contentResolver.openInputStream(uri) ?: throw Exception("Could not open file.")
        BufferedReader(InputStreamReader(inputStream)).use { reader ->
            var line: String?
            var rowNum = 1
            var isHeader = true
            var headerMap = mapOf<String, Int>()
            while (reader.readLine().also { line = it } != null) {
                val strLine = line ?: ""
                if (strLine.isBlank()) continue
                
                val columns = parseCsvLine(strLine)
                if (isHeader) {
                    headerMap = columns.mapIndexed { index, header -> header.lowercase().trim() to index }.toMap()
                    val hasInvoiceCol = headerMap.keys.any { it.contains("invoice no") || it.contains("invoice number") } ||
                                        (columns.isNotEmpty() && columns[0].contains("Invoice No", ignoreCase = true))
                    if (!hasInvoiceCol) {
                        throw Exception("Invalid template format. Header row must contain 'Invoice No'.")
                    }
                    isHeader = false
                    rowNum++
                    continue
                }

                // Minimum columns check
                if (columns.size < 8) continue // Ignore empty or broken lines

                fun getCol(vararg keys: String, defaultIdx: Int): String {
                    for (k in keys) {
                        val idx = headerMap[k]
                        if (idx != null) {
                            val v = columns.getOrNull(idx)?.trim() ?: ""
                            if (v.isNotBlank()) return v
                        }
                    }
                    return columns.getOrNull(defaultIdx)?.trim() ?: ""
                }

                val invoiceNo = getCol("invoice no", "invoice number", defaultIdx = 0)
                if (invoiceNo.isBlank()) continue // Skip completely blank invoice numbers

                result.add(
                    ParsedPurchaseRow(
                        rowNumber = rowNum,
                        invoiceNo = invoiceNo,
                        invoiceDate = getCol("invoice date", "date", defaultIdx = 1),
                        supplier = columns.getOrNull(2)?.trim() ?: "",
                        productName = getCol("product name", "product", defaultIdx = 3),
                        modelNo = columns.getOrNull(4)?.trim() ?: "",
                        hsn = columns.getOrNull(5)?.trim() ?: "",
                        qty = columns.getOrNull(6)?.trim() ?: "",
                        purchase = columns.getOrNull(7)?.trim() ?: "",
                        discountPercent = columns.getOrNull(8)?.trim() ?: "",
                        gstPercent = columns.getOrNull(9)?.trim() ?: "",
                        serialNo = getCol("serial no", "serial number", "material", "unique id", defaultIdx = 10),
                        power = getCol("power", defaultIdx = 11),
                        expDate = getCol("exp date", "expiry", "expiry date", defaultIdx = 12)
                    )
                )
                rowNum++
            }
        }
        return result
    }

    private fun formatExpiryDate(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return ""
        
        // Check for YYYY-MM format
        if (trimmed.matches(Regex("""^\d{4}-\d{2}$"""))) {
            val parts = trimmed.split("-")
            if (parts.size == 2) {
                val year = parts[0]
                val month = parts[1]
                val shortYear = year.takeLast(2)
                return "$month$shortYear"
            }
        }
        
        // Otherwise strip common separators in case they typed MM-YY or MM/YY
        return trimmed.replace("-", "").replace("/", "")
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        var current = StringBuilder()
        var inQuotes = false
        for (char in line) {
            if (char == '\"') {
                inQuotes = !inQuotes
            } else if (char == ',' && !inQuotes) {
                result.add(current.toString().trim())
                current.clear()
            } else {
                current.append(char)
            }
        }
        result.add(current.toString().trim())
        return result
    }
}

class PurchaseUploadsViewModelFactory(
    private val purchaseRepository: PurchaseRepository,
    private val partyRepository: PartyRepository,
    private val productRepository: ProductMasterRepository,
    private val currentFinancialYear: Int
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return PurchaseUploadsViewModel(purchaseRepository, partyRepository, productRepository, currentFinancialYear) as T
    }
}
