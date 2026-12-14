package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.InventoryDistribution
import com.example.data.model.InventoryExtraField
import com.example.data.model.InventoryPayment
import com.example.data.model.InventoryStock
import com.example.data.model.UserProfile
import com.example.domain.inventory.SerialParser
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple

private enum class InventorySection {
    GRID, STOCK, DISTRIBUTE, PAYMENT, REPORT
}

private enum class ReportDrill {
    NONE, TOTAL_STOCK, DISTRIBUTE_VALUE, TOTAL_PAID, TOTAL_DUE
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun InventoryScreen(
    currentUser: UserProfile?,
    teamMembers: List<UserProfile>,
    stockList: List<InventoryStock>,
    distributions: List<InventoryDistribution>,
    payments: List<InventoryPayment>,
    onAddStock: (
        name: String,
        serials: List<String>,
        qty: Int,
        price: Double,
        extraFields: List<InventoryExtraField>,
        onDone: () -> Unit
    ) -> Unit,
    onDistributeStock: (
        stock: InventoryStock,
        recipientUid: String,
        recipientName: String,
        serials: List<String>,
        manualQty: Int,
        extraFields: List<InventoryExtraField>,
        onDone: () -> Unit
    ) -> Unit,
    onRecordPayment: (
        recipientUid: String,
        recipientName: String,
        unpaid: List<InventoryDistribution>,
        amount: Double
    ) -> Unit,
    onDeleteStock: (InventoryStock) -> Unit = {},
    onDeleteDistribution: (InventoryDistribution) -> Unit = {},
    onDeletePayment: (InventoryPayment) -> Unit = {},
    onBack: () -> Unit
) {
    var section by remember { mutableStateOf(InventorySection.GRID) }
    var showAddStockForm by remember { mutableStateOf(false) }
    var showDistributeForm by remember { mutableStateOf(false) }
    var selectedRecipientUidForDist by remember { mutableStateOf<String?>(null) }
    var selectedRecipientUidForPay by remember { mutableStateOf<String?>(null) }
    var reportDrill by remember { mutableStateOf(ReportDrill.NONE) }
    var selectedReportRecipientUid by remember { mutableStateOf<String?>(null) }
    var selectedReportPayerUid by remember { mutableStateOf<String?>(null) }

    var pendingDeleteStock by remember { mutableStateOf<InventoryStock?>(null) }
    var pendingDeleteDistribution by remember { mutableStateOf<InventoryDistribution?>(null) }
    var pendingDeletePayment by remember { mutableStateOf<InventoryPayment?>(null) }

    fun handleBack() {
        when {
            showAddStockForm -> showAddStockForm = false
            showDistributeForm -> showDistributeForm = false
            selectedRecipientUidForDist != null -> selectedRecipientUidForDist = null
            selectedRecipientUidForPay != null -> selectedRecipientUidForPay = null
            selectedReportRecipientUid != null -> selectedReportRecipientUid = null
            selectedReportPayerUid != null -> selectedReportPayerUid = null
            reportDrill != ReportDrill.NONE -> reportDrill = ReportDrill.NONE
            section != InventorySection.GRID -> section = InventorySection.GRID
            else -> onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    pendingDeleteStock?.let { st ->
        val distributedQty = (st.totalQuantity - st.remainingQuantity).coerceAtLeast(0L)
        AlertDialog(
            onDismissRequest = { pendingDeleteStock = null },
            title = { Text("স্টক মুছে ফেলবেন?") },
            text = {
                val msg = if (distributedQty > 0L) {
                    "\"${st.name}\" এর অবশিষ্ট ${BangladeshTime.toBengaliDigits(st.remainingQuantity.toString())} টি স্টক মুছে ফেলা হবে। পূর্বে বিতরণ করা ${BangladeshTime.toBengaliDigits(distributedQty.toString())} টি ফাইল ও হিসাব সম্পূর্ণ অপরিবর্তিত থাকবে।"
                } else {
                    "\"${st.name}\" স্টক তালিকা থেকে মুছে ফেলা হবে।"
                }
                Text(msg)
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteStock(st)
                        pendingDeleteStock = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                    modifier = Modifier.testTag("inv_confirm_delete_stock")
                ) {
                    Text("মুছে ফেলুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteStock = null }) { Text("বাতিল") }
            }
        )
    }

    pendingDeleteDistribution?.let { dist ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDistribution = null },
            title = { Text("বিতরণ মুছে ফেলবেন?") },
            text = {
                Text("\"${dist.itemName}\" (${BangladeshTime.toBengaliDigits(dist.quantity.toString())} টি) এবং এর সাথে সম্পর্কিত পেমেন্ট হিসাব সম্পূর্ণ মুছে ফেলা হবে।")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDistribution(dist)
                        pendingDeleteDistribution = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                    modifier = Modifier.testTag("inv_confirm_delete_dist")
                ) {
                    Text("মুছে ফেলুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDistribution = null }) { Text("বাতিল") }
            }
        )
    }

    pendingDeletePayment?.let { pay ->
        AlertDialog(
            onDismissRequest = { pendingDeletePayment = null },
            title = { Text("পেমেন্ট মুছে ফেলবেন?") },
            text = {
                Text("${pay.recipientName}-এর ${BangladeshTime.formatBdCurrency(pay.amountPaid)} টাকার পেমেন্ট তথ্য মুছে ফেলা হবে এবং বকেয়া হিসাব পুনরায় সমন্বয় হবে।")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePayment(pay)
                        pendingDeletePayment = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                    modifier = Modifier.testTag("inv_confirm_delete_payment")
                ) {
                    Text("মুছে ফেলুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePayment = null }) { Text("বাতিল") }
            }
        )
    }

    val recipientsList = remember(currentUser, teamMembers) {
        buildList {
            if (currentUser != null) add(currentUser.uid to "${currentUser.name} (নিজে)")
            teamMembers.forEach { add(it.uid to "${it.name} (${it.designation})") }
        }
    }

    val distributionsByRecipient = remember(distributions) {
        distributions.groupBy { it.recipientUid }
    }
    val paymentsByRecipient = remember(payments) {
        payments.groupBy { it.recipientUid }
    }

    fun recipientTotalPaid(uid: String): Double {
        val payList = paymentsByRecipient[uid].orEmpty()
        if (payList.isNotEmpty()) return payList.sumOf { it.amountPaid }
        return distributionsByRecipient[uid].orEmpty().sumOf { it.paidAmount }
    }

    val totalStockCount = stockList.sumOf { it.remainingQuantity }
    val totalDistValue = distributions.sumOf { it.totalAmount }
    val totalPaid = remember(distributions, payments) {
        val allUids = (distributions.map { it.recipientUid } + payments.map { it.recipientUid }).distinct()
        allUids.sumOf { uid -> recipientTotalPaid(uid) }
    }
    val totalDue = remember(distributions, payments) {
        distributionsByRecipient.entries.sumOf { (uid, list) ->
            val distAmt = list.sumOf { it.totalAmount }
            val paidAmt = recipientTotalPaid(uid)
            (distAmt - paidAmt).coerceAtLeast(0.0)
        }
    }

    val screenTitle = when {
        showAddStockForm -> "স্টক যুক্ত করুন"
        showDistributeForm -> "ফাইল বিতরণ করুন"
        selectedReportRecipientUid != null -> "প্রাপক ভিত্তিক হিসাব"
        selectedReportPayerUid != null -> "জমার বিস্তারিত ইতিহাস"
        reportDrill != ReportDrill.NONE -> when (reportDrill) {
            ReportDrill.TOTAL_STOCK -> "মোট স্টক রিপোর্ট"
            ReportDrill.DISTRIBUTE_VALUE -> "বিতরণ মূল্য (প্রাপক তালিকা)"
            ReportDrill.TOTAL_PAID -> "জমা রিপোর্ট"
            ReportDrill.TOTAL_DUE -> "বাকি রিপোর্ট"
            ReportDrill.NONE -> "রিপোর্ট বিস্তারিত"
        }
        else -> when (section) {
            InventorySection.GRID -> "ইনভেন্টরি"
            InventorySection.STOCK -> "স্টক"
            InventorySection.DISTRIBUTE -> "বিতরণ"
            InventorySection.PAYMENT -> "পেমেন্ট"
            InventorySection.REPORT -> "রিপোর্ট"
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(screenTitle) },
                navigationIcon = {
                    IconButton(onClick = ::handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        },
        floatingActionButton = {
            if (section == InventorySection.STOCK && !showAddStockForm) {
                FloatingActionButton(
                    onClick = { showAddStockForm = true },
                    containerColor = FocusIndigo,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("inv_add_stock_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "স্টক যুক্ত করুন")
                }
            } else if (section == InventorySection.DISTRIBUTE && !showDistributeForm && selectedRecipientUidForDist == null) {
                FloatingActionButton(
                    onClick = { showDistributeForm = true },
                    containerColor = FocusOrange,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("inv_distribute_fab")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "বিতরণ করুন")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
        ) {
            if (showAddStockForm) {
                AddStockForm(
                    onSubmit = { name, serials, qty, price, extraFields ->
                        onAddStock(name, serials, qty, price, extraFields) {
                            showAddStockForm = false
                        }
                    }
                )
                return@Column
            }

            if (showDistributeForm) {
                DistributeForm(
                    stockList = stockList.filter { it.remainingQuantity > 0 },
                    recipients = recipientsList,
                    onSubmit = { st, rUid, rName, serials, qty, extraFields ->
                        onDistributeStock(st, rUid, rName, serials, qty, extraFields) {
                            showDistributeForm = false
                        }
                    }
                )
                return@Column
            }

            when (section) {
                InventorySection.GRID -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashboardMetricTile(
                                title = "বিতরণ",
                                value = BangladeshTime.toBengaliDigits(distributions.size.toString()),
                                icon = Icons.Filled.Share,
                                tint = FocusOrange,
                                onClick = { section = InventorySection.DISTRIBUTE },
                                modifier = Modifier.weight(1f)
                            )
                            DashboardMetricTile(
                                title = "পেমেন্ট",
                                value = BangladeshTime.formatBdCurrency(totalPaid),
                                icon = Icons.Filled.Payments,
                                tint = FocusIncomeGreen,
                                onClick = { section = InventorySection.PAYMENT },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashboardMetricTile(
                                title = "স্টক",
                                value = BangladeshTime.toBengaliDigits(totalStockCount.toString()),
                                icon = Icons.Filled.Inventory2,
                                tint = FocusIndigo,
                                onClick = { section = InventorySection.STOCK },
                                modifier = Modifier.weight(1f)
                            )
                            DashboardMetricTile(
                                title = "রিপোর্ট",
                                value = "বাকি: ${BangladeshTime.formatBdCurrency(totalDue)}",
                                icon = Icons.Filled.Assessment,
                                tint = FocusPurple,
                                onClick = { section = InventorySection.REPORT },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                InventorySection.STOCK -> {
                    if (stockList.isEmpty()) {
                        BoxEmptyMessage("কোনো স্টক যুক্ত করা হয়নি। '+' বাটনে চাপ দিয়ে স্টক যুক্ত করুন।")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(stockList, key = { it.id }) { st ->
                                val extras = remember(st.extraFields, st.extraFieldLabel, st.extraFieldValue) {
                                    st.parsedExtraFields()
                                }
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {},
                                            onLongClick = { pendingDeleteStock = st }
                                        )
                                        .testTag("inv_stock_card_${st.id}")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(st.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "অবশিষ্ট: ${BangladeshTime.toBengaliDigits(st.remainingQuantity.toString())} / ${BangladeshTime.toBengaliDigits(st.totalQuantity.toString())}",
                                                color = FocusIndigo,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = "একক মূল্য: ${BangladeshTime.formatBdCurrency(st.unitPrice)} • যুক্ত: ${st.createdAtBdt}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (st.remainingSerials.isNotEmpty()) {
                                            Text(
                                                text = "সিরিয়াল: ${st.remainingSerials.take(6).joinToString(", ")}${if (st.remainingSerials.size > 6) "..." else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FocusCyan
                                            )
                                        }
                                        extras.forEach { ex ->
                                            Text("${ex.label}: ${ex.value}", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(72.dp)) }
                        }
                    }
                }

                InventorySection.DISTRIBUTE -> {
                    if (selectedRecipientUidForDist != null) {
                        val list = distributions.filter { it.recipientUid == selectedRecipientUidForDist }
                        if (list.isEmpty()) {
                            BoxEmptyMessage("এই প্রাপকের কোনো বিতরণ অবশিষ্ট নেই।")
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(list, key = { it.id }) { dist ->
                                    DistributionItemCard(
                                        dist = dist,
                                        onLongClick = { pendingDeleteDistribution = dist }
                                    )
                                }
                            }
                        }
                    } else {
                        val byRecipient = distributions.groupBy { it.recipientUid }
                        if (byRecipient.isEmpty()) {
                            BoxEmptyMessage("এখনো কোনো ফাইল বিতরণ করা হয়নি।")
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(byRecipient.entries.toList(), key = { it.key }) { (uid, list) ->
                                    val name = list.firstOrNull()?.recipientName ?: "সদস্য"
                                    val totalCount = list.sumOf { it.quantity }
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedRecipientUidForDist = uid }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(
                                                    "মোট ফাইল: ${BangladeshTime.toBengaliDigits(totalCount.toString())} টি",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            Text("দেখুন ›", color = FocusIndigo, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                item { Spacer(modifier = Modifier.height(72.dp)) }
                            }
                        }
                    }
                }

                InventorySection.PAYMENT -> {
                    val priced = distributions.filter { it.totalAmount > 0.0 }
                    if (selectedRecipientUidForPay != null) {
                        val rUid = selectedRecipientUidForPay!!
                        val rList = priced.filter { it.recipientUid == rUid }
                        val rPayments = payments.filter { it.recipientUid == rUid }
                        val rName = rList.firstOrNull()?.recipientName
                            ?: rPayments.firstOrNull()?.recipientName
                            ?: "সদস্য"
                        val totalAmt = rList.sumOf { it.totalAmount }
                        val paidAmt = recipientTotalPaid(rUid)
                        val diff = totalAmt - paidAmt
                        var showPayDialog by remember { mutableStateOf(false) }

                        if (showPayDialog) {
                            var payInput by remember { mutableStateOf("") }
                            AlertDialog(
                                onDismissRequest = { showPayDialog = false },
                                title = { Text("পেমেন্ট গ্রহণ ($rName)") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val hint = if (diff > 0.01) {
                                            "বকেয়া রয়েছে: ${BangladeshTime.formatBdCurrency(diff)} (সবচেয়ে কম বকেয়া ফাইল আগে পরিশোধ হবে)"
                                        } else {
                                            "সকল বকেয়া পরিশোধিত (অতিরিক্ত জমা দিতে পারেন)"
                                        }
                                        Text(
                                            text = hint,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        FocusOutlinedTextField(
                                            value = payInput,
                                            onValueChange = { payInput = BangladeshTime.formatBdInputDigits(it) },
                                            label = { Text("টাকার পরিমাণ") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                },
                                confirmButton = {
                                    Button(onClick = {
                                        val amt = BangladeshTime.toEnglishDigits(payInput).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
                                        if (amt > 0.0) {
                                            onRecordPayment(rUid, rName, rList.filter { it.remainingAmount > 0.0 }, amt)
                                            showPayDialog = false
                                        }
                                    }) { Text("জমা নিন") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showPayDialog = false }) { Text("বাতিল") }
                                }
                            )
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(rName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("মোট ফাইল: ${BangladeshTime.toBengaliDigits(rList.sumOf { it.quantity }.toString())} টি")
                                        Text("মোট মূল্য: ${BangladeshTime.formatBdCurrency(totalAmt)}")
                                        Text("মোট জমা: ${BangladeshTime.formatBdCurrency(paidAmt)}", color = FocusIncomeGreen, fontWeight = FontWeight.Bold)
                                        if (diff > 0.01) {
                                            Text("বাকি আছে: ${BangladeshTime.formatBdCurrency(diff)}", color = FocusDangerRed, fontWeight = FontWeight.Bold)
                                        } else if (diff < -0.01) {
                                            Text("বেশি / অগ্রিম জমা আছে: ${BangladeshTime.formatBdCurrency(-diff)}", color = FocusIndigo, fontWeight = FontWeight.Bold)
                                        } else {
                                            Text("সম্পূর্ণ পরিশোধিত", color = FocusIncomeGreen, fontWeight = FontWeight.Bold)
                                        }
                                        if (rList.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Button(
                                                onClick = { showPayDialog = true },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("inv_pay_button")
                                            ) {
                                                Text("পেমেন্ট যুক্ত করুন")
                                            }
                                        }
                                    }
                                }
                            }

                            if (rPayments.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "পেমেন্ট ইতিহাস (${BangladeshTime.toBengaliDigits(rPayments.size.toString())} টি • মুছতে লং-প্রেস করুন)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                items(rPayments, key = { "pay_${it.id}" }) { payment ->
                                    PaymentHistoryCard(
                                        payment = payment,
                                        onLongClick = { pendingDeletePayment = payment }
                                    )
                                }
                            }

                            if (rList.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "বিতরণকৃত ফাইলসমূহ",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                items(rList, key = { it.id }) { dist ->
                                    DistributionItemCard(
                                        dist = dist,
                                        onLongClick = { pendingDeleteDistribution = dist }
                                    )
                                }
                            }
                        }
                    } else {
                        val grouped = priced.groupBy { it.recipientUid }
                        if (grouped.isEmpty()) {
                            BoxEmptyMessage("মূল্যযুক্ত কোনো বিতরণ এখনো হয়নি")
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(grouped.entries.toList(), key = { it.key }) { (uid, list) ->
                                    val name = list.firstOrNull()?.recipientName ?: "সদস্য"
                                    val totalAmt = list.sumOf { it.totalAmount }
                                    val paidAmt = recipientTotalPaid(uid)
                                    val diff = totalAmt - paidAmt
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedRecipientUidForPay = uid }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(name, fontWeight = FontWeight.Bold)
                                                Text(
                                                    "মোট ফাইল: ${BangladeshTime.toBengaliDigits(list.sumOf { it.quantity }.toString())} টি",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            Text(
                                                text = when {
                                                    diff > 0.01 -> "বাকি: ${BangladeshTime.formatBdCurrency(diff)}"
                                                    diff < -0.01 -> "বেশি: ${BangladeshTime.formatBdCurrency(-diff)}"
                                                    else -> "পরিশোধিত"
                                                },
                                                color = when {
                                                    diff > 0.01 -> FocusDangerRed
                                                    diff < -0.01 -> FocusIndigo
                                                    else -> FocusIncomeGreen
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                InventorySection.REPORT -> {
                    when (reportDrill) {
                        ReportDrill.NONE -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    DashboardMetricTile(
                                        title = "মোট স্টক",
                                        value = BangladeshTime.toBengaliDigits(totalStockCount.toString()),
                                        icon = Icons.Filled.Inventory2,
                                        tint = FocusIndigo,
                                        onClick = { reportDrill = ReportDrill.TOTAL_STOCK },
                                        modifier = Modifier.weight(1f)
                                    )
                                    DashboardMetricTile(
                                        title = "বিতরণ মূল্য",
                                        value = BangladeshTime.formatBdCurrency(totalDistValue),
                                        icon = Icons.Filled.Share,
                                        tint = FocusOrange,
                                        onClick = {
                                            selectedReportRecipientUid = null
                                            reportDrill = ReportDrill.DISTRIBUTE_VALUE
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    DashboardMetricTile(
                                        title = "জমা",
                                        value = BangladeshTime.formatBdCurrency(totalPaid),
                                        icon = Icons.Filled.Payments,
                                        tint = FocusIncomeGreen,
                                        onClick = {
                                            selectedReportPayerUid = null
                                            reportDrill = ReportDrill.TOTAL_PAID
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    DashboardMetricTile(
                                        title = "বাকি",
                                        value = BangladeshTime.formatBdCurrency(totalDue),
                                        icon = Icons.Filled.Assessment,
                                        tint = FocusDangerRed,
                                        onClick = { reportDrill = ReportDrill.TOTAL_DUE },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        ReportDrill.TOTAL_STOCK -> {
                            if (stockList.isEmpty()) {
                                BoxEmptyMessage("কোনো স্টক তথ্য নেই")
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(stockList, key = { it.id }) { s ->
                                        ReportRowCard(
                                            title = s.name,
                                            subtitle = if (s.unitPrice > 0.0) "একক মূল্য: ${BangladeshTime.formatBdCurrency(s.unitPrice)}" else null,
                                            value = "অবশিষ্ট: ${BangladeshTime.toBengaliDigits(s.remainingQuantity.toString())} টি",
                                            color = FocusIndigo
                                        )
                                    }
                                }
                            }
                        }

                        ReportDrill.DISTRIBUTE_VALUE -> {
                            val selectedUid = selectedReportRecipientUid
                            if (selectedUid != null) {
                                val rDists = distributionsByRecipient[selectedUid].orEmpty()
                                val rName = rDists.firstOrNull()?.recipientName
                                    ?: paymentsByRecipient[selectedUid]?.firstOrNull()?.recipientName
                                    ?: "সদস্য"
                                val rDistTotal = rDists.sumOf { it.totalAmount }
                                val rPaidTotal = recipientTotalPaid(selectedUid)
                                val balanceDiff = rDistTotal - rPaidTotal

                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    item {
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, FocusOrange.copy(alpha = 0.35f)),
                                            modifier = Modifier.testTag("report_recipient_summary_card")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(rName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                                ReportStatLine("মোট বিতরণ মূল্য", BangladeshTime.formatBdCurrency(rDistTotal), FocusOrange)
                                                ReportStatLine("মোট পরিশোধিত", BangladeshTime.formatBdCurrency(rPaidTotal), FocusIncomeGreen)
                                                when {
                                                    balanceDiff > 0.01 -> {
                                                        ReportStatLine("কত টাকা বাকি আছে", BangladeshTime.formatBdCurrency(balanceDiff), FocusDangerRed)
                                                    }
                                                    balanceDiff < -0.01 -> {
                                                        ReportStatLine("কত টাকা বেশি আছে", BangladeshTime.formatBdCurrency(-balanceDiff), FocusIndigo)
                                                    }
                                                    else -> {
                                                        ReportStatLine("হিসাব অবস্থা", "সম্পূর্ণ পরিশোধিত", FocusIncomeGreen)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    item {
                                        Text(
                                            text = "বিতরণকৃত ফাইলের তালিকা (${BangladeshTime.toBengaliDigits(rDists.size.toString())} টি)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    items(rDists, key = { it.id }) { dist ->
                                        DistributionItemCard(
                                            dist = dist,
                                            onLongClick = { pendingDeleteDistribution = dist }
                                        )
                                    }
                                }
                            } else {
                                if (distributionsByRecipient.isEmpty()) {
                                    BoxEmptyMessage("এখনো কোনো বিতরণ হয়নি")
                                } else {
                                    LazyColumn(
                                        contentPadding = PaddingValues(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(distributionsByRecipient.entries.toList(), key = { it.key }) { (uid, list) ->
                                            val name = list.firstOrNull()?.recipientName ?: "সদস্য"
                                            val distAmt = list.sumOf { it.totalAmount }
                                            val qtyCount = list.sumOf { it.quantity }
                                            ReportRowCard(
                                                title = name,
                                                subtitle = "মোট ফাইল: ${BangladeshTime.toBengaliDigits(qtyCount.toString())} টি • বিস্তারিত দেখতে ট্যাপ করুন",
                                                value = BangladeshTime.formatBdCurrency(distAmt),
                                                color = FocusOrange,
                                                onClick = { selectedReportRecipientUid = uid },
                                                testTag = "report_dist_recipient_$uid"
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ReportDrill.TOTAL_PAID -> {
                            val selectedPayer = selectedReportPayerUid
                            val byPayer = payments.groupBy { it.recipientUid.ifBlank { it.recipientName } }
                            if (selectedPayer != null) {
                                val payerPayments = byPayer[selectedPayer].orEmpty()
                                val payerName = payerPayments.firstOrNull()?.recipientName ?: "সদস্য"
                                val payerTotal = payerPayments.sumOf { it.amountPaid }
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    item {
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.35f))
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(payerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = "মোট জমা: ${BangladeshTime.formatBdCurrency(payerTotal)} (${BangladeshTime.toBengaliDigits(payerPayments.size.toString())} বার)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = FocusIncomeGreen
                                                )
                                            }
                                        }
                                    }
                                    items(payerPayments, key = { it.id }) { p ->
                                        PaymentHistoryCard(
                                            payment = p,
                                            onLongClick = { pendingDeletePayment = p }
                                        )
                                    }
                                }
                            } else {
                                if (byPayer.isEmpty()) {
                                    BoxEmptyMessage("এখনো কোনো পেমেন্ট জমা হয়নি")
                                } else {
                                    LazyColumn(
                                        contentPadding = PaddingValues(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(byPayer.entries.toList(), key = { it.key }) { (payerKey, pList) ->
                                            val payerName = pList.firstOrNull()?.recipientName ?: "সদস্য"
                                            val sumPaid = pList.sumOf { it.amountPaid }
                                            ReportRowCard(
                                                title = payerName,
                                                subtitle = "${BangladeshTime.toBengaliDigits(pList.size.toString())} বার জমা • তারিখ অনুযায়ী দেখতে ট্যাপ করুন",
                                                value = BangladeshTime.formatBdCurrency(sumPaid),
                                                color = FocusIncomeGreen,
                                                onClick = { selectedReportPayerUid = payerKey },
                                                testTag = "report_payer_$payerKey"
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ReportDrill.TOTAL_DUE -> {
                            val dueEntries = distributionsByRecipient.entries.mapNotNull { (uid, list) ->
                                val distTotal = list.sumOf { it.totalAmount }
                                val paidTotal = recipientTotalPaid(uid)
                                val dueAmt = (distTotal - paidTotal).coerceAtLeast(0.0)
                                if (dueAmt > 0.01) Triple(uid, list.firstOrNull()?.recipientName ?: "সদস্য", dueAmt)
                                else null
                            }.sortedByDescending { it.third }

                            if (dueEntries.isEmpty()) {
                                BoxEmptyMessage("কারো কাছে কোনো টাকা বাকি নেই")
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(dueEntries, key = { it.first }) { (uid, name, dueAmt) ->
                                        val list = distributionsByRecipient[uid].orEmpty()
                                        ReportRowCard(
                                            title = name,
                                            subtitle = "মোট ফাইল: ${BangladeshTime.toBengaliDigits(list.sumOf { it.quantity }.toString())} টি • বিস্তারিত দেখতে ট্যাপ করুন",
                                            value = "বাকি: ${BangladeshTime.formatBdCurrency(dueAmt)}",
                                            color = FocusDangerRed,
                                            onClick = {
                                                selectedReportRecipientUid = uid
                                                reportDrill = ReportDrill.DISTRIBUTE_VALUE
                                            },
                                            testTag = "report_due_member_$uid"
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
}

@Composable
private fun ReportStatLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
private fun ReportRowCard(
    title: String,
    value: String,
    color: Color,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(value, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaymentHistoryCard(
    payment: InventoryPayment,
    onLongClick: () -> Unit
) {
    val itemSummary = remember(payment.allocations) {
        payment.allocations.mapNotNull { alloc ->
            val itemName = (alloc["itemName"] as? String).orEmpty().trim()
            val applied = (alloc["appliedAmount"] as? Number)?.toDouble() ?: 0.0
            if (itemName.isBlank()) null
            else "$itemName (${BangladeshTime.formatBdCurrency(applied)})"
        }.joinToString(", ")
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.8.dp, FocusIncomeGreen.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick
            )
            .testTag("inv_payment_card_${payment.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = payment.paidAtBdt.ifBlank { "তারিখ অনির্ধারিত" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = BangladeshTime.formatBdCurrency(payment.amountPaid),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = FocusIncomeGreen
                )
            }
            if (itemSummary.isNotBlank()) {
                Text(
                    text = "ফাইল: $itemSummary",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DistributionItemCard(
    dist: InventoryDistribution,
    onLongClick: (() -> Unit)? = null
) {
    val statusText = when {
        dist.totalAmount <= 0.0 -> "বিনামূল্যে"
        dist.remainingAmount <= 0.0 -> "পরিশোধিত"
        dist.paidAmount > 0.0 -> "আংশিক পরিশোধিত"
        else -> "বাকি"
    }
    val statusColor = when {
        dist.totalAmount <= 0.0 -> FocusIndigo
        dist.remainingAmount <= 0.0 -> FocusIncomeGreen
        dist.paidAmount > 0.0 -> FocusOrange
        else -> FocusDangerRed
    }
    val extras = remember(dist.extraFields, dist.extraFieldLabel, dist.extraFieldValue) {
        dist.parsedExtraFields()
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick)
                } else {
                    Modifier
                }
            )
            .testTag("inv_dist_card_${dist.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${dist.itemName} (${BangladeshTime.toBengaliDigits(dist.quantity.toString())} টি)", fontWeight = FontWeight.Bold)
                Text(statusText, color = statusColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            }
            Text("তারিখ: ${dist.distributedAtBdt}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (dist.serialNumbers.isNotEmpty()) {
                Text("সিরিয়াল: ${dist.serialNumbers.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = FocusCyan)
            }
            if (dist.totalAmount > 0.0) {
                Text(
                    text = "মূল্য: ${BangladeshTime.formatBdCurrency(dist.totalAmount)} • জমা: ${BangladeshTime.formatBdCurrency(dist.paidAmount)} • বাকি: ${BangladeshTime.formatBdCurrency(dist.remainingAmount)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            extras.forEach { ex ->
                Text("${ex.label}: ${ex.value}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ExtraFieldsEditorSection(
    extraFields: MutableList<InventoryExtraField>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "অতিরিক্ত তথ্য",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = { extraFields.add(InventoryExtraField()) },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag("inv_add_extra_field_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("নতুন ফিল্ড যোগ", style = MaterialTheme.typography.labelMedium)
            }
        }

        extraFields.forEachIndexed { idx, field ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "অতিরিক্ত তথ্য #${BangladeshTime.toBengaliDigits((idx + 1).toString())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = FocusIndigo,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = { extraFields.removeAt(idx) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "ফিল্ড মুছুন",
                                tint = FocusDangerRed,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    FocusOutlinedTextField(
                        value = field.label,
                        onValueChange = { newLabel ->
                            extraFields[idx] = field.copy(label = newLabel)
                        },
                        label = { Text("তথ্যের নাম") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inv_extra_label_$idx")
                    )
                    FocusOutlinedTextField(
                        value = field.value,
                        onValueChange = { newVal ->
                            extraFields[idx] = field.copy(value = newVal)
                        },
                        label = { Text("বিস্তারিত তথ্য") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inv_extra_value_$idx")
                    )
                }
            }
        }
    }
}

@Composable
private fun AddStockForm(
    onSubmit: (String, List<String>, Int, Double, List<InventoryExtraField>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var serialInput by remember { mutableStateOf("") }
    var qtyInput by remember { mutableStateOf("") }
    var priceInput by remember { mutableStateOf("") }
    val extraFields = remember { mutableStateListOf(InventoryExtraField()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedSerials = remember(serialInput) { SerialParser.parseSerials(serialInput) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "নতুন স্টক তথ্য",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FocusOutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("পণ্যের নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stock_name_input")
                )
                FocusOutlinedTextField(
                    value = serialInput,
                    onValueChange = { raw -> serialInput = SerialParser.sanitizeDigitsOnlyInput(raw) },
                    label = { Text("সিরিয়াল নাম্বার") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (parsedSerials.isNotEmpty()) {
                    Text(
                        text = "স্বয়ংক্রিয় পরিমাণ: ${BangladeshTime.toBengaliDigits(parsedSerials.size.toString())} টি",
                        color = FocusIncomeGreen,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    FocusOutlinedTextField(
                        value = qtyInput,
                        onValueChange = { qtyInput = BangladeshTime.toEnglishDigits(it).filter { c -> c.isDigit() } },
                        label = { Text("পরিমাণ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                FocusOutlinedTextField(
                    value = priceInput,
                    onValueChange = { priceInput = BangladeshTime.formatBdInputDigits(it) },
                    label = { Text("একক মূল্য") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ExtraFieldsEditorSection(extraFields = extraFields)

                if (errorMsg != null) {
                    Text(errorMsg!!, color = FocusDangerRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Button(
            onClick = {
                val qty = if (parsedSerials.isNotEmpty()) parsedSerials.size else (qtyInput.toIntOrNull() ?: 0)
                val price = BangladeshTime.toEnglishDigits(priceInput).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
                if (name.isBlank() || qty <= 0) {
                    errorMsg = "সঠিক নাম ও পরিমাণ দিন"
                    return@Button
                }
                val validExtras = extraFields.filter { it.label.isNotBlank() || it.value.isNotBlank() }
                onSubmit(name, parsedSerials, qty, price, validExtras)
            },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("stock_save_button")
        ) {
            Text("স্টক সংরক্ষণ করুন", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DistributeForm(
    stockList: List<InventoryStock>,
    recipients: List<Pair<String, String>>,
    onSubmit: (InventoryStock, String, String, List<String>, Int, List<InventoryExtraField>) -> Unit
) {
    var selectedStock by remember { mutableStateOf<InventoryStock?>(null) }
    var stockSearch by remember { mutableStateOf("") }
    var stockExpanded by remember { mutableStateOf(false) }

    var selectedRecipient by remember { mutableStateOf<Pair<String, String>?>(null) }
    var recipientSearch by remember { mutableStateOf("") }
    var recipientExpanded by remember { mutableStateOf(false) }

    val chosenSerials = remember { mutableStateListOf<String>() }
    var manualQty by remember { mutableStateOf("") }
    val extraFields = remember { mutableStateListOf(InventoryExtraField()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val filteredStocks = remember(stockList, stockSearch) {
        if (stockSearch.isBlank()) stockList
        else stockList.filter { it.name.contains(stockSearch, ignoreCase = true) }
    }
    val filteredRecipients = remember(recipients, recipientSearch) {
        if (recipientSearch.isBlank()) recipients
        else recipients.filter { it.second.contains(recipientSearch, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "বিতরণের তথ্য",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                ExposedDropdownMenuBox(expanded = stockExpanded, onExpandedChange = { stockExpanded = !stockExpanded }) {
                    FocusOutlinedTextField(
                        value = stockSearch,
                        onValueChange = {
                            stockSearch = it
                            stockExpanded = true
                        },
                        label = { Text("স্টক ফাইল") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = stockExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable)
                    )
                    ExposedDropdownMenu(expanded = stockExpanded, onDismissRequest = { stockExpanded = false }) {
                        filteredStocks.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.name} (অবশিষ্ট: ${BangladeshTime.toBengaliDigits(st.remainingQuantity.toString())})") },
                                onClick = {
                                    selectedStock = st
                                    stockSearch = st.name
                                    chosenSerials.clear()
                                    extraFields.clear()
                                    val carried = st.parsedExtraFields()
                                    if (carried.isNotEmpty()) {
                                        extraFields.addAll(carried)
                                    } else {
                                        extraFields.add(InventoryExtraField())
                                    }
                                    stockExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = recipientExpanded, onExpandedChange = { recipientExpanded = !recipientExpanded }) {
                    FocusOutlinedTextField(
                        value = recipientSearch,
                        onValueChange = {
                            recipientSearch = it
                            recipientExpanded = true
                        },
                        label = { Text("প্রাপক") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = recipientExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable)
                    )
                    ExposedDropdownMenu(expanded = recipientExpanded, onDismissRequest = { recipientExpanded = false }) {
                        filteredRecipients.forEach { pair ->
                            DropdownMenuItem(
                                text = { Text(pair.second) },
                                onClick = {
                                    selectedRecipient = pair
                                    recipientSearch = pair.second
                                    recipientExpanded = false
                                }
                            )
                        }
                    }
                }

                val st = selectedStock
                if (st != null) {
                    if (st.remainingSerials.isNotEmpty()) {
                        Text("সিরিয়াল নির্বাচন করুন (${BangladeshTime.toBengaliDigits(chosenSerials.size.toString())} টি নির্বাচিত):", fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            st.remainingSerials.take(60).forEach { ser ->
                                val active = ser in chosenSerials
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        if (active) chosenSerials.remove(ser) else chosenSerials.add(ser)
                                    },
                                    label = { Text(ser) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = FocusIndigo,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    } else {
                        FocusOutlinedTextField(
                            value = manualQty,
                            onValueChange = { manualQty = BangladeshTime.toEnglishDigits(it).filter { c -> c.isDigit() } },
                            label = { Text("পরিমাণ") },
                            supportingText = { Text("সর্বোচ্চ ${BangladeshTime.toBengaliDigits(st.remainingQuantity.toString())} টি") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val qty = if (st.remainingSerials.isNotEmpty()) chosenSerials.size else (manualQty.toIntOrNull() ?: 0)
                    Text(
                        text = "মোট মূল্য: ${BangladeshTime.formatBdCurrency(qty * st.unitPrice)}",
                        color = FocusIncomeGreen,
                        fontWeight = FontWeight.Bold
                    )
                }

                ExtraFieldsEditorSection(extraFields = extraFields)

                if (errorMsg != null) {
                    Text(errorMsg!!, color = FocusDangerRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Button(
            onClick = {
                val stock = selectedStock
                val recip = selectedRecipient
                if (stock == null || recip == null) {
                    errorMsg = "স্টক ফাইল এবং প্রাপক নির্বাচন করুন"
                    return@Button
                }
                val qty = if (stock.remainingSerials.isNotEmpty()) chosenSerials.size else (manualQty.toIntOrNull() ?: 0)
                if (qty <= 0 || qty > stock.remainingQuantity) {
                    errorMsg = "সঠিক পরিমাণ বা সিরিয়াল নির্বাচন করুন"
                    return@Button
                }
                val validExtras = extraFields.filter { it.label.isNotBlank() || it.value.isNotBlank() }
                onSubmit(stock, recip.first, recip.second, chosenSerials.toList(), qty, validExtras)
            },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FocusOrange),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("distribute_save_button")
        ) {
            Text("বিতরণ সম্পন্ন করুন", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
