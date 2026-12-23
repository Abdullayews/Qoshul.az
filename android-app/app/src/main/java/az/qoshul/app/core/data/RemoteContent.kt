package az.qoshul.app.core.data

import az.qoshul.app.core.model.CategoryGroupData
import az.qoshul.app.core.model.City

/**
 * MƏZMUN HALIQASI (0046): taksonomiya ARTIQ serverdən gəlir
 * ([TaxonomyRemote] → [load_taxonomy] RPC). Bu obyekt hər oxunuşda GÜNCƏL
 * dəyəri qaytarır — offline/rejim kəsiləndə [Taxonomy] builtin dəyərləri
 * fallback olaraq qalır (APK-dakı son seed). NIA (Now in Android) tərzi:
 * state bir yerdə, immutable siyahılar, @Volatile görünüş.
 */
object RemoteContent {

    @Volatile private var citiesV: List<City> = Taxonomy.cities
    @Volatile private var groupsV: List<CategoryGroupData> = Taxonomy.categoryGroups
    @Volatile private var statusLabelsV: Map<String, String> = Taxonomy.statusLabels
    @Volatile private var universitiesV: List<String> = Taxonomy.universities
    @Volatile private var schoolsV: List<String> = Taxonomy.schools
    @Volatile private var workFieldsV: List<String> = Taxonomy.workFields
    @Volatile private var languageOptionsV: List<String> = Taxonomy.languageOptions
    @Volatile private var languageLevelsV: List<String> = Taxonomy.languageLevels
    @Volatile private var goalsV: List<String> = Taxonomy.goals
    @Volatile private var availabilityV: List<String> = Taxonomy.availabilityOptions
    @Volatile private var groupSizesV: List<String> = Taxonomy.groupSizes
    @Volatile private var budgetsV: List<String> = Taxonomy.budgets
    @Volatile private var rolCategoriesV: List<String> = Taxonomy.rolCategories
    @Volatile private var rolHintsV: Map<String, String> = Taxonomy.rolCategoryHints
    @Volatile private var traitLabelsV: Map<String, String> = Taxonomy.traitLabels

    /** Server payload-u tətbiq et (boş siyahılar builtin-i DƏYİŞMİR). */
    fun applyRemote(
        cities: List<City>?,
        groups: List<CategoryGroupData>?,
        statusLabels: Map<String, String>?,
        universities: List<String>?,
        schools: List<String>?,
        workFields: List<String>?,
        languageOptions: List<String>?,
        languageLevels: List<String>?,
        goals: List<String>?,
        availability: List<String>?,
        groupSizes: List<String>?,
        budgets: List<String>?,
        rolCategories: List<String>?,
        rolHints: Map<String, String>?,
        traitLabels: Map<String, String>?,
    ) {
        cities?.takeIf { it.isNotEmpty() }?.let { citiesV = it }
        groups?.takeIf { it.isNotEmpty() }?.let { groupsV = it }
        statusLabels?.takeIf { it.isNotEmpty() }?.let { statusLabelsV = it }
        universities?.takeIf { it.isNotEmpty() }?.let { universitiesV = it }
        schools?.takeIf { it.isNotEmpty() }?.let { schoolsV = it }
        workFields?.takeIf { it.isNotEmpty() }?.let { workFieldsV = it }
        languageOptions?.takeIf { it.isNotEmpty() }?.let { languageOptionsV = it }
        languageLevels?.takeIf { it.isNotEmpty() }?.let { languageLevelsV = it }
        goals?.takeIf { it.isNotEmpty() }?.let { goalsV = it }
        availability?.takeIf { it.isNotEmpty() }?.let { availabilityV = it }
        groupSizes?.takeIf { it.isNotEmpty() }?.let { groupSizesV = it }
        budgets?.takeIf { it.isNotEmpty() }?.let { budgetsV = it }
        rolCategories?.takeIf { it.isNotEmpty() }?.let { rolCategoriesV = it }
        rolHints?.takeIf { it.isNotEmpty() }?.let { rolHintsV = it }
        traitLabels?.takeIf { it.isNotEmpty() }?.let { traitLabelsV = it }
    }

