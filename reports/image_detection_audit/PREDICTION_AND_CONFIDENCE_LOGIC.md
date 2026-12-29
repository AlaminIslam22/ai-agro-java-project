# AgroAI — Prediction & Confidence Logic

## Active Model (`disease_detection_service.py:217–284`)

- **Output check:** Asserts 1-D vector of length `94`, all finite, values in `[0, 1]`, sum `≈ 1.0 ± 0.02`.
- **Selection:** Sorts all 94 softmax scores descending; picks index `0` as `predicted_class` (`diseaseName`).
- **Healthy check:** `is_healthy_class()` checks `"healthy" in lower or "normal" in lower`.
- **Confidence:** `confidence_score = float(top_score)` (`0–1`), `confidence = round(top_score * 100, 2)` (`0–100`).
- **Low-confidence handling:** If `top_score < 0.45` (`settings.DISEASE_MIN_CONFIDENCE`), appends a warning limitation and updates `message`, **but still returns `status: "COMPLETED"` and the top-1 class**.

## Direct Answers to the 8 Required Questions (Active `main` Pipeline)

1. **Does it always return the highest-probability disease?** **YES** — `ranked[0]` is always returned (`disease_detection_service.py:232–234`).
2. **Can it reject an image as unknown?** **NO** — only blank/uniform frames (`std < 2.0`), invalid formats, or out-of-range dimensions are rejected.
3. **Can it identify a crop but reject its disease prediction?** **NO** in the active 94-class model. (In standalone **`v3.1`**, `rejected = gate_unknown_prob >= 0.26049057063460507` sets `disease: null, confidence: null` while still returning `crop` and `top3` — `v3_1/app.py:27–28`.)
4. **Can it mistakenly classify an unrelated image as a plant disease?** **YES** — both the active flat 94-class model (no OOD gate) and even standalone `v3.1` (trained gate is limited on aerial/wide canopies) can misclassify non-leaf/OOD images.
5. **Is the confidence score calibrated probability?** **NOT VERIFIED** — it is a raw softmax output, not verified temperature-scaled/ECE-calibrated probability.
6. **Is the threshold applied before or after ensemble aggregation?** There is **no ensemble** on `main`; in `v3.1` the gate threshold applies directly to `probs['gate'][1]`.
7. **Can the frontend display a misleading confidence score?** **YES (RISK IDENTIFIED)** — because the active model lacks unknown rejection, a non-leaf photo can still receive a high softmax percentage.
8. **What happens when a model artifact is unavailable?** Fails closed with `status: "MODEL_UNAVAILABLE"` and null `predicted_class`/`confidence_score` (`disease_detection_service.py:208–215`, validated in `DiseaseAnalysisService.java:240–254`). Never fabricates predictions.
