# Licence and model distribution review

Date: 11 December 2026. Status: **open. No commercial clearance. No weight
distribution approved.**

**Day 7 verification (17 December 2026):** the locked model files were checked in the
workspace. `metadata.json` reports `modelVersion: etid-v1`, architecture
`mobilenet_v3_small`, 3 labels (BATTERY, CABLE, PCB) and 224x224 input. SHA-256 values match
the records above: `model.pt`
`f58a0cac509b3718b80dd3b221c54788a2a58d4813e21a03a8f0c543ec17f464`, `metadata.json`
`31d12645d8e33588dc1266b2007c0f729f586d7722984abb7b9cfadc12b12183`, and
`reference_embeddings.npz`
`966df14bb783adc696a78274189526b4cf02978ab42b2304c55936f4a864431d`. The running inference
service reported `modelLoaded=true`, `modelName=mobilenet_v3_small`, `modelVersion=etid-v1`.
No field photographs exist in the project or in the field manifest (template only), so field
validation remains NOT VERIFIED. No commercial-use or distribution permission has been
established; the verdict in section 8 remains current.

This is a technical record, not legal advice. Do not distribute the trained
weights or call the model commercially ready until a qualified reviewer signs
off.

## 1. What was trained on

| Item | Detail |
| --- | --- |
| Dataset | ETID v1 (E-Tadweer Image Dataset), Mendeley Data |
| DOI | 10.17632/bndsgcspbx.1 |
| Declared licence | CC BY 4.0 |
| Used subset | Battery, Cable, PCB only |
| Images used | 2,829 after size and duplicate checks |
| Dataset hash | `e8ad5d65f235dc66ad6c94c6128835fb5b720b74ef87b753eeb2891b72df3b29` |
| Unknown-evaluation add-on | ETID Keyboard, Laptop, Mobile, Mouse (evaluation only, not training) |
| Bangladeshi E-Waste | Not used |
| Field photos | None |
| Pretrained weights | torchvision 0.20.1, `IMAGENET1K_V1` |

ETID publication page:
`https://data.mendeley.com/datasets/bndsgcspbx/1`

## 2. ETID source-image rights

What is known:

- ETID is published by E-Tadweer and lists CC BY 4.0.
- The dataset description says the images were collected from public sources
  and that **third-party content may require further permission**.
- Individual image provenance is not supplied per photo. The prepared manifest
  records only the class folder, ETID DOI and the declared licence. There is no
  per-image author, source URL or original licence.
- Some image file names suggest more than one collection session
  (`Ewaste-6`, `Ewaste-11`, `Ewaste-12`, `ewaste-mixed-1`). We do not know who
  took those photos or under what terms.

Consequence: the chain of title for each photo is **incomplete**. A CC BY 4.0
statement by the publisher is a claim, not proof of permission from every
original photographer.

Unresolved questions for a reviewer:

1. Did E-Tadweer obtain permission to relicense every image under CC BY 4.0?
2. Do any images come from sources that forbid commercial use, require
   attribution to a named person, or require removal on request?
3. Does an ETID takedown request apply to derived model weights and to the
   reference embeddings?
4. Does the answer differ for training (used) and for evaluation only (the
   Keyboard/Laptop/Mobile/Mouse set)?
5. Is an internal, non-commercial accuracy evaluation acceptable now, while the
   questions above stay open?

## 3. Third-party material and attribution

CC BY 4.0 requires attribution, a licence link and a statement of changes. Any
publication, demo or distribution that uses ETID data must credit:

> E-Tadweer Image Dataset (ETID), Mendeley Data,
> DOI 10.17632/bndsgcspbx.1, CC BY 4.0. Changes were made: a subset was
> selected, resized during training augmentation, and split for evaluation.

Attribution belongs in this repository, in any public model card and in any
dataset redistribution. It does **not** by itself resolve the third-party
caveat. If a third-party photo needs its own credit, we cannot give it, because
we do not know the author.

Open questions:

1. Who is the correct attribution target for images that came from public
   sources: E-Tadweer, or the unknown original photographer?
2. Must the attribution appear in the app user interface, or is a repository
   and model-card notice enough?
3. Does a derived model (weights, embeddings) count as "adapted material" under
   CC BY 4.0 section 3(b), and what change statement is required?

## 4. Image redistribution

The project does not ship ETID images. Images stay in
`CircularChain-Datasets/` outside Git. Keep it that way:

- Do not commit ETID images.
- Do not attach ETID images to issues, tickets or chat.
- Do not publish a demo gallery from ETID.
- The field-test set must be collected separately with consent; it must not
  reuse ETID images.

