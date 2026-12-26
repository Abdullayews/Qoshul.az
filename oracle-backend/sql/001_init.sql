-- Qoshul.az Oracle sxeması — Loop 79 (Oracle-only arxitektura)
-- 44 Postgres miqrasiyasının strukturu toplayan V1 sxema: profiles,
-- chat_messages + CHAT_PKG (qaydalar SERVERDƏ). İstifadəçi: qoshul.

CREATE TABLE profiles (
  id NUMBER(19) PRIMARY KEY,
  handle VARCHAR2(64) NOT NULL UNIQUE,
  password_hash VARCHAR2(256) NOT NULL,
  first_name VARCHAR2(128) NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL
);

CREATE TABLE chat_messages (
  id NUMBER(19) PRIMARY KEY,
  sender_id NUMBER(19) NOT NULL REFERENCES profiles(id),
  receiver_id NUMBER(19) NOT NULL REFERENCES profiles(id),
  body VARCHAR2(2000) NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL
);

CREATE INDEX ix_chat_pair ON chat_messages (sender_id, receiver_id, created_at DESC);
CREATE INDEX ix_chat_created ON chat_messages (created_at);

-- Rate-limit sayğacı: saatda 60 mesaj
CREATE TABLE chat_rate_counter (
  user_id NUMBER(19) NOT NULL,
  hour_bucket VARCHAR2(16) NOT NULL,
  cnt NUMBER(6) DEFAULT 0 NOT NULL,
  PRIMARY KEY (user_id, hour_bucket)
);

-- Spam qanı: eyni mətn 60 saniyə
CREATE TABLE chat_last_body (
  user_id NUMBER(19) PRIMARY KEY,
  body_hash VARCHAR2(64) NOT NULL,
  sent_at TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Sequence-lər
CREATE SEQUENCE seq_profiles START WITH 1 INCREMENT BY 1 CACHE 100;
CREATE SEQUENCE seq_chat START WITH 1 INCREMENT BY 1 CACHE 500;

-- ID trigger-ləri
CREATE OR REPLACE TRIGGER trg_profiles_id
BEFORE INSERT ON profiles FOR EACH ROW
BEGIN
  IF :new.id IS NULL THEN :new.id := seq_profiles.NEXTVAL; END IF;
END;
/

CREATE OR REPLACE TRIGGER trg_chat_id
BEFORE INSERT ON chat_messages FOR EACH ROW
BEGIN
  IF :new.id IS NULL THEN :new.id := seq_chat.NEXTVAL; END IF;
END;
/

-- Qaydalar SERVERDƏ — CHAT_PKG (M4 chat_send RPC pariteti):
-- 1..=2000 simvol, saatda 60 mesaj, 60s eyni-mətn spam.
CREATE OR REPLACE PACKAGE CHAT_PKG AS
  FUNCTION SEND(p_sender IN NUMBER, p_receiver IN NUMBER, p_body IN VARCHAR2)
    RETURN NUMBER;
  FUNCTION HISTORY(p_user IN NUMBER, p_peer IN NUMBER, p_limit IN NUMBER DEFAULT 50)
    RETURN SYS_REFCURSOR;
END CHAT_PKG;
/

CREATE OR REPLACE PACKAGE BODY CHAT_PKG AS
  FUNCTION SEND(p_sender IN NUMBER, p_receiver IN NUMBER, p_body IN VARCHAR2)
    RETURN NUMBER IS
    l_bucket VARCHAR2(16);
    l_cnt NUMBER;
    l_hash VARCHAR2(64);
    l_id NUMBER;
    l_receiver_exists NUMBER;
  BEGIN
    -- validasiya: uzunluq
    IF p_body IS NULL OR LENGTH(p_body) = 0 OR LENGTH(p_body) > 2000 THEN
      RAISE_APPLICATION_ERROR(-20001, 'QA_CHAT_LEN');
    END IF;
    -- qəbul edən mövcuddur?
    SELECT COUNT(*) INTO l_receiver_exists FROM profiles WHERE id = p_receiver;
    IF l_receiver_exists = 0 THEN
      RAISE_APPLICATION_ERROR(-20002, 'QA_CHAT_NOReceiver');
    END IF;
    -- rate-limit: saat sayğacı
    l_bucket := TO_CHAR(SYSTIMESTAMP, 'YYYYMMDDHH24');
    SELECT cnt INTO l_cnt FROM chat_rate_counter
      WHERE user_id = p_sender AND hour_bucket = l_bucket
      FOR UPDATE;
    IF l_cnt >= 60 THEN
      ROLLBACK;
      RAISE_APPLICATION_ERROR(-20003, 'QA_CHAT_RATE');
    END IF;
    UPDATE chat_rate_counter SET cnt = cnt + 1
      WHERE user_id = p_sender AND hour_bucket = l_bucket;
    IF SQL%ROWCOUNT = 0 THEN
      INSERT INTO chat_rate_counter (user_id, hour_bucket, cnt) VALUES (p_sender, l_bucket, 1);
    END IF;
    -- spam: eyni mətn 60s
    l_hash := STANDARD_HASH(p_body, 'MD5');
    DECLARE
      l_prev VARCHAR2(64);
      l_sent TIMESTAMP WITH TIME ZONE;
    BEGIN
      SELECT body_hash, sent_at INTO l_prev, l_sent FROM chat_last_body WHERE user_id = p_sender;
      IF l_prev = l_hash AND (SYSTIMESTAMP - l_sent) < INTERVAL '60' SECOND THEN
        RAISE_APPLICATION_ERROR(-20004, 'QA_CHAT_SPAM');
      END IF;
    EXCEPTION WHEN NO_DATA_FOUND THEN NULL;
    END;
    -- insert
    INSERT INTO chat_messages (sender_id, receiver_id, body)
      VALUES (p_sender, p_receiver, p_body) RETURNING id INTO l_id;
    UPDATE chat_last_body SET body_hash = l_hash, sent_at = SYSTIMESTAMP WHERE user_id = p_sender;
    IF SQL%ROWCOUNT = 0 THEN
      INSERT INTO chat_last_body (user_id, body_hash, sent_at) VALUES (p_sender, l_hash, SYSTIMESTAMP);
    END IF;
    RETURN l_id;
  END SEND;

  FUNCTION HISTORY(p_user IN NUMBER, p_peer IN NUMBER, p_limit IN NUMBER DEFAULT 50)
    RETURN SYS_REFCURSOR IS
    l_cur SYS_REFCURSOR;
  BEGIN
    OPEN l_cur FOR
      SELECT id, sender_id, receiver_id, body, created_at
      FROM chat_messages
      WHERE (sender_id = p_user AND receiver_id = p_peer)
         OR (sender_id = p_peer AND receiver_id = p_user)
      ORDER BY created_at DESC
      FETCH FIRST p_limit ROWS ONLY;
    RETURN l_cur;
  END HISTORY;
END CHAT_PKG;
/

-- Test datası yoxdur — Loop 77-də userlər təmizlənib, Oracle tərəfdə sıfırdan.
