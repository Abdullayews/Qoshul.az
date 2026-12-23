package az.qoshul.app.features.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.engine.ProfileEngine
import az.qoshul.app.core.model.PersonalityResult
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.model.personalityTypes
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.StaggerIn
import az.qoshul.app.core.theme.Onest
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import androidx.compose.material3.ButtonColors
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.XpBar

/**
 * Şəxsiyyət testi (D-056) — FakeData-da 10 sual + 5 trait əvvəldən var idi,
 * amma heç bir UI bunları istifadə etmirdi (PersonalityResult həmişə null →
 * profildə TraitBars heç vaxt göstərilmirdi).
 *
 * 3 bal: razıyam(2) / qismən(1) / razı deyiləm(0); tərs suallarda çevrilir.
 * Loop 27: nəticə 4 oxlu koddan (E/I·N/S·F/T·J/P) 16 şəxsiyyət tipindən
 * BİRİNİ adlandırır + -A/-T şəkilçisi (emosional sabitlik); tam
 * deterministik — eyni cavablar həmişə eyni tipi verir. Yalnız local
 * hesab — heç bir məlumat çıxarılmır.
 */
@Composable
fun PersonalityQuizScreen(engine: ProfileEngine, nav: NavState) {
    val questions = engine.dataSource.personalityQuestions
    val traitLabels = engine.dataSource.traitLabels

    // -1 = intro, 0..size-1 = sual, size = nəticə
    // U2.2 (UI-02): test addımı + cavablar saveable (List<Int> — Serializable)
    var step by rememberSaveable { mutableIntStateOf(-1) }
    // Loop 18: SnapshotStateList Bundle-ə yazıla BİLMİR (Parcelable/
    // Serializable deyil) — fırlanma/proses-ölümü save zamanı crash.
    // listSaver: Bundle-yazıla bilən sadə siyahı ⇄ state list.
    val answers = rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<Int>, Int>(
            save = { it.toList() },
            restore = { it.toMutableStateList() },
        ),
    ) { mutableStateListOf<Int>() }

    // §7.8 (Green Campus spec): istifadəçi HEÇ VAXT testdə tələnmiş
    // qalmır — suallardan GERİ → intro/məlumat ekranı; intro-dan GERİ →
    // Profil (scaffold-ın öz pop-u).
    androidx.activity.compose.BackHandler(enabled = step >= 0) { step = -1 }
    PushScreenScaffold(title = "Şəxsiyyət testi", onBack = { nav.pop() }) { pad ->
        // D-063: məzmun yuxarıda topa-laşib, ekranın ~60%-i boş qalırdı
        // (vizual audit: "bottom 60% completely empty — looks like a loading error").
        // fillParentMaxHeight = viewport hündürlüyü; daxildə addımlar şaquli
        // MƏRKƏZLƏŞİR — boş sahə bərabər paylanır, kiçik ekranda da sığışır.
        Box(
            pad
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn(tween(Motion.D2, easing = Motion.ease)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(Motion.D2, easing = Motion.ease)))
                        .togetherWith(fadeOut(tween(Motion.D2)))
                },
                label = "quizStep",
                modifier = Modifier.fillMaxSize(),
            ) { s ->
                when {
                    s < 0 -> Intro(questions.size, onStart = { step = 0 })
                    s < questions.size -> {
                        val (text, _) = questions[s]
                        QuestionStep(
                            index = s, total = questions.size, text = text,
                            onAnswer = { a ->
                                answers.add(a)
                                step = s + 1
                            },
                        )
                    }
                    else -> {
                        val result = computeResult(questions, answers.toList(), traitLabels)
                        QuizResult(
                            result = result, traitLabels = traitLabels,
                            onSave = {
                                engine.setPersonality(result)
                                nav.pop()
                            },
                        )
                    }
                }
            }
        }
    }
}

// ═══════════════════ Görünümlər ═══════════════════

