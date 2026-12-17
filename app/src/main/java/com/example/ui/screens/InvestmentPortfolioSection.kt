package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.InvestmentAsset
import com.example.data.model.InvestmentAssetType
import com.example.data.model.InvestmentPlatform
import com.example.data.model.InvestmentPortfolioSummary
import com.example.data.model.InvestmentTradeRecord
import com.example.data.model.PortfolioCompositionCategory
import com.example.data.model.Transaction
import com.example.ui.components.TradingViewTickerTapeStrip
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AppThemeState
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
import com.example.ui.theme.contrastingContentColor
import com.example.ui.components.FinancialDataPoint
import com.example.util.CurrencyHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun InvestmentPortfolioSection(
    summary: InvestmentPortfolioSummary,
    assets: List<InvestmentAsset>,
    allAssetsCount: Int,
    selectedPlatformFilter: InvestmentPlatform?,
    selectedTypeFilter: InvestmentAssetType?,
    isBalanceHidden: Boolean,
    onSelectPlatformFilter: (InvestmentPlatform?) -> Unit,
    onSelectTypeFilter: (InvestmentAssetType?) -> Unit,
    onClearFilters: () -> Unit,
    onAddInvestmentClick: () -> Unit,
    onAssetClick: (InvestmentAsset) -> Unit,
    modifier: Modifier = Modifier,
    allPortfolioAssets: List<InvestmentAsset> = assets,
    chartPoints: Map<String, List<FinancialDataPoint>> = emptyMap(),
    transactions: List<Transaction> = emptyList(),
    investmentTrades: List<InvestmentTradeRecord> = emptyList(),
    selectedCompositionCategory: PortfolioCompositionCategory = PortfolioCompositionCategory.SEMUA,
    isRefreshingLivePrices: Boolean = false,
    lastRefreshTime: Long = 0L,
    onSelectCompositionCategory: (PortfolioCompositionCategory) -> Unit = {},
    onRefreshLivePrices: () -> Unit = {},
    onAddSpecificCategoryClick: (InvestmentAssetType) -> Unit = { onAddInvestmentClick() },
    onRevertTrade: (String) -> Unit = {},
    onBulkDeleteTrades: (Set<String>) -> Unit = {}
) {
    var activeSectionTab by remember { mutableIntStateOf(0) } // 0 = Aset, 1 = Ringkasan, 2 = Riwayat

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("investment_portfolio_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Section Header + Live Refresh & Add CTAs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Portofolio Investasi",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite
                )
                Text(
                    text = "Saham Global, Reksa Dana NAB Live, Emas & Crypto",
                    fontSize = 11.sp,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, DarkCardBorder),
                    modifier = Modifier
                        .clickable(enabled = !isRefreshingLivePrices) { onRefreshLivePrices() }
                        .testTag("btn_refresh_live_portfolio")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isRefreshingLivePrices) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentBlue)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Perbarui Harga Live", tint = IncomeGreen, modifier = Modifier.size(15.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isRefreshingLivePrices) "Sync..." else "Live",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AccentBlue.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .clickable { onAddInvestmentClick() }
                        .testTag("btn_add_investment_asset")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Tambah Aset Investasi",
                            tint = AccentBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Tambah",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentBlue
                        )
                    }
                }
            }
        }

        // Live TradingView Ticker Tape Strip
        TradingViewTickerTapeStrip(isDarkTheme = AppThemeState.isDarkMode)

        // Sub-Tab Selector: Aset | Ringkasan | Riwayat
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = DarkSurface,
            border = BorderStroke(1.dp, DarkCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Aset", "Ringkasan", "Riwayat").forEachIndexed { idx, title ->
                    val selected = activeSectionTab == idx
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) AccentBlue.copy(alpha = 0.22f) else DarkSurfaceElevated.copy(alpha = 0.35f),
                        border = if (selected) BorderStroke(1.dp, AccentBlue) else null,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeSectionTab = idx }
                            .testTag("tab_portfolio_$idx")
                    ) {
                        Text(
                            text = title,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) TextWhite else TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Summary Card always visible at top of Aset and Ringkasan tabs
        InvestmentPortfolioSummaryCard(
            summary = summary,
            isBalanceHidden = isBalanceHidden,
            lastRefreshTime = lastRefreshTime
        )

        when (activeSectionTab) {
            1 -> {
                PortfolioPerformanceChartCard(
                    chartPoints = chartPoints,
                    isBalanceHidden = isBalanceHidden
                )
                PortfolioCompositionCard(
                    allPortfolioAssets = allPortfolioAssets,
                    selectedCategory = selectedCompositionCategory,
                    isBalanceHidden = isBalanceHidden,
                    onSelectCategory = onSelectCompositionCategory
                )
            }
            2 -> {
                InvestmentJournalView(
                    trades = investmentTrades,
                    portfolioAssets = allPortfolioAssets,
                    isBalanceHidden = isBalanceHidden,
                    onRevertTrade = onRevertTrade,
                    onBulkDeleteTrades = onBulkDeleteTrades,
                    showHeaderBanner = true
                )
            }
            else -> {
                // Composition Bar + Category Pills
                PortfolioCompositionCard(
                    allPortfolioAssets = allPortfolioAssets,
                    selectedCategory = selectedCompositionCategory,
                    isBalanceHidden = isBalanceHidden,
                    onSelectCategory = onSelectCompositionCategory
                )

                // Filter Chips: Platform & Jenis Aset
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Filter Platform", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)
                        if (selectedPlatformFilter != null || selectedTypeFilter != null || selectedCompositionCategory != PortfolioCompositionCategory.SEMUA) {
                            TextButton(
                                onClick = onClearFilters,
                                modifier = Modifier.testTag("btn_clear_investment_filters")
                            ) {
                                Icon(Icons.Default.FilterAltOff, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset Filter", fontSize = 11.sp, color = AccentBlue)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PortfolioFilterChip(
                            label = "Semua",
                            selected = selectedPlatformFilter == null,
                            onClick = { onSelectPlatformFilter(null) },
                            modifier = Modifier.testTag("filter_platform_ALL")
                        )
                        InvestmentPlatform.entries.forEach { platform ->
                            PortfolioFilterChip(
                                label = platform.displayName,
                                selected = selectedPlatformFilter == platform,
                                onClick = {
                                    onSelectPlatformFilter(if (selectedPlatformFilter == platform) null else platform)
                                },
                                modifier = Modifier.testTag("filter_platform_${platform.name}")
                            )
                        }
                    }

                    Text("Filter Jenis Aset", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PortfolioFilterChip(
                            label = "Semua",
                            selected = selectedTypeFilter == null,
                            onClick = { onSelectTypeFilter(null) },
                            modifier = Modifier.testTag("filter_type_ALL")
                        )
                        InvestmentAssetType.entries.forEach { type ->
                            PortfolioFilterChip(
                                label = type.shortLabel,
                                selected = selectedTypeFilter == type,
                                onClick = {
                                    onSelectTypeFilter(if (selectedTypeFilter == type) null else type)
                                },
                                modifier = Modifier.testTag("filter_type_${type.name}")
                            )
                        }
                    }
                }

                // Asset List or Category Empty State
                if (assets.isEmpty()) {
                    val emptyCategoryType = when (selectedCompositionCategory) {
                        PortfolioCompositionCategory.SAHAM -> InvestmentAssetType.SAHAM
                        PortfolioCompositionCategory.REKSADANA -> InvestmentAssetType.REKSADANA_PASAR_UANG
                        PortfolioCompositionCategory.EMAS -> InvestmentAssetType.EMAS
                        PortfolioCompositionCategory.CRYPTO -> InvestmentAssetType.CRYPTO
                        PortfolioCompositionCategory.OBLIGASI -> InvestmentAssetType.OBLIGASI
                        PortfolioCompositionCategory.DEPOSITO -> InvestmentAssetType.DEPOSITO
                        PortfolioCompositionCategory.SEMUA -> null
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        border = BorderStroke(1.dp, DarkCardBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.CandlestickChart, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(34.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = when {
                                    allAssetsCount == 0 -> "Belum Ada Aset Investasi"
                                    selectedCompositionCategory != PortfolioCompositionCategory.SEMUA ->
                                        "Belum Ada ${selectedCompositionCategory.label}"
                                    else -> "Tidak Ada Aset Sesuai Filter"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextWhite,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (allAssetsCount == 0) {
                                    "Pantau saham IDX & global, reksa dana NAB live, emas, crypto, dan deposito Anda."
                                } else {
                                    "Tambah posisi baru di kategori ini atau ubah filter untuk melihat aset lainnya."
                                },
                                fontSize = 11.5.sp,
                                color = TextMuted,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    when {
                                        allAssetsCount == 0 -> onAddInvestmentClick()
                                        emptyCategoryType != null -> onAddSpecificCategoryClick(emptyCategoryType)
                                        else -> onClearFilters()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentBlue,
                                    contentColor = contrastingContentColor(AccentBlue)
                                ),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    text = when {
                                        allAssetsCount == 0 -> "Tambah Investasi Pertama"
                                        emptyCategoryType != null -> "+ Tambah ${selectedCompositionCategory.label}"
                                        else -> "Tampilkan Semua"
                                    },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    assets.forEach { asset ->
                        InvestmentAssetCard(
                            asset = asset,
                            isBalanceHidden = isBalanceHidden,
                            onClick = { onAssetClick(asset) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InvestmentPortfolioSummaryCard(
    summary: InvestmentPortfolioSummary,
    isBalanceHidden: Boolean,
    modifier: Modifier = Modifier,
    lastRefreshTime: Long = 0L
) {
    val pnlColor = if (summary.isProfit) IncomeGreen else ExpenseRed
    val pnlBg = if (summary.isProfit) IncomeGreenSoft else ExpenseRedSoft
    val sign = if (summary.totalUnrealizedProfitLoss >= 0.0) "+" else ""

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("investment_portfolio_summary_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, DarkCardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total Nilai Portofolio Saat Ini", fontSize = 11.5.sp, color = TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (lastRefreshTime > 0L) {
                        val timeText = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")).format(Date(lastRefreshTime))
                        Text("Live $timeText", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = IncomeGreen)
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = DarkSurfaceElevated) {
                        Text(
                            text = "${summary.assetCount} Aset",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (isBalanceHidden) "Rp ••••••••" else CurrencyHelper.formatRupiah(summary.totalCurrentValue),
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextWhite,
                modifier = Modifier.testTag("summary_total_current_value")
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = DarkCardBorder.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total Modal Diinvestasikan",
                        fontSize = 10.5.sp,
                        color = TextSubtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isBalanceHidden) "Rp ••••••" else CurrencyHelper.formatRupiah(summary.totalInvestedCapital),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite,
                        modifier = Modifier.testTag("summary_total_capital")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = pnlBg,
                    border = BorderStroke(0.8.dp, pnlColor.copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1.1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text("Unrealized P/L", fontSize = 10.sp, color = pnlColor)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (summary.isProfit) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                contentDescription = null,
                                tint = pnlColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isBalanceHidden) {
                                    "•••• (${String.format(Locale.US, "%+.2f", summary.totalUnrealizedProfitLossPercent)}%)"
                                } else {
                                    "$sign${CurrencyHelper.formatRupiah(summary.totalUnrealizedProfitLoss)}"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = pnlColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isBalanceHidden) {
                            Text(
                                text = "${String.format(Locale.US, "%+.2f", summary.totalUnrealizedProfitLossPercent)}%",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pnlColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortfolioFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AccentBlue.copy(alpha = 0.2f) else DarkSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) AccentBlue else DarkCardBorder),
        modifier = modifier.clickable { onClick() }
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) TextWhite else TextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
fun InvestmentAssetCard(
    asset: InvestmentAsset,
    isBalanceHidden: Boolean,
    onClick: () -> Unit
) {
    val pnlColor = if (asset.isProfit) IncomeGreen else ExpenseRed
    val sign = if (asset.unrealizedProfitLoss >= 0.0) "+" else ""
    val qtyLabel = when {
        asset.isStock && asset.shareMultiplier >= 100.0 -> {
            val lot = if (asset.quantity % 1.0 == 0.0) asset.quantity.toLong().toString() else String.format(Locale.US, "%.2f", asset.quantity)
            "$lot Lot · ${asset.totalUnitsOrShares.roundToLong()} lbr"
        }
        asset.assetType == InvestmentAssetType.EMAS -> {
            val g = if (asset.quantity % 1.0 == 0.0) asset.quantity.toLong().toString() else String.format(Locale.US, "%.3f", asset.quantity)
            "$g gram"
        }
        asset.assetType == InvestmentAssetType.CRYPTO -> {
            val c = if (asset.quantity % 1.0 == 0.0) asset.quantity.toLong().toString() else String.format(Locale.US, "%.4f", asset.quantity)
            "$c ${asset.effectiveUnitLabel}"
        }
        else -> {
            val unit = if (asset.quantity % 1.0 == 0.0) asset.quantity.toLong().toString() else String.format(Locale.US, "%.2f", asset.quantity)
            "$unit ${asset.effectiveUnitLabel}"
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("investment_asset_card_${asset.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, DarkCardBorder.copy(alpha = 0.75f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (asset.cleanTicker.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(6.dp), color = AccentBlue.copy(alpha = 0.2f)) {
                            Text(
                                text = if (asset.isStock && !asset.market.equals("IDX", true) && asset.market.isNotBlank()) {
                                    "${asset.cleanTicker}·${asset.market}"
                                } else asset.cleanTicker,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AccentBlue,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = asset.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = DarkBackground, border = BorderStroke(0.6.dp, DarkCardBorder)) {
                        Text(
                            text = asset.effectivePlatformName,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextWhite,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = asset.assetType.shortLabel,
                        fontSize = 10.5.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (asset.lastSyncedPriceAt > 0L) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(IncomeGreen))
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                val metaText = buildString {
                    append(qtyLabel)
                    if (asset.investmentManager.isNotBlank()) {
                        append(" · ")
                        append(asset.investmentManager)
                    } else if (asset.interestRate > 0.0) {
                        append(" · ${asset.interestRate}% p.a.")
                    }
                }
                Text(text = metaText, fontSize = 11.sp, color = TextSubtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (isBalanceHidden) "Rp ••••••" else CurrencyHelper.formatRupiah(asset.currentValue),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextWhite
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isBalanceHidden) {
                        "(${String.format(Locale.US, "%+.2f", asset.unrealizedProfitLossPercent)}%)"
                    } else {
                        "$sign${CurrencyHelper.formatRupiah(asset.unrealizedProfitLoss)}"
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = pnlColor
                )
                Text(
                    text = "${String.format(Locale.US, "%+.2f", asset.unrealizedProfitLossPercent)}%",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pnlColor
                )
            }
        }
    }
}
