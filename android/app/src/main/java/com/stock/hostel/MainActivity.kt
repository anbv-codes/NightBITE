package com.stock.hostel

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val supabase = SupabaseClient(applicationContext)
        setContent {
            MaterialTheme {
                var signedIn by remember { mutableStateOf(supabase.isSignedIn) }
                if (!signedIn) {
                    LoginScreen(
                        supabase = supabase,
                        onSignedIn = { signedIn = true }
                    )
                } else {
                    StockScreen(
                        supabase = supabase,
                        onSignOut = {
                            supabase.signOut()
                            signedIn = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LoginScreen(
    supabase: SupabaseClient,
    onSignedIn: () -> Unit
) {
    var email by remember { mutableStateOf(supabase.userEmail.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Hostel Stock Admin", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Sign in with the Supabase user you created.", style = MaterialTheme.typography.bodyMedium)

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            errorMsg?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        errorMsg = null
                        supabase.signIn(email, password)
                            .onSuccess { onSignedIn() }
                            .onFailure { errorMsg = it.message }
                        loading = false
                    }
                },
                enabled = !loading && email.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                } else {
                    Text("Sign In")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockScreen(
    supabase: SupabaseClient,
    onSignOut: () -> Unit
) {
    var snacks by remember { mutableStateOf<List<Snack>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var editingSnack by remember { mutableStateOf<Snack?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
            supabase.fetchSnacks()
                .onSuccess { snacks = it }
                .onFailure { snackbarHostState.showSnackbar(it.message ?: "Error loading snacks") }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    val categories = remember(snacks) {
        listOf("All") + snacks.map { it.category }.distinct().sorted()
    }

    val filtered = remember(snacks, search, selectedCategory) {
        val q = search.trim().lowercase()
        snacks.filter { s ->
            val catOk = selectedCategory == "All" || s.category == selectedCategory
            val textOk = q.isEmpty() || s.name.lowercase().contains(q) || s.category.lowercase().contains(q)
            catOk && textOk
        }
    }

    val totalUnits = snacks.sumOf { it.quantity }
    val totalStockValue = snacks.sumOf { it.quantity * it.sellPrice }
    val totalPotentialProfit = snacks.sumOf { it.quantity * it.profitPerUnit }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hostel Stock") },
                actions = {
                    TextButton(onClick = { reload() }) { Text("Refresh") }
                    TextButton(onClick = onSignOut) { Text("Sign Out") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Text("+", style = MaterialTheme.typography.headlineSmall)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            SummaryCard(totalUnits, totalStockValue, totalPotentialProfit)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search snacks...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { cat ->
                    FilterChip(
                        selected = cat == selectedCategory,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (loading && snacks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { snack ->
                        SnackCard(
                            snack = snack,
                            onDelta = { delta ->
                                val nextQty = (snack.quantity + delta).coerceAtLeast(0)
                                val updated = snack.copy(quantity = nextQty)
                                snacks = snacks.map { if (it.id == snack.id) updated else it }
                                scope.launch {
                                    supabase.updateSnack(updated).onSuccess {
                                        if (delta < 0) {
                                            supabase.recordSale(snack, -delta)
                                        }
                                    }.onFailure {
                                        snackbarHostState.showSnackbar(it.message ?: "Update failed")
                                        reload()
                                    }
                                }
                            },
                            onEdit = { editingSnack = snack },
                            onDelete = {
                                scope.launch {
                                    supabase.deleteSnack(snack.id)
                                        .onSuccess { snacks = snacks.filterNot { it.id == snack.id } }
                                        .onFailure { snackbarHostState.showSnackbar(it.message ?: "Delete failed") }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        SnackFormDialog(
            initial = null,
            supabase = supabase,
            onDismiss = { showAddDialog = false },
            onSave = { newSnack ->
                showAddDialog = false
                scope.launch {
                    supabase.addSnack(newSnack)
                        .onSuccess { reload() }
                        .onFailure { snackbarHostState.showSnackbar(it.message ?: "Add failed") }
                }
            }
        )
    }

    editingSnack?.let { target ->
        SnackFormDialog(
            initial = target,
            supabase = supabase,
            onDismiss = { editingSnack = null },
            onSave = { updated ->
                editingSnack = null
                scope.launch {
                    supabase.updateSnack(updated)
                        .onSuccess { reload() }
                        .onFailure { snackbarHostState.showSnackbar(it.message ?: "Save failed") }
                }
            }
        )
    }
}

@Composable
private fun SummaryCard(units: Int, value: Double, profit: Double) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Units Left", style = MaterialTheme.typography.labelMedium)
                Text("$units", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Column {
                Text("Stock Value", style = MaterialTheme.typography.labelMedium)
                Text("₹${value.toInt()}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Column {
                Text("Est. Profit", style = MaterialTheme.typography.labelMedium)
                Text("₹${profit.toInt()}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SnackCard(
    snack: Snack,
    onDelta: (Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(snack.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${snack.category} • Buy ₹${snack.buyPrice.toInt()} • Sell ₹${snack.sellPrice.toInt()} (MRP ₹${snack.mrp.toInt()})",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    "${snack.quantity} left",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (snack.quantity <= 2) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onDelta(-1) }, enabled = snack.quantity > 0) {
                        Text("-1 Sold")
                    }
                    OutlinedButton(onClick = { onDelta(1) }) {
                        Text("+1")
                    }
                }
                Row {
                    TextButton(onClick = onEdit) { Text("Edit") }
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun SnackFormDialog(
    initial: Snack?,
    supabase: SupabaseClient,
    onDismiss: () -> Unit,
    onSave: (Snack) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "Snacks") }
    var quantity by remember { mutableStateOf(initial?.quantity?.toString() ?: "1") }
    var buyPrice by remember { mutableStateOf(initial?.buyPrice?.toString() ?: "") }
    var sellPrice by remember { mutableStateOf(initial?.sellPrice?.toString() ?: "") }
    var mrp by remember { mutableStateOf(initial?.mrp?.toString() ?: "") }
    var imageUrl by remember { mutableStateOf(initial?.imageUrl.orEmpty()) }
    var photoStatus by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                photoStatus = "Uploading..."
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null) {
                    photoStatus = "Could not read file"
                    return@launch
                }
                supabase.uploadSnackImage(bytes, mime)
                    .onSuccess {
                        imageUrl = it
                        photoStatus = "Uploaded!"
                    }
                    .onFailure { photoStatus = it.message }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Snack" else "Edit Snack") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyPrice,
                        onValueChange = { buyPrice = it },
                        label = { Text("Buy ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellPrice,
                        onValueChange = { sellPrice = it },
                        label = { Text("Sell ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mrp,
                        onValueChange = { mrp = it },
                        label = { Text("MRP ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = { imageUrl = it },
                    label = { Text("Image URL (optional)") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (name.isNotBlank()) {
                                scope.launch {
                                    photoStatus = "Searching..."
                                    supabase.searchOpenFoodFactsImage(name)
                                        .onSuccess { found ->
                                            if (found != null) {
                                                imageUrl = found
                                                photoStatus = "Photo found!"
                                            } else {
                                                photoStatus = "No photo found"
                                            }
                                        }
                                        .onFailure { photoStatus = it.message }
                                }
                            }
                        },
                        enabled = name.isNotBlank()
                    ) { Text("Find Photo") }
                    OutlinedButton(onClick = { picker.launch("image/*") }) { Text("Upload") }
                }
                photoStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sell = sellPrice.toDoubleOrNull() ?: 0.0
                    onSave(
                        Snack(
                            id = initial?.id ?: 0L,
                            name = name,
                            category = category,
                            quantity = quantity.toIntOrNull() ?: 0,
                            buyPrice = buyPrice.toDoubleOrNull() ?: 0.0,
                            sellPrice = sell,
                            mrp = mrp.toDoubleOrNull() ?: sell,
                            imageUrl = imageUrl.trim().ifEmpty { null }
                        )
                    )
                },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
