# Tamil (தமிழ்) Review Log

**Status:** All Tamil strings in `frontend/src/i18n/ta.json` are machine-generated drafts.
No native speaker has reviewed them. A reviewer must check tone, recycling vocabulary
and grammar before release. This file is the hand-over list for that review.

## Scope

- 640 keys, identical key set to `en.json` (checked by `src/test/i18n-parity.test.js`).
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
