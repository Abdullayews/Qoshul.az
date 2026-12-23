-- Loop 65 (2026-12-19) — İSTEHSLATAT CRASH REPORT YIĞIMI (additiv).
-- m4 POST /m4/crash → insert (service_role). İstifadəçilər oxuya Bilmir;
-- yalnız admin (RLS: heç bir policy = public erişim YOX).
-- Bütün sahələr nullable/soft — gələn JSON-dan boş olanlar NULL düşür.

CREATE TABLE IF NOT EXISTS public.crash_reports (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    report_type   text NOT NULL DEFAULT 'uncaught',
    exception_class text,
    message       text,
    stack_trace   text,
    app_version   text,
    app_version_code integer,
    android_api   integer,
    device_model  text,
    thread_name   text,
    session_id    text,
    occurred_at   timestamptz NOT NULL DEFAULT now(),
    created_at    timestamptz NOT NULL DEFAULT now()
);

-- user_id-i JWT sub-dan m4 tərəfində doldururuq (client etibarsızdır).
-- RLS ON + heç bir policy → anonim/authenticated üçün tam bağlı (yalnız
-- service_role bypass RLSS)
ALTER TABLE public.crash_reports ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.crash_reports IS
'Loop 65: self-host crash reporting (m4 /m4/crash) — yalnız service_role yazır, admin oxuyur';
