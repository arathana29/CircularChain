# Privacy notice and data handling (draft)

> **Draft for qualified legal review. Not legal advice, and not a claim of compliance.**
> The Digital Personal Data Protection Act 2023, the IT Act and rules, and consumer-protection
> rules must be reviewed by an Indian lawyer before any public launch. The same text is shown
> in the app under **Privacy notice** in English and Tamil. The Tamil text has not been
> reviewed by a native speaker.

Version: `2026-01`. The version string is stored in `circularchain.privacy.consent-version`
and recorded for every consent event.

---

## 1. Who is responsible

CircularChain is a student project built for Smart India Hackathon problem statement SIH26229.
The operator of the deployed instance is the data fiduciary. Contact details must be added
here before launch; the placeholder address is not a real grievance channel.

---

## 2. What is collected

| Data | Why | Required |
| --- | --- | --- |
| Phone number | Login identity. There is no email or password login. | Yes |
| Name | Identify the collector or recycler in a handover. | Yes |
| Six-digit PIN (BCrypt hash only) | Authentication. The PIN itself is never stored. | Yes |
| Village, city, district, state | Show the user to nearby recyclers and rank by distance. | City yes; rest optional |
| Approximate latitude and longitude | Distance and net-earning estimate. | Optional |
| Lot photos | Show the material to the recycler. | Optional |
| Material type and estimated weight | Matching and price estimate. | Yes |
| Handover weight, final price, payment mode | Create the earnings record. | Yes, from the handover |
| Device language | Show English or Tamil. | Yes |
| Audit events (login, PIN change, admin action) | Security and dispute investigation. | Yes |

Not collected: contacts, SMS, call logs, precise background location, advertising identifiers,
biometrics, or data about other people on the device.

---

## 3. What is not done

* No advertising and no sale of personal data.
* No third-party analytics or tracking SDK.
* No automated decision that denies a service. Price ranges are a documented percentile rule
  over sourced prices, and a recycler match is a ranking the user can ignore.
* AI never decides the material on its own. The suggestion is advisory; see section 3a.

---

## 3a. AI material suggestion

* AI is optional and controlled by the operator with `AI_ENABLED`. When it is off, or the
  service fails, the collector chooses the material and the app works normally. Lot creation
  is never blocked by AI.
* When it is on, the uploaded lot photo is sent over the private Docker network to the
  operator's own inference service. It is not sent to a third-party cloud or AI provider.
* The service reads the image in memory to produce a label, a score and a model version. It
  stores no copy of the image and writes no image content to its log.
* The suggestion is stored with the lot, together with the model name, model version and
  score, so a correction can be traced. A score is a softmax value, not a calibrated
  probability, and the app does not present it as one.
* The collector must confirm or correct the suggestion. The human-confirmed material is
  authoritative and is the only value used for matching and price. The original suggestion
  is kept as history and is never silently replaced.
* Correction history and the AI suggestion are part of the data export. They are removed or
  pseudonymised on erasure like the rest of the lot data.
* The current model was not trained on user photos. If a future model is trained on uploaded
  photos, this notice must be updated and consent obtained before that training starts.

---

## 4. Photos and access control

* Photos are stored outside the web root. There is no public `/uploads` path.
* The API returns a short-lived, signed URL (`/api/media?p=…&l=…&e=…&s=…`). The signature is
  an HMAC over the path, the lot and the expiry. A URL cannot be guessed, edited, or moved to
  another lot, and it stops working after 30 minutes by default.
* A photo can be attached only by the account that uploaded it, and to one lot only. A
  storage path copied from another user is refused.
* Every image is checked by magic bytes and by its declared type, the header is read before
  the pixels so an oversized image is refused early, and the image is re-encoded by the
  server. Re-encoding removes EXIF metadata, including GPS. A per-account storage quota
  applies.
* Only the collector who owns the lot, the assigned recycler and an administrator can ask for
  a photo URL. A deleted photo returns "not found" even with an old link.
* The signed URL is a bearer credential for a short time. Anyone who copies the exact link
  can open that one photo until it expires. Do not paste photo links into chat groups.

---

## 5. Who sees what

| Role | Sees |
| --- | --- |
| Collector | Own lots, own earnings, own ledger, matched recycler contact details |
| Recycler | Lots assigned to them, the collector's name and phone for that handover only |
| Admin | Accounts, lots, handovers, ledger, audit events, flags |

Phone numbers are shown only where a handover needs them. There is no public directory.

---

## 6. Sharing

Data is shared with a recycler only after the collector selects that recycler for a lot. No
data is sold. Infrastructure providers (hosting, backup storage) process data on the
operator's instructions and must be listed here before launch.

---

## 7. Retention

See [RETENTION.md](RETENTION.md). In short: account data while the account exists; lot photos
for 365 days after the lot closes; audit events for 730 days; refresh tokens until they expire.
Ledger and handover records are kept because they are financial history.

---

## 8. Rights

The app provides these tools on the **Privacy** page for the logged-in user:

* **Download my data** — a JSON export of the caller's own account, lots, handovers,
  payments, ledger entries, photo list, consents and data requests. The export is complete:
  it walks every page instead of stopping at a fixed number of rows, and it states
  `"complete": true` with a list of anything it could not include.
* **Request erasure** — pseudonymises the account's personal fields (name, phone, location),
  deletes the account's photos, invalidates every session, and deactivates the account.
* **Withdraw consent** — stops further optional processing; it does not delete records the
  operator must keep.

Every rights request is stored in `data_request` with a status and a timestamp so an operator
can answer within the statutory period.

### Why erasure is partial

The ledger is append-only by a database trigger, so one user's erasure cannot rewrite another
user's earnings. On erasure the account is pseudonymised and deactivated, the photos are
deleted, and ledger rows remain with the account identifier but without the name, phone or
location. This limit is stated in the app and must be confirmed by legal review. Photos taken
before the request can still exist inside an older database backup until that backup expires
(see [BACKUP.md](BACKUP.md)).

---

## 9. Security measures

* PINs are BCrypt hashes; six digits are required for every new PIN.
* Short-lived JWT access tokens (60 minutes maximum) with a `jti` and a token version, plus
  rotating opaque refresh tokens stored only as SHA-256 hashes. Logout, logout-all and PIN
  change revoke them.
* Account lockout after repeated failures, plus per-client and per-account rate limits.
* Explicit access rules: `/api/auth/me`, `/api/privacy/**`, `/api/media` and every role area
  require authentication. There is no catch-all permit.
* Audit events for authentication, privilege and admin actions.
* HTTPS with HSTS at the gateway; CSP, `X-Content-Type-Options`, `X-Frame-Options`,
  `Referrer-Policy` and `Permissions-Policy` on every response.

No system is perfectly secure. Report a suspected breach to the operator immediately; the
statutory notification duty applies.

---

## 10. Children

The service is for adults who work in the recycling trade. It is not directed at children,
and accounts for minors are not intended.

---

## 11. Changes

A new consent version is required when this notice changes materially. The old consent record
stays, with its version and timestamp.

---

## 12. Grievance

Add the real name, postal address, email and response time of the grievance officer here
before launch. Until then this section is a placeholder and the deployment must not be
presented as a live public service.
