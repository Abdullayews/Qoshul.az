-- ══════════════════════════════════════════════════════════════════
-- Qoshul.az — 0047 — QOŞA AI SÖHBƏT YADDAŞI (ai_chat_messages)
-- 2026-12-12 · istifadəçi hesabatı: „qoşa ai hələ də eyni sesionda
-- əvvəlki mesajları xatırlamır, databasedə memory kimi qeyd etmir"
--
-- HƏLL (iki qat):
--   1. SESSİYA YADDAŞI — klient hər /ai/chat sorğusunda son 12
--      mesajı `history` massivi ilə göndərir; M4 Gemini contents-ə
--      düzür (m4 service/src/ai_chat.rs).
--   2. DB YADDAŞI — M4 hər sual+cavab cütünü bu cədvələ yazır
--      (service-role); təzə sessiyada klient tarixçəni buradan
--      oxuyub söhbəti bərpa edir və kontekst kimi göndərir.
--
-- TƏHLÜKƏSİZLİK: RLS — istifadəçi YALNIZ öz söhbətini oxuyur;
-- yazma yalnız service_role (M4) — klient tərəfdən süni mesaj
-- yazıla bilməz; anon üçün heç nə.
-- ══════════════════════════════════════════════════════════════════

CREATE TABLE IF NOT EXISTS public.ai_chat_messages (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    profile_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role text NOT NULL CHECK (role IN ('user', 'model')),
    content text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS ai_chat_messages_profile_idx
    ON public.ai_chat_messages (profile_id, created_at DESC);

ALTER TABLE public.ai_chat_messages ENABLE ROW LEVEL SECURITY;

CREATE POLICY ai_chat_select_own ON public.ai_chat_messages
    FOR SELECT TO authenticated
    USING (profile_id = auth.uid());

REVOKE ALL ON public.ai_chat_messages FROM PUBLIC, anon;
GRANT SELECT ON public.ai_chat_messages TO authenticated;
GRANT SELECT, INSERT ON public.ai_chat_messages TO service_role;
