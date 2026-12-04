# All Providers Audit and Hardening Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** إصلاح أخطاء القوائم والحلقات والمصادر والترجمات والتحقق الأمني في الإضافات الخمس، مع إبقاء كل مسارات الصوت والترجمة التي يعيدها المصدر، ثم بناء ونشر الإصدارات المتأثرة.

**Architecture:** نحافظ على بنية كل provider الحالية ونضيف أقل قدر من helpers المحلية للتحقق من URI والمضيف والحجم. تُختبر parsing وvalidation ببيانات fixtures ثابتة، ثم تُجرى اختبارات HTTP read-only منفصلة للمواقع المتاحة. لا ننشئ resolver بديلًا لموقع خارجي متوقف أو مصدر غير موثوق.

**Tech Stack:** Kotlin, CloudStream 3 APIs, Jsoup, kotlinx.coroutines, Gradle, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-03-all-providers-audit-design.md`

## Global Constraints

- تعديل الإضافات الخمس فقط عند وجود نتيجة مراجعة مثبتة لكل إضافة.
- قبول روابط `https` الصالحة فقط قبل إنشاء `ExtractorLink` أو `SubtitleFile`، مع استثناء موثق عند الحاجة.
- عدم تخزين استجابة مصادر فارغة أو ناقصة في cache.
- فرض الحدود أثناء parsing لا بعد تجميع البيانات.
- عدم اختلاق subtitles أو audio tracks غير موجودة في المصدر.
- عدم إجراء probing هجومي أو تحميل كثيف للمواقع الحية.
- لا تُعتبر صفحة صيانة `qesen.net` خطأ قابلًا للإصلاح من داخل Qesset دون مصدر بديل موثوق.

## Review Focus

- رابط بث placeholder أو scheme غير آمن — يجب رفضه دون callback.
- استجابة مصادر فارغة/ناقصة — يجب عدم تخزينها وإتاحة retry.
- HTML/JSON بترتيب attributes أو query مختلف — يجب ألا يخفي كل النتائج.
- موسم متعدد أو fallback بلا marker — يجب عدم إسناد كل الحلقات للموسم الأول.
- catalog كبير أو روابط ورؤوس خارجية — يجب تطبيق حدود وallowlist قبل إنشاء الروابط.

---

### Task 1: Add shared-style validation tests and audit fixtures

**Files:**
- Create: `tools/provider-audit/README.md`
- Create: `tools/provider-audit/fixtures/unsafe-links.txt`
- Create: `tools/provider-audit/fixtures/empty-sources.json`
- Modify: provider source files only as needed to expose private behavior through existing methods

**Interfaces:**
- Consumes: existing provider parsing and `loadLinks` behavior.
- Produces: reproducible fixture cases for URI, empty-source, malformed JSON, and placeholder-link handling.

- [ ] **Step 1: Record failing cases**
  - Add fixtures/assertion scripts that prove unsafe `file:`, `data:`, malformed `httpx:`, HTTP downgrade, empty source arrays, and placeholder hosts are not valid playback results.
- [ ] **Step 2: Run the assertions**
  - Run the provider-audit checks and verify they fail against at least one current behavior.
- [ ] **Step 3: Document fixture intent**
  - State which provider and source behavior each fixture represents; do not contact live services from the fixture checks.
- [ ] **Step 4: Commit**
  - `git add tools/provider-audit && git commit -m "test: add provider audit fixtures"`

### Task 2: Harden AlooyTV

**Files:**
- Modify: `AlooyTV/src/main/kotlin/com/example/alooytv/AlooyTV.kt`
- Modify: `AlooyTV/build.gradle.kts` only if version increment is needed

**Interfaces:**
- Consumes: current `fetchCards`, episode parsing, `load`, `loadLinks`, and SubtitleCat fallback.
- Produces: valid watch links for `bt.alooy-tv.xyz`, all valid sources/subtitles, and rejected external/placeholder URLs.

- [ ] **Step 1: Write failing parser/validation assertions**
  - Cover absolute and relative watch links, query parameters where `key` is not first, single/double quotes, placeholder `vid6.0`, and valid `vid*.ujeklsj.site` media URLs.
- [ ] **Step 2: Run the assertions and capture RED**
- [ ] **Step 3: Implement minimal fixes**
  - Keep `mainUrl` on `https://bt.alooy-tv.xyz`.
  - Parse episode URLs with URI/query handling rather than a rigid regex.
  - Reject placeholder and non-HTTPS/non-allowlisted playback URLs before `callback`.
  - Keep every valid source with stable server/quality labels.
  - Match SubtitleCat results using title plus season/episode when available and emit every verified subtitle.
  - Reject untrusted `load`/`loadLinks` inputs before network access.
