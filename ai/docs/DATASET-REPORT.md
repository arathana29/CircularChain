# Dataset report

Date of investigation: 2026-12-10 (dataset acquisition pass).

This report records what was actually verified from public sources and from the
downloaded archives. It does not claim that a model was trained, that any
accuracy was measured, or that any image count was estimated rather than
counted.

## CircularChain classes

| Code | Meaning | Type of image needed |
| --- | --- | --- |
| PCB | Printed circuit boards | Close photo of a board, components visible |
| CABLE | Insulated or bare cable and wire | Coil or bundle of cable |
| BATTERY | Batteries (li-ion, lead-acid, dry cell) | Single battery or a small group |
| MOTOR | Electric motors, compressors, fans | Motor body with housing |
| ALUMINIUM | Aluminium scrap (extrusion, casting, sheet) | Clean aluminium piece |
| PLASTIC | Recyclable plastic scrap | Bottle, crate, granule or mixed plastic |

## Dataset root (outside the repository)

All data lives outside the application source tree and outside Git:

`C:\Users\91882\Desktop\CircularChain-Datasets\`

```
CircularChain-Datasets/
    ETID/
        raw/            ETID.zip (original archive, 2,138,154,315 bytes)
        extracted/      E-Tadweer Image Dataset (ETID)/{Battery,Cable,Keyboard,Laptop,Mobile,Mouse,PCB}
        documentation/  (licence and attribution notes)
    Bangladesh-EWaste/
        raw/            Bangladesh-EWaste.zip (72,987,704 bytes)
        extracted/      YOLO train/valid/test split
        documentation/
    additional-datasets/  (not populated; candidates listed below only)
    prepared/
        source-mapped/ETID/   PCB/, CABLE/, BATTERY/ + provenance.csv
        etid/                 prepared output (train/val/test) + manifest.csv
    reports/
        etid_validation.json
        etid_report.json
```

## Primary dataset: ETID (E-Tadweer Image Dataset)

- Source page: https://data.mendeley.com/datasets/bndsgcspbx/1
- DOI: 10.17632/bndsgcspbx.1
- Version: 1, published 2026-10-09
- Contributors: Aya Sayed, Md Mosarrof Hossen, Tala Jano, Ridha Hamila,
  Faycal Bensaali, Farid Touati, Iraklis Varlamis (Qatar University)
- Funder: Qatar Research, Development, and Innovation Council, grant CCEC01-1029-230097
- Licence: CC BY 4.0 (Creative Commons Attribution 4.0 International).
  The licence text states that further permission may be required for any
  content within the dataset that is identified as belonging to a third party.
- Archive: "E-Tadweer Image Dataset (ETID).zip", one file,
  2,138,154,315 bytes, SHA-256
  `518d1f20407f23ae4a09b7cd9da30877799e815907fc602c43ba25c214bc9b63`.
- Description: curated benchmark built by integrating selected publicly
  available real-world e-waste image datasets with images collected using a
  smart e-waste collection kiosk. 6,269 RGB images across seven categories:
  Battery, Cable, Keyboard, Laptop, Mobile Phone, Mouse, PCB.

### Acquisition status

Downloaded successfully through the Mendeley public API
(`https://data.mendeley.com/public-files/datasets/bndsgcspbx/files/.../file_downloaded`).
No Cloudflare/CAPTCHA challenge was hit on this run. The archive was saved to
`ETID/raw/ETID.zip` and its size and SHA-256 were verified against the
official record. The archive was extracted into `ETID/extracted/`, preserving
the original folder structure. No original file was modified.

### Actual image counts (ETID v1)

| Class folder | Images | Valid (>=224 px, <=40 MP) |
| --- | --- | --- |
| Battery | 1452 | 1445 |
| Cable | 183 | 183 |
| Keyboard | 684 | 684 |
| Laptop | 528 | 528 |
| Mobile | 1123 | 1091 |
| Mouse | 1098 | 1098 |
| PCB | 1201 | 1201 |
| **Total** | **6269** | **6230** |

File types: 6227 JPEG, 3 PNG. Corrupt files: 0. Too small (<224 px): 38
(all in Battery 7 and Mobile 31). Too large (>40 MP): 1. Non-image files: 2
`.DS_Store` entries inside Cable and Laptop folders (ignored). Exact duplicate
groups: 2, both cross-class between Mobile and Mouse (Mobile/Mouse filename
pairs); none inside the supported classes.

