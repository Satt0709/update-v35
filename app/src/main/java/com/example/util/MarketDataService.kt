package com.example.util

import android.util.Log
import com.example.data.model.InvestmentAsset
import com.example.data.model.InvestmentAssetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class StockMarketRegion(
    val code: String,
    val label: String,
    val currency: String,
    val tvScannerSlug: String,
    val tvExchangeFilter: String,
    val yahooSuffix: String,
    val supportsLotUnit: Boolean
) {
    IDX("IDX", "Indonesia (IDX)", "IDR", "indonesia", "IDX", ".JK", true),
    US("US", "US", "USD", "america", "NASDAQ", "", false),
    MY("MY", "Malaysia", "MYR", "malaysia", "MYX", ".KL", false),
    PH("PH", "Filipina", "PHP", "philippines", "PSE", ".PS", false);

    companion object {
        fun fromCode(code: String?): StockMarketRegion {
            val upper = code?.trim()?.uppercase() ?: "IDX"
            return entries.firstOrNull { it.code == upper } ?: IDX
        }
    }
}

data class LiveStockSearchResult(
    val ticker: String,
    val companyName: String,
    val exchange: String,
    val marketCode: String,
    val nativePrice: Double = 0.0,
    val currency: String = "IDR",
    val idrPrice: Double = 0.0,
    val changePercent: Double = 0.0,
    val isLiveFromServer: Boolean = false
)

data class LiveMutualFundProduct(
    val productId: String,
    val productCode: String,
    val name: String,
    val investmentManager: String,
    val assetType: InvestmentAssetType,
    val isSyariah: Boolean = false,
    val navPrice: Double,
    val navDateLabel: String = "",
    val return1YPercent: Double = 0.0,
    val isLiveFromServer: Boolean = false
)

data class LiveCryptoSearchResult(
    val coinId: String,
    val symbol: String,
    val name: String,
    val idrPrice: Double = 0.0,
    val usdPrice: Double = 0.0,
    val change24hPercent: Double = 0.0,
    val isLiveFromServer: Boolean = false
)

data class LiveGoldPriceResult(
    val pricePerGramIdr: Double,
    val change24hPercent: Double = 0.0,
    val sourceLabel: String = "XAU/IDR",
    val isLiveFromServer: Boolean = false
)

data class PortfolioLivePriceUpdate(
    val assetId: String,
    val newPriceIdr: Double,
    val dailyChangePercent: Double,
    val syncedAt: Long
)

object MarketDataService {

    private const val TAG = "MarketDataService"
    private const val TROY_OZ_TO_GRAM = 31.1034768
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val fxRateToIdrCache = ConcurrentHashMap<String, Double>().apply {
        put("IDR", 1.0)
        put("USD", 16_300.0)
        put("MYR", 3_720.0)
        put("PHP", 282.0)
    }

    private var cachedMutualFunds: List<LiveMutualFundProduct> = emptyList()
    private var lastMutualFundFetchAt: Long = 0L

    private var cachedGoldResult: LiveGoldPriceResult? = null
    private var lastGoldFetchAt: Long = 0L

    val fallbackGlobalStocks: List<LiveStockSearchResult> = listOf(
        // IDX
        LiveStockSearchResult("BBRI", "Bank Rakyat Indonesia (Persero) Tbk", "IDX", "IDX", 3770.0, "IDR", 3770.0, 0.0, false),
        LiveStockSearchResult("BBCA", "Bank Central Asia Tbk", "IDX", "IDX", 9850.0, "IDR", 9850.0, 0.0, false),
        LiveStockSearchResult("BMRI", "Bank Mandiri (Persero) Tbk", "IDX", "IDX", 5875.0, "IDR", 5875.0, 0.0, false),
        LiveStockSearchResult("BBNI", "Bank Negara Indonesia (Persero) Tbk", "IDX", "IDX", 4650.0, "IDR", 4650.0, 0.0, false),
        LiveStockSearchResult("BRIS", "Bank Syariah Indonesia Tbk", "IDX", "IDX", 2890.0, "IDR", 2890.0, 0.0, false),
        LiveStockSearchResult("TLKM", "Telkom Indonesia (Persero) Tbk", "IDX", "IDX", 2680.0, "IDR", 2680.0, 0.0, false),
        LiveStockSearchResult("ASII", "Astra International Tbk", "IDX", "IDX", 4930.0, "IDR", 4930.0, 0.0, false),
        LiveStockSearchResult("ANTM", "Aneka Tambang Tbk", "IDX", "IDX", 1610.0, "IDR", 1610.0, 0.0, false),
        LiveStockSearchResult("INCO", "Vale Indonesia Tbk", "IDX", "IDX", 3750.0, "IDR", 3750.0, 0.0, false),
        LiveStockSearchResult("AMMN", "Amman Mineral Internasional Tbk", "IDX", "IDX", 8850.0, "IDR", 8850.0, 0.0, false),
        LiveStockSearchResult("ADRO", "Alamtri Resources Indonesia Tbk", "IDX", "IDX", 2420.0, "IDR", 2420.0, 0.0, false),
        LiveStockSearchResult("ICBP", "Indofood CBP Sukses Makmur Tbk", "IDX", "IDX", 11250.0, "IDR", 11250.0, 0.0, false),
        LiveStockSearchResult("KLBF", "Kalbe Farma Tbk", "IDX", "IDX", 1420.0, "IDR", 1420.0, 0.0, false),
        LiveStockSearchResult("GOTO", "GoTo Gojek Tokopedia Tbk", "IDX", "IDX", 72.0, "IDR", 72.0, 0.0, false),
        // US
        LiveStockSearchResult("AAPL", "Apple Inc.", "NASDAQ", "US", 228.0, "USD", 228.0 * 16_300.0, 0.0, false),
        LiveStockSearchResult("NVDA", "NVIDIA Corporation", "NASDAQ", "US", 136.0, "USD", 136.0 * 16_300.0, 0.0, false),
        LiveStockSearchResult("MSFT", "Microsoft Corporation", "NASDAQ", "US", 442.0, "USD", 442.0 * 16_300.0, 0.0, false),
        LiveStockSearchResult("GOOGL", "Alphabet Inc.", "NASDAQ", "US", 192.0, "USD", 192.0 * 16_300.0, 0.0, false),
        LiveStockSearchResult("AMZN", "Amazon.com Inc.", "NASDAQ", "US", 224.0, "USD", 224.0 * 16_300.0, 0.0, false),
        LiveStockSearchResult("TSLA", "Tesla Inc.", "NASDAQ", "US", 390.0, "USD", 390.0 * 16_300.0, 0.0, false),
        // Malaysia
        LiveStockSearchResult("1155", "Malayan Banking Berhad (Maybank)", "MYX", "MY", 10.2, "MYR", 10.2 * 3_720.0, 0.0, false),
        LiveStockSearchResult("1295", "Public Bank Berhad", "MYX", "MY", 4.45, "MYR", 4.45 * 3_720.0, 0.0, false),
        LiveStockSearchResult("5347", "Tenaga Nasional Berhad", "MYX", "MY", 14.1, "MYR", 14.1 * 3_720.0, 0.0, false),
        // Filipina
        LiveStockSearchResult("BDO", "BDO Unibank, Inc.", "PSE", "PH", 148.0, "PHP", 148.0 * 282.0, 0.0, false),
        LiveStockSearchResult("SM", "SM Investments Corporation", "PSE", "PH", 895.0, "PHP", 895.0 * 282.0, 0.0, false),
        LiveStockSearchResult("BPI", "Bank of the Philippine Islands", "PSE", "PH", 132.0, "PHP", 132.0 * 282.0, 0.0, false)
    )

