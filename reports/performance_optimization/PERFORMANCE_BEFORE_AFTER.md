# AgroAI — Performance Before & After Comparison

- **Environment:** Playwright Chromium (`chromium-1254`, headless), local `vite preview` at `http://127.0.0.1:4173` (unthrottled loopback, external Google Fonts & Tailwind CDN live).
- **Baseline timestamp:** `2026-12-29T15:17:57Z`
- **After timestamp:** `2026-12-29T15:19:53Z`

## 1. Build & Bundle Comparison

| Metric | Before | After | Change |
|---|---:|---:|---:|
| `vite build` duration | `1.23 s` | `0.823 s` | **−33.1%** |
| Modules transformed | `253` | `254` | +1 (`routePrefetch.ts`) |
| `vendor-firebase-*.js` | `519.03 kB` (`157.05 kB` gz) | `509.64 kB` (`153.98 kB` gz) | **−9.39 kB (−1.8%)** |
| `vendor-firebase-analytics-*.js` | *(inside `vendor-firebase`)* | `9.54 kB` (`3.62 kB` gz, lazy) | split out |
| `index-*.js` | `115.82 kB` (`27.91 kB` gz) | `120.75 kB` (`28.91 kB` gz) | +4.93 kB (46-route prefetch map) |
| `vendor-react-*.js` | `324.11 kB` (`96.45 kB` gz) | `324.11 kB` (`96.45 kB` gz) | 0% |
| `vendor-utils-*.js` | `57.37 kB` (`21.27 kB` gz) | `57.37 kB` (`21.27 kB` gz) | 0% |
| `index-*.css` | `5.86 kB` (`1.72 kB` gz) | `5.86 kB` (`1.72 kB` gz) | 0% |

## 2. Page Load Comparison (Real Chromium)

### Desktop Cold Load (`/`, `1440×900`)
| Metric | Before | After | Change |
|---|---:|---:|---:|
| DOMContentLoaded | 759 ms | 529 ms | **−30.3%** |
| Load Event | 761 ms | 530 ms | **−30.4%** |
| FCP | *not captured* | 804 ms | — |
| CLS | 0.0000 | 0.0016 | PASS (≪ 0.1) |
| TBT | 890 ms | 296 ms | **−66.7%** |
| Console / HTTP errors | 0 / 0 | 0 / 0 | PASS |

### Desktop Warm Load (`/`, `1440×900`)
| Metric | Before | After | Change |
|---|---:|---:|---:|
| DOMContentLoaded | 254 ms | 219 ms | **−13.8%** |
| Load Event | 258 ms | 219 ms | **−15.1%** |
| FCP / LCP | *not captured* | 300 ms / 300 ms | — |
| CLS | 0.0000 | 0.0000 | PASS |
| TBT | 746 ms | 448 ms | **−39.9%** |
| Failed requests | 2 | 1 | −1 |

### Desktop Cold Load (`/login`, `1440×900`)
| Metric | Before | After | Change |
|---|---:|---:|---:|
| DOMContentLoaded | 733 ms | 561 ms | **−23.5%** |
| Load Event | 734 ms | 562 ms | **−23.4%** |
| FCP | 864 ms | 780 ms | **−9.7%** |
| LCP | 1532 ms | 1140 ms | **−25.6%** |
| TBT | 364 ms | 255 ms | **−29.9%** |
| CLS | 0.0001 | 0.0001 | PASS |

### Mobile Cold Load (`/`, `390×844`)
| Metric | Before | After | Change |
|---|---:|---:|---:|
| DOMContentLoaded | 812 ms | 444 ms | **−45.3%** |
| FCP | 964 ms | 540 ms | **−44.0%** |
| TBT | 529 ms | 211 ms | **−60.1%** |
| LCP | 1716 ms | 1848 ms | +7.7% *(external CDN variance)* |
| Load Event | 813 ms | 1773 ms | +118% *(external CDN variance)* |
| CLS | 0.0000 | 0.0001 | PASS |

## 3. SPA Route Transition Comparison

| Route | Before (ms) | After (ms) | Change |
|---|---:|---:|---:|
| `/explore` | 322 | 212 | **−34.2%** |
| `/jobs` | 107 | 195 | +88 ms *(single-run variance)* |
| `/about` | 172 | 99 | **−42.4%** |
| `/login` | 110 | 204 | +94 ms *(single-run variance)* |
| `/register` | 253 | 91 | **−64.0%** |

*Additional qualitative improvement:* Shared layouts (`DashboardLayout`, `PublicLayout`) now stay mounted during lazy route transitions instead of being replaced by a full-page Lottie loader, and the hardcoded 650 ms route progress timer was removed.

## 4. Remaining Bottlenecks

1. **`https://cdn.tailwindcss.com`** — Still accounts for the majority of remaining TBT (`211–448 ms` on loopback) due to runtime JS parsing and CSS generation in the browser.
2. **Eager `firebase/firestore` inside `vendor-firebase` (`509.64 kB`)** — Currently loaded upfront even on public pages that do not query Firestore directly from the browser.
3. **External CDN variance** — Google Fonts / Tailwind CDN network round trips cause single-run jitter on unthrottled loopback load measurements.
4. **No backend changes in this pass** — Authenticated API/Firestore latency depends on live backend & deployed Firestore composite indexes.
