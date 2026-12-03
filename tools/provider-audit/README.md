# Provider audit checks

These checks are offline, source-level regression checks. They do not send
requests to provider websites. They verify that each provider contains the
validation and bounded parsing guards required by the audit plan.

Run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\provider-audit\audit.ps1
```
