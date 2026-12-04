$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)

$required = @{
    "AlooyTV/src/main/kotlin/com/example/alooytv/AlooyTV.kt" = @("isSafeHttpUrl", "isTrustedPageUrl", "if (!isTrustedPageUrl(pageUrl))")
    "NovaHD/src/main/kotlin/com/example/novahd/NovaHD.kt" = @("isSafeHttpUrl", "SOURCES_MAX_BLOCK_MS", "list == null || list.length() == 0")
    "BingeBang/src/main/kotlin/com/example/bingebang/BingeBang.kt" = @("isSafeHttpUrl", "MAX_EPISODES", "coerceAtMost(MAX_EPISODES)")
    "Qesset/src/main/kotlin/com/example/qesset/Qesset.kt" = @("isSafeHttpUrl", "MAX_PAYLOAD_CHARS", "isTrustedEmbedUrl")
    "CineHDLive/src/main/kotlin/com/example/cinehdlive/CineHdLiveProvider.kt" = @("isSafeHttpUrl", "MAX_STREAMS", "foundLink", "userAgent")
}

foreach ($entry in $required.GetEnumerator()) {
    $path = Join-Path $root $entry.Key
    $text = Get-Content $path -Raw
    foreach ($token in $entry.Value) {
        if ($text -notmatch [regex]::Escape($token)) {
            throw "RED: $($entry.Key) is missing required audit guard '$token'"
        }
    }
}

$fixtures = Get-Content (Join-Path $PSScriptRoot "fixtures/unsafe-links.txt")
if ($fixtures.Count -ne 5) { throw "Expected five unsafe-link fixtures" }
if ((Get-Content (Join-Path $PSScriptRoot "fixtures/empty-sources.json") -Raw) -notmatch '"sources"\s*:\s*\[\s*\]') {
    throw "Empty sources fixture is invalid"
}
"PASS: provider audit guard structure and fixtures"
