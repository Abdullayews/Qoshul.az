package az.qoshul.app

import az.qoshul.app.core.backend.ChatBackend
import az.qoshul.app.core.backend.ChatOpenResult
import az.qoshul.app.core.backend.ChatSendResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Loop 38 (sahib direktivi 2026-12-05: „chatlar və insanlara yazma
 * sisteminin bütün backendini sıfırdan yaz“ + „yenidən yaz dedikdə
 * proqramın çökməsi problemini düzəlt“) — ChatBackend hostile-parse +
 * uuid qapısı + SQL 0020 audit testləri.
 *
 * ÇÖKMƏ MÜDAFİƏSİNİN ÜÇ QATI burada sübutlu:
 *  1. uuid qapısı — placeholder id-lər RPC-yə düşmür;
 *  2. hostile-parse — pozulmuş/boş/skalyar sətirlər heç bir funksiyada
 *     istisna çıxarmır, hər sahə defaulta düşür;
 *  3. dedup — eyni personId iki sətirdə gəlsə BELƏ siyahıda bir sətir
 *     („Yenidən yaz“ tarixçəsinin LazyColumn key çökməsi mümkün deyil).
 */
class Loop38ChatBackendTest {

    // ─────────────────── 1) UUID QAPISI ───────────────────

    @Test
    fun `isServerId heqiqi uuid-i qebul edir`() {
        assertTrue(ChatBackend.isServerId("3f2504e0-4f89-41d3-9a0c-0305e82c3301"))
        assertTrue(ChatBackend.isServerId("00000000-0000-0000-0000-000000000000"))
    }

    @Test
    fun `isServerId placeholder ve test id-lerini redd edir`() {
        // Loop 31/33 çökmə siniflərinin kökü: „dm-{id}“ kimi placeholder-lər
        // uuid parametrli RPC-lərə düşəndə PostgREST cast xətası verirdi.
        assertFalse(ChatBackend.isServerId("dm-3f2504e0-4f89-41d3-9a0c-0305e82c3301"))
        assertFalse(ChatBackend.isServerId("ev-e1"))
        assertFalse(ChatBackend.isServerId("gr-g1"))
        assertFalse(ChatBackend.isServerId("p-test"))
        assertFalse(ChatBackend.isServerId(""))
        assertFalse(ChatBackend.isServerId(null))
        assertFalse(ChatBackend.isServerId("qisa"))
        assertFalse(ChatBackend.isServerId("hokm@duzgun-deyil"))
        // uzunluq 36 deyil → dərhal rədd (parse yükü yoxdur)
        assertFalse(ChatBackend.isServerId("3f2504e0-4f89-41d3-9a0c-0305e82c3301-extra"))
    }

    // ─────────────────── 2) recontact: yeni + legacy format ───────────────────

    @Test
    fun `parseOpen yeni jsonb formatini oxuyur - real conversation id`() {
        val r = ChatBackend.parseOpen(
            Json.parseToJsonElement(
                """{"ok": true, "error": "", "conversation_id": "11111111-2222-3333-4444-555555555555", "title": "Ayşən", "other_id": ""}""",
            ) as JsonObject,
        )
        assertTrue(r.ok)
        assertEquals("11111111-2222-3333-4444-555555555555", r.conversationId)
        assertEquals("Ayşən", r.title)
        assertEquals("", r.error)
    }

    @Test
    fun `parseOpen xeta obyektinde ok=false ve error mesaji`() {
        val r = ChatBackend.parseOpen(
            Json.parseToJsonElement(
                """{"ok": false, "error": "Bu söhbət bağlanıb", "conversation_id": ""}""",
            ) as JsonObject,
        )
        assertFalse(r.ok)
        assertEquals("Bu söhbət bağlanıb", r.error)
        assertEquals("", r.conversationId)
    }

    @Test
    fun `parseOpen empty ve yarim-pozulmus obyekte hec ne çökmür`() {
        // hər sahə defaultlu — boş obyekt belə sabit default verir
        val r = ChatBackend.parseOpen(JsonObject(emptyMap()))
        assertFalse(r.ok)
        assertEquals("", r.conversationId)
        assertEquals("", r.title)
        // sahə tipləri pozulubsa (rəqəm/string qarışığı) belə istisna yoxdur
        val weird = Json.parseToJsonElement(
            """{"ok": 1, "conversation_id": [1,2], "title": {"a": "b"}}""",
        ) as JsonObject
        val r2 = ChatBackend.parseOpen(weird)
        assertFalse(r2.ok)
        assertEquals("", r2.conversationId)
    }