    // ── Loop 61 (0047): APP MƏZMUNU — APK-da qalan son static data da
    // serverdən (load_app_content). Builtin yalnız İLK quraşdırma
    // üçün seed-dir; server payload-u gələn kimi üstün yazılır.
    @Volatile private var reportReasonsV: List<String> = emptyList()
    @Volatile private var safetyTipsV: List<Pair<String, String>> = emptyList()
    @Volatile private var personalityQuestionsV: List<Pair<String, Pair<String, Boolean>>> =
        Taxonomy.personalityQuestions

    /** Server məzmunu (0047) — boş olmayan hər dəyər üstün yazılır. */
    fun applyAppContent(
        reportReasons: List<String>?,
        safetyTips: List<Pair<String, String>>?,
        personalityQuestions: List<Pair<String, Pair<String, Boolean>>>?,
    ) {
        reportReasons?.takeIf { it.isNotEmpty() }?.let { reportReasonsV = it }
        safetyTips?.takeIf { it.isNotEmpty() }?.let { safetyTipsV = it }
        personalityQuestions?.takeIf { it.isNotEmpty() }?.let { personalityQuestionsV = it }
    }

    val cities: List<City> get() = citiesV
    val categoryGroups: List<CategoryGroupData> get() = groupsV
    val allCategories: List<String> get() = groupsV.flatMap { it.items }
    val statusLabels: Map<String, String> get() = statusLabelsV
    val statuses: List<String> get() = statusLabelsV.keys.toList()
    val universities: List<String> get() = universitiesV
    val schools: List<String> get() = schoolsV
    val workFields: List<String> get() = workFieldsV
    val languageOptions: List<String> get() = languageOptionsV
    val languageLevels: List<String> get() = languageLevelsV
    val goals: List<String> get() = goalsV
    val availabilityOptions: List<String> get() = availabilityV
    val groupSizes: List<String> get() = groupSizesV
    val budgets: List<String> get() = budgetsV
    val rolCategories: List<String> get() = rolCategoriesV
    val rolCategoryHints: Map<String, String> get() = rolHintsV
    val traitLabels: Map<String, String> get() = traitLabelsV

    /** Kateqoriyanın qrupu — GÜNCƏL server qruplarından (fallback: builtin). */
    fun groupOf(category: String): String =
        groupsV.firstOrNull { it.items.contains(category) }?.group
            ?: Taxonomy.groupOf(category)

    // ── Slug köməkçiləri (DB FK-safe; builtin xəritə əsasında) ──────────

    /** Ad → slug (naməlum adda sadə çevirmə). */
    fun slugOf(category: String): String = Taxonomy.slugOf(category)

    /** Slug → ad (Loop 17 əks-xəritəsi). */
    val categoryBySlug: Map<String, String> get() = Taxonomy.categoryBySlug

    /** Onboarding maraq SEÇİMİ → server slüqları (D-181, FK-safe). */
    fun slugsForSelection(selection: String): List<String> =
        Taxonomy.slugsForSelection(selection)

    fun findCity(name: String): City? = citiesV.firstOrNull { it.name.equals(name, ignoreCase = true) }

    fun statusLabel(id: String?): String = if (id == null) "" else statusLabelsV[id] ?: ""

    /** Brend şəkli açarı — APK asset-i, Taxonomy mapping qalır (D-177). */
    fun imageKeyForCategory(category: String): String = Taxonomy.imageKeyForCategory(category)

    /**
     * 60 suallıq şəxsiyyət testi — Loop 61-dən serverdən (0047
     * app_content; offline-da keşdəki son server payload-u, ilk
     * quraşdırmada builtin seed).
     */
    val personalityQuestions: List<Pair<String, Pair<String, Boolean>>>
        get() = personalityQuestionsV

    /** Report səbəbləri — serverdən (0047); builtin fallback Domain.kt-də. */
    val reportReasons: List<String>
        get() = reportReasonsV

    /** Təhlükəsizlik məsləhətləri — serverdən (0047). */
    val safetyTips: List<Pair<String, String>>
        get() = safetyTipsV
}
