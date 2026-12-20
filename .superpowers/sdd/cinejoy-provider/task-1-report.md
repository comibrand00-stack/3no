# Cinejoy Task 1 report

## Confirmed

Read-only inspection of `https://cinejoy.pk/`, its SvelteKit route map, published
JavaScript, and bounded Chromium captures confirmed:

- Routes: `/`, `/movies`, `/series`, `/search/{query}`, `/movie/{tmdb_id}`,
  `/series/{tmdb_id}`, `/watch/movie/{tmdb_id}`, and
  `/watch/tv/{tmdb_id}/{season}/{episode}`.
- Catalogue/search metadata: TMDB trending, top-rated, discover, and
  `search/multi` endpoints. Card/search objects use `id`, `media_type`,
  `title`/`name`, poster/backdrop paths, overview, dates, and vote average.
- Detail metadata: TMDB movie/TV detail endpoints with the observed
  `append_to_response` sets; TV details expose seasons. Cinejoy-specific
  metadata requests were observed at `api2.wing.st/info` and trailer metadata
  at `trailers.wing.st/trailer`.
- Featured lists: `lists2.wing.st/joy` and
  `lists2.wing.st/joy/{slug}?limit=25`.
- TV episode shape is sourced from TMDB season details and is keyed by
  `tmdb_id + season_number + episode_number`.

The exact sanitized endpoint/key fixture is
`tools/cinejoy-audit/fixtures/cinejoy-endpoints.txt`.
Parsing seeds are available in `tools/cinejoy-audit/fixtures/` as
`catalogue.json`, `search.json`, `detail.json`, `episodes.json`, and
`detail.html`.

## Not verified

The bounded read-only watch-page capture did not expose a playback request or
response. Stream URL, subtitle, and alternate-audio field names therefore
remain unknown. The fixture explicitly records this gap; no resolver endpoint
or playable URL was invented. The browser capture also had event-budget
omissions, so it is not evidence that such endpoints do not exist.

Evidence references from the investigation:

- Homepage capture: `ev_11ef9641f584ab5c485b4bcdd98a2b2a7cbae31d6eb2d44dce47268bc46921b0`
- Search capture: `ev_7195b5e648496ae71bbbdca1de6f5c950009959fe9428418b03c4b0f30bb40e8`
- Detail capture: `ev_e1b0b22c49279b7fa80de0408d98ec95f6c8207554429ac3e89d5a9d823408ea`
- Watch capture: `ev_f321f3007ce3594abc34f7ee15a540f1cf6135bfb0e576ab72a9008d674c9131`

## Tests

- RED: after adding content assertions, `audit.ps1` failed with
  `RED: JSON fixture detail.json is missing`.
- GREEN: `audit.ps1` passed with
  `PASS: Cinejoy endpoint content and parsing fixtures`.
- The audit no longer checks the production source for absence of
  `cinejoy.pk`; it is safe to rerun after the provider migration.

## Commit

Commit hash: 4f21cb9 (review-fix commit recorded before the report metadata amend).
