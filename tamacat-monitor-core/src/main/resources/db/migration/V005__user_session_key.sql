-- V005: stateless sessions (signed tokens, no server-side session store)
-- session_key: random per-user value; the token signing key is derived from it and the master key
-- (secret.key), so a DB copy alone cannot forge tokens. Replacing it signs out every session of the
-- user (logout, password change or reset). Created at the first sign-in.
alter table users add column session_key varbinary(32) null;