@Composable
private fun Intro(questionCount: Int, onStart: () -> Unit) {
    StaggerIn(0) {
        // D-063: şaquli mərkəzləşmə — intro məzmunu ekranın mərkəzində;
        // altdan 90dp — nav pill zonası hesabına vizual mərkəzə düzəliş
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 90.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Psychology, null, tint = Q.primaryText, modifier = Modifier.height(56.dp))
                Spacer(Modifier.height(20.dp))
                // Loop 22 (Faza VI): 60 sual AYDIN vurğulanır (tam test —
                // onboarding qarşılanma ekranı ilə eyni rəqəm)
                Text(
                    "$questionCount sual · ~10 dəqiqə",
                    style = T.h1.copy(textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Cavablarına görə 16 şəxsiyyət tipindən SƏNİNKİNİ tapırıq. " +
                        "Nəticə yalnız sənin profilində görünür, heç yerə göndərilmir.",
                    style = T.subtitle.copy(textAlign = TextAlign.Center, lineHeight = 21.sp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Nəticə profili tamamlayır: şəkil, bio və maraqlar mövcud olanda +${XpRules.PERSONALITY_QUIZ_XP} Qoşul Coin.",
                    style = T.meta.copy(textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                ) {
                    Icon(Icons.Filled.NorthEast, null, modifier = Modifier.height(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Testə başla", style = T.button)
                }
            }
        }
    }
}

@Composable
private fun QuestionStep(index: Int, total: Int, text: String, onAnswer: (Int) -> Unit) {
    // D-063: gedişat yuxarıda SABİT, sual+cavablar qalan sahənin MƏRKƏZİNDƏ —
    // interaktiv məzmun əvvəl yuxarı 40%-də topa-laşırdı, alt 60% boş qalırdı.
    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 14.dp),
        ) {
            Text("${index + 1}/$total", style = T.button.copy(color = Q.primaryText, fontWeight = FontWeight.W800))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                XpBar(progress = index.toFloat() / total, height = 5.dp)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // D-063: məzmun blokunu böyüdürük — sual 18→20sp, seçim kartları
            // 52→56dp, aralar 10→14dp (ekranın ortasında dolğun blok dayanır)
            Column(Modifier.fillMaxWidth().padding(bottom = 90.dp)) {
                Text(text, style = T.statSm.copy(fontWeight = FontWeight.W800))
                Spacer(Modifier.height(28.dp))
                listOf(
                    "Razıyam" to 2,
                    "Qismən" to 1,
                    "Razı deyiləm" to 0,
                ).forEach { (label, score) ->
                    OutlinedButton(
                        onClick = { onAnswer(score) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        // D-058: seçim kartı — reference dil: 16dp radius, 1.5dp kənar
                        // (düymələrdən fərqli olaraq kapsul DEYİL — reference option kartları 16px)
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Q.card, contentColor = Q.foreground),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Q.border),
                    ) { Text(label, style = T.button.copy(fontWeight = FontWeight.W600)) }
                    Spacer(Modifier.height(14.dp))
                }
                // §7.8 (Green Campus spec): „növbəti sual dərhal görünür,
                // geri qayıtmaq olmur“ göstərişi SİL — GERİ həmişə işləyir
                // (BackHandler aşağıda: suallardan → intro, introdan → Profil).
            }
        }
    }
}

@Composable
private fun QuizResult(
    result: PersonalityResult,
    traitLabels: Map<String, String>,
    onSave: () -> Unit,
) {
    PopIn {
        // D-063: nəticə də mərkəzdə; altdan 90dp — nav pill zonası nəzərə alınır
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().padding(bottom = 90.dp)) {
                Icon(Icons.Filled.AutoAwesome, null, tint = Q.primaryText, modifier = Modifier.height(30.dp))
                Spacer(Modifier.height(10.dp))
                Text(result.type, style = T.h1)
                Spacer(Modifier.height(8.dp))
                Text(result.summary, style = T.subtitle.copy(lineHeight = 21.sp))
                Spacer(Modifier.height(18.dp))
                // — trait zolaqları (ProfileScreen TraitBars pariteti) —
                result.traits.forEach { (trait, pct) ->
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(traitLabels[trait] ?: trait, style = T.meta.copy(fontWeight = FontWeight.W700))
                            Text("$pct%", style = T.meta.copy(color = Q.primaryText, fontWeight = FontWeight.W800))
                        }
                        Spacer(Modifier.height(6.dp))
                        XpBar(progress = pct / 100f, height = 6.dp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(containerColor = Q.primary, contentColor = Q.primaryFg),
                ) {
                    Icon(Icons.Filled.Psychology, null, modifier = Modifier.height(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Profildə göstər", style = T.button)
                }
            }
        }
    }
}