- [ ] **Step 4: Run focused assertions and module build**
  - `.\gradlew.bat :AlooyTV:make --no-daemon`
- [ ] **Step 5: Commit**
  - `git add AlooyTV && git commit -m "fix: harden AlooyTV sources and episodes"`

### Task 3: Harden NovaHD

**Files:**
- Modify: `NovaHD/src/main/kotlin/com/example/novahd/NovaHD.kt`
- Modify: `NovaHD/build.gradle.kts` only if version increment is needed

**Interfaces:**
- Consumes: `SourcePayload`, source cache, SubtitleCat fallback, and current API headers.
- Produces: retryable empty-source handling, bounded `loadLinks`, validated sources/headers/subtitles, and all returned audio-capable sources.

- [ ] **Step 1: Write failing assertions**
  - Cover empty/missing `sources`, invalid URL schemes, hostile headers, flexible SubtitleCat HTML, and timeout behavior.
- [ ] **Step 2: Run assertions and capture RED**
- [ ] **Step 3: Implement minimal fixes**
  - Make empty/missing source arrays non-cacheable.
  - Wrap the complete source fetch/retry path in the declared global timeout.
  - Validate HTTPS URI/host before emitting links or subtitles.
  - Allow only required safe headers and prevent untrusted overwrite of identity headers.
  - Preserve every valid source and source metadata instead of selecting one.
- [ ] **Step 4: Build**
  - `.\gradlew.bat :NovaHD:make --no-daemon`
- [ ] **Step 5: Commit**
  - `git add NovaHD && git commit -m "fix: harden NovaHD sources and subtitles"`

### Task 4: Harden BingeBang

**Files:**
- Modify: `BingeBang/src/main/kotlin/com/example/bingebang/BingeBang.kt`
- Modify: `BingeBang/build.gradle.kts` only if version increment is needed

**Interfaces:**
- Consumes: search API, season/episode payloads, player source/resolve APIs, and subtitle extraction.
- Produces: typed search results, bounded episode parsing, HTTPS-only validated playback/subtitles, deduplicated multilingual subtitles, and all valid server/audio sources.

- [ ] **Step 1: Write failing assertions**
  - Cover `person` search results, missing episode marker, oversized episode arrays, `http`/`httpx` sources, `ar-SA` subtitles, duplicates, and source audio metadata.
- [ ] **Step 2: Run assertions and capture RED**
- [ ] **Step 3: Implement minimal fixes**
  - Filter search result types to loadable movies/series.
  - Return no episode payload when marker is absent instead of slicing the first JSON object.
  - Bound seasons/episodes and avoid guessed fallback episodes when data is invalid.
  - Parse URLs using URI validation and require HTTPS.
  - Validate source/subtitle hosts and deduplicate subtitles by URL/language.
  - Preserve all valid source tracks and audio metadata returned by the API.
- [ ] **Step 4: Build**
  - `.\gradlew.bat :BingeBang:make --no-daemon`
- [ ] **Step 5: Commit**
  - `git add BingeBang && git commit -m "fix: harden BingeBang search and playback"`

### Task 5: Harden Qesset

**Files:**
- Modify: `Qesset/src/main/kotlin/com/example/qesset/Qesset.kt`
- Modify: `Qesset/build.gradle.kts` only if version increment is needed

**Interfaces:**
- Consumes: article/episode parser, Base64 watch payload, server resolver, and extractor callbacks.
- Produces: correct season grouping, bounded tolerant payload parsing, validated external sources, and explicit behavior while `qesen.net` is under maintenance.

- [ ] **Step 1: Write failing assertions**
  - Cover season numbers in title/URL, URL-encoded Base64, JSON whitespace/property order, unknown server names, unsafe media URLs, and maintenance-page HTML.