    val fallbackMutualFunds: List<LiveMutualFundProduct> = listOf(
        LiveMutualFundProduct(
            productId = "RD832",
            productCode = "RD832",
            name = "Majoris Pasar Uang Syariah Indonesia",
            investmentManager = "PT Majoris Asset Management",
            assetType = InvestmentAssetType.REKSADANA_PASAR_UANG,
            isSyariah = true,
            navPrice = 1513.36,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 5.42,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_SUCOR_MM",
            productCode = "SCMMF",
            name = "Sucorinvest Money Market Fund",
            investmentManager = "PT Sucorinvest Asset Management",
            assetType = InvestmentAssetType.REKSADANA_PASAR_UANG,
            isSyariah = false,
            navPrice = 1862.45,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 5.65,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_SUCOR_STABLE",
            productCode = "SCSTF",
            name = "Sucorinvest Stable Fund",
            investmentManager = "PT Sucorinvest Asset Management",
            assetType = InvestmentAssetType.REKSADANA_PENDAPATAN_TETAP,
            isSyariah = false,
            navPrice = 1694.12,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 7.15,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_SUCOR_EQ",
            productCode = "SCEQF",
            name = "Sucorinvest Equity Fund",
            investmentManager = "PT Sucorinvest Asset Management",
            assetType = InvestmentAssetType.REKSADANA_SAHAM,
            isSyariah = false,
            navPrice = 2784.90,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 9.80,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_BATAVIA_KAS",
            productCode = "BDKM",
            name = "Batavia Dana Kas Maxima",
            investmentManager = "PT Batavia Prosperindo Aset Manajemen",
            assetType = InvestmentAssetType.REKSADANA_PASAR_UANG,
            isSyariah = false,
            navPrice = 1791.24,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 5.18,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_MANULIFE_KAS",
            productCode = "MDK2",
            name = "Manulife Dana Kas II Kelas A",
            investmentManager = "PT Manulife Aset Manajemen Indonesia",
            assetType = InvestmentAssetType.REKSADANA_PASAR_UANG,
            isSyariah = false,
            navPrice = 1842.77,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 5.05,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_MANDIRI_PU",
            productCode = "MIPU",
            name = "Mandiri Investa Pasar Uang Kelas A",
            investmentManager = "PT Mandiri Manajemen Investasi",
            assetType = InvestmentAssetType.REKSADANA_PASAR_UANG,
            isSyariah = false,
            navPrice = 1764.80,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 5.10,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_BNI_SYARIAH",
            productCode = "BNILS",
            name = "BNI-AM Dana Lancar Syariah",
            investmentManager = "PT BNI Asset Management",
            assetType = InvestmentAssetType.REKSADANA_PASAR_UANG,
            isSyariah = true,
            navPrice = 1485.62,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 5.28,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_SCHRODER_PRESTASI",
            productCode = "SDPP",
            name = "Schroder Dana Prestasi Plus",
            investmentManager = "PT Schroder Investment Management Indonesia",
            assetType = InvestmentAssetType.REKSADANA_CAMPURAN,
            isSyariah = false,
            navPrice = 34210.50,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 8.40,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_TRIMEGAH_OBL",
            productCode = "TMOP",
            name = "Trimegah Dana Tetap Syariah",
            investmentManager = "PT Trimegah Asset Management",
            assetType = InvestmentAssetType.REKSADANA_PENDAPATAN_TETAP,
            isSyariah = true,
            navPrice = 1540.35,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 6.85,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_BRI_SERUNI",
            productCode = "BRISP",
            name = "BRI Seruni Pasar Uang III",
            investmentManager = "PT BRI Manajemen Investasi",
            assetType = InvestmentAssetType.REKSADANA_PASAR_UANG,
            isSyariah = false,
            navPrice = 1328.90,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 5.34,
            isLiveFromServer = false
        ),
        LiveMutualFundProduct(
            productId = "RD_BAHANA_LIKA",
            productCode = "BLSA",
            name = "Bahana Likuid Syariah Kelas G",
            investmentManager = "PT Bahana TCW Investment Management",
            assetType = InvestmentAssetType.REKSADANA_PASAR_UANG,
            isSyariah = true,
            navPrice = 1412.18,
            navDateLabel = "NAB Terbaru",
            return1YPercent = 5.20,
            isLiveFromServer = false
        )
    )