If images are ever redistributed, the reviewer must decide whether the
third-party caveat allows it. A CC BY 4.0 notice alone is not enough while the
caveat is unresolved.

## 5. Model weight distribution

Technical facts:

- Architecture: MobileNetV3-Small, 3 output classes.
- Weights file: `model.pt`, 6,206,618 bytes.
- SHA-256: `f58a0cac509b3718b80dd3b221c54788a2a58d4813e21a03a8f0c543ec17f464`.
- Reference file: `reference_embeddings.npz`, 1,981 x 576 vectors, SHA-256
  `966df14bb783adc696a78274189526b4cf02978ab42b2304c55936f4a864431d`.
- The weights encode statistical patterns from ETID photos. They do not contain
  the images, but a model can memorise some training examples.
- The reference embeddings are closer to the images: they are per-image vectors
  from the training split. They are a derived dataset, not only a model file.

Risks:

1. If ETID's licence does not cover model training, the weights inherit that
   problem.
2. If an image must be removed from ETID, retraining may be needed to remove
   its influence; the reference embeddings would need rebuilding.
3. Distributing weights, and especially the reference embeddings, makes derived
   statistics from the images public.

Current rule: keep the weights and the reference file inside the private
deployment. Do not publish them, do not push them to a public container
registry, and do not ship them in a client app. `.gitignore` excludes
`ai/inference-service/models/*.pt`, `*.npz` and `*.bin`.

Open questions:

1. May the weights be distributed under any condition (internal only, named
   partner only, not at all)?
2. Do the reference embeddings need a stricter rule than the weights, because
   they are closer to the images?
3. If a container image is shared with a recycler partner, is the embedded
   model a distribution?
4. Who signs the written approval, and what wording is required in a model
   card?

## 6. Pretrained ImageNet weights

- Source: `torchvision.models.MobileNet_V3_Small_Weights.IMAGENET1K_V1`.
- torchvision is distributed under the BSD 3-Clause licence.
- The weights were trained on ImageNet. ImageNet images are not distributed
  with torchvision, and the weights are released for reuse. Some ImageNet
  images are themselves subject to separate terms.
- Record the torchvision version (0.20.1) and the weight tag in any model card.
- No evidence was found that these weights block commercial use, but this is a
  review point, not a legal conclusion.

Open question: does the ImageNet terms-of-access position affect a commercial
product that uses these weights indirectly through a fine-tuned model? The
reviewer should confirm the current torchvision and ImageNet statements.

## 7. Other datasets reviewed

| Dataset | Declared licence | Commercial use | Note |
| --- | --- | --- | --- |
| ETID v1 | CC BY 4.0 plus third-party caveat | Conditional | Used for this model |
| ETID v2 | CC BY 4.0 plus caveat | Conditional | Not used |
| Bangladeshi E-Waste | CC BY 4.0, Roboflow export | Conditional | Not used. Augmented copies and provenance need review |
| TACO | Annotations CC BY 4.0; each image its own licence | Per image | Images come from Flickr, licence recorded per image; many are non-commercial |
| TrashNet | Repository MIT; per-photo rights unclear | Unclear | Not used |
| Zenodo "Images of mixed-type recyclable waste" (RECLAIM) | CC BY 4.0 | Conditional | Candidate for PLASTIC and ALUMINIUM evaluation |
| PlasticVision-BD | CC BY 4.0 | Conditional | Plastic only; new, needs duplicate review |

The TACO site states that annotations are CC BY 4.0 and images may be under
different public licences, with the licence and original URL in the annotation
file. TACO is usable only after a per-image licence filter.

## 8. Verdict

| Question | Answer |
| --- | --- |
| Does the code licence cover the model? | Separate question; the code licence does not cover the data |
| Is ETID attribution recorded? | Yes, in this file, `DATASET-REPORT.md` and `ai/README.md` |
| Is every ETID image's provenance known? | **No** |
| Are ETID source-image rights resolved? | **No** |
| Is commercial use approved? | **No** |
| May the images be redistributed? | **Not approved** |
| May the weights be published or shipped? | **No** |
| Are the reference embeddings cleared? | **No** |
| Is a legal review required before production? | **Yes** |

## 9. Actions for the reviewer

1. Ask E-Tadweer for the provenance and permission statement behind the CC BY
   4.0 declaration, including the third-party-content caveat.
2. Decide whether internal, non-commercial evaluation is acceptable now.
3. Require a per-image licence check before using TACO, TrashNet or the
   Bangladeshi export.
4. Approve or reject weight and reference-embedding distribution in writing.
5. Confirm the ImageNet and torchvision position for commercial use.
6. Record the decision, the reviewer role and the date in this file. Until then
   the status stays **open**.
