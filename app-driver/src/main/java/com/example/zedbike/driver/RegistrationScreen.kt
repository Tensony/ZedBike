@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.zedbike.driver

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.zedbike.core.ui.theme.ZedGreen
import com.example.zedbike.core.ui.theme.ZedCopper

@Composable
fun RegistrationScreen(viewModel: AuthViewModel) {
    var fullName by remember { mutableStateOf("") }
    var nrcNumber by remember { mutableStateOf("") }
    var bikeDetails by remember { mutableStateOf("") }
    var licenseUri by remember { mutableStateOf<Uri?>(null) }
    var insuranceUri by remember { mutableStateOf<Uri?>(null) }

    val licenseLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { licenseUri = it }
    val insuranceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { insuranceUri = it }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Driver Application", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.White)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Personal Information", modifier = Modifier.align(Alignment.Start), color = Color.Gray, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Full Name") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = nrcNumber,
                onValueChange = { nrcNumber = it },
                label = { Text("NRC Number (e.g. 123456/11/1)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(32.dp))
            Text("Vehicle Information", modifier = Modifier.align(Alignment.Start), color = Color.Gray, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = bikeDetails,
                onValueChange = { bikeDetails = it },
                label = { Text("Bike Model & Plate Number") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(32.dp))
            Text("Documents (PDF or Image)", modifier = Modifier.align(Alignment.Start), color = Color.Gray, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(12.dp))

            DocumentPickerRow("Driver's License", licenseUri != null) { licenseLauncher.launch("*/*") }
            Spacer(modifier = Modifier.height(12.dp))
            DocumentPickerRow("Bike Insurance", insuranceUri != null) { insuranceLauncher.launch("*/*") }

            Spacer(modifier = Modifier.height(40.dp))

            Button(
                onClick = {
                    viewModel.submitApplication(
                        DriverApplication(fullName, nrcNumber, bikeDetails, licenseUri, insuranceUri)
                    )
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ZedGreen),
                enabled = fullName.isNotBlank() && nrcNumber.isNotBlank() && licenseUri != null
            ) {
                Text("Submit Application", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
    }
}

@Composable
fun DocumentPickerRow(label: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) ZedGreen.copy(0.05f) else Color(0xFFF8F8F8))
            .border(1.dp, if (isSelected) ZedGreen else Color.LightGray, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (isSelected) Icons.Default.CheckCircle else Icons.Default.UploadFile, null, tint = if (isSelected) ZedGreen else Color.Gray)
        Spacer(modifier = Modifier.width(16.dp))
        Text(label, modifier = Modifier.weight(1f), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
        if (isSelected) Text("Attached", color = ZedGreen, fontSize = 12.sp)
    }
}

@Composable
fun ReviewPendingScreen(onCheckStatus: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.PendingActions, null, modifier = Modifier.size(80.dp), tint = ZedCopper)
        Spacer(modifier = Modifier.height(24.dp))
        Text("Application Under Review", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            "We have received your documents. Our team in Ndola will review your application within 24 hours.",
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            color = Color.Gray,
            modifier = Modifier.padding(top = 12.dp)
        )
        Spacer(modifier = Modifier.height(40.dp))
        Button(
            onClick = onCheckStatus,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ZedGreen)
        ) {
            Text("Refresh Status")
        }
    }
}
