# POMForge 0.1.0 test report

All results below come from runs on Linux (Ubuntu, JDK 21, headless Chromium) on 14 December 2026. The CI workflow repeats the unit and browser tests on Windows and macOS and builds the installers on each of them.

## Functional

64 automated tests, all passing.

| Area | Tests | Result |
|---|---|---|
| Masking of secrets and personal data | 3 | Pass |
| HTML pruning | 4 | Pass |
| Dynamic value detection | 3 | Pass |
| Locator candidates and priority | 6 | Pass |
| Locator validation (unique, visible, stable) | 6 | Pass |
| Confidence scoring | 2 | Pass |
| Style learning from Java, Python, TS, JS samples | 5 | Pass |
| Naming | 4 | Pass |
| Locator rendering per language | 4 | Pass |
| Code writers, all four languages, compiled or syntax checked | 9 | Pass |
| AI naming and response parsing | 4 | Pass |
| OpenAI-compatible provider against a stub server | 2 | Pass |
| Existing page object parsing | 3 | Pass |
| End to end on four fixture pages (browser) | 6 | Pass |
| Diff mode on a changed page (browser) | 1 | Pass |
| Security end to end (browser) | 1 | Pass |
| Desktop window end to end (virtual display) | 1 | Pass |

Each end to end run passes four gates on the generated code: Style, Compile (or syntax for Python, JS, TS), Smoke run against the live page, and Duplicates (skipped when no project folder is given).

## Non-functional

Time per page, offline provider, two reload checks per locator.

| Page | Language | Elements captured | In page object | Verified | Total time |
|---|---|---|---|---|---|
| login | Java | 13 | 11 | 11 | 2.4 s |
| login | Python | 13 | 11 | 11 | 2.2 s |
| login | JavaScript | 13 | 11 | 11 | 2.4 s |
| login | TypeScript | 13 | 11 | 11 | 2.6 s |
| shop | Java | 16 | 13 | 13 | 3.1 s |
| forms | TypeScript | 15 | 11 | 11 | 2.5 s |
| widgets (tabs, accordion, iframe, shadow DOM) | Python | 17 | 11 | 11 | 5.4 s |

On widgets, 2 elements were kept but flagged for review because they are only visible after a click and scored below 70.

Cost per page with the offline provider is zero. With Claude, one naming call per page is made and the estimated cost is shown in the app from the token counts.

Package size on Linux: app folder 253 MB, deb installer 145 MB. The bundled Playwright driver is trimmed to the current platform, which saves about 170 MB.

## Security

| Check | Result |
|---|---|
| Masking test: a page with an email, card number, phone, JWT and API key; the text and screenshot sent to the AI stub are captured and checked | No sensitive value present. Inputs are covered in the screenshot. |
| Storage state for logged-in pages | Read locally, never sent in any AI request and never written to output |
| API keys | Held in memory only. Not in settings.json, logs or reports. |
| Secret scan of the repository (gitleaks) | No findings in tracked files |
| Dependency scan (osv-scanner) and code scan (CodeQL) | Run in CI on every push and weekly |
| GitHub Actions | Pinned to commit SHAs, least privilege tokens |
