package az.qoshul.app.core.ui

import androidx.compose.runtime.Composable
import az.qoshul.app.core.data.Taxonomy

/**
 * STATUSA BAĞLI DİNAMİK SAHƏLƏR (Loop 22, Faza IV — sahib direktivi):
 * „Status seçimindən sonra açılan alt sahələr ciddi şəkildə status
 * parametrlərinə bağlanmalıdır. «Məktəbli» statusu seçildikdə, növbəti
 * sahə yalnız «Məktəb adı» siyahısını (axtarışlı drop-down) göstərməlidir.
 * «Tələbə» statusu seçildikdə, növbəti sahə sırf «Universitet adı»
 * siyahısını təqdim etməlidir. Digər statuslar üçün də bu məntiqlə
 * uyğun sahələr formalaşdırılmalıdır.“
 *
 * Onboarding (AboutStep) və Profil redaktəsi HƏR İKİSİ bu komponentdən
 * istifadə edir — status→sahə məntiqi tək yerdədir (DRY).
 */

/** Statusa görə təhsil sahəsinin etiketi (status təhsillə bağlı deyilsə null). */
fun statusEducationLabel(status: String): String? = when (status) {
    STATUS_SCHOOL -> "Məktəb adı"
    STATUS_STUDENT -> "Universitet adı"
    else -> null
}

/** Statusa görə iş sahəsinin etiketi (status işlə bağlı deyilsə null). */
fun statusWorkLabel(status: String): String? = when (status) {
    STATUS_WORKING, STATUS_JOB_SEEKING, STATUS_FREELANCER -> "İş sahəsi"
    STATUS_ENTREPRENEUR -> "Fəaliyyət sahəsi"
    else -> null
}

// Kanonik status ID-ləri (Taxonomy.statuses ilə eyni dəyərlər — adlandırılmış
// sabitlər magic string-lərin təkrarına yol vermir).
private const val STATUS_SCHOOL = "school"
private const val STATUS_STUDENT = "student"
private const val STATUS_WORKING = "working"
private const val STATUS_JOB_SEEKING = "job_seeking"
private const val STATUS_ENTREPRENEUR = "entrepreneur"
private const val STATUS_FREELANCER = "freelancer"

/**
 * Statusa bağlı sahələr: „Məktəbli“ → YALNIZ Məktəb adı (axtarışlı
 * drop-down); „Tələbə“ → YALNIZ Universitet adı; iş statusları → İş
 * sahəsi; „Digər“ → heç bir alt sahə.
 */
@Composable
fun StatusDependentFields(
    status: String,
    education: String,
    work: String,
    onEducation: (String) -> Unit,
    onWork: (String) -> Unit,
) {
    statusEducationLabel(status)?.let { label ->
        SearchDropDown(
            label = label,
            // 0048: DB mənbə (ServerDataSource) — Taxonomy yalnız fallback
            options = if (status == STATUS_SCHOOL) az.qoshul.app.core.data.ServerDataSource.schools
            else az.qoshul.app.core.data.ServerDataSource.universities,
            selected = education,
            allowEmpty = true,
            emptyLabel = "Seçilməyib",
            onPick = onEducation,
        )
    }
    statusWorkLabel(status)?.let { label ->
        SearchDropDown(
            label = label,
            options = az.qoshul.app.core.data.ServerDataSource.workFields,
            selected = work,
            allowEmpty = true,
            emptyLabel = "Seçilməyib",
            onPick = onWork,
        )
    }
}
