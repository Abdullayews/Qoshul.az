// Qoshul.az native (Kotlin + Jetpack Compose) — D-036.
// Kök build faylı; versiyalar gradle/libs.versions.toml-də mərkəzləşib.
plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9+: Kotlin daxili dəstək (built-in) — kotlin.android plugin silinib
    alias(libs.plugins.kotlin.compose) apply false
    // Loop 34 (KMP mərhələ 1): shared modulu — versiyalar burada pinlənir
    // (subproject-də versiyasız tətbiq classpath konfliktini aradan qaldırır)
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
}
