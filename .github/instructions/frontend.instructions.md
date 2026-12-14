---
applyTo: "frontend/**"
---
# PulseGuard Frontend Rules (React 19 · Vite 8 · Tailwind 4 · React Router 8.5.4)

- **Imports & Stack:**
  - Routing: import from `"react-router"` (NEVER `"react-router-dom"`).
  - State: Zustand `5.1.0` (`authStore.ts`), server state: TanStack Query `5.108.7`, validation: Zod `4.6.7`.
- **Critical Guardrails:**
  - `MonitorFormModal.tsx` (`250` LOC) and `AppShell.tsx` (`246` LOC) are at the `250` LOC ceiling — extract new UI into sibling components (`MonitorStackFields.tsx`, `OfflineBanner.tsx`, `ThemeToggle.tsx`, `GlobalFooter.tsx`, etc.).
  - Wave A keeps Bearer auth in `authStore.ts`; `HttpOnly` cookie refactor happens ONLY in Wave B (`Task B3`).
  - GA4 (`ga4.ts`) must NEVER load `googletagmanager.com` unless `VITE_GA_MEASUREMENT_ID` is non-empty AND user opted in via cookie banner.
  - CSV export (`exportData.ts`) must neutralize formula injection (`=`, `+`, `-`, `@`).
- **Verification:** Run `npm run typecheck` and `npm run build` from `D:\codes\PulseGuard\frontend`.
