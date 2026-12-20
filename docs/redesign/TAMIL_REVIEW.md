# Tamil (தமிழ்) Review Log

**Status:** All Tamil strings in `frontend/src/i18n/ta.json` are machine-generated drafts.
No native speaker has reviewed them. A reviewer must check tone, recycling vocabulary
and grammar before release. This file is the hand-over list for that review.

## Day 6 technical fixes (still need native confirmation)

- Replaced the wrong term `விவசாயி` (farmer) with `சேகரிப்பாளர்` (collector) in 7 keys:
  `status.PENDING_CONFIRMATION`, `recycler.waitingCollector`, `recycler.collectorRejected`,
  `recycler.submittedPending`, `recycler.collectorConfirmedAt`, `recycler.twoSidedHint`,
  `handover.paymentDisclaimer`.
- Standardised `லெட்ஜர்` to `பேரேட்டு` in the remaining 4 keys (`edit.confirmText`,
  `lots.editBlockedHint`, `privacy.retentionText`, `privacy.closureText`).
- Added missing translations for latitude/longitude labels, menu/navigation labels, session
  loading text and the payment reference placeholder.
- These are technical/terminology fixes only. Native review is still required.

## Day 7 privacy notice changes (need native and legal confirmation)

Three privacy notice strings were changed in English and Tamil to match the real behaviour.
A native Tamil reviewer must check the Tamil text, and a legal reviewer must check both.

| Key | English summary | Tamil status |
| --- | --- | --- |
| `privacy.whatWeCollectText` | Adds that offline lot details and photo stay in browser local storage until sync, and that the login session is kept in browser storage on the device. | Machine draft updated; native review pending. |
| `privacy.retentionText` | States that photos no longer used by a lot are removed after 365 days, and that deleted photos can remain in older backups until those backups expire. | Machine draft updated; native review pending. |
| `privacy.closureText` | States that name, phone, profile address fields and lot location details are cleared, photos are deleted and the account is disabled; ledger, handover amounts and payment records stay. | Machine draft updated; native review pending. |

No other Tamil keys changed in Day 7. Key parity and placeholder parity must still pass
`npm test`.

## Scope

- 810 keys, identical key set to `en.json` (checked by `src/test/i18n-parity.test.js`).
- Machine drafts generated during Phases 1–5, extended in Phase 6, 7 and 8.
- Parity proves only that every key exists in both files. It does not prove that the
  Tamil text is correct, natural or polite.

## Phase 8 strings to check first

AI suggestions, corrections and the "no suggestion yet" state:

- `lot.aiSuggestion`, `lot.aiConfidence`, `lot.aiNoSuggestion`, `lot.aiRetry`
- `lot.aiDisclaimer`, `lot.aiUncertain`, `lot.aiUnsupported`
- `lot.confirmMaterial`, `lot.correctMaterial`, `lot.correctedByHuman`
- `newLot.analysing`, `newLot.suggestionReady`
- `admin.aiTitle`, `admin.aiModel`, `admin.aiUncertainCount`, `admin.aiFailureCount`

Price and matching copy:

- `price.insufficientData`, `price.provenance`, `price.neverFinalPrice`
- `matches.distanceNote` (uses the `{{factor}}` placeholder)

Authentication and errors:

- `auth.pinHint` (must not state a PIN length)
- `errors.AI_INFERENCE_FAILED`, `errors.AI_INFERENCE_INVALID`,
  `errors.MEDIA_NOT_OWNED`, `errors.PAYMENT_AMOUNT_MISMATCH`
- Offline and sync messages: `offline.*`, `sync.*`

## Known problem areas

- Technical terms: "IndexedDB", "UUID", "ledger", "percentile", "transport cost",
  "softmax", "confidence".
- Safety copy (battery/cable guidance) needs a safety reviewer, not only a translator.
- Number formatting: Indian grouping (lakh/crore) is produced by `format.js`; check the
  Tamil locale output.
- Date and time formatting in the `ta` locale.
- Tone: collectors may prefer direct, familiar wording; check that the formal forms are
  not cold or confusing.

## Review process

1. Export `ta.json` to a native Tamil reviewer who works in the recycling trade.
2. Apply corrections in place and keep the key set identical.
3. Run `npm test` (i18n parity) and `npm run build` after the edits.
4. Ask the reviewer to open the app in Tamil and read the collector, recycler and admin
   screens on a phone.
5. Mark this file "Reviewed by <name> on <date>" only after the reviewer signs off.

## Sign-off

- [ ] Not yet reviewed.