// ═══════════════════ Hesablama (pure, JVM-test oluna bilər) ═══════════════════

/**
 * 4 oxun hər hərfi — E/I (Ekstroversiya), N/S (Açıqlıq — intuisiya/
 * realizm), F/T (Xoş münasibət — hiss/düşünən), J/P (Məsuliyyətlilik —
 * planlı/implusiv). 16personalities strukturunun pariteti.
 */
private fun axisLetters(traits: Map<String, Int>): String = buildString {
    append(if ((traits["extraversion"] ?: 50) >= 50) 'E' else 'I')
    append(if ((traits["openness"] ?: 50) >= 50) 'N' else 'S')
    append(if ((traits["agreeableness"] ?: 50) >= 50) 'F' else 'T')
    append(if ((traits["conscientiousness"] ?: 50) >= 50) 'J' else 'P')
}

/**
 * Loop 27 (sahib direktivi: „testin sonunda 16 şəxsiyyət tipindən birinin
 * dəqiq və birmənalı deyilməsi“): suallar + alqoritm YENİDƏN işlənilib.
 *
 *  1) 60 sual (5 cəhət × 12, tərs suallar çevrilir) → hər cəhət 0-100%;
 *  2) 4 ox → 4 hərfli kod (E/I · N/S · F/T · J/P) — 16 kombinasiyanın
 *     HƏR BİRİ kataloqda adlıdır (personalityTypes) — birmənalı seçim;
 *  3) 5-ci cəhət (emosional sabitlik) -A (Qətiyyətli) / -T (Həyəcanlı)
 *     şəkilçisi kimi nəticəni dəqiqləşdirir (16-lıq dəstə daxil deyil);
 *  4) tam deterministik — eyni cavablar → həmişə eyni tip.
 *
 * Nəticə formatı: „Kampaniyaçı (ENFP-A)“ — ad + kod + şəkilçi.
 */
fun computeResult(
    questions: List<Pair<String, Pair<String, Boolean>>>,
    answers: List<Int>,
    traitLabels: Map<String, String>,
): PersonalityResult {
    val scores = mutableMapOf<String, Int>()
    val maxima = mutableMapOf<String, Int>()
    questions.forEachIndexed { i, (_, traitRev) ->
        val (trait, reversed) = traitRev
        val raw = answers.getOrElse(i) { 1 }
        val score = if (reversed) 2 - raw else raw
        scores[trait] = (scores[trait] ?: 0) + score
        maxima[trait] = (maxima[trait] ?: 0) + 2
    }
    val traits = scores.mapValues { (t, s) ->
        val pct = 100 * s / (maxima[t] ?: 1)
        pct.coerceIn(25, 95)
    }
    val letters = axisLetters(traits)
    val suffix = if ((traits["stability"] ?: 50) >= 50) "-A" else "-T"
    val type16 = personalityTypes[letters]
    val type = "${type16?.name ?: letters} ($letters$suffix)"
    val ranked = traits.entries.sortedByDescending { it.value }
    val top = ranked.firstOrNull()
    val topLabel = top?.let { traitLabels[it.key] ?: it.key } ?: ""
    val summary = if (type16 != null && top != null) {
        "Şəxsiyyət tipin: ${type16.name} ($letters$suffix). ${type16.description} " +
            "Ən güclü cəhətin $topLabel (${top.value}%). Nəticə profilində " +
            "görünür və tədbir tövsiyələrində nəzərə alınır."
    } else {
        "Cavablar qeydə alındı — nəticəni profilində görəcəksən."
    }
    return PersonalityResult(type = type, summary = summary, traits = traits)
}
