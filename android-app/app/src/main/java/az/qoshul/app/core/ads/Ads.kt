package az.qoshul.app.core.ads

/*
 * ════════════════════════════════════════════════════════════════════
 * Loop 31 (sahib direktivi 2026-12-04) — REKLAMLAR SİSTEMİ.
 *
 * Sahib: „reklamlar sistemi də əlavə et, google ads və brevo mail
 * əlavə olunacaq sonradan“ → sistem İNDİ tam işləyir EV reklamları
 * üzərində (partnyor təklifləri + yaxınlaşan tədbirlər), Google Ads
 * üçün isə PROVAYDER NÖQTƏSİ hazırdır:
 *
 *   AdProvider (interfeys) ── HouseAdsProvider (EV — aktiv)
 *                        └── GoogleAdsProvider (STUB — Google Ads SDK
 *                            əlavə olunanda implementasiya burada doldu-
 *                            rulacaq; load() indi null qaytarır = „reklam
 *                            yoxdur“, fallback avtomatik ev reklamına düşür).
 *
 * Tezlik limiti (AdsGate): feed-də FEED_INTERVAL item-dən bir kart,
 * gündə FEED_DAILY_CAP impressiya; mükafatlı reklam gündə
 * REWARDED_DAILY_CAP (hər biri +AdsConfig.REWARDED_XP Coin).
 * Bütün hadisələr analitikaya düşür (ad_impression / ad_click / ad_reward).
 * ════════════════════════════════════════════════════════════════════
 */

import az.qoshul.app.core.analytics.Analytics
import az.qoshul.app.core.model.AdItem
import az.qoshul.app.core.model.AdPlacement
import az.qoshul.app.core.model.AdsConfig

/** Reklam provayderi — məzmun mənbəyi. Yeni provayder (Google Ads) bu
 *  interfeysi implement edib AdsManager.providers siyahısına düşür. */
interface AdProvider {
    val id: String
    suspend fun load(placement: AdPlacement): AdItem?
}

/**
 * EV reklamı — partnyor təklifləri və yaxınlaşan tədbirlər.
 * Məzmun engine state-indən gəlir (offers + gələcək eventlər).
 */
class HouseAdsProvider(
    private val offers: List<AdItem>,
    private val events: List<AdItem>,
) : AdProvider {
    override val id: String = "house"

    override suspend fun load(placement: AdPlacement): AdItem? {
        val pool = if (offers.isNotEmpty() && (placement != AdPlacement.REWARDED || events.isEmpty())) {
            offers
        } else {
            events
        }
        if (pool.isEmpty()) return null
        // deterministik seçim — sessiya boyu davamlı (təsadüfi sıçrayış YOX)
        return pool[(System.currentTimeMillis() / 60_000 % pool.size).toInt()]
    }
}

/**
 * GOOGLE ADS PROVAYDERİ — İNTEQRASİYA NÖQTƏSİ (STUB).
 * Sahib direktivi: Google Ads sonradan əlavə olunacaq. SDK əlavə
 * olunanda: (1) build.gradle.kts dependency, (2) AndroidManifest
 * AdMob APP_ID, (3) load() içində NativeAd/Banner yükləmə və AdItem-ə
 * çevirmə. İndi null qaytarır — AdsManager avtomatik ev reklamına düşür.
 */
class GoogleAdsProvider : AdProvider {
    override val id: String = "google_ads"
    override suspend fun load(placement: AdPlacement): AdItem? = null
}

/**
 * Reklam qapısı — tezlik limiti (pure funksiyalar; JVM testləri ilə
 * qorunur). Göstərilən günlük sayı engine-də saxlanılır və gün
 * dəyişəndə sıfırlanır.
 */
object AdsGate {

    /** Feed-də bu indeksdə reklam kartı olmalıdırmı? */
    fun feedSlot(itemIndex: Int): Boolean =
        itemIndex > 0 && itemIndex % AdsConfig.FEED_INTERVAL == 0

    /** Gün limiti çatıbmu? */
    fun underDailyCap(shownToday: Int, cap: Int): Boolean = shownToday < cap

    /** Mükafatlı reklam üçün qalan baxış sayı. */
    fun rewardedLeft(watchedToday: Int): Int =
        (AdsConfig.REWARDED_DAILY_CAP - watchedToday).coerceAtLeast(0)
}

/** Reklam meneceri — provayderlər + limitlər + analitika. */
object AdsManager {

    /** Aktiv provayder sırası: əvvəl Google Ads (gələcəkdə), sonra ev. */
    val providers: List<AdProvider> = listOf(GoogleAdsProvider())

    /**
     * Yerləşdirmə üçün reklam yüklə — GoogleAdsProvider (indi null) →
     * HouseAdsProvider fallback. Heç biri yoxdursa null (reklam göstəril-məz).
     */
    suspend fun load(placement: AdPlacement, house: HouseAdsProvider): AdItem? {
        for (p in providers) {
            val item = runCatching { p.load(placement) }.getOrNull()
            if (item != null) return item
        }
        return runCatching { house.load(placement) }.getOrNull()
    }

    /** Impressiya — analitikaya düşür (göstərilmə anı). */
    fun onImpression(placement: AdPlacement) {
        Analytics.adImpression(placement.name)
    }

    /** Klik — analitikaya düşür. */
    fun onClick(placement: AdPlacement, adId: String) {
        Analytics.adClick(placement.name, adId)
    }

    /** Mükafat verildi — analitikaya düşür. */
    fun onReward(placement: AdPlacement, xp: Int) {
        Analytics.adReward(placement.name, xp)
    }
}