    val fallbackCryptoCoins: List<LiveCryptoSearchResult> = listOf(
        LiveCryptoSearchResult("bitcoin", "BTC", "Bitcoin", 1_650_000_000.0, 101_200.0, 0.0, false),
        LiveCryptoSearchResult("ethereum", "ETH", "Ethereum", 58_500_000.0, 3_590.0, 0.0, false),
        LiveCryptoSearchResult("solana", "SOL", "Solana", 3_420_000.0, 210.0, 0.0, false),
        LiveCryptoSearchResult("tether", "USDT", "Tether USDt", 16_300.0, 1.0, 0.0, false),
        LiveCryptoSearchResult("binancecoin", "BNB", "BNB", 11_400_000.0, 700.0, 0.0, false),
        LiveCryptoSearchResult("ripple", "XRP", "XRP", 39_100.0, 2.4, 0.0, false),
        LiveCryptoSearchResult("cardano", "ADA", "Cardano", 17_100.0, 1.05, 0.0, false),
        LiveCryptoSearchResult("dogecoin", "DOGE", "Dogecoin", 6_150.0, 0.38, 0.0, false)
    )

    suspend fun getFxRateToIdr(currencyCode: String): Double = withContext(Dispatchers.IO) {
        val cur = currencyCode.trim().uppercase()
        if (cur == "IDR" || cur.isBlank()) return@withContext 1.0

        val yahooPair = "${cur}IDR=X"
        val yahooRate = fetchYahooChartPrice(yahooPair)?.first
        if (yahooRate != null && yahooRate > 0.0) {
            fxRateToIdrCache[cur] = yahooRate
            return@withContext yahooRate
        }

        val tvSymbol = "FX_IDC:${cur}IDR"
        val tvRate = fetchTradingViewSingleScan("global", tvSymbol)?.nativePrice
        if (tvRate != null && tvRate > 0.0) {
            fxRateToIdrCache[cur] = tvRate
            return@withContext tvRate
        }

        fxRateToIdrCache[cur] ?: 1.0
    }

    suspend fun searchStocks(
        query: String,
        marketRegion: StockMarketRegion
    ): List<LiveStockSearchResult> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val fxRate = if (marketRegion.currency == "IDR") 1.0 else getFxRateToIdr(marketRegion.currency)
        val merged = linkedMapOf<String, LiveStockSearchResult>()

        // 1. Live TradingView Symbol Search v3
        try {
            val encoded = URLEncoder.encode(cleanQuery.ifBlank { "bank" }, "UTF-8")
            val exchParam = when (marketRegion) {
                StockMarketRegion.IDX -> "&exchange=IDX"
                StockMarketRegion.MY -> "&exchange=MYX"
                StockMarketRegion.PH -> "&exchange=PSE"
                StockMarketRegion.US -> ""
            }
            val url = "https://symbol-search.tradingview.com/symbol_search/v3/?text=$encoded&hl=0&lang=en&search_type=stocks&domain=production$exchParam"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Origin", "https://www.tradingview.com")
                .header("Referer", "https://www.tradingview.com/")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val parsed = parseTradingViewSearchJson(body, marketRegion, fxRate)
                    parsed.forEach { item ->
                        merged[item.ticker.uppercase()] = item
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "TradingView search failed: ${e.message}")
        }

        // 2. Live TradingView Scanner to get live close & daily change% for matched tickers
        val tickersToQuote = if (merged.isNotEmpty()) {
            merged.keys.take(12).toList()
        } else {
            fallbackGlobalStocks
                .filter { it.marketCode == marketRegion.code }
                .filter {
                    cleanQuery.isBlank() ||
                        it.ticker.contains(cleanQuery, ignoreCase = true) ||
                        it.companyName.contains(cleanQuery, ignoreCase = true)
                }
                .map { it.ticker }
                .ifEmpty {
                    if (cleanQuery.length in 1..6) listOf(cleanQuery.uppercase()) else emptyList()
                }
        }

        if (tickersToQuote.isNotEmpty()) {
            val fullSymbols = tickersToQuote.map { code ->
                val prefix = merged[code]?.exchange?.takeIf { it.isNotBlank() } ?: marketRegion.tvExchangeFilter
                "$prefix:$code"
            }
            val liveQuotes = fetchTradingViewBatchScan(marketRegion.tvScannerSlug, fullSymbols)
            liveQuotes.forEach { (_, scanItem) ->
                val key = scanItem.ticker.uppercase()
                val existing = merged[key]
                val native = scanItem.nativePrice
                val idr = native * fxRate
                merged[key] = LiveStockSearchResult(
                    ticker = key,
                    companyName = scanItem.companyName.ifBlank { existing?.companyName ?: key },
                    exchange = scanItem.exchange.ifBlank { existing?.exchange ?: marketRegion.tvExchangeFilter },
                    marketCode = marketRegion.code,
                    nativePrice = native,
                    currency = marketRegion.currency,
                    idrPrice = idr,
                    changePercent = scanItem.changePercent,
                    isLiveFromServer = true
                )
            }
        }

        // 3. Direct exact ticker lookup via Yahoo Chart if user typed exact code not yet priced live
        if (cleanQuery.length in 1..8) {
            val upperCode = cleanQuery.uppercase().filter { it.isLetterOrDigit() }
            if (upperCode.isNotBlank() && (merged[upperCode]?.nativePrice ?: 0.0) <= 0.0) {
                val yahooSymbol = "$upperCode${marketRegion.yahooSuffix}"
                val yahooQuote = fetchYahooChartDetailed(yahooSymbol)
                if (yahooQuote != null && yahooQuote.first > 0.0) {
                    val existing = merged[upperCode]
                    merged[upperCode] = LiveStockSearchResult(
                        ticker = upperCode,
                        companyName = yahooQuote.third.ifBlank { existing?.companyName ?: upperCode },
                        exchange = marketRegion.tvExchangeFilter,
                        marketCode = marketRegion.code,
                        nativePrice = yahooQuote.first,
                        currency = marketRegion.currency,
                        idrPrice = yahooQuote.first * fxRate,
                        changePercent = yahooQuote.second,
                        isLiveFromServer = true
                    )
                }
            }
        }

        if (merged.isNotEmpty()) {
            return@withContext merged.values.toList()
        }