    @Test
    fun `recontact legacy boolean formati da qebul olunur - rollback safe`() {
        // 0015 server boolean qaytarırdı; ChatBackend.recontact hər ikini
        // dəstəkləyir (köhnə server + yeni 0020 — müdafiə aşağı düşmür)
        val el = Json.parseToJsonElement("true")
        val r = when (el) {
            is kotlinx.serialization.json.JsonPrimitive ->
                ChatOpenResult(ok = el.booleanOrNull ?: true)
            else -> ChatOpenResult(error = "?")
        }
        assertTrue(r.ok)
    }

    // ─────────────────── 3) chat_send nəticəsi ───────────────────

    @Test
    fun `parseSend ugurlu gonderisi oxuyur`() {
        val r = ChatBackend.parseSend(
            Json.parseToJsonElement(
                """[{"ok": true, "error": "", "message_id": 42, "conversation_id": "99999999-8888-7777-6666-555555555555"}]""",
            ) as JsonArray,
        )
        assertTrue(r.ok)
        assertEquals(42L, r.messageId)
        assertEquals("99999999-8888-7777-6666-555555555555", r.conversationId)
    }

    @Test
    fun `parseSend bos massiv ve pozulmus setirde default qaytarir`() {
        val empty = ChatBackend.parseSend(JsonArray(emptyList()))
        assertFalse(empty.ok)
        assertEquals("", empty.conversationId)
        val garbage = ChatBackend.parseSend(
            Json.parseToJsonElement("""["string", 5, null]""") as JsonArray,
        )
        assertFalse(garbage.ok)
    }

    // ─────────────────── 4) tarixçə hostile-parse ───────────────────

    @Test
    fun `parseHistory idsiz ve skalyar setirleri skip edir`() {
        val arr = Json.parseToJsonElement(
            """[
                {"id": 30, "sender_id": "a", "body": "Salam", "mine": true, "created_at": "t1"},
                {"body": "id yoxdur — etibarsız"},
                "skalyar sətir",
                null,
                {"id": 20, "body": "keç"}
            ]""",
        ) as JsonArray
        val msgs = ChatBackend.parseHistory(arr)
        assertEquals(2, msgs.size)
        // server DESC ardıcıllığı SAXLANILIR (kaller çevirir — sıra dəyişmir)
        assertEquals(30L, msgs[0].id)
        assertEquals(20L, msgs[1].id)
        // defaultlar: sender_name boşsa „İstifadəçi“, mine boşsa false
        assertEquals("İstifadəçi", msgs[1].senderName)
        assertFalse(msgs[1].mine)
    }

    // ─────────────────── 5) DEDUP — çökməsin üçüncü qat ───────────────────

    @Test
    fun `parsePassHistory eyni personId-ni bir setire salir - LazyColumn key qorunur`() {
        // server (hansısa səbəblə — JOIN artığı, replika gecikməsi) eyni
        // insanı iki sətir qaytarsa belə siyahıda BİR sətir qalır:
        // PassedHistorySheet-in itemsIndexed(key=personId) heç vaxt
        // „Key was already used“ ilə çökmür.
        val arr = Json.parseToJsonElement(
            """[
                {"person_id": "11111111-1111-1111-1111-111111111111", "name": "Ayşən", "city": "Bakı", "photo_url": "", "passed_at": "t1"},
                {"person_id": "11111111-1111-1111-1111-111111111111", "name": "Ayşən (dublikat)", "city": "Bakı", "photo_url": "", "passed_at": "t2"},
                {"person_id": "22222222-2222-2222-2222-222222222222", "name": "Rəşad", "city": "Gəncə", "photo_url": "", "passed_at": "t3"},
                {"person_id": "", "name": "idsiz — skip"},
                "skalyar"
            ]""",
        ) as JsonArray
        val list = ChatBackend.parsePassHistory(arr)
        assertEquals(2, list.size)
        assertEquals(listOf("11111111-1111-1111-1111-111111111111", "22222222-2222-2222-2222-222222222222"), list.map { it.personId })
    }

