# Deployment

This document describes one supported deployment: a single hardened Linux VM that runs
Docker Compose. It is written for a small pilot, not for a large cluster.

> **Verification status:** the files in this repository were written and their syntax was
> checked on the development machine. The stack was **not** started, and no certificate was
> issued, because this machine has no Docker daemon and no public domain. Treat every step
> below as a runbook to execute and record, not as a tested result.

---

## 1. What runs

| Container | Image | Port | Reachable from |
| --- | --- | --- | --- |
| `gateway` | `nginx:1.27-alpine` | 80, 443 | the internet |
| `frontend` | built from `frontend/Dockerfile` | 8080 (internal) | the gateway only |
| `backend` | built from `backend/Dockerfile` | 8080 (internal) | the frontend only |
| `db` | `postgres:16-alpine` | 5432 (internal) | the backend only |

Only the gateway publishes a port. With `docker-compose.yml` (local) the frontend publishes
`8081` on the host, and PostgreSQL publishes `5433` on **127.0.0.1 only**.

Neither container runs as root:

* the backend runs as uid 1001 (`circularchain`);
* the frontend uses `nginxinc/nginx-unprivileged`, uid 101, and listens on 8080.

---

## 2. Prepare the VM

1. Ubuntu 22.04 or 24.04 LTS, 2 vCPU, 2 GB RAM, 20 GB disk.
2. Create a non-root user with `sudo` and SSH key access. Disable password SSH login.
3. Install Docker Engine and the Compose plugin from the official Docker repository.
4. Enable the host firewall and allow only 22, 80 and 443:

   ```bash
   sudo ufw default deny incoming
   sudo ufw allow 22/tcp
   sudo ufw allow 80/tcp
   sudo ufw allow 443/tcp
   sudo ufw enable
   ```

5. Point an A record for your domain at the VM address.

Do not open 5432 or 8080. The compose files do not need them.

---

## 3. Configure secrets

```bash
git clone <your-repository> circularchain
cd circularchain
cp .env.example .env
```

Edit `.env` and set at least:

| Variable | Rule |
| --- | --- |
| `JWT_SECRET` | At least 32 random characters. `openssl rand -base64 48`. No default exists. |
| `DB_PASSWORD` | A long random password. Not `circularchain`. |
| `SPRING_PROFILES_ACTIVE` | `prod`. Never `demo` on a public host. |
| `SEED_ENABLED` | `false`. Demo seeding also needs the demo profile, so this is a second lock. |
| `ADMIN_PHONE`, `ADMIN_PIN`, `DEMO_PIN` | Leave empty. They are used only by the demo seeder. |

The application **fails at startup** when `JWT_SECRET` is missing, shorter than 32
characters, or a known development value. That is intentional: a silent weak secret is worse
than a failed start.

`.env` is excluded by `.gitignore`. Set `chmod 600 .env`.

---

## 4. Certificates

The gateway expects two files:

```
certs/fullchain.pem
certs/privkey.pem
```

Obtain them with any ACME client on the host. Example with certbot in standalone mode
(stop the gateway while it runs):

```bash
sudo certbot certonly --standalone -d example.org
sudo mkdir -p certs
sudo cp /etc/letsencrypt/live/example.org/fullchain.pem certs/
sudo cp /etc/letsencrypt/live/example.org/privkey.pem certs/
sudo chown $USER certs/*
```

Replace `example.org` in `deploy/gateway/nginx.conf` with the real domain.

Renewal: add a host cron or systemd timer that renews the certificate, copies the two files
into `certs/`, and runs `docker compose -f docker-compose.prod.yml exec gateway nginx -s reload`.
Renewal is **not** automated by this repository. Test it once with `--dry-run`.

Start HSTS with a short `max-age` on a new domain and raise it only after HTTPS works for
every path. The value in the file is two years, which is the production target.

---

## 5. Start the stack

```bash
docker compose -f docker-compose.prod.yml up -d --build
docker compose -f docker-compose.prod.yml ps
```

Expected: every container `running`, `db`, `backend` and `frontend` marked `healthy`.

Check the API through the gateway:

```bash
curl -fsS https://example.org/api/health
# {"status":"UP","service":"circularchain","database":"UP", ...}
```

Check that unsafe paths are closed:

```bash
curl -o /dev/null -w '%{http_code}\n' https://example.org/uploads/test.jpg   # 404
curl -o /dev/null -w '%{http_code}\n' https://example.org/api/auth/me        # 401
curl -o /dev/null -w '%{http_code}\n' https://example.org/api/media?p=x.jpg   # 403
```

