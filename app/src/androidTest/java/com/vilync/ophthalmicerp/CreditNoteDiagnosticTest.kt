package com.vilync.ophthalmicerp

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vilync.ophthalmicerp.data.database.DatabaseProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CreditNoteDiagnosticTest {

    @Test
    fun diagnoseCreditNoteStockReturn() {
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val database = DatabaseProvider.getDatabase(context)
            val creditNoteDao = database.salesCreditNoteDao()
            val inventoryDao = database.inventoryDao()
            val movementDao = database.stockMovementDao()

            val targetNumber = "VMCN/2627/0007"
            Log.i("CreditNoteDiag", "=== START DIAGNOSTIC FOR CREDIT NOTE: $targetNumber ===")

            val allCNs = creditNoteDao.searchCreditNotes(targetNumber)
            val cn = allCNs.find { it.creditNoteNumber.equals(targetNumber, true) }

            if (cn == null) {
                Log.e("CreditNoteDiag", "Credit Note $targetNumber NOT FOUND in database.")
                return@runBlocking
            }

            Log.i("CreditNoteDiag", "Found Credit Note ID: ${cn.id}")
            Log.i("CreditNoteDiag", "Status: ${cn.status}")
            Log.i("CreditNoteDiag", "Type: ${cn.creditNoteType}")
            Log.i("CreditNoteDiag", "Original Invoice Number: ${cn.originalInvoiceNumber} (ID: ${cn.originalSaleId})")
            Log.i("CreditNoteDiag", "Posting / Issue Date: ${cn.creditNoteDate}")

            val items = creditNoteDao.getItemsByCreditNoteId(cn.id)
            val lenses = creditNoteDao.getLensesByCreditNoteId(cn.id)

            Log.i("CreditNoteDiag", "--- Items & Lenses (${lenses.size} lenses found) ---")

            if (lenses.isEmpty()) {
                Log.w("CreditNoteDiag", "No physical lenses attached to this Credit Note (may be FINANCIAL_ADJUSTMENT).")
            }

            lenses.forEach { lens ->
                val item = items.find { it.id == lens.creditNoteItemId }
                val productName = item?.productName ?: "Unknown"
                val power = lens.power.ifBlank { item?.power ?: "" }
                val serial = lens.serialNumber
                val returnToStock = lens.returnToStock

                Log.i("CreditNoteDiag", "Product: $productName | Power: $power | Serial: $serial | returnToStock: $returnToStock")

                val unit = inventoryDao.getById(lens.inventoryUnitId)
                if (unit != null) {
                    Log.i("CreditNoteDiag", "  -> Inventory Unit ID: ${unit.id} | Current Status: ${unit.status} | Serial in DB: ${unit.serialNumber}")
                } else {
                    Log.e("CreditNoteDiag", "  -> Inventory Unit ID ${lens.inventoryUnitId} NOT FOUND in inventory_units table!")
                }

                val movements = movementDao.getMovementHistoryByUnit(lens.inventoryUnitId).first()
                val salesReturnMovements = movements.filter { it.movementType.equals("SALES_RETURN", true) && it.referenceNumber.equals(targetNumber, true) }

                if (salesReturnMovements.isNotEmpty()) {
                    salesReturnMovements.forEach { m ->
                        Log.i("CreditNoteDiag", "  -> SALES_RETURN Movement Found: ID=${m.id}, Type=${m.movementType}, From=${m.fromStatus}, To=${m.toStatus}, Ref=${m.referenceNumber}, Date=${m.movementDate}")
                    }
                } else {
                    Log.w("CreditNoteDiag", "  -> NO matching SALES_RETURN movement found for reference $targetNumber and unit ID ${lens.inventoryUnitId}.")
                }

                val isInStock = unit != null && unit.status.equals("IN_STOCK", true)
                Log.i("CreditNoteDiag", "  -> Included in Stock Register (IN_STOCK): $isInStock")

                val totalSalesReturnForUnit = movements.count { it.movementType.equals("SALES_RETURN", true) }
                if (totalSalesReturnForUnit == 0 && returnToStock) {
                    Log.e("CreditNoteDiag", "  -> ANOMALY: returnToStock=true but 0 SALES_RETURN movements recorded!")
                } else if (totalSalesReturnForUnit > 1) {
                    Log.e("CreditNoteDiag", "  -> ANOMALY: Multiple ($totalSalesReturnForUnit) SALES_RETURN movements recorded for unit!")
                } else {
                    Log.i("CreditNoteDiag", "  -> Movement record count normal ($totalSalesReturnForUnit).")
                }

                val conclusion = when {
                    !returnToStock -> "N/A (returnToStock = false / Financial)"
                    unit != null && unit.status.equals("IN_STOCK", true) && salesReturnMovements.isNotEmpty() && totalSalesReturnForUnit == 1 -> "VERIFIED"
                    unit != null && unit.status.equals("SOLD", true) -> "NOT RESTORED"
                    else -> "INCONCLUSIVE"
                }
                Log.i("CreditNoteDiag", "  => UNIT CONCLUSION FOR SERIAL '$serial': $conclusion")
            }

            Log.i("CreditNoteDiag", "=== END DIAGNOSTIC ===")
        }
    }
}