### Mapping to CircularChain (ETID)

| ETID class | Target class | Decision |
| --- | --- | --- |
| Battery | BATTERY | Direct match |
| Cable | CABLE | Direct match |
| PCB | PCB | Direct match |
| Keyboard | (none) | Unsupported. Generic electronic device, not a board |
| Laptop | (none) | Unsupported. Generic electronic device |
| Mobile | (none) | Unsupported. Generic electronic device |
| Mouse | (none) | Unsupported. Generic electronic device |

No ETID class covers MOTOR, ALUMINIUM or PLASTIC.

### Prepared training data (ETID, supported classes only)

Prepared with the existing `ai/training/prepare_dataset.py` pipeline, using
`prepared/source-mapped/ETID/` (PCB, CABLE, BATTERY folders) as input and a
provenance CSV recording origin, licence and consent reference.

- Input images: 2836 (PCB 1201, CABLE 183, BATTERY 1445).
- Exact duplicates removed: 0 (within the supported subset).
- Invalid files rejected: 7 (Battery images below 224 px).
- Total valid: 2829.
- Per class: PCB 1201, CABLE 183, BATTERY 1445.
- Split (70/15/15, stratified, seed 1337):
  - train: PCB 841, CABLE 129, BATTERY 1011 (1981)
  - val: PCB 180, CABLE 27, BATTERY 217 (424)
  - test: PCB 180, CABLE 27, BATTERY 217 (424)
- Dataset hash: `328808ba690374a1cef71d6d48fd5b16f9d7a0131080b4a64a985dd82f2c5e88`
- Location: `CircularChain-Datasets/prepared/etid/` with `manifest.csv`.
- Report: `CircularChain-Datasets/reports/etid_report.json`.

No model was trained in that pass. **This was superseded on 11 December 2026:**
the split was rebuilt and `etid-v1` was trained. See the audit section below and
`MODEL-REPORT.md`.

### Licence caveat (ETID)

ETID v1 was assembled by integrating selected publicly available real-world
e-waste image datasets with images collected by the authors. The publisher
declares CC BY 4.0, but that licence covers the compiled dataset; whether
every source photo is theirs to license is not stated. The CC BY 4.0 text
itself warns that further permission may be required for third-party content.
Commercial use therefore requires a licence review of the underlying source
datasets before any model trained on ETID is shipped. Attribution to ETID
and its contributors is required in any case.

## Secondary dataset: Bangladeshi E-Waste Image Dataset

- Source page: https://data.mendeley.com/datasets/77383kmdnw/1
- DOI: 10.17632/77383kmdnw.1
- Version: 1, published 2025-10-10
- Contributors: Tanzila Afrin, Azizul Abedin Azmi (East West University)
- Licence: CC BY 4.0 (same third-party caveat).
- Archive: "E-Waste Dataset (2).zip", 72,987,704 bytes, SHA-256
  `f73b30286225c208e98b34f81eb5ffef7baf79e883039d2087e8db53f6ee284e`.
- Description: 2,157 images across 12 classes captured with handheld
  camera/smartphone under varied lighting and backgrounds.

### Acquisition status

Downloaded successfully via the Mendeley public API. Archive saved to
`Bangladesh-EWaste/raw/Bangladesh-EWaste.zip`; size and SHA-256 verified.
Extracted into `Bangladesh-EWaste/extracted/`.

### Actual image counts (Bangladeshi)

- 2,157 images, all 640x640, 0 corrupt, 0 exact duplicates.
- YOLO object detection format (train/valid/test with images and labels),
  12 classes: Battery_Waste, Glass_Waste, Keyboard, Light_Bulb, Medical_Waste,
  Metal_Waste, Mobile, Mouse, Organic_Waste, PCB, Paper_Waste, Plastic_Waste.
- Each image contains a single class (no multi-class images), so whole-image
  classification mapping is possible in principle.
- Class distribution (images containing the class): Battery_Waste 148,
  Glass_Waste 127, Keyboard 126, Light_Bulb 43, Medical_Waste 282,
  Metal_Waste 293, Mobile 151, Mouse 80, Organic_Waste 100, PCB 205,
  Paper_Waste 200, Plastic_Waste 398.