Check the headers:

```bash
curl -sI https://example.org/ | grep -Ei 'strict-transport|content-security|referrer|x-frame'
```

---

## 6. Trusted proxy and client address

The backend does not believe `X-Forwarded-For` by default. It reads the header only when the
direct TCP peer is in `TRUSTED_PROXIES`. The list is then walked from right to left and the
first address that is not itself a trusted proxy is used. A forged value at the left of the
header has no effect, and a request that reaches the backend directly is identified by its
socket address.

Set it in `.env`:

```
TRUSTED_PROXIES=172.16.0.0/12
```

* `172.16.0.0/12` covers the default Docker bridge networks, which is what
  `docker-compose.prod.yml` uses. Both nginx layers sit in that range.
* If the proxy runs in another range, use that range instead. Use the narrowest range that
  contains the proxy containers.
* Leave it empty (`TRUSTED_PROXIES=`) when nothing sits in front of the backend. Every
  forwarded header is then ignored, which is the safest choice.
* Never add a public range. Any address in the list can set its own client address.

nginx overwrites the header at both hops: the TLS gateway sets `X-Forwarded-For` to the real
socket address and the frontend server passes that value on unchanged. `proxy_add_x_forwarded_for`
is not used, because it appends a client-supplied value.

### Same-origin browser calls and CORS

A browser sends an `Origin` header on every POST. Behind a reverse proxy the SPA and the API
share one public origin, but the backend sees the internal address (`http://backend:8080`),
so Spring classifies the call as cross-origin and the CORS filter answers 403. This was seen
on a real stack: login from the browser failed while `curl` worked.

`SameOriginHeaderFilter` hides the `Origin` header only when its host matches the host the
client addressed (`X-Forwarded-Host` or `Host`). Real cross-origin requests keep their
`Origin` and are still checked against `CORS_ORIGINS`. A regression test asserts both cases.

Do not work around this by adding a wildcard origin. Keep `CORS_ORIGINS` for genuine
cross-origin clients only.

### Frontend nginx details

* `proxy-map.conf` is included at the http level, because a `map` directive is not allowed
  inside a `server` block. Putting it in the server block stops the container at start-up.
* `security-headers.conf` is included in every location that sets its own `add_header`.
  nginx stops inheriting server-level headers in that case, so a location without the
  include would serve the SPA HTML without CSP or `X-Frame-Options`.

Check it from outside:

```bash
curl -s https://example.org/api/health -H 'X-Forwarded-For: 1.2.3.4'
```

A login flood from a spoofed address must not block other clients. The application logs the
resolved address in the rate-limit decision and in audit rows for lockouts.

### Rate limits in one process

The limiter is an in-memory sliding window in a single backend process. With more than one
backend instance each instance keeps its own counters, so a client can make `limit × instances`
requests. The per-account limit and the database-backed lockout in `AuthService` still apply
and do not depend on the limiter. Move the counters to a shared store before adding a second
instance.

---

## 7. Create the first administrator

There is no default administrator in production. Create it once, on the server, with the
application's own registration path or a SQL statement that uses a BCrypt hash. Then log in
and set a personal six-digit PIN: the seeded administrator always carries
`mustChangePin = true`.

Never set a weak PIN "just to test" on a public host.

---

## 8. Operations

| Task | Command |
| --- | --- |
| Logs | `docker compose -f docker-compose.prod.yml logs -f backend` |
| Restart one service | `docker compose -f docker-compose.prod.yml restart backend` |
| Update | `git pull && docker compose -f docker-compose.prod.yml up -d --build` |
| Backup | `COMPOSE_FILE=docker-compose.prod.yml ./scripts/backup.sh` |
| Restore drill | see [BACKUP.md](BACKUP.md) |
| Migrations | Flyway runs at startup. Only additive migrations are allowed. |

Resource limits are set in the compose file (db 1 GB, backend 1 GB, frontend 128 MB,
gateway 64 MB). Raise them only after you measure memory use.

---

## 9. What this deployment does not do

* No horizontal scaling, no load balancer, no managed database.
* No automatic certificate renewal and no automatic off-host backup copy.
* No external log or metric store. Container logs go to the Docker log driver.
* No WAF or DDoS protection beyond the nginx defaults and the application rate limits.

For a public launch with real users, move the database to a managed service with
point-in-time recovery, and put the backup copies on separate storage.

---

## 10. Separate hosting for a public pilot

Vercel cannot host the Spring Boot backend, PostgreSQL or the Python AI service.
The application is split into separate pieces:

