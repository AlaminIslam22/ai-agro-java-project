# AgroAI — Model Performance & Reliability

## 1. Active Model (`crop_disease_model.tflite`, Su 0.1)

- **Real-plant Accuracy / Precision / Recall / F1 / Confusion Matrix:** **NOT VERIFIED** — no real-plant evaluation set or metrics exist in `ai-service/app/models/disease/conversion_report.json`.
- **Verified evidence present:** Only Keras-vs-TFLite synthetic parity probes (`black`, `mid-gray`, `seeded-rgb`) — `class_matches: true` on all 3, `max_absolute_output_delta ≤ 0.000135` (fp32).
- **Calibration metrics (ECE / Brier / temperature scaling):** **NOT VERIFIED**.
- **Unknown rejection rate:** **0%** (no unknown/OOD rejection head).

## 2. Standalone `v3.1` Model (Metadata Evidence Only — NOT Independently Re-run)

Reported in `ai-service/models/disease_detection/v3_1_hier_unknown_rejection_rice_tomato_2026-12-24_v1/metadata.json`:

| Evaluation Set | `n` | Crop Acc | Gated Top-1 | Gated Top-3 | False Rejection | Coverage |
|---|---:|---:|---:|---:|---:|---:|
| Validation (`disease`) | 1,547 | 100.0% | 94.63% | 100.0% | 0.39% | 99.61% |
| `tricrop_locked_tomato_reserve` | 1,454 | 100.0% | 94.43% | 100.0% | 1.31% | 98.69% |
| `copallin_rice_test` | 790 | 100.0% | 97.22% | 100.0% | 0.13% | 99.87% |
| `unknown_test` | 753 | — | — | — | — | 99.73% rejected (`nonleaf_n=187`: 99.47% rejected) |
| `v29_unknown_test_resolved` | 762 / 1,043 | — | — | — | — | 99.48% rejected |

- **Reported Colab CPU latency:** `28.46 ms` (note: explicitly caveated `"Colab CPU latency not target device"`).
- **TFLite vs Keras agreement (`agree600_real_images`):** `1.0` across `gate`, `crop`, `rice`, `tomato`.
- **Self-reported readiness flags:** `"website_usable": true`, **`"production_ready": false`**.
- **Independent verification status:** **NOT VERIFIED** (raw external datasets not present locally to independently re-evaluate `v3.1`).
