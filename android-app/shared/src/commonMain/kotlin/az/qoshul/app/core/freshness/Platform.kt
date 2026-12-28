package az.qoshul.app.core.freshness

/**
 * Loop 82 — expect/actual NÜMUNƏSİ (rəsmi sənədin "narrow common declaration"
 * qaydasına uyğun): platformanın ADINI verən bir bəyanat. Bu, expect/actual-in
 * CANLI sübutudur: commonMain-də gövdə YOX, hər platformada actual VAR —
 * CI-də :shared:compileKotlinIosArm64 bu cütlüyün tamlığını yoxlayır.
 *
 * Production koda təsiri SIFIR (yalnız platforma etiketi); əsas saat/disk
 * asılılıqları inject olunur (bax Freshness.Clock) — sənəddəki "avoid wrapping
 * entire host SDKs behind expect/actual" qaydasına əməl.
 */
expect fun platformLabel(): String