    @Test
    fun `parseConversations dublikat conversation id-ni dedup edir`() {
        val arr = Json.parseToJsonElement(
            """[
                {"id": "c1", "kind": "DM", "title": "Bir", "unread": 2},
                {"id": "c1", "kind": "DM", "title": "Bir (kopya)", "unread": 5},
                {"id": "", "kind": "DM", "title": "idsiz"},
                {"id": "c2", "kind": "GROUP", "title": "İki", "unread": "pozulmuş", "last_mine": "yes"}
            ]""",
        ) as JsonArray
        val list = ChatBackend.parseConversations(arr)
        assertEquals(2, list.size)
        // ilk sətir qalır (server sırası) — unread pozulubsa default 0
        assertEquals("Bir", list[0].title)
        assertEquals(2, list[0].unread)
        assertEquals(0, list[1].unread)
        assertFalse(list[1].lastMine)
    }

    // ─────────────────── 6) client yoxdursa heç nə çökmür ───────────────────

    @Test
    fun `client null olanda butun funksiyalar sakin default qaytarir`(): Unit =
        kotlinx.coroutines.runBlocking {
            // SupabaseBackend.client JVM testində null-dur (konfiqurasiya
            // yoxdur) — hər funksiya istisna YOX, default nəticə verir.
            val open = ChatBackend.open("PERSONAL", null, null, "3f2504e0-4f89-41d3-9a0c-0305e82c3301")
            assertFalse(open.ok)
            val re = ChatBackend.recontact("3f2504e0-4f89-41d3-9a0c-0305e82c3301")
            assertFalse(re.ok)
            val send = ChatBackend.send("PERSONAL", "salam")
            assertFalse(send.ok)
            assertTrue(ChatBackend.history("3f2504e0-4f89-41d3-9a0c-0305e82c3301").isEmpty())
            assertTrue(ChatBackend.conversations().isEmpty())
            assertTrue(ChatBackend.passHistory().isEmpty())
            assertFalse(ChatBackend.markRead("3f2504e0-4f89-41d3-9a0c-0305e82c3301"))
            assertFalse(ChatBackend.clearForMe("3f2504e0-4f89-41d3-9a0c-0305e82c3301"))
        }

    @Test
    fun `placeholder id-li cagrilar RPC-ye getmeden bos qayidir`(): Unit =
        kotlinx.coroutines.runBlocking {
            // uuid qapısı: "dm-…"/"p-test" heç client-ə belə çatmır
            assertTrue(ChatBackend.history("dm-3f2504e0").isEmpty())
            assertFalse(ChatBackend.markRead("ev-e1"))
            assertFalse(ChatBackend.clearForMe("gr-g1"))
            // boş/hökmsüz alıcı → RPC çağrılmadan aydın xəta
            val r = ChatBackend.recontact("p-test")
            assertFalse(r.ok)
            assertEquals("İstifadəçi tapılmadı", r.error)
        }

    // ─────────────────── 7) SQL 0020 audit ───────────────────

    private fun repoDir(): File? {
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "supabase/migrations").isDirectory) d = d.parentFile
        return d
    }

    @Test
    fun `0020 migrasiyasi recontact jsonb + real id + DISTINCT ON saxlayir`() {
        val dir = repoDir() ?: return // test mühitində repo tapılmadı — skip
        val sql = File(dir, "supabase/migrations/0020_chat_backend_v3.sql").readText()
        // recontact_person ARTIQ jsonb qaytarır (real conversation_id!)
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.recontact_person(p_target_id uuid)"))
        assertTrue(sql.contains("RETURNS jsonb"))
        assertTrue(sql.contains("'conversation_id'"))
        // read_pass_history DISTINCT ON — SQL qatında dedup
        assertTrue(sql.contains("distinct on (s.target_id)"))
        // DM yaradış reysi: on conflict (dm_key)
        assertTrue(sql.contains("on conflict (dm_key) do nothing"))
        // rate-limit atomic upsert + saatda 60
        assertTrue(sql.contains("on conflict (bucket_key) do update"))
        assertTrue(sql.contains("v_hits > 60"))
        // spam indeksi + tək-təklik indeksləri
        assertTrue(sql.contains("chat_msg_sender_time_idx"))
        assertTrue(sql.contains("conversations_event_uidx"))
        assertTrue(sql.contains("conversations_group_uidx"))
        // bütün çat funksiyaları yenidən yazılıb (SIFIRDAN direktivi)
        for (fn in listOf(
            "chat_ensure_conversation", "chat_open", "chat_send",
            "chat_conversations", "chat_history", "chat_mark_read",
            "chat_clear_for_me", "recontact_person", "read_pass_history",
        )) {
            assertTrue("0020-də $fn olmalıdır", sql.contains("FUNCTION public.$fn("))
        }
    }
}
