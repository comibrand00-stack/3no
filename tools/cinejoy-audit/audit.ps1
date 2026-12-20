$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$fixturePath = Join-Path $PSScriptRoot "fixtures/cinejoy-endpoints.txt"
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

$requiredContent = @(
    "tmdb_trending_movie=GET https://api.themoviedb.org/3/trending/movie/day",
    "tmdb_multi_search=GET https://api.themoviedb.org/3/search/multi",
    "tmdb_movie_detail=GET https://api.themoviedb.org/3/movie/{tmdb_id}",
    "tmdb_tv_episode=GET https://api.themoviedb.org/3/tv/{tmdb_id}/season/{season}",
    "wing_movie_info=GET https://api2.wing.st/info?type=movie&tmdb={tmdb_id}",
    "tmdb_card_keys=id,media_type,title,name,overview,poster_path,backdrop_path,release_date,first_air_date,vote_average",
    "tmdb_episode_response_keys=_id,id,name,overview,air_date,episode_number,season_number,runtime,still_path,vote_average",
    "stream_url_keys=result.url;serverName;sourceType",
    "subtitle_keys=url,language,type,display",
    "audio_track_keys=hls-audio-renditions-not-separately-addressable"
)
foreach ($value in $requiredContent) {
    if ($fixture -notmatch [regex]::Escape($value)) {
        throw "Fixture is missing required discovery content '$value'"
    }
}

$jsonFixtures = @{
    "catalogue.json" = @("page", "results", "id", "media_type")
    "search.json" = @("page", "results", "id", "media_type", "title", "name")
    "detail.json" = @("id", "title", "overview", "genres", "seasons")
    "episodes.json" = @("id", "episodes", "episode_number", "season_number")
}
foreach ($entry in $jsonFixtures.GetEnumerator()) {
    $path = Join-Path $PSScriptRoot "fixtures/$($entry.Key)"
    if (-not (Test-Path $path)) { throw "RED: JSON fixture $($entry.Key) is missing" }
    try { $json = Get-Content $path -Raw | ConvertFrom-Json } catch { throw "Invalid JSON fixture $($entry.Key)" }
    $text = Get-Content $path -Raw
    foreach ($key in $entry.Value) {
        if ($text -notmatch ('"' + [regex]::Escape($key) + '"\s*:')) {
            throw "JSON fixture $($entry.Key) is missing key '$key'"
        }
    }
}

$htmlPath = Join-Path $PSScriptRoot "fixtures/detail.html"
if (-not (Test-Path $htmlPath)) { throw "RED: HTML detail fixture is missing" }
$html = Get-Content $htmlPath -Raw
foreach ($marker in @("data-cinejoy-detail", "data-tmdb-id", "data-media-type")) {
    if ($html -notmatch [regex]::Escape($marker)) { throw "HTML fixture is missing marker '$marker'" }
}

"PASS: Cinejoy endpoint content and parsing fixtures"