### Mapping to CircularChain (Bangladeshi)

| Bangladeshi class | Target class | Decision |
| --- | --- | --- |
| Battery_Waste | BATTERY | Match (review needed) |
| PCB | PCB | Match |
| Plastic_Waste | PLASTIC | Match (review needed) |
| Metal_Waste | (none) | Unsupported. Generic metal, not specifically aluminium |
| Glass_Waste, Keyboard, Light_Bulb, Medical_Waste, Mobile, Mouse, Organic_Waste, Paper_Waste | (none) | Unsupported |

### Status: not prepared, kept separate

Bangladeshi is validated but deliberately not prepared or merged into the ETID prepared set, because:

1. It is a Roboflow export with pre-applied augmentation (horizontal/vertical
   flip, rotation, shear, brightness) producing three versions per source
   image. Those augmented copies are not caught by exact-hash deduplication and
   would leak across train/test splits.
2. The images were resized to 640x640 with stretching, which differs from the
   original capture resolution and from ETID's varied sizes.
3. Roboflow's own terms apply on top of CC BY 4.0.
4. Metal_Waste is not aluminium and needs manual review before any decision.

It is retained as a separate, documented candidate for later review and
possible manual labelling. No Bangladeshi image was used in the prepared
dataset.

## Additional dataset research

Candidates reviewed (no download unless rights were clear):

| Dataset | URL | Licence | Commercial use | Images | Classes | Fit for CircularChain |
| --- | --- | --- | --- | --- | --- | --- |
| ETID v1 | https://data.mendeley.com/datasets/bndsgcspbx/1 | CC BY 4.0 (third-party caveat) | Conditional | 6269 | Battery, Cable, Keyboard, Laptop, Mobile, Mouse, PCB | PCB, CABLE, BATTERY (prepared) |
| ETID v2 | https://data.mendeley.com/datasets/bndsgcspbx/2 | CC BY 4.0 (third-party caveat) | Conditional | 14055 | 23 (incl. PCB, cable, battery, capacitor, LED, resistor, IC, ...) | Larger; not used here (task specified v1) |
| Bangladeshi E-Waste | https://data.mendeley.com/datasets/77383kmdnw/1 | CC BY 4.0 (Roboflow export) | Conditional | 2157 | 12 (YOLO detection) | BATTERY, PCB, PLASTIC (pending review) |
| TrashNet | https://github.com/garythung/trashnet | Repo MIT; per-photo rights unclear | Unclear | 2527 | glass, paper, cardboard, plastic, metal, trash | PLASTIC only; metal not aluminium-specific |
| TACO | http://tacodataset.org/ | Annotations CC BY 4.0; each image own licence | Per image | 1500 | 60 litter categories | Occasional plastic/metal/battery; detection in the wild, not a classification set |
| Garbage Classification (Kaggle mirror of TrashNet) | https://www.kaggle.com/asdasdasasdas/garbage-classification | Uploader-set; TrashNet derivative | Unclear | 2467 | same six as TrashNet | Same limits as TrashNet |
| AgaMiko/waste-datasets-review | https://github.com/AgaMiko/waste-datasets-review | Review document | n/a | n/a | n/a | Confirms most public sets are household waste/litter/plastic grades; no verified six-class e-waste set |

No public dataset was verified to cover MOTOR or ALUMINIUM with a clear
commercial licence. No dataset was found that covers all six CircularChain
classes.

## What is missing

- MOTOR: no usable public data. Must collect with permission.
- ALUMINIUM: no aluminium-specific public data. TrashNet "metal" is not
  aluminium. Must collect or source from a metal-recycling partner.
- PLASTIC: ETID has none; Bangladeshi has Plastic_Waste but not yet
  approved. TrashNet plastic is usable for a prototype with licence review.
- Near-duplicate detection across the ETID supported subset was not performed
  (only exact SHA-256 duplicates). Augmented variants (Bangladeshi) are a
  leakage risk and must be handled before any split is used for training.
- No human-labelled CircularChain photos exist yet.

## Training-ready category counts (prepared/etid)

| Class | Train | Val | Test | Total |
| --- | --- | --- | --- | --- |
| PCB | 841 | 180 | 180 | 1201 |
| CABLE | 129 | 27 | 27 | 183 |
| BATTERY | 1011 | 217 | 217 | 1445 |
| **Total** | **1981** | **424** | **424** | **2829** |

