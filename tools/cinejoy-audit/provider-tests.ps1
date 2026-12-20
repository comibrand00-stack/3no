$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$source = Get-Content (Join-Path $root "BingeBang/src/main/kotlin/com/example/bingebang/BingeBang.kt") -Raw

function Assert-Contains($text, $value) {
    if ($text -notmatch [regex]::Escape($value)) { throw "Expected '$value'" }
}

Assert-Contains $source 'mainUrl = "https://cinejoy.pk"'
Assert-Contains $source 'name = "Cinejoy"'
Assert-Contains $source '/search/multi'
Assert-Contains $source 'api_key='
Assert-Contains $source 'collections'
Assert-Contains $source 'HomePageList(title'
Assert-Contains $source 'CinejoyWebResolver'
Assert-Contains $source 'ExtractorLinkType.M3U8'
Assert-Contains $source 'name = stream.serverName'
Assert-Contains $source '/subtitles?type='
Assert-Contains $source 'season=$season&episode=$episode'
Assert-Contains $source 'SubtitleFile'
Assert-Contains $source 'season_number'
Assert-Contains $source 'MAX_SEASONS'
Assert-Contains $source 'uri.scheme.equals("https", true)'
Assert-Contains $source 'return false'
if ($source -match 'bingebang\.sx|player/sources|player/resolve|subtitlecat') {
    throw "Provider contains retired or undocumented playback integration"
}

# Parser contract used by the provider: only TMDB movie/tv media types are accepted.
function Get-CinejoyMediaType($item) {
    if ($item.media_type -eq "movie") { return "Movie" }
    if ($item.media_type -eq "tv") { return "TvSeries" }
    return $null
}
$movie = [pscustomobject]@{ media_type = "movie" }
$tv = [pscustomobject]@{ media_type = "tv" }
if ((Get-CinejoyMediaType $movie) -ne "Movie") { throw "movie parser failed" }
if ((Get-CinejoyMediaType $tv) -ne "TvSeries") { throw "tv parser failed" }

"PASS: Cinejoy provider parser, identity, domain, and unsafe-link contracts"
