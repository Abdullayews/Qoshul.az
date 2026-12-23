#!/usr/bin/env bash
# e2e_cleanup.sh — e2e_0046.sh-in yaratdığı TEST qalıqlarını silir
# (istifadəçilər, profillər, müraciətlər; istehsal datasına toxunmur).
set -u
ENV="${QOSHUL_ENV:-$HOME/Qoshul.az/infra/selfhost/.env}"
SROLE=$(grep '^SERVICE_ROLE_KEY=' $ENV | cut -d= -f2)
BASE="${QOSHUL_BASE:-https://supabase.qoshul.com}"

PSQL() { docker exec supabase-db psql -U postgres -d postgres -tAc "$1"; }

echo "── e2e istifadəçiləri:"
UIDS=$(PSQL "SELECT string_agg(''''||id::text||'''', ',') FROM auth.users WHERE email LIKE 'e2etest%'")
if [ -z "$UIDS" ]; then echo "heç biri yoxdur — təmizdir ✓"; exit 0; fi

echo "── bağlı datalar (id — auth.users ilə eyni FK):"
PSQL "SELECT count(*) FROM public.profiles WHERE id IN ($UIDS)" | xargs echo "  profiles silinəcək:"
PSQL "SELECT count(*) FROM public.profile_badges WHERE profile_id IN ($UIDS)" | xargs echo "  profile_badges silinəcək:"
PSQL "SELECT count(*) FROM public.business_applications WHERE profile_id IN ($UIDS)" | xargs echo "  business_applications silinəcək:"

# sil: əvvəl FK istinad edən uşaqlar, sonra auth.users (geri qalan
# cascade-lər öz arxasında gedir; 0022 ON DELETE CASCADE)
PSQL "DELETE FROM public.profile_badges WHERE profile_id IN ($UIDS)" > /dev/null
PSQL "DELETE FROM public.business_applications WHERE profile_id IN ($UIDS)" > /dev/null
PSQL "DELETE FROM public.profiles WHERE id IN ($UIDS)" > /dev/null
# auth.users cascade qalan hər şeyi götürür (FK ON DELETE CASCADE)
for u in $(PSQL "SELECT id FROM auth.users WHERE email LIKE 'e2etest%'"); do
  curl -s -X DELETE "$BASE/auth/v1/admin/users/$u" \
    -H "apikey: $SROLE" -H "Authorization: Bearer $SROLE" > /dev/null
done
echo "── qalıq yoxlama:"
PSQL "SELECT count(*) FROM auth.users WHERE email LIKE 'e2etest%'" | xargs echo "  qalan e2e istifadəçi:"
echo "təmiz ✓"