- [ ] **Step 2: Run assertions and capture RED**
- [ ] **Step 3: Implement minimal fixes**
  - Derive season from normalized episode metadata/URL/title, defaulting to 1 only when no evidence exists.
  - URL-decode and size-limit payloads before Base64/JSON parsing.
  - Parse JSON structurally and preserve unknown servers for safe generic resolution where possible.
  - Allow only validated HTTPS media links and safe known embed hosts.
  - Keep maintenance detection explicit; do not fabricate links or bypass it.
  - Emit all subtitles/audio metadata provided by extractors without inventing tracks.
- [ ] **Step 4: Build**
  - `.\gradlew.bat :Qesset:make --no-daemon`
- [ ] **Step 5: Commit**
  - `git add Qesset && git commit -m "fix: harden Qesset episodes and sources"`

### Task 6: Harden CineHDLive and catalog ingestion

**Files:**
- Modify: `CineHDLive/src/main/kotlin/com/example/cinehdlive/CineHdLiveProvider.kt`
- Modify: `.github/workflows/cinehd-catalog.yml` if integrity/pinning is implemented
- Modify: `CineHDLive/build.gradle.kts` only if version increment is needed

**Interfaces:**
- Consumes: catalog parser, catalog mirror fallback, channel filters, and stream metadata.
- Produces: bounded catalog ingestion, validated links/posters, preserved stream headers, deduplicated sources, and explicit live-subtitle/audio limitations.

- [ ] **Step 1: Write failing assertions**
  - Cover unsafe stream/logo schemes, malformed URLs, duplicate streams, excessive channels/streams, and required `user_agent`/`referrer`.
- [ ] **Step 2: Run assertions and capture RED**
- [ ] **Step 3: Implement minimal fixes**
  - Enforce channel/stream limits during parsing.
  - Validate HTTPS URLs and host presence before `posterUrl` or `ExtractorLink`.
  - Deduplicate streams and preserve all valid sources up to the documented limit.
  - Pass validated User-Agent/Referer metadata where supported by CloudStream.
  - Add a maintainable integrity check for the mirror or fail closed to the direct source when verification fails.
  - Leave subtitle/audio callbacks empty when the live manifest provides no extractable metadata, and document this behavior.
- [ ] **Step 4: Build**
  - `.\gradlew.bat :CineHDLive:make --no-daemon`
- [ ] **Step 5: Commit**
  - `git add CineHDLive .github/workflows/cinehd-catalog.yml && git commit -m "fix: harden CineHDLive catalog and streams"`

### Task 7: Repository-wide verification and metadata

**Files:**
- Modify: `README.md`
- Generated: `build/plugins.json`
- Generated: module `.cs3` artifacts

**Interfaces:**
- Consumes: completed provider changes and committed module versions.
- Produces: accurate feature/limitation documentation and publishable artifacts.

- [ ] **Step 1: Update README**
  - Correct AlooyTV’s new domain, document all-language subtitles/audio passthrough, and explicitly document Qesset maintenance and live-TV subtitle limitations.
- [ ] **Step 2: Run every module build**
  - `.\gradlew.bat :AlooyTV:make :NovaHD:make :BingeBang:make :Qesset:make :CineHDLive:make --no-daemon`
- [ ] **Step 3: Generate metadata**
  - `.\gradlew.bat makePluginsJson --no-daemon`
- [ ] **Step 4: Run static audit fixtures and live read-only smoke checks**
  - Verify lists, search, details, episode presence, valid source callbacks, subtitle callbacks where available, and rejection of unsafe URLs.
- [ ] **Step 5: Inspect artifacts**
  - Confirm manifest names/versions, file sizes, SHA-256 values, and no unrelated plugin changes.
- [ ] **Step 6: Commit**
  - `git add README.md build && git commit -m "docs: document provider coverage and limitations"`

### Task 8: Publish and post-publish verification

**Files:**
- No source files; publish generated artifacts through the repository workflow.

- [ ] **Step 1: Push the reviewed branch/commit to the configured publication branch**
- [ ] **Step 2: Wait for CI and verify success**
- [ ] **Step 3: Download each published `.cs3` artifact**
- [ ] **Step 4: Compare published size and SHA-256 with local artifacts and `plugins.json`**
- [ ] **Step 5: Report remaining external blockers separately from fixed code issues**

