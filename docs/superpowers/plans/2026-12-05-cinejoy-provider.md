# Cinejoy Provider Replacement Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the published BingeBang v7 provider with a provider named `cinejoy` backed by `https://cinejoy.pk`, without changing the other four providers.

**Architecture:** Keep the existing BingeBang module and CloudStream interfaces, but replace its site-specific rows, search/detail parsing, and link resolver with the Cinejoy schema discovered from the live SPA assets. Reuse the existing URI validation, bounds, subtitle callbacks, and extractor-link construction patterns; add no dependency.

**Tech Stack:** Kotlin, CloudStream 3 APIs, Jsoup/JSON, kotlinx.coroutines, Gradle, PowerShell offline audit fixtures.

**Spec:** `docs/superpowers/specs/2026-12-05-cinejoy-provider-design.md`

## Global Constraints

- The provider name must be `cinejoy`.
- The provider URL must be `https://cinejoy.pk`.
- BingeBang is replaced inside the existing module; it is not published as a second provider.
- Do not change AlooyTV, NovaHD, Qesset, or CineHDLive.
- Do not bypass site protection or invent playback/subtitle/audio sources.
- Keep HTTPS/host validation and bounded parsing at trust boundaries.

## Review Focus

- Cinejoy SPA shell with no server-rendered cards — endpoint discovery must use the shipped app assets, not assume HTML selectors.
- Movie and TV routes — search/detail parsing must preserve type and stable IDs.
- Season/episode payloads — missing or malformed episodes must not create guessed unbounded episodes.
- Resolver response — only validated HTTPS playback URLs and all valid mirrors/tracks should reach callbacks.
- Site schema drift — unknown/missing JSON fields should produce empty sections, not crash the provider.

---

### Task 1: Discover and pin Cinejoy endpoints

**Files:**
- Create: `tools/cinejoy-audit/README.md`
- Create: `tools/cinejoy-audit/fixtures/cinejoy-endpoints.txt`
- Modify: none in production

**Interfaces:**
- Consumes: Cinejoy live homepage and its published JavaScript assets.
- Produces: exact read-only endpoints/routes, expected JSON keys, and one safe fixture per flow.

- [ ] **Step 1: Write the failing discovery assertion**
  - Assert that the current BingeBang source does not contain `cinejoy.pk` and does not expose a Cinejoy endpoint fixture.
- [ ] **Step 2: Run it and record RED**
- [ ] **Step 3: Inspect Cinejoy SPA assets read-only**
  - Identify catalogue/list, search, detail, episode, and playback requests or route payloads.
  - Record only endpoints and response shapes needed by the provider.
- [ ] **Step 4: Add fixtures**
  - Store sanitized minimal JSON/HTML fixtures with no credentials or live stream secrets.
- [ ] **Step 5: Run the discovery check GREEN**
- [ ] **Step 6: Commit**
  - `git add tools/cinejoy-audit && git commit -m "test: pin Cinejoy endpoint fixtures"`

### Task 2: Rename module/provider and implement Cinejoy parsing

**Files:**
- Modify: `BingeBang/src/main/kotlin/com/example/bingebang/BingeBang.kt`
- Modify: `BingeBang/src/main/kotlin/com/example/bingebang/BingeBangPlugin.kt`
- Modify: `BingeBang/build.gradle.kts`

**Interfaces:**
- Consumes: Task 1 endpoint fixture/schema.
- Produces: `cinejoy` MainAPI with `getMainPage`, `search`, `load`, and `loadLinks`.

- [ ] **Step 1: Write failing parser assertions**
  - Assert provider name `cinejoy`, main URL `https://cinejoy.pk`, Cinejoy list/search/detail keys, movie/TV type mapping, episode extraction, and unsafe-link rejection.
- [ ] **Step 2: Run assertions and record RED**
- [ ] **Step 3: Implement the minimal provider conversion**
  - Rename class/plugin symbols only where needed for metadata and registration.
  - Replace BingeBang rows/API paths with Cinejoy paths and response keys.
  - Preserve all valid movie/series cards, seasons, episodes, mirrors, subtitles, and audio metadata.
  - Keep `isSafeHttpUrl`, bounds, deduplication, and timeout behavior.
  - Return `false` when no valid playback callback was emitted.
- [ ] **Step 4: Run focused assertions GREEN**
- [ ] **Step 5: Build**
  - `.\gradlew.bat :BingeBang:make --no-daemon`
- [ ] **Step 6: Commit**
  - `git add BingeBang && git commit -m "feat: replace BingeBang with Cinejoy"`

### Task 3: Update documentation and repository metadata

**Files:**
- Modify: `README.md`
- Modify: `BingeBang/build.gradle.kts`
- Modify: `docs/superpowers/specs/2026-12-05-cinejoy-provider-design.md` only if discovery changes a documented limitation

**Interfaces:**
- Consumes: completed Cinejoy provider.
- Produces: metadata and documentation that no longer advertise BingeBang.

- [ ] **Step 1: Update provider description, author-facing name, language, and version**
  - Use `Cinejoy - movies and series` and increment the replacement provider version from 1 only if a prior Cinejoy artifact exists.
- [ ] **Step 2: Update README**
  - Replace BingeBang sections/domain/features with Cinejoy behavior and document unavailable capabilities explicitly.
- [ ] **Step 3: Build and generate metadata**
  - `.\gradlew.bat :BingeBang:make makePluginsJson --no-daemon`
- [ ] **Step 4: Verify manifest**
  - Confirm manifest name is `cinejoy`/`Cinejoy` and no BingeBang v7 entry remains.
- [ ] **Step 5: Commit**
  - `git add README.md BingeBang build && git commit -m "docs: publish Cinejoy metadata"`

### Task 4: Live smoke test and publish

**Files:**
- No additional source files.

- [ ] **Step 1: Run offline audit fixtures**
- [ ] **Step 2: Run read-only Cinejoy checks**
  - Verify homepage availability, discovered list/search/detail endpoints, and at least one valid playback response when the site exposes one.
- [ ] **Step 3: Compare local artifact hash with `plugins.json`**
- [ ] **Step 4: Push the reviewed commits to `master`**
- [ ] **Step 5: Wait for CI**
- [ ] **Step 6: Download the published Cinejoy `.cs3` and compare size/SHA-256**
- [ ] **Step 7: Report external blockers separately**
  - Especially if Cinejoy exposes no resolver or requires unavailable browser-only behavior.
