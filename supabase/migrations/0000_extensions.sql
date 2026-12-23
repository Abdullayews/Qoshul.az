-- Extensions that every later migration relies on.
-- On a new database this file runs first (its name sorts before 0001).
-- On a server that already has the extensions the statements change nothing.
CREATE SCHEMA IF NOT EXISTS extensions;
CREATE EXTENSION IF NOT EXISTS postgis WITH SCHEMA extensions;
CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA extensions;
