# AgroAI Phase 2 — Tailwind CDN Risk Assessment

- **Date:** 2026-12-29
- **Inspected Script:** `https://cdn.tailwindcss.com` in `frontend/index.html` (line 36)
- **Status:** **Not modified** (documented for a future dedicated migration task)

## 1. Confirmed Runtime Behavior (Chromium `PerformanceResourceTiming`)

| Metric | Observed Value |
|---|---|
| Present on page | `true` (`hasTailwindGlobal: true`) |
| `renderBlockingStatus` | **`"blocking"`** (CONFIRMED render-blocking) |
| `startTime` → `responseEnd` | `43 ms` → `264 ms` (`duration: 221 ms` even on fast local connection) |
| `injectedStyleTags` | `1` (runtime-generated stylesheet injected into `<head>`) |
| Google Fonts `renderBlockingStatus` | Both **`"non-blocking"`** (confirms Phase 1 font optimization succeeded) |

*Note: `transferSize`/`encodedBodySize` reported `0` in `PerformanceResourceTiming` because `cdn.tailwindcss.com` does not emit a `Timing-Allow-Origin` header for cross-origin byte-size inspection.*

## 2. Codebase Dependency Inventory

Scanned `frontend/src` across all `.ts`, `.tsx`, and `.css` files:
- **`1,858` usages** of custom MD3 theme tokens defined inline in `index.html`'s `tailwind.config`:
  - `surface-container*`, `on-surface-variant`, `secondary-container`, `tertiary-fixed*`, `outline-variant*`
- **`113` usages** of arbitrary hex color utilities (`bg-[#...]`, `text-[#...]`, `border-[#...]`, `from-[#...]`, `to-[#...]`, `via-[#...]`)
- Inline `darkMode: "class"` configuration paired with anti-flash `localStorage.getItem('agroai_theme')` script in `index.html`.
- Custom `borderRadius`, `spacing`, and `fontFamily` (`Plus Jakarta Sans`, `Hind Siliguri`) extensions in `tailwind.config`.

## 3. Risks of Replacing with Build-Time Tailwind

1. **High visual-regression surface:** With `1,858` custom token usages and `113` arbitrary colors, missing any token mapping or dynamic class string (`clsx`/template literal) will silently drop styles.
2. **Tailwind v3 vs v4 config differences:** Play CDN uses Tailwind v3 JS config syntax (`tailwind.config = { ... }`); migrating directly to v4 CSS-first `@theme` requires translating every color variable and opacity `<alpha-value>` rule carefully.
3. **Dark mode parity:** Must preserve `class`-based dark mode (`@custom-variant dark` in v4 or `darkMode: 'class'` in v3).
4. **Offline / CDN resilience gain:** Once migrated properly, the site will eliminate the external blocking script (`221 ms+`), shrink main-thread JIT parsing TBT dramatically, and work even if `cdn.tailwindcss.com` is slow or blocked.

## 4. Recommendation

**Yes — schedule a separate, isolated Tailwind build-time migration branch** with side-by-side light/dark screenshot QA on Landing, Login, Owner Dashboard, Field Details, IoT Panel, and Farmer Dashboard. Do **not** bundle it into this zero-regression optimization commit.