        // Offline curated fallback filtered by query
        fallbackGlobalStocks
            .filter { it.marketCode == marketRegion.code }
            .filter {
                cleanQuery.isBlank() ||
                    it.ticker.contains(cleanQuery, ignoreCase = true) ||
                    it.companyName.contains(cleanQuery, ignoreCase = true)
            }
    }

    suspend fun fetchStockQuote(
        ticker: String,
        marketCode: String
    ): LiveStockSearchResult? = withContext(Dispatchers.IO) {
        val region = StockMarketRegion.fromCode(marketCode)
        val cleanCode = ticker.trim().uppercase()
            .substringAfter(":")
            .removeSuffix(".JK")
            .removeSuffix(".KL")
            .removeSuffix(".PS")
        if (cleanCode.isBlank()) return@withContext null

        val fxRate = if (region.currency == "IDR") 1.0 else getFxRateToIdr(region.currency)
        val exchangesToTry = when (region) {
            StockMarketRegion.US -> listOf("NASDAQ:$cleanCode", "NYSE:$cleanCode", "AMEX:$cleanCode")
            else -> listOf("${region.tvExchangeFilter}:$cleanCode")
        }

        val scanResult = fetchTradingViewBatchScan(region.tvScannerSlug, exchangesToTry)
            .values
            .firstOrNull { it.nativePrice > 0.0 }
        if (scanResult != null) {
            return@withContext LiveStockSearchResult(
                ticker = cleanCode,
                companyName = scanResult.companyName.ifBlank { cleanCode },
                exchange = scanResult.exchange.ifBlank { region.tvExchangeFilter },
                marketCode = region.code,
                nativePrice = scanResult.nativePrice,
                currency = region.currency,
                idrPrice = scanResult.nativePrice * fxRate,
                changePercent = scanResult.changePercent,
                isLiveFromServer = true
            )
        }

        val yahooQuote = fetchYahooChartDetailed("$cleanCode${region.yahooSuffix}")
        if (yahooQuote != null && yahooQuote.first > 0.0) {
            return@withContext LiveStockSearchResult(
                ticker = cleanCode,
                companyName = yahooQuote.third.ifBlank { cleanCode },
                exchange = region.tvExchangeFilter,
                marketCode = region.code,
                nativePrice = yahooQuote.first,
                currency = region.currency,
                idrPrice = yahooQuote.first * fxRate,
                changePercent = yahooQuote.second,
                isLiveFromServer = true
            )
        }

        null
    }

    suspend fun searchMutualFunds(
        query: String,
        typeFilter: InvestmentAssetType? = null
    ): List<LiveMutualFundProduct> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val now = System.currentTimeMillis()
        val catalog = if (cachedMutualFunds.isNotEmpty() && (now - lastMutualFundFetchAt) < 300_000L && cleanQuery.isBlank()) {
            cachedMutualFunds
        } else {
            val remoteList = fetchMutualFundsFromServer(cleanQuery)
            if (remoteList.isNotEmpty()) {
                if (cleanQuery.isBlank()) {
                    cachedMutualFunds = remoteList
                    lastMutualFundFetchAt = now
                }
                remoteList
            } else if (cachedMutualFunds.isNotEmpty()) {
                cachedMutualFunds
            } else {
                fallbackMutualFunds
            }
        }

        catalog.filter { item ->
            val matchType = typeFilter == null || item.assetType == typeFilter
            val matchQuery = cleanQuery.isBlank() ||
                item.name.contains(cleanQuery, ignoreCase = true) ||
                item.investmentManager.contains(cleanQuery, ignoreCase = true) ||
                item.productCode.contains(cleanQuery, ignoreCase = true)
            matchType && matchQuery
        }.ifEmpty {
            fallbackMutualFunds.filter { item ->
                val matchType = typeFilter == null || item.assetType == typeFilter
                val matchQuery = cleanQuery.isBlank() ||
                    item.name.contains(cleanQuery, ignoreCase = true) ||
                    item.investmentManager.contains(cleanQuery, ignoreCase = true) ||
                    item.productCode.contains(cleanQuery, ignoreCase = true)
                matchType && matchQuery
            }
        }
    }

    private fun fetchMutualFundsFromServer(query: String): List<LiveMutualFundProduct> {
        // 1. Primary: Bibit Public Products API
        try {
            val encodedQ = URLEncoder.encode(query.trim(), "UTF-8")
            val bibitUrl = if (query.isNotBlank()) {
                "https://api.bibit.id/products/filter?tradable=1&currency=IDR&limit=50&page=1&keyword=$encodedQ"
            } else {
                "https://api.bibit.id/products/filter?tradable=1&currency=IDR&limit=80&page=1"
            }
            val req = Request.Builder()
                .url(bibitUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val parsed = parseBibitProductsJson(body)
                    if (parsed.isNotEmpty()) return parsed
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Bibit products API unavailable: ${e.message}")
        }

        // 2. Secondary: Open Indonesian Mutual Fund directory
        val secondaryUrls = listOf(
            "https://reksadana.risanb.com/v1/reksadana.json",
            "https://raw.githubusercontent.com/risan/reksadana-id/master/data/reksadana.json"
        )
        for (url in secondaryUrls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val parsed = parseRisanReksadanaJson(body)
                        if (parsed.isNotEmpty()) return parsed
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Secondary mutual fund endpoint failed ($url): ${e.message}")
            }
        }

        return emptyList()
    }

    suspend fun fetchGoldPricePerGramIdr(): LiveGoldPriceResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedGoldResult
        if (cached != null && (now - lastGoldFetchAt) < 120_000L && cached.isLiveFromServer) {
            return@withContext cached
        }

        val usdIdr = getFxRateToIdr("USD")

        // 1. Yahoo Finance GC=F (COMEX Gold Futures USD / troy oz)
        val yahooGold = fetchYahooChartPrice("GC=F")
        if (yahooGold != null && yahooGold.first > 100.0) {
            val idrPerGram = (yahooGold.first / TROY_OZ_TO_GRAM) * usdIdr
            return@withContext LiveGoldPriceResult(
                pricePerGramIdr = idrPerGram,
                change24hPercent = yahooGold.second,
                sourceLabel = "Live XAU/IDR",
                isLiveFromServer = true
            ).also {
                cachedGoldResult = it
                lastGoldFetchAt = now
            }
        }

        // 2. TradingView TVC:GOLD
        val tvGold = fetchTradingViewSingleScan("global", "TVC:GOLD")
        if (tvGold != null && tvGold.nativePrice > 100.0) {
            val idrPerGram = (tvGold.nativePrice / TROY_OZ_TO_GRAM) * usdIdr
            return@withContext LiveGoldPriceResult(
                pricePerGramIdr = idrPerGram,
                change24hPercent = tvGold.changePercent,
                sourceLabel = "TradingView XAU/IDR",
                isLiveFromServer = true
            ).also {
                cachedGoldResult = it
                lastGoldFetchAt = now
            }
        }

        LiveGoldPriceResult(
            pricePerGramIdr = 1_520_000.0,
            change24hPercent = 0.0,
            sourceLabel = "Referensi Pasar",
            isLiveFromServer = false
        )
    }

    suspend fun searchCryptoCoins(query: String): List<LiveCryptoSearchResult> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()

        // 1. Try CoinGecko /search + /simple/price
        try {
            if (cleanQuery.isBlank()) {
                val ids = fallbackCryptoCoins.joinToString(",") { it.coinId }
                val priced = fetchCoinGeckoSimplePrices(ids)
                if (priced.isNotEmpty()) {
                    return@withContext fallbackCryptoCoins.map { base ->
                        val live = priced[base.coinId]
                        if (live != null && live.idrPrice > 0.0) {
                            base.copy(
                                idrPrice = live.idrPrice,
                                usdPrice = live.usdPrice,
                                change24hPercent = live.change24hPercent,
                                isLiveFromServer = true
                            )
                        } else base
                    }
                }
            } else {
                val encodedQ = URLEncoder.encode(cleanQuery, "UTF-8")
                val searchReq = Request.Builder()
                    .url("https://api.coingecko.com/api/v3/search?query=$encodedQ")
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                val matches = client.newCall(searchReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        parseCoinGeckoSearchJson(resp.body?.string().orEmpty())
                    } else emptyList()
                }
                if (matches.isNotEmpty()) {
                    val topIds = matches.take(8).joinToString(",") { it.coinId }
                    val prices = fetchCoinGeckoSimplePrices(topIds)
                    return@withContext matches.take(10).map { coin ->
                        val p = prices[coin.coinId]
                        if (p != null) {
                            coin.copy(
                                idrPrice = p.idrPrice,
                                usdPrice = p.usdPrice,
                                change24hPercent = p.change24hPercent,
                                isLiveFromServer = true
                            )
                        } else coin
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "CoinGecko search failed: ${e.message}")
        }

        // 2. TradingView BINANCE USDT fallback for exact symbol query
        if (cleanQuery.length in 2..10) {
            val sym = cleanQuery.uppercase().filter { it.isLetterOrDigit() }
            if (sym.isNotBlank()) {
                val usdIdr = getFxRateToIdr("USD")
                val tvCrypto = fetchTradingViewSingleScan("global", "BINANCE:${sym}USDT")
                if (tvCrypto != null && tvCrypto.nativePrice > 0.0) {
                    return@withContext listOf(
                        LiveCryptoSearchResult(
                            coinId = sym.lowercase(),
                            symbol = sym,
                            name = sym,
                            idrPrice = tvCrypto.nativePrice * usdIdr,
                            usdPrice = tvCrypto.nativePrice,
                            change24hPercent = tvCrypto.changePercent,
                            isLiveFromServer = true
                        )
                    )
                }
            }
        }

        fallbackCryptoCoins.filter {
            cleanQuery.isBlank() ||
                it.symbol.contains(cleanQuery, ignoreCase = true) ||
                it.name.contains(cleanQuery, ignoreCase = true)
        }
    }

    suspend fun fetchCryptoQuote(coinId: String, symbol: String): LiveCryptoSearchResult? = withContext(Dispatchers.IO) {
        val cleanId = coinId.trim().lowercase()
        val cleanSym = symbol.trim().uppercase()
        if (cleanId.isNotBlank()) {
            val prices = fetchCoinGeckoSimplePrices(cleanId)
            val hit = prices[cleanId]
            if (hit != null && hit.idrPrice > 0.0) {
                return@withContext LiveCryptoSearchResult(
                    coinId = cleanId,
                    symbol = cleanSym.ifBlank { cleanId.uppercase() },
                    name = cleanSym.ifBlank { cleanId },
                    idrPrice = hit.idrPrice,
                    usdPrice = hit.usdPrice,
                    change24hPercent = hit.change24hPercent,
                    isLiveFromServer = true
                )
            }
        }

        if (cleanSym.isNotBlank()) {
            val usdIdr = getFxRateToIdr("USD")
            val tvCrypto = fetchTradingViewSingleScan("global", "BINANCE:${cleanSym}USDT")
            if (tvCrypto != null && tvCrypto.nativePrice > 0.0) {
                return@withContext LiveCryptoSearchResult(
                    coinId = cleanId.ifBlank { cleanSym.lowercase() },
                    symbol = cleanSym,
                    name = cleanSym,
                    idrPrice = tvCrypto.nativePrice * usdIdr,
                    usdPrice = tvCrypto.nativePrice,
                    change24hPercent = tvCrypto.changePercent,
                    isLiveFromServer = true
                )
            }
            val yahooCrypto = fetchYahooChartPrice("$cleanSym-USD")
            if (yahooCrypto != null && yahooCrypto.first > 0.0) {
                return@withContext LiveCryptoSearchResult(
                    coinId = cleanId.ifBlank { cleanSym.lowercase() },
                    symbol = cleanSym,
                    name = cleanSym,
                    idrPrice = yahooCrypto.first * usdIdr,
                    usdPrice = yahooCrypto.first,
                    change24hPercent = yahooCrypto.second,
                    isLiveFromServer = true
                )
            }
        }

        null
    }

    suspend fun refreshAllInvestmentPrices(assets: List<InvestmentAsset>): Map<String, PortfolioLivePriceUpdate> =
        withContext(Dispatchers.IO) {
            val updates = mutableMapOf<String, PortfolioLivePriceUpdate>()
            val now = System.currentTimeMillis()
            val liveAssets = assets.filter { it.isAutoLivePrice && !it.isDeleted }
            if (liveAssets.isEmpty()) return@withContext updates

            // 1. Batch Stocks per market
            liveAssets.filter { it.assetType == InvestmentAssetType.SAHAM && it.cleanTicker.isNotBlank() }
                .groupBy { StockMarketRegion.fromCode(it.market) }
                .forEach { (region, regionAssets) ->
                    val fxRate = if (region.currency == "IDR") 1.0 else getFxRateToIdr(region.currency)
                    val symbols = regionAssets.map { "${region.tvExchangeFilter}:${it.cleanTicker}" }.distinct()
                    val scanQuotes = fetchTradingViewBatchScan(region.tvScannerSlug, symbols)

                    regionAssets.forEach { asset ->
                        val scanHit = scanQuotes[asset.cleanTicker.uppercase()]
                            ?: scanQuotes["${region.tvExchangeFilter}:${asset.cleanTicker}"]
                        if (scanHit != null && scanHit.nativePrice > 0.0) {
                            updates[asset.id] = PortfolioLivePriceUpdate(
                                assetId = asset.id,
                                newPriceIdr = scanHit.nativePrice * fxRate,
                                dailyChangePercent = scanHit.changePercent,
                                syncedAt = now
                            )
                        } else {
                            val fallbackQuote = fetchStockQuote(asset.cleanTicker, region.code)
                            if (fallbackQuote != null && fallbackQuote.idrPrice > 0.0) {
                                updates[asset.id] = PortfolioLivePriceUpdate(
                                    assetId = asset.id,
                                    newPriceIdr = fallbackQuote.idrPrice,
                                    dailyChangePercent = fallbackQuote.changePercent,
                                    syncedAt = now
                                )
                            }
                        }
                    }
                }

            // 2. Mutual Funds (match against live server catalog by product code / externalProductId / name)
            val mfAssets = liveAssets.filter { it.assetType.isMutualFund }
            if (mfAssets.isNotEmpty()) {
                val liveFunds = fetchMutualFundsFromServer("")
                if (liveFunds.isNotEmpty()) {
                    cachedMutualFunds = liveFunds
                    lastMutualFundFetchAt = now
                    mfAssets.forEach { asset ->
                        val match = liveFunds.firstOrNull { f ->
                            (asset.externalProductId.isNotBlank() &&
                                (f.productId.equals(asset.externalProductId, ignoreCase = true) ||
                                    f.productCode.equals(asset.externalProductId, ignoreCase = true))) ||
                                (asset.cleanTicker.isNotBlank() &&
                                    f.productCode.equals(asset.cleanTicker, ignoreCase = true)) ||
                                f.name.equals(asset.name, ignoreCase = true) ||
                                f.name.contains(asset.name, ignoreCase = true)
                        }
                        if (match != null && match.navPrice > 0.0) {
                            updates[asset.id] = PortfolioLivePriceUpdate(
                                assetId = asset.id,
                                newPriceIdr = match.navPrice,
                                dailyChangePercent = match.return1YPercent,
                                syncedAt = now
                            )
                        }
                    }
                }
            }

            // 3. Gold
            val goldAssets = liveAssets.filter { it.assetType == InvestmentAssetType.EMAS }
            if (goldAssets.isNotEmpty()) {
                val goldQuote = fetchGoldPricePerGramIdr()
                if (goldQuote.isLiveFromServer && goldQuote.pricePerGramIdr > 0.0) {
                    goldAssets.forEach { asset ->
                        updates[asset.id] = PortfolioLivePriceUpdate(
                            assetId = asset.id,
                            newPriceIdr = goldQuote.pricePerGramIdr,
                            dailyChangePercent = goldQuote.change24hPercent,
                            syncedAt = now
                        )
                    }
                }
            }

            // 4. Crypto
            val cryptoAssets = liveAssets.filter { it.assetType == InvestmentAssetType.CRYPTO }
            if (cryptoAssets.isNotEmpty()) {
                val ids = cryptoAssets.mapNotNull { it.externalProductId.trim().lowercase().takeIf { id -> id.isNotBlank() } }.distinct()
                val batchPrices = if (ids.isNotEmpty()) fetchCoinGeckoSimplePrices(ids.joinToString(",")) else emptyMap()
                cryptoAssets.forEach { asset ->
                    val extId = asset.externalProductId.trim().lowercase()
                    val hit = batchPrices[extId]
                    if (hit != null && hit.idrPrice > 0.0) {
                        updates[asset.id] = PortfolioLivePriceUpdate(
                            assetId = asset.id,
                            newPriceIdr = hit.idrPrice,
                            dailyChangePercent = hit.change24hPercent,
                            syncedAt = now
                        )
                    } else if (asset.cleanTicker.isNotBlank()) {
                        val single = fetchCryptoQuote(extId, asset.cleanTicker)
                        if (single != null && single.idrPrice > 0.0) {
                            updates[asset.id] = PortfolioLivePriceUpdate(
                                assetId = asset.id,
                                newPriceIdr = single.idrPrice,
                                dailyChangePercent = single.change24hPercent,
                                syncedAt = now
                            )
                        }
                    }
                }
            }

            updates
        }

    // ==================== HTTP HELPERS & PURE TESTABLE PARSERS ====================

    private fun fetchCoinGeckoSimplePrices(commaIds: String): Map<String, LiveCryptoSearchResult> {
        if (commaIds.isBlank()) return emptyMap()
        return try {
            val encodedIds = URLEncoder.encode(commaIds, "UTF-8")
            val url = "https://api.coingecko.com/api/v3/simple/price?ids=$encodedIds&vs_currencies=idr,usd&include_24hr_change=true"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyMap()
                parseCoinGeckoSimplePriceJson(resp.body?.string().orEmpty())
            }
        } catch (e: Exception) {
            Log.d(TAG, "CoinGecko simple price error: ${e.message}")
            emptyMap()
        }
    }

    private fun fetchTradingViewSingleScan(scannerSlug: String, fullSymbol: String): LiveStockSearchResult? {
        val batch = fetchTradingViewBatchScan(scannerSlug, listOf(fullSymbol))
        return batch[fullSymbol] ?: batch[fullSymbol.substringAfter(":")]
    }

    private fun fetchTradingViewBatchScan(
        scannerSlug: String,
        fullSymbols: List<String>
    ): Map<String, LiveStockSearchResult> {
        if (fullSymbols.isEmpty()) return emptyMap()
        return try {
            val bodyJson = JSONObject().apply {
                put("symbols", JSONObject().apply {
                    put("tickers", JSONArray().apply { fullSymbols.forEach { put(it) } })
                })
                put("columns", JSONArray().apply {
                    put("name")
                    put("description")
                    put("close")
                    put("change")
                    put("currency")
                })
            }.toString()

            val req = Request.Builder()
                .url("https://scanner.tradingview.com/$scannerSlug/scan")
                .post(bodyJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .header("User-Agent", USER_AGENT)
                .header("Origin", "https://www.tradingview.com")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyMap()
                parseTradingViewScanQuotes(resp.body?.string().orEmpty())
            }
        } catch (e: Exception) {
            Log.d(TAG, "TradingView scan error ($scannerSlug): ${e.message}")
            emptyMap()
        }
    }

    private fun fetchYahooChartPrice(yahooSymbol: String): Pair<Double, Double>? {
        val detailed = fetchYahooChartDetailed(yahooSymbol) ?: return null
        return detailed.first to detailed.second
    }

    private fun fetchYahooChartDetailed(yahooSymbol: String): Triple<Double, Double, String>? {
        return try {
            val encoded = URLEncoder.encode(yahooSymbol, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=1d&range=2d"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                parseYahooChartJson(resp.body?.string().orEmpty())
            }
        } catch (e: Exception) {
            Log.d(TAG, "Yahoo chart error ($yahooSymbol): ${e.message}")
            null
        }
    }

    fun parseTradingViewSearchJson(
        jsonStr: String,
        region: StockMarketRegion,
        fxRateToIdr: Double = 1.0
    ): List<LiveStockSearchResult> {
        if (jsonStr.isBlank()) return emptyList()
        return try {
            val arr = if (jsonStr.trim().startsWith("[")) {
                JSONArray(jsonStr)
            } else {
                JSONObject(jsonStr).optJSONArray("symbols") ?: return emptyList()
            }
            val list = mutableListOf<LiveStockSearchResult>()
            val usExchanges = setOf("NASDAQ", "NYSE", "AMEX")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rawSymbol = o.optString("symbol").replace("<em>", "").replace("</em>", "").trim()
                val rawExch = o.optString("exchange").replace("<em>", "").replace("</em>", "").trim().uppercase()
                val rawDesc = o.optString("description").replace("<em>", "").replace("</em>", "").trim()
                if (rawSymbol.isBlank()) continue
                if (region == StockMarketRegion.US && rawExch.isNotBlank() && rawExch !in usExchanges) continue
                if (region != StockMarketRegion.US && rawExch.isNotBlank() && !rawExch.equals(region.tvExchangeFilter, ignoreCase = true)) continue
                val cleanCode = rawSymbol.uppercase().substringAfter(":")
                list.add(
                    LiveStockSearchResult(
                        ticker = cleanCode,
                        companyName = rawDesc.ifBlank { cleanCode },
                        exchange = rawExch.ifBlank { region.tvExchangeFilter },
                        marketCode = region.code,
                        nativePrice = 0.0,
                        currency = region.currency,
                        idrPrice = 0.0,
                        changePercent = 0.0,
                        isLiveFromServer = true
                    )
                )
            }
            list.distinctBy { it.ticker }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseTradingViewScanQuotes(jsonStr: String): Map<String, LiveStockSearchResult> {
        if (jsonStr.isBlank()) return emptyMap()
        return try {
            val root = JSONObject(jsonStr)
            val dataArr = root.optJSONArray("data") ?: return emptyMap()
            val out = mutableMapOf<String, LiveStockSearchResult>()
            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                val fullSym = item.optString("s")
                val dArr = item.optJSONArray("d") ?: continue
                if (dArr.length() < 3) continue
                val ticker = dArr.optString(0).ifBlank { fullSym.substringAfter(":") }.uppercase()
                val desc = dArr.optString(1)
                val close = dArr.optDouble(2, 0.0)
                val change = dArr.optDouble(3, 0.0)
                val currency = dArr.optString(4, "IDR").ifBlank { "IDR" }
                if (close <= 0.0 || close.isNaN()) continue
                val exchange = fullSym.substringBefore(":", "")
                val result = LiveStockSearchResult(
                    ticker = ticker,
                    companyName = desc,
                    exchange = exchange,
                    marketCode = when (exchange.uppercase()) {
                        "IDX" -> "IDX"
                        "MYX" -> "MY"
                        "PSE" -> "PH"
                        else -> "US"
                    },
                    nativePrice = close,
                    currency = currency,
                    idrPrice = close,
                    changePercent = if (change.isNaN()) 0.0 else change,
                    isLiveFromServer = true
                )
                out[fullSym] = result
                out[ticker] = result
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun parseYahooChartJson(jsonStr: String): Triple<Double, Double, String>? {
        if (jsonStr.isBlank()) return null
        return try {
            val root = JSONObject(jsonStr)
            val resultArr = root.optJSONObject("chart")?.optJSONArray("result") ?: return null
            if (resultArr.length() == 0) return null
            val first = resultArr.getJSONObject(0)
            val meta = first.optJSONObject("meta") ?: return null
            val price = meta.optDouble("regularMarketPrice", 0.0)
            if (price <= 0.0 || price.isNaN()) return null
            val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
            val changePct = if (prevClose > 0.0 && abs(prevClose) > 1e-6) {
                ((price - prevClose) / prevClose) * 100.0
            } else 0.0
            val name = meta.optString("longName").ifBlank { meta.optString("shortName") }
            Triple(price, changePct, name)
        } catch (_: Exception) {
            null
        }
    }

    fun parseBibitProductsJson(jsonStr: String): List<LiveMutualFundProduct> {
        if (jsonStr.isBlank()) return emptyList()
        return try {
            val trimmed = jsonStr.trim()
            val itemsArr: JSONArray = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> {
                    val root = JSONObject(trimmed)
                    root.optJSONArray("data")
                        ?: root.optJSONObject("data")?.optJSONArray("products")
                        ?: root.optJSONObject("data")?.optJSONArray("items")
                        ?: root.optJSONArray("products")
                        ?: root.optJSONArray("results")
                        ?: return emptyList()
                }
            }
            val list = mutableListOf<LiveMutualFundProduct>()
            for (i in 0 until itemsArr.length()) {
                val o = itemsArr.optJSONObject(i) ?: continue
                val name = o.optString("name").ifBlank { o.optString("product_name") }.trim()
                if (name.isBlank()) continue
                val code = o.optString("symbol").ifBlank { o.optString("code") }.trim()
                val id = o.optString("id").ifBlank { code.ifBlank { name.take(16) } }
                val miObj = o.optJSONObject("investment_manager") ?: o.optJSONObject("manager")
                val manager = miObj?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: o.optString("mi").ifBlank {
                        o.optString("investment_manager_name").ifBlank {
                            o.optString("manager_name")
                        }
                    }

                val navObj = o.optJSONObject("nav")
                val navPrice = when {
                    navObj != null -> navObj.optDouble("value", navObj.optDouble("nav", 0.0))
                    o.has("nav") -> o.optDouble("nav", 0.0)
                    o.has("last_nav") -> o.optDouble("last_nav", 0.0)
                    else -> o.optDouble("price", 0.0)
                }
                if (navPrice <= 0.0 || navPrice.isNaN()) continue

                val rawDate = navObj?.optString("date")
                    ?: o.optString("nav_date").ifBlank { o.optString("last_nav_date") }
                val typeStr = o.optString("type").ifBlank { o.optString("category") }
                val assetType = mapMutualFundCategory(typeStr, name)
                val isSyariah = o.optBoolean("shariah", o.optBoolean("is_syariah", name.contains("Syariah", ignoreCase = true)))
                val ret1y = o.optJSONObject("return")?.optDouble("1y", 0.0)
                    ?: o.optDouble("1y", o.optDouble("return_1y", 0.0))

                list.add(
                    LiveMutualFundProduct(
                        productId = id,
                        productCode = code.ifBlank { id },
                        name = name,
                        investmentManager = manager,
                        assetType = assetType,
                        isSyariah = isSyariah,
                        navPrice = navPrice,
                        navDateLabel = formatNavDateLabel(rawDate),
                        return1YPercent = if (ret1y.isNaN()) 0.0 else ret1y,
                        isLiveFromServer = true
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseRisanReksadanaJson(jsonStr: String): List<LiveMutualFundProduct> {
        if (jsonStr.isBlank()) return emptyList()
        return try {
            val trimmed = jsonStr.trim()
            val arr = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("data") ?: root.optJSONArray("reksadana") ?: return emptyList()
            }
            val list = mutableListOf<LiveMutualFundProduct>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").ifBlank { o.optString("nama") }.trim()
                if (name.isBlank()) continue
                val code = o.optString("code").ifBlank { o.optString("kode") }.trim()
                val manager = o.optString("manager").ifBlank { o.optString("mi") }.ifBlank { o.optString("manajer_investasi") }
                val nav = o.optDouble("nav", o.optDouble("nab", 0.0))
                if (nav <= 0.0 || nav.isNaN()) continue
                val typeStr = o.optString("type").ifBlank { o.optString("jenis") }
                val rawDate = o.optString("date").ifBlank { o.optString("tanggal") }
                val syariah = o.optBoolean("syariah", name.contains("Syariah", ignoreCase = true))
                list.add(
                    LiveMutualFundProduct(
                        productId = code.ifBlank { "RD_${i}" },
                        productCode = code.ifBlank { "RD_${i}" },
                        name = name,
                        investmentManager = manager,
                        assetType = mapMutualFundCategory(typeStr, name),
                        isSyariah = syariah,
                        navPrice = nav,
                        navDateLabel = formatNavDateLabel(rawDate),
                        return1YPercent = o.optDouble("return_1y", 0.0),
                        isLiveFromServer = true
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseCoinGeckoSearchJson(jsonStr: String): List<LiveCryptoSearchResult> {
        if (jsonStr.isBlank()) return emptyList()
        return try {
            val coins = JSONObject(jsonStr).optJSONArray("coins") ?: return emptyList()
            val out = mutableListOf<LiveCryptoSearchResult>()
            for (i in 0 until coins.length()) {
                val o = coins.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val sym = o.optString("symbol").trim().uppercase()
                val name = o.optString("name").trim()
                if (id.isNotBlank() && sym.isNotBlank()) {
                    out.add(
                        LiveCryptoSearchResult(
                            coinId = id,
                            symbol = sym,
                            name = name.ifBlank { sym },
                            isLiveFromServer = true
                        )
                    )
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseCoinGeckoSimplePriceJson(jsonStr: String): Map<String, LiveCryptoSearchResult> {
        if (jsonStr.isBlank()) return emptyMap()
        return try {
            val root = JSONObject(jsonStr)
            val out = mutableMapOf<String, LiveCryptoSearchResult>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val coinId = keys.next()
                val o = root.optJSONObject(coinId) ?: continue
                val idr = o.optDouble("idr", 0.0)
                val usd = o.optDouble("usd", 0.0)
                val chg = o.optDouble("idr_24h_change", o.optDouble("usd_24h_change", 0.0))
                if (idr > 0.0 || usd > 0.0) {
                    val effectiveIdr = if (idr > 0.0) idr else usd * (fxRateToIdrCache["USD"] ?: 16_300.0)
                    out[coinId] = LiveCryptoSearchResult(
                        coinId = coinId,
                        symbol = coinId.uppercase(),
                        name = coinId,
                        idrPrice = effectiveIdr,
                        usdPrice = usd,
                        change24hPercent = if (chg.isNaN()) 0.0 else chg,
                        isLiveFromServer = true
                    )
                }
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun mapMutualFundCategory(rawType: String, name: String): InvestmentAssetType {
        val combined = "$rawType $name".lowercase(Locale.US)
        return when {
            combined.contains("money market") || combined.contains("pasar uang") || combined.contains("kas") ->
                InvestmentAssetType.REKSADANA_PASAR_UANG
            combined.contains("fixed income") || combined.contains("pendapatan tetap") || combined.contains("obligasi") ->
                InvestmentAssetType.REKSADANA_PENDAPATAN_TETAP
            combined.contains("mixed") || combined.contains("campuran") ->
                InvestmentAssetType.REKSADANA_CAMPURAN
            combined.contains("equity") || combined.contains("saham") || combined.contains("index") || combined.contains("indeks") ->
                InvestmentAssetType.REKSADANA_SAHAM
            else -> InvestmentAssetType.REKSADANA_PASAR_UANG
        }
    }

    private fun formatNavDateLabel(rawDate: String): String {
        if (rawDate.isBlank()) {
            return SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())
        }
        return rawDate.take(10)
    }
}
