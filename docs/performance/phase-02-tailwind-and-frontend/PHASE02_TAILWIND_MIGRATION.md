# Phase 02 — Tailwind Build-Time Migration

## Original Configuration
- Runtime script: `https://cdn.tailwindcss.com` (render-blocking in `<head>`).
- Inline config: `<script id="tailwind-config">` in `frontend/index.html`.

## Dependency Changes (`frontend/package.json` devDependencies)
- Added `tailwindcss: 3.4.17`
- Added `postcss: 8.5.35`
- Added `autoprefixer: 10.7.1`
- *(Note: pnpm reported pre-existing ignored build scripts warning for `@firebase/util@1.15.3` and `protobufjs@7.6.6`; packages installed cleanly.)*

## New Build-Time Configuration
- Created `frontend/tailwind.config.js` with `content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}']`, `darkMode: 'class'`, and the exact colors, borderRadius, spacing, and fontFamily from the original inline config.
- Created `frontend/postcss.config.js` enabling `tailwindcss` and `autoprefixer`.
- Added `@tailwind base; @tailwind components; @tailwind utilities;` at the top of `frontend/src/index.css`.

## Runtime CDN Removal Status
- **Removed** from `frontend/index.html` (`cdn.tailwindcss.com` present in source HTML: **False**).
- Verified absent in built `frontend/dist/index.html` (`cdn.tailwindcss.com` present in dist HTML: **False**).

## Dynamic Class Handling
Regex audit across `frontend/src/**/*.{ts,tsx}` found no interpolated Tailwind utility class constructions. All classes are statically analyzable.

## CSS Output Analysis
- `dist/index.html`: `8.35 kB` (`1.74 kB` gzip) → **`3.01 kB` (`1.06 kB` gzip)** (`-64.0%`).
- `dist/assets/index-uPw75ZmY.css`: **`102.72 kB` raw (`16.98 kB` gzip)** static, cacheable, hashed CSS (`CSS Total: 101.32 KB` across chunks).
- Eliminates downloading the external Play CDN JS compiler and running main-thread DOM `MutationObserver` style compilation on every page load and route transition.

## Compatibility & Rollback
- 100% Tailwind v3.4 token parity (`rgb(var(--color-*) / <alpha-value>)`, `darkMode: 'class'`, fonts, spacing, radii).
- Rollback: Remove `tailwind.config.js`, `postcss.config.js`, `@tailwind` directives in `index.css`, and restore the `<script>` tags in `index.html` from `git diff`.

## Exact Modified/Created Files
- `frontend/tailwind.config.js` (created)
- `frontend/postcss.config.js` (created)
- `frontend/src/index.css` (added `@tailwind base/components/utilities`)
- `frontend/index.html` (removed Play CDN + inline config script)
- `frontend/package.json` & `frontend/pnpm-lock.yaml` (added devDependencies)
