package az.qoshul.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/*
 * LOOP 62 qoruyucu testləri — sahib inventarı: „QoshulApi-ya
 * Reader/ChatBackend keçidi“ (V3 Faza 6a-nın davamı).
 *
 * Səbəb: QoshulApi vahid server qatı (Loop 61) yalnız AppContentRemote +
 * TaxonomyRemote-u əhatə edirdi; SupabaseReader / ChatBackend /
 * EcosystemBackend hələ öz runCatching-i ilə işləyirdi: 15 s timeout
 * YOX (sonsuz spinner riski), retry YOX, xətalar raw string.
 * Bu loopda bütün RPC transportu QoshulApi-dən keçir; ictimai API-lər
 * dəyişmir (null → null, Result → Result), yazı RPC-ləri retry olunmaz.
 */
class Loop62AuditTest {

    private fun repoDir(): File {
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "supabase/migrations").isDirectory) d = d.parentFile
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()
    private val main = "android-app/app/src/main/java/az/qoshul/app"

    // ═══ 1) Vahid qat: raw transport sıfır ═══

    @Test
    fun `butun backendler raw postgrest transportundan kesilib`() {
        listOf(
            "ChatBackend.kt",
            "EcosystemBackend.kt",
            "SupabaseReader.kt",
        ).forEach { f ->
            val t = read("$main/core/backend/$f")
            assertFalse(
                "$f: raw postgrest.rpc qalmalı DEYİL (vahid qat)",
                t.contains("postgrest.rpc"),
            )
        }
    }

    @Test
    fun `chatBackend qoshulApi funneldir ve yazilar retry olunmaz`() {
        val c = read("$main/core/backend/ChatBackend.kt")
        // vahid funnel: bütün çağırışlar QoshulApi.rpc-dən keçir
        assertTrue("ChatBackend rpc → QoshulApi", c.contains("QoshulApi.rpc(fn, buildJsonObject(params), idempotent)"))
        // yazı RPC-ləri idempotent=false (double-send qoruması)
        listOf("chat_open", "chat_send", "chat_mark_read", "chat_clear_for_me", "recontact_person")
            .forEach { fn ->
                assertTrue(
                    "$fn yazı RPC: idempotent = false",
                    c.contains("\"$fn\", idempotent = false"),
                )
            }
        // dördqatlı müdafiə qorunur: istisna kallerə çatmır (getOrNull)
        assertTrue("null müdafiə qalır", c.contains(".getOrNull()"))
    }

    @Test
    fun `supabaseReader butun rpc oxulari qoshulApi dan kecir`() {
        val r = read("$main/core/backend/SupabaseReader.kt")
        assertTrue("rpcRead köməkçisi var", r.contains("QoshulApi.rpc(fn, params, idempotent = true)"))
        // 8 köhnə sayt hamısı köməkçidən keçir (bəziləri çoxsətirli
        // çağırışdır — fn adı + rpcRead mövcudluğu birlikdə yoxlanılır)
        assertTrue("rpcRead köməkçisi çağırılır", Regex("rpcRead\\(").containsMatchIn(r))
        listOf(
            "load_home", "read_swipes", "recommend_events", "chat_conversations",
            "chat_history", "list_activity", "my_referral_links", "read_pass_history",
        ).forEach { fn ->
            assertTrue("$fn QoshulApi yolundadır", r.contains("\"$fn\""))
        }
        // legacy fallback qorunur: load_home boş → throw → legacy yol
        assertTrue("legacy fallback qorunur", r.contains("checkNotNull") && r.contains("loadAllLegacy"))
        // hostile-parse massiv normallaşdırıcı
        assertTrue("decodeRows var", r.contains("private fun decodeRows("))
    }

    @Test
    fun `ecosystemBackend de qoshulApi dan kecir`() {
        val e = read("$main/core/backend/EcosystemBackend.kt")
        assertTrue("Eco rpc → QoshulApi", e.contains("QoshulApi.rpc(fn, buildJsonObject(params), idempotent)"))
        // presence yazı RPC: retry YOX
        assertTrue("touch_presence yazı RPC (retry YOX)", e.contains("\"touch_presence\", buildJsonObject { }, idempotent = false"))
    }

    @Test
    fun `p03 timeout vahid qatdan irsi alinir`() {
        // QoshulApi-ın TIMEOUT_MS = 15_000L bütün bu üç backendə şamil edir
        // (Loop 61 testi mənbəyi yoxlayır; bu test keçidin dəyişmədiyini saxlayır)
        val q = read("$main/core/backend/QoshulApi.kt")
        assertTrue("15 s qaydası sabitdir", q.contains("TIMEOUT_MS = 15_000L"))
        val c = read("$main/core/backend/ChatBackend.kt")
        assertTrue("ChatBackend öz timeout-u TƏMİZLƏNİB (vahiddən irs)",
            !c.contains("withTimeout") && !c.contains("TIMEOUT_MS"))
    }
}
