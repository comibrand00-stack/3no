# Cinejoy endpoint audit

This directory pins the read-only discovery from `https://cinejoy.pk` and its
published SvelteKit assets. The fixture is intentionally sanitized: it contains
routes, endpoint templates, response keys, and bounded example shapes, but no
credentials, API keys, cookies, or playable stream URLs.

Run the offline RED→GREEN check:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\cinejoy-audit\audit.ps1
```

The live site is a client-rendered SPA. Catalogue/search/detail metadata is
primarily obtained from TMDB, while Cinejoy-specific list/insight metadata is
served by Wing endpoints. Playback, subtitle, and alternate-audio requests
were not confirmed by the bounded read-only capture and must not be invented by
the provider implementation.

The check is source-independent so it remains green after the provider is
renamed to Cinejoy. The RED phase is represented by the missing-fixture failure
recorded in the task report; GREEN validates endpoint lines, JSON key content,
and the minimal JSON/HTML fixtures.