MOTOR, ALUMINIUM and PLASTIC have no prepared images. The service will report
them as unsupported.

## Provenance record

`prepared/etid/manifest.csv` records relative path, SHA-256, class, split,
width, height, format, origin, licence and consent reference for all 2829
images. `reports/etid_report.json` records per-class counts, per-split counts,
duplicates skipped, invalid files and the dataset hash. `reports/etid_validation.json`
records the pre-preparation validation (corrupt, too small, too large, exact
duplicates). Do not edit these files by hand; re-run the scripts to reproduce.

## Safety notes

- No model was trained in the acquisition pass. No weights or metrics came
  from it. The training pass of 11 December 2026 is documented below and in
  `MODEL-REPORT.md`.
- No random weights are used as a trained model.
- No website protection was bypassed; both archives were downloaded through the
  official Mendeley public API with normal access.
- No unofficial copy was substituted.
- Raw archives and extracted images are kept outside the repository.
- MOTOR, ALUMINIUM and PLASTIC remain unsupported rather than being guessed.

## Prepared-dataset audit (2026-12-11)

This section supersedes the split, duplicate and dataset-hash statements above.
The earlier text is kept as history. Tools: `ai/training/audit_dataset.py`,
`embed_dataset.py` and `fix_split.py`. Reports are in
`CircularChain-Datasets/reports/` (`etid_audit.json`, `etid_resplit.json`,
`etid_embeddings.npz`).

### Checks that passed

- Manifest rows: 2,829. Files on disk: 2,829. Unlisted files: 0. Missing
  files: 0.
- Every SHA-256, width, height and format in the manifest matched the file.
- Labels were only BATTERY, CABLE and PCB. Splits were only train, val, test.
- No path and no SHA-256 appeared twice. Exact-duplicate groups: 0.
- Per class: BATTERY 1,445, CABLE 183, PCB 1,201.
- Per split: train 1,981, val 424, test 424.

### Why BATTERY has 1,445 images, not 1,452

The ETID Battery folder holds 1,452 files. Seven of them are below the 224 px
minimum side and `prepare_dataset.py` rejected them:
`Ewaste-5_battery_2/3/4/6/9/103/119.jpg` (7,500-14,900 bytes each).
1,452 - 7 = 1,445. Nothing else was dropped.

### The two earlier cross-class duplicates

Re-hashing all 6,269 raw ETID images found exactly two exact-duplicate groups,
both between Mobile and Mouse:

- `Mobile/ewaste-mixed-18_Mobile_02015.jpg` =
  `Mouse/ewaste-mixed-22_Mobile_03610.jpg`
- `Mobile/ewaste-mixed-18_Mobile_02017.jpg` =
  `Mouse/ewaste-mixed-22_Mobile_03615.jpg`

Mobile and Mouse are unsupported classes and were never copied into the
prepared set, so these groups cannot leak into this model. They remain an ETID
label-quality note.

### Near-duplicate leakage: found and fixed

A 64-bit difference hash (dHash) was tried first. It is not usable on this
subset: the photos share flat green-conveyor or white backgrounds, so different
batteries on the same rig collide (one dHash group held 460 different battery
photos; their ImageNet embeddings were only about 0.83 similar). dHash is still
reported in `etid_audit.json` as a secondary check, but it was not used to
make decisions.

The reliable check used MobileNetV3-Small ImageNet penultimate embeddings and
cosine similarity. At cosine >= 0.97:

- 205 near-duplicate groups, 770 images, largest group 64.
- The first audit failed because near-duplicate groups crossed split
  boundaries. After the fix the same audit passes with 0 crossing groups.
- 3 groups mixed BATTERY and PCB in the same group. They stayed in one split
  and were **not** relabelled. They are a label-quality question for a human
  reviewer, not something this pass may decide.

`fix_split.py` then reassigned whole groups to train/val/test, keeping the
70/15/15 class targets. It moved 1,273 images, deleted none and changed no
label. The movement log is `reports/etid_resplit.json` (1,273 entries). The
split counts stayed at train 1,981 / val 424 / test 424; only membership moved.
Afterwards the audit passed with 0 near-duplicate groups crossing a split.

