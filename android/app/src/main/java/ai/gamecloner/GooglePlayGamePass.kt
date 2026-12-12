package ai.gamecloner

import android.app.Activity
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Google Play subscription client.
 * Entitlements are granted only by the server after Google Play Developer API verification.
 */
internal class GooglePlayGamePass(
    private val activity: Activity,
    private val apiUrl: String,
    private val sessionToken: String,
    private val username: String,
    private val onMessage: (String) -> Unit
) : PurchasesUpdatedListener {
    companion object {
        const val PRODUCT_ID = "gamepass_yearly"
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val billingClient = BillingClient.newBuilder(activity)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun purchase() {
        if (billingClient.isReady) {
            checkExistingThenLaunch()
        } else {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        checkExistingThenLaunch()
                    } else {
                        onMessage("Google Play bağlantısı kurulamadı: ${result.debugMessage}")
                    }
                }

                override fun onBillingServiceDisconnected() {
                    onMessage("Google Play bağlantısı kesildi. Yeniden deneyebilirsin.")
                }
            })
        }
    }

    private fun loadProductAndLaunch() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                onMessage("GamePass ürünü alınamadı: ${result.debugMessage}")
                return@queryProductDetailsAsync
            }
            val details = detailsResult.productDetailsList.firstOrNull()
            val offer = details?.subscriptionOfferDetails?.firstOrNull {
                it.pricingPhases.pricingPhaseList.lastOrNull()?.billingPeriod == "P1Y"
            }
            if (details == null || offer == null) {
                onMessage("GamePass yıllık aboneliği mağazada bulunamadı. Ürün ve yıllık plan ayarlarını kontrol edin.")
                return@queryProductDetailsAsync
            }
            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(details)
                            .setOfferToken(offer.offerToken)
                            .build()
                    )
                )
                .setObfuscatedAccountId(
                    MessageDigest.getInstance("SHA-256")
                        .digest(username.lowercase().toByteArray(Charsets.UTF_8))
                        .joinToString("") { "%02x".format(it) }
                )
                .build()
            activity.runOnUiThread {
                val launchResult = billingClient.launchBillingFlow(activity, flowParams)
                if (launchResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    onMessage("Satın alma ekranı açılamadı: ${launchResult.debugMessage}")
                }
            }
        }
    }

    private fun checkExistingThenLaunch() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                onMessage("Mevcut GamePass kontrol edilemedi: ${result.debugMessage}")
                return@queryPurchasesAsync
            }
            val existing = purchases.firstOrNull {
                it.products.contains(PRODUCT_ID) && it.purchaseState == Purchase.PurchaseState.PURCHASED
            }
            if (existing != null) {
                verifyOnServer(existing)
                onMessage("Mevcut GamePass satın alımı bulundu; hesap doğrulaması yapılıyor.")
                return@queryPurchasesAsync
            }
            val pending = purchases.any {
                it.products.contains(PRODUCT_ID) && it.purchaseState == Purchase.PurchaseState.PENDING
            }
            if (pending) {
                onMessage("GamePass ödemen beklemede. Yeni satın alma başlatılmadı.")
                return@queryPurchasesAsync
            }
            loadProductAndLaunch()
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases.orEmpty().forEach { purchase ->
                when (purchase.purchaseState) {
                    Purchase.PurchaseState.PURCHASED -> verifyOnServer(purchase)
                    Purchase.PurchaseState.PENDING -> onMessage("Ödeme beklemede. Ödeme tamamlanınca GamePass etkinleşecek.")
                    else -> onMessage("Satın alma tamamlanmadı.")
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> onMessage("Satın alma iptal edildi.")
            else -> onMessage("Satın alma hatası: ${result.debugMessage}")
        }
    }

    private fun verifyOnServer(purchase: Purchase) {
        if (!purchase.products.contains(PRODUCT_ID) || purchase.purchaseToken.isBlank()) return
        executor.execute {
            val response = runCatching {
                val body = JSONObject()
                    .put("purchase_token", purchase.purchaseToken)
                    .toString()
                AccountApi(apiUrl).post("/gamepass/verify", body, sessionToken)
            }
            activity.runOnUiThread {
                response.onSuccess {
                    onMessage("GamePass doğrulandı ve hesabına bağlandı!")
                }.onFailure {
                    onMessage("Ödeme doğrulanamadı; üyelik açılmadı. Tekrar deneyebilirsin. (${it.message})")
                }
            }
        }
    }

    fun close() {
        if (billingClient.isReady) billingClient.endConnection()
        executor.shutdown()
    }
}
