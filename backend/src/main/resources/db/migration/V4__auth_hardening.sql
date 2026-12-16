-- =====================================================================
-- V4: authentication hardening.
--
--   * token_version lets a single account revoke every issued access token
--     without touching the signing secret.
--   * must_change_pin forces a seeded administrator to choose a real PIN on
--     the first successful login.
--   * refresh_token stores only a SHA-256 hash, never the raw secret.
--
-- Existing rows are preserved. The last statement marks existing administrator
-- accounts (created by the seeder with a shared default PIN) as needing a PIN
-- change. This is a deliberate, documented legacy rule: the administrator can
-- still log in with the old PIN and is then required to set a new six-digit
-- PIN. No other account is touched.
-- =====================================================================

alter table account add column token_version integer not null default 0;
alter table account add column must_change_pin boolean not null default false;
alter table account add column pin_changed_at timestamptz;
alter table account add column last_login_at timestamptz;
alter table account add column anonymised_at timestamptz;

create table refresh_token (
    id           bigserial primary key,
    account_id   bigint      not null references account(id) on delete cascade,
    token_hash   varchar(64) not null unique,
    expires_at   timestamptz not null,
    created_at   timestamptz not null default now(),
    revoked_at   timestamptz,
    replaced_by  varchar(64),
    user_agent   varchar(200)
);

create index idx_refresh_account on refresh_token(account_id, created_at desc);
create index idx_refresh_expiry on refresh_token(expires_at);

-- Administrator accounts seeded with the shared default PIN must be rotated.
update account
   set must_change_pin = true
 where role = 'ADMIN'
   and pin_changed_at is null;