- New dataset hash:
  `e8ad5d65f235dc66ad6c94c6128835fb5b720b74ef87b753eeb2891b72df3b29`
- The old hash `328808ba...` and `reports/etid_report.json` describe the
  pre-audit split and are now historical only.

### Limits of this audit

- The 0.97 cosine threshold is a choice. Genuine re-encodes score >= 0.99;
  different objects on the same rig score about 0.83-0.95. Pairs between 0.95
  and 0.97 were not grouped and were not reviewed by a human.
- The embeddings come from an ImageNet model, not from a trained material
  model. They are an analysis aid only.
- The three mixed BATTERY/PCB groups and all label quality still need human
  review. No image was removed or relabelled in this pass.

## Unknown-material evaluation set (2026-12-11)

Location: `C:\Users\91882\Desktop\CircularChain-Datasets\unknown-eval\`
(outside Git). Built by `ai/training/build_unknowns.py`.

Source: the ETID v1 classes that the prepared dataset never used: Keyboard,
Laptop, Mobile and Mouse. These are not ETID test images of PCB, CABLE or
BATTERY. They are in-domain e-waste photos, but they are still not CircularChain
field photos.

| Split | Images |
| --- | --- |
| Dev (threshold selection) | 1,724 |
| Final (one evaluation) | 1,709 |
| **Originals** | **3,433** |
| Derived stress copies (blurred, dark, low resolution) | 288 |
| Synthetic probes (colours, noise) | 20 |

Per category: keyboard 684, laptop 528, mobile 1,123, mouse 1,098. Split
assignment uses SHA-256, so it is deterministic and exact duplicates stay in one
split. Nothing from this set was used for training.

`unknown-eval/manifest.csv` records path, label, category, split, condition,
transform, source, source URL, licence, derived-from path, SHA-256, size and
format. `unknown-eval/summary.json` records the counts.

License: ETID CC BY 4.0 with the same third-party caveat. No image was copied
into the repository.

Limitations:

- This set has no motors, aluminium scrap, plastic waste, background-only
  photos or genuine blurred field photos. Those categories remain untested.
- Near-duplicate images may cross the dev/final boundary. The split is not
  group-aware, so the final rejection rate can be slightly optimistic.
- It cannot measure field performance or collector behaviour.

Rebuild:

```bash
cd ai/training
python build_unknowns.py \
    --etid "<...>/ETID/extracted/E-Tadweer Image Dataset (ETID)" \
    --prepared "<...>/prepared/etid" --out "<...>/unknown-eval"
```

## Mixed-label near-duplicate groups

The three cross-class groups (12 images) are listed with paths, labels,
SHA-256, origin and a decision field in `ai/docs/review/mixed-groups.md`. A
contact sheet is at `ai/docs/review/mixed-groups.png`. Status: **unresolved**.
No image was relabelled, moved or deleted.

## Acquisition plan for MOTOR, ALUMINIUM and PLASTIC

The model stays at three classes until each new class has enough eligible data
and its own evaluation. Do not merge the Bangladeshi dataset in its current
form.

| Class | Target | Preferred sources | Rights to verify | Capture protocol |
| --- | --- | --- | --- | --- |
| MOTOR | 500-800 | Partner repair shops and e-waste dismantlers; consented field photos; a licensed motor dataset if one is found | Written consent for model training; no background customer data | Motor housing, fan and compressor types; whole and partly dismantled; single object per photo |
| ALUMINIUM | 500-800 | Metal recycler partner; extrusion, casting, sheet and turnings; consented photos | Partner agreement; no scrap dealer personal data | Clean and painted pieces, single and small piles; scale reference optional |
| PLASTIC | 500-800 | Consented field photos; Zenodo RECLAIM mixed recyclable waste (CC BY 4.0, needs duplicate review); TrashNet only after per-photo licence review | Image-level licence; no Roboflow augmentation leaks | Bottle, crate, film and mixed plastic; report the grade, because "plastic" is broad |

Rules for the new data:

1. Record image-level provenance and consent before capture.
2. Run `embed_dataset.py` and the audit on the new set before any split.
3. Keep near-duplicate groups in one split; augmented copies are not new data.
4. Add one class at a time and compare against `etid-v1` on the same test set.
5. Do not force MOTOR, ALUMINIUM or PLASTIC into the current three classes.
