# Code analysis tools

Run from the repository root:

```powershell
./scripts/analyze-code.ps1 -Project frontend
./scripts/analyze-code.ps1 -Project mobile
npx.cmd --yes jscpd frontend/src mobile/src backend/src/main/java --reporters json --output docs/analysis-duplicates
```

For frontend bundle inspection, run from `frontend/`:

```powershell
npx.cmd --yes vite-bundle-visualizer --open false --output ../docs/analysis-bundle.html
```

Knip findings require review before deletion. Mobile uses `knip.json` because
Expo enters via `App.tsx`; default discovery produced false positives.
Both apps use `.madgerc` to exclude type-only imports from runtime cycles.
A nonzero Knip exit can mean findings rather than a tool crash.
The commands use registry-resolved versions; pin approved versions before
adopting them as a reproducible CI gate. No automatic destructive fixes enabled.
React Scan is a development browser profiler, not a static performance test or
a React Native Android profiler. Do not enable its instrumentation in production.

React Scan: `cd frontend`, then `npm run dev:scan`. See REPORT.txt for limitations.

Native app checks: ./scripts/check-mobile.ps1 -Export
Latest mobile applicability/results: MOBILE_REVIEW_2026-12-17.txt