| Part | Where it can run | Notes |
| --- | --- | --- |
| Frontend | Vercel Hobby or any static HTTPS host | `frontend/vercel.json` adds SPA rewrites, cache rules and security headers |
| Backend | Always-on VM (Docker Compose) or a paid 2 GB instance | Free 512 MB instances are too small for Spring Boot and spin down |
| Database | PostgreSQL 16 (managed or the VM) | Never expose the database port publicly |
| AI inference | Same private network as the backend | Keep the model files private; licensing clearance is still open |
| Photos | Local `uploads` volume or a future object-storage adapter | Private bucket only; see section 12 |

Recommended free-first option: Vercel Hobby for the static frontend (non-commercial
use), and one always-on VM for the backend, database and AI service. A strictly free
PaaS combination (Vercel Free + Render Free + Supabase Free) is not reliable for public
use because of memory limits, spin-down, pausing and missing backups. See
`docs/DEPLOYMENT-READINESS-REPORT.md` for the full comparison.

### Same-origin proxy (recommended)

Serve the frontend and the API under one public origin:

* Put a reverse proxy or Vercel rewrite in front of the backend, for example a rewrite
  from `/api/*` to `https://api.example.org/api/*`. A rewrite target is not
  parameterised in `vercel.json`, so add it in the Vercel project settings or edit the
  file before deploying.
* Leave `VITE_API_BASE_URL` empty. Signed media URLs stay relative (`/api/media?...`).
* Set `CORS_ORIGINS` to the public frontend origin only if the API is called directly
  from another origin.
* Keep the CSP in `frontend/vercel.json` and `frontend/nginx.conf` at `'self'`.

### Separate API origin

If the API must live on another host:

1. Build the frontend with `VITE_API_BASE_URL=https://api.example.org` (no trailing slash).
   Signed photo URLs are then resolved against that origin.
2. Set `CORS_ORIGINS=https://your-frontend.example.org` on the backend. Credentials are
   not used, so `allowCredentials` stays false.
3. Add the API origin to `connect-src` and `img-src` in the CSP of the static host.
4. Test login, photo upload, photo display, offline sync and session refresh across origins.

---

## 11. Production environment checklist

Local `.env` values are demo values. On a public host:

* `SPRING_PROFILES_ACTIVE=prod`, `SEED_ENABLED=false`, empty `ADMIN_PHONE`, `ADMIN_PIN`,
  `DEMO_PIN`.
* New random `JWT_SECRET` (32+ characters) and a strong `DB_PASSWORD`.
* `DB_URL` points to the production PostgreSQL with SSL as required by the provider.
* `AI_SERVICE_URL` is an internal address only. Do not publish port 8090.
* `TRUSTED_PROXIES` matches the proxy network only.
* Create the first administrator manually (section 7). Never enable demo seeding publicly.
* Set `VITE_API_BASE_URL` only for a separate API origin (section 10).
* Keep `frontend/vercel.json` headers; add the API origin to the CSP only when split.

---

## 12. Image storage adapter (future cloud storage)

All image storage calls go through `StorageService`
(`backend/src/main/java/com/circularchain/storage/StorageService.java`):

* `storeImage` validates, re-encodes and stores a new photo.
* `read`, `exists` and `delete` are used by `MediaController`, `MediaService`
  (erasure and retention) and `HttpLotImageInference`.

The current implementation is `LocalFileStorageService` and keeps the local
`uploads` volume. To use a cloud object store later:

1. Add a second `StorageService` implementation (for example S3-compatible Cloudflare R2
   or Supabase Storage) backed by a private bucket, using the same relative key
   (`lots/YYYY/MM/<random>.jpg`).
2. Select it with configuration (for example a provider property) while keeping
   `LocalFileStorageService` as the default for local use.
3. Copy existing files into the bucket under the same keys and verify checksums and
   `media_record` rows before switching.
4. Do not change `/api/media` signing or the database path format.

No cloud adapter is implemented, and no uploaded file was moved or changed in this task.

---

## 13. Before public launch

- [ ] Confirm the host plan, domain and HTTPS certificates.
- [ ] Verify the production environment checklist (section 11).
- [ ] Copy backups off-host, schedule them, and test a restore on the target host.
- [ ] Add edge rate limits, registration abuse protection and upload quota review.
- [ ] Complete AI licensing review before shipping model weights; keep the model internal.
- [ ] Complete field-photo AI validation and native Tamil review.
- [ ] Complete legal review of `docs/PRIVACY.md` and decide the ledger adjustment rule.
- [ ] Re-run backend, frontend, Playwright, Python tests and a live smoke test on the
      public host before opening registration.

