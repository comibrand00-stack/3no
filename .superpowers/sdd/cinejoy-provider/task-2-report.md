# Task 2 report — Cinejoy provider

## Status

Implemented the BingeBang module replacement as the `Cinejoy` provider:

- Provider metadata is `Cinejoy`, URL `https://cinejoy.pk`, version `1`.
- Search, movie/TV details, season and episode parsing use only the TMDB and Wing
  endpoints documented by the Task 1 fixture.
- Movie/TV identity and URL handling are bounded and HTTPS-validated.
- `loadLinks` safely returns `false`: Task 1 explicitly does not document a
  resolver, stream, subtitle, or audio endpoint, so no playback URL was invented.
- Added the focused PowerShell parser/domain/unsafe-link contract test.

## Tests

- RED: `provider-tests.ps1` failed before the provider conversion because the
  Cinejoy provider contract was absent.
- GREEN: `powershell -NoProfile -ExecutionPolicy Bypass -File tools/cinejoy-audit/provider-tests.ps1`
- GREEN: `.\gradlew.bat :BingeBang:make --no-daemon`
- `git diff --check` completed without whitespace errors.

## Commit

Commit hash: `38703a939b649cb5a7e6c5c9804c8415c8bfd0e9`

## Concerns / blockers

- Playback remains intentionally unavailable until a documented read-only Cinejoy
  resolver/stream response is captured. The generated provider builds successfully
  but returns no links by design.
- The Gradle build reports existing Kotlin daemon connection fallback and R8
  metadata warnings, but finishes successfully.

