# Final Real-Browser Performance Measurements (Vite Preview)

## Environment & Method
- **Tool:** Headless Chromium via installed `@playwright/test` (`1440×900` desktop viewport, unthrottled local loopback)
- **Target:** `pnpm --dir frontend run preview -- --host 127.0.0.1 --port 4173 --strictPort`
- **Sample count:** `3` runs per route (`/`, `/login`)
- **Note on Lighthouse CLI:** `lighthouse` CLI is not installed locally; Google Chrome and Microsoft Edge are installed. `Performance Score`, `INP`, `TBT`, and `Speed Index` are marked `unavailable` rather than estimated. Real `FCP`, `LCP`, `CLS`, `DOMContentLoaded`, `Load`, and encoded transfer bytes were measured directly via Chromium `PerformanceObserver` & `Resource Timing API`.

## Measured Results — Landing Page `/` (3 Runs)
| Run | FCP (ms) | LCP (ms) | CLS | DCL (ms) | Load (ms) | JS (KB) | CSS (KB) | IMG (KB) | Reqs | Console Errors |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 624 | 3416 | 0.0087 | 409.6 | 4343.3 | 306.85 | 16.50 | 234.80 | 19 | 0 |
| 2 | 400 | 1948 | 0.0027 | 264.0 | 1690.3 | 306.85 | 16.50 | 234.80 | 19 | 0 |
| 3 | 344 | 1288 | 0.0034 | 217.0 | 1371.6 | 306.85 | 16.50 | 234.80 | 19 | 0 |
| **Median** | **400** | **1948** | **0.0034** | **264.0** | **1690.3** | **306.85** | **16.50** | **234.80** | **19** | **0** |

## Measured Results — Login Page `/login` (3 Runs)
| Run | FCP (ms) | LCP (ms) | CLS | DCL (ms) | Load (ms) | JS (KB) | CSS (KB) | IMG (KB) | Reqs | Console Errors |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 400 | 760 | 0.0421 | 212.2 | 387.5 | 302.89 | 16.50 | 393.08 | 17 | 0 |
| 2 | 280 | 512 | 0.0667 | 148.4 | 1324.7 | 302.89 | 16.50 | 393.08 | 17 | 0 |
| 3 | 308 | 580 | 0.0421 | 163.0 | 299.1 | 302.89 | 16.50 | 393.08 | 17 | 0 |
| **Median** | **308** | **580** | **0.0421** | **163.0** | **387.5** | **302.89** | **16.50** | **393.08** | **17** | **0** |

## Key Verified Findings
- **`cdn.tailwindcss.com` loaded:** **`false`** on all 6 runs (runtime Play CDN fully eliminated!).
- **CSS transfer:** Only **`16.50 KB`** encoded (build-time Tailwind CSS v3.4.17).
- **Console errors:** **`0`** across all 6 runs.
- **LCP (median):** **`1948 ms`** on `/`, **`580 ms`** on `/login` (both well under 2500 ms target).
- **CLS (median):** **`0.0034`** on `/`, **`0.0421`** on `/login` (both well under 0.1 target).
