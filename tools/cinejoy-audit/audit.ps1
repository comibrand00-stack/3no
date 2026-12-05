$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$fixturePath = Join-Path $PSScriptRoot "fixtures/cinejoy-endpoints.txt"
$sourcePath = Join-Path $root "BingeBang/src/main/kotlin/com/example/bingebang/BingeBang.kt"

$source = Get-Content $sourcePath -Raw
if ($source -match "cinejoy\.pk") {
    throw "RED: production BingeBang source already contains Cinejoy"
}
if (-not (Test-Path $fixturePath)) {
    throw "RED: Cinejoy endpoint fixture is missing"
}

$fixture = Get-Content $fixturePath -Raw
$requiredSections = @(
    "[routes]",
    "[catalogue]",
    "[search]",
    "[detail]",
    "[episodes]",
    "[playback]"
)
foreach ($section in $requiredSections) {
    if ($fixture -notmatch [regex]::Escape($section)) {
        throw "Fixture is missing section $section"
    }
}
if ($fixture -match "api_key=|Authorization:|Bearer |\.m3u8|\.mp4") {
    throw "Fixture contains a credential or live playback secret"
}

"PASS: Cinejoy endpoint fixture structure"
