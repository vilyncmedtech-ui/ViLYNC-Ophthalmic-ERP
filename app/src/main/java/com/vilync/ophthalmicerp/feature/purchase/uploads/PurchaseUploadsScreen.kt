package com.vilync.ophthalmicerp.feature.purchase.uploads

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vilync.ophthalmicerp.core.util.ShareUtils
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter

@Composable
fun PurchaseUploadsScreen(
    viewModel: PurchaseUploadsViewModel,
    onBack: () -> Unit,
    onDashboard: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.processExcelFile(context, uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F9FD))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = {
                if (uiState.importSuccess || uiState.previewState != null) {
                    viewModel.clearSuccess()
                } else {
                    onBack()
                }
            }) {
                Text("← Back")
            }
            Text("Purchase Uploads", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14233C))
            OutlinedButton(onClick = onDashboard) {
                Text("⌂ Dashboard")
            }
        }

        if (uiState.importSuccess) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("✅ IMPORT SUCCESSFUL", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(uiState.importSummary, fontSize = 16.sp, color = Color.Black)
                }
            }
        } else if (uiState.previewState != null) {
            val preview = uiState.previewState!!
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text("Import Preview", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SummaryBox("Invoices Found", preview.invoicesFound.toString(), Color(0xFFE4EEFF))
                        SummaryBox("Purchase Lines", preview.purchaseLines.toString(), Color(0xFFF3E5F5))
                        SummaryBox("Serialized IOLs", preview.serializedUnits.toString(), Color(0xFFE8F5E9))
                        SummaryBox("Non-Serialized", preview.nonSerializedUnits.toString(), Color(0xFFFFFDE7))
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Validation Result:", fontWeight = FontWeight.Bold)
                    Text("${preview.validInvoices} Valid Invoices", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                    Text("${preview.errorInvoices} Invoices with Errors", color = Color(0xFFC62828), fontWeight = FontWeight.Bold)
                    
                    if (preview.errors.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Errors:", fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                        LazyColumn(modifier = Modifier.weight(1f).background(Color(0xFFFFEBEE)).padding(8.dp)) {
                            items(preview.errors) { error ->
                                Text("• $error", color = Color(0xFFC62828), fontSize = 13.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = viewModel::confirmImport,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14233C)),
                        enabled = preview.validInvoices > 0 && !uiState.isImporting
                    ) {
                        if (uiState.isImporting) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Text("CONFIRM IMPORT", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Text("Bulk Purchase Import via CSV", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    
                    Text("1. Download the predefined CSV Template.\n2. Fill the Purchase details and serialized dispatch data on your PC.\n3. Save and upload the file here.", color = Color.DarkGray)
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(
                            onClick = {
                                try {
                                    val exportDir = File(context.cacheDir, "exports")
                                    if (!exportDir.exists()) exportDir.mkdirs()
                                    val file = File(exportDir, "ViLYNC_Purchase_Import_Template.csv")
                                    OutputStreamWriter(FileOutputStream(file), Charsets.UTF_8).use { w ->
                                        w.write("Invoice No,Invoice Date,Supplier,Product Name,Model No,HSN,Qty,Purchase,Discount %,GST %,Serial No,Power,EXP Date\n")
                                        w.write("\"LMDPL/2627/359\",\"21-09-2026\",\"Lifeline Medical devices Pvt. Ltd.\",\"Spirant EDOF\",\"VVB180CLA\",\"902190\",\"2\",\"1800\",\"0\",\"5\",\"08904418105109LMDE250973\",\"21.5\",\"2029-01\"\n")
                                        w.write("\"LMDPL/2627/359\",\"21-09-2026\",\"Lifeline Medical devices Pvt. Ltd.\",\"Spirant EDOF\",\"VVB180CLA\",\"902190\",\"2\",\"1800\",\"0\",\"5\",\"08904418105109LMDE250974\",\"22\",\"2029-02\"\n")
                                        w.write("\"INV-002\",\"21-09-2026\",\"Zeiss\",\"Surgical Blade\",\"\",\"901890\",\"50\",\"45\",\"10\",\"12\",\"\",\"\",\"\"\n")
                                    }
                                    ShareUtils.shareFile(context, file, "text/csv", "Share Template")
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Failed to create template: ${e.message}", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.weight(1f).height(64.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF345FA8))
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("DOWNLOAD CSV TEMPLATE")
                        }

                        Button(
                            onClick = { filePickerLauncher.launch(arrayOf("text/comma-separated-values", "text/csv")) },
                            modifier = Modifier.weight(1f).height(64.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14945A))
                        ) {
                            if (uiState.isUploading) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                            } else {
                                Icon(Icons.Default.Upload, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("UPLOAD CSV")
                            }
                        }
                    }
                    
                    if (uiState.errorMessage != null) {
                        Text(uiState.errorMessage!!, color = Color.Red, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryBox(title: String, value: String, bgColor: Color) {
    Card(
        modifier = Modifier.width(120.dp).height(80.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 12.sp, color = Color.DarkGray)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        }
    }
}
