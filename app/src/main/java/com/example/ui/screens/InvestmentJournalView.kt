package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.InvestmentAsset
import com.example.data.model.InvestmentTradeRecord
import com.example.data.model.InvestmentTradeType
import com.example.ui.components.FullScreenModalContainer
import com.example.ui.dialogs.InvestmentFormFieldColors
import com.example.ui.dialogs.formatQtyDisplay
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkCardBorder
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ExpenseRedSoft
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.IncomeGreenSoft
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSubtle
import com.example.ui.theme.TextWhite
import com.example.ui.theme.TrophyYellow
import com.example.util.CurrencyHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InvestmentJournalModal(
    trades: List<InvestmentTradeRecord>,
    portfolioAssets: List<InvestmentAsset>,
    isBalanceHidden: Boolean,
    initialAssetId: String? = null,
    initialAssetLabel: String = "",
    onRevertTrade: (String) -> Unit,
    onBulkDeleteTrades: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    FullScreenModalContainer(onDismissRequest = onDismiss) {
        BackHandler(onBack = onDismiss)
        Surface(
            modifier = Modifier.fillMaxSize().testTag("modal_investment_journal"),
            color = DarkBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("btn_close_journal_modal")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = TextWhite)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text("CATATAN MANUAL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AccentBlue)
                        Text("Jurnal trading", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    InvestmentJournalView(
                        trades = trades,
                        portfolioAssets = portfolioAssets,
                        isBalanceHidden = isBalanceHidden,
                        initialAssetFilterId = initialAssetId,
                        initialAssetFilterLabel = initialAssetLabel,
                        onRevertTrade = onRevertTrade,
                        onBulkDeleteTrades = onBulkDeleteTrades,
                        showHeaderBanner = false
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
fun InvestmentJournalView(
    trades: List<InvestmentTradeRecord>,
    portfolioAssets: List<InvestmentAsset>,
    isBalanceHidden: Boolean,
    initialAssetFilterId: String? = null,
    initialAssetFilterLabel: String = "",
    onRevertTrade: (String) -> Unit,
    onBulkDeleteTrades: (Set<String>) -> Unit,
    showHeaderBanner: Boolean = true
) {
    var activeTypeFilter by remember { mutableIntStateOf(0) } // 0 = Semua, 1 = Beli, 2 = Jual
    var searchQuery by remember { mutableStateOf("") }
    var activeAssetFilterId by remember(initialAssetFilterId) { mutableStateOf(initialAssetFilterId) }
    var isManageMode by remember { mutableStateOf(false) }
    var selectedTradeIds by remember { mutableStateOf(setOf<String>()) }
    var tradePendingRevert by remember { mutableStateOf<InvestmentTradeRecord?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val assetById = remember(portfolioAssets) { portfolioAssets.associateBy { it.id } }

    val baseByAsset = remember(trades, activeAssetFilterId) {
        val sorted = trades.sortedByDescending { it.tradeDate }
        if (activeAssetFilterId != null) sorted.filter { it.assetId == activeAssetFilterId } else sorted
    }

    val filteredTrades = remember(baseByAsset, activeTypeFilter, searchQuery) {
        val byType = when (activeTypeFilter) {
            1 -> baseByAsset.filter { it.tradeType == InvestmentTradeType.BUY }
            2 -> baseByAsset.filter { it.tradeType == InvestmentTradeType.SELL }
            else -> baseByAsset
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) byType
        else byType.filter { t ->
            t.assetName.lowercase().contains(q) ||
                t.ticker.lowercase().contains(q) ||
                t.walletName.lowercase().contains(q) ||
                t.note.lowercase().contains(q)
        }
    }

    val buyCount = remember(baseByAsset) { baseByAsset.count { it.tradeType == InvestmentTradeType.BUY } }
    val sellCount = remember(baseByAsset) { baseByAsset.count { it.tradeType == InvestmentTradeType.SELL } }

    Column(
        modifier = Modifier.fillMaxWidth().testTag("investment_journal_view"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showHeaderBanner) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CATATAN MANUAL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AccentBlue)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Jurnal trading", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                        Surface(shape = RoundedCornerShape(8.dp), color = DarkSurfaceElevated) {
                            Text(
                                text = "${filteredTrades.size} catatan",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextMuted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Filter Pills + Kelola riwayat button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Semua (${baseByAsset.size})",
                    "Beli ($buyCount)",
                    "Jual ($sellCount)"
                ).forEachIndexed { idx, label ->
                    val selected = activeTypeFilter == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) AccentBlue.copy(alpha = 0.22f) else DarkSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) AccentBlue else DarkCardBorder),
                        modifier = Modifier
                            .clickable { activeTypeFilter = idx }
                            .testTag("journal_filter_$idx")
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) TextWhite else TextMuted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            if (filteredTrades.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isManageMode) AccentBlue.copy(alpha = 0.2f) else DarkSurfaceElevated,
                    border = BorderStroke(1.dp, if (isManageMode) AccentBlue else DarkCardBorder),
                    modifier = Modifier
                        .clickable {
                            isManageMode = !isManageMode
                            if (!isManageMode) selectedTradeIds = emptySet()
                        }
                        .testTag("btn_toggle_manage_journal")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Checklist, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isManageMode) "Selesai" else "Kelola riwayat",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite
                        )
                    }
                }
            }
        }

        if (activeAssetFilterId != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AccentBlue.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.45f)),
                modifier = Modifier.clickable { activeAssetFilterId = null }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Filter aset: ${initialAssetFilterLabel.ifBlank { activeAssetFilterId }}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentBlue
                    )
                    Icon(Icons.Default.Close, contentDescription = "Hapus filter aset", tint = AccentBlue, modifier = Modifier.size(14.dp))
                }
            }
        }

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Cari aset, ticker, atau dompet") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
            trailingIcon = if (searchQuery.isNotBlank()) {
                {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Hapus pencarian", tint = TextMuted)
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = InvestmentFormFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("input_journal_search")
        )

        // Bulk Manage Bar
        if (isManageMode) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkSurface,
                border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val visibleIds = filteredTrades.take(300).map { it.id }.toSet()
                    val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedTradeIds }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = DarkSurfaceElevated,
                        modifier = Modifier.clickable {
                            selectedTradeIds = if (allVisibleSelected) selectedTradeIds - visibleIds else selectedTradeIds + visibleIds
                        }.testTag("btn_select_visible_trades")
                    ) {
                        Text(
                            text = if (allVisibleSelected) "Batal pilih semua" else "Pilih yang tampil (maks. 300)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }

                    if (selectedTradeIds.isNotEmpty()) {
                        Button(
                            onClick = { showBulkDeleteConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp).testTag("btn_bulk_delete_trades")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Hapus pilihan (${selectedTradeIds.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (filteredTrades.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                border = BorderStroke(1.dp, DarkCardBorder)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Belum Ada Riwayat Trading", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextWhite)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Catatan beli dan jual aset investasi akan otomatis muncul di jurnal ini beserta rincian PnL dan dompet.",
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }
            }
        } else {
            filteredTrades.forEach { trade ->
                val activeAsset = assetById[trade.assetId]
                val isBuy = trade.tradeType == InvestmentTradeType.BUY
                val badgeBg = if (isBuy) IncomeGreenSoft else ExpenseRedSoft
                val badgeColor = if (isBuy) IncomeGreen else ExpenseRed
                val formattedDate = remember(trade.tradeDate) {
                    SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.forLanguageTag("id-ID")).format(Date(trade.tradeDate))
                }
                val isSelected = trade.id in selectedTradeIds

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = isManageMode) {
                            selectedTradeIds = if (isSelected) selectedTradeIds - trade.id else selectedTradeIds + trade.id
                        }
                        .testTag("journal_trade_card_${trade.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    border = BorderStroke(1.dp, if (isSelected) AccentBlue else DarkCardBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isManageMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedTradeIds = if (checked) selectedTradeIds + trade.id else selectedTradeIds - trade.id
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = AccentBlue)
                                    )
                                }
                                Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                                    Text(
                                        text = trade.tradeType.label,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(formattedDate, fontSize = 11.sp, color = TextMuted)
                            }
                            if (trade.walletName.isNotBlank()) {
                                Surface(shape = RoundedCornerShape(6.dp), color = DarkSurfaceElevated) {
                                    Text(
                                        text = if (isBuy) "Dari ${trade.walletName}" else "Ke ${trade.walletName}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AccentBlue,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (trade.ticker.isNotBlank()) "${trade.assetName} (${trade.ticker})" else trade.assetName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatQtyDisplay(trade.quantity, trade.shareMultiplier, trade.unitLabel),
                                    fontSize = 11.5.sp,
                                    color = TextMuted
                                )
                            }
                            Text(
                                text = if (isBalanceHidden) "Rp ••••••" else CurrencyHelper.formatRupiah(trade.totalAmount),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextWhite
                            )
                        }

                        HorizontalDivider(color = DarkCardBorder.copy(alpha = 0.45f))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Harga transaksi / unit", fontSize = 10.5.sp, color = TextSubtle)
                                Text(
                                    text = if (isBalanceHidden) "Rp ••••" else CurrencyHelper.formatUnitPrice(trade.effectiveTransactionPricePerUnit),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextWhite
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                                Text("Harga entry rata-rata", fontSize = 10.5.sp, color = TextSubtle)
                                Text(
                                    text = if (isBalanceHidden) "Rp ••••" else CurrencyHelper.formatUnitPrice(trade.entryAvgPrice),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextMuted
                                )
                            }
                        }

                        if (!isBuy) {
                            val pColor = if (trade.realizedPnl >= 0.0) IncomeGreen else ExpenseRed
                            val pSign = if (trade.realizedPnl >= 0.0) "+" else ""
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("PnL terealisasi", fontSize = 11.sp, color = TextMuted)
                                Text(
                                    text = if (isBalanceHidden) "•••• (${String.format(Locale.US, "%+.2f", trade.realizedPnlPercent)}%)"
                                    else "$pSign${CurrencyHelper.formatRupiah(trade.realizedPnl)} (${String.format(Locale.US, "%+.2f", trade.realizedPnlPercent)}%)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pColor
                                )
                            }
                        } else if (activeAsset != null && activeAsset.currentPrice > 0.0 && trade.totalUnitsOrShares > 0.0) {
                            val unrealized = (activeAsset.currentPrice - trade.effectiveTransactionPricePerUnit) * trade.totalUnitsOrShares
                            val uPct = if (trade.totalAmount > 0.0) (unrealized / trade.totalAmount) * 100.0 else 0.0
                            val uColor = if (unrealized >= 0.0) IncomeGreen else ExpenseRed
                            val uSign = if (unrealized >= 0.0) "+" else ""
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Belum direalisasi", fontSize = 11.sp, color = TextMuted)
                                Text(
                                    text = if (isBalanceHidden) "•••• (${String.format(Locale.US, "%+.2f", uPct)}%)"
                                    else "$uSign${CurrencyHelper.formatRupiah(unrealized)} (${String.format(Locale.US, "%+.2f", uPct)}%)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = uColor
                                )
                            }
                        }

                        if (trade.adminFee > 0.0 || trade.note.isNotBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                if (trade.adminFee > 0.0) {
                                    Text(
                                        text = "Biaya admin ${CurrencyHelper.formatRupiah(trade.adminFee)} (${if (trade.adminFeeAsExpense) "Pengeluaran" else "Masuk posisi"})",
                                        fontSize = 10.5.sp,
                                        color = TrophyYellow
                                    )
                                }
                                if (trade.note.isNotBlank()) {
                                    Text(
                                        text = trade.note,
                                        fontSize = 10.5.sp,
                                        color = TextSubtle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (!isManageMode) {
                            OutlinedButton(
                                onClick = { tradePendingRevert = trade },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_revert_trade_${trade.id}")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isBuy) "Batalkan pembelian" else "Batalkan penjualan",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ExpenseRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingRevert = tradePendingRevert
    if (pendingRevert != null) {
        val isBuy = pendingRevert.tradeType == InvestmentTradeType.BUY
        AlertDialog(
            onDismissRequest = { tradePendingRevert = null },
            containerColor = DarkSurface,
            title = {
                Text(
                    text = if (isBuy) "Batalkan Pembelian?" else "Batalkan Penjualan?",
                    fontWeight = FontWeight.Bold,
                    color = TextWhite
                )
            },
            text = {
                val walletDesc = if (pendingRevert.walletName.isNotBlank()) {
                    if (isBuy) " Saldo dompet ${pendingRevert.walletName} akan dikembalikan."
                    else " Dana hasil penjualan dari dompet ${pendingRevert.walletName} akan ditarik kembali."
                } else ""
                Text(
                    text = "Transaksi ${pendingRevert.tradeType.label.lowercase()} ${pendingRevert.assetName} sebesar ${CurrencyHelper.formatRupiah(pendingRevert.totalAmount)} akan dihapus, posisi & harga rata-rata akan dihitung ulang.$walletDesc",
                    fontSize = 13.sp,
                    color = TextMuted,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRevertTrade(pendingRevert.id)
                        tradePendingRevert = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                    modifier = Modifier.testTag("btn_confirm_revert_trade")
                ) {
                    Text("Ya, Batalkan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { tradePendingRevert = null }, border = BorderStroke(1.dp, DarkCardBorder)) {
                    Text("Tidak", color = TextMuted)
                }
            }
        )
    }

    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            containerColor = DarkSurface,
            title = { Text("Hapus ${selectedTradeIds.size} Catatan?", fontWeight = FontWeight.Bold, color = TextWhite) },
            text = {
                Text(
                    text = "Catatan trading terpilih akan dihapus dan saldo dompet terkait akan dikembalikan.",
                    fontSize = 13.sp,
                    color = TextMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onBulkDeleteTrades(selectedTradeIds)
                        selectedTradeIds = emptySet()
                        isManageMode = false
                        showBulkDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                    modifier = Modifier.testTag("btn_confirm_bulk_delete_trades")
                ) {
                    Text("Hapus Semua", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showBulkDeleteConfirm = false }, border = BorderStroke(1.dp, DarkCardBorder)) {
                    Text("Batal", color = TextMuted)
                }
            }
        )
    }
}
