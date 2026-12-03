<#
.SYNOPSIS
  Incrementa a versão (SemVer) em version.properties.

.EXAMPLE
  ./scripts/bump-version.ps1 patch   # 1.0.0 -> 1.0.1
  ./scripts/bump-version.ps1 minor   # 1.0.1 -> 1.1.0
  ./scripts/bump-version.ps1 major   # 1.1.0 -> 2.0.0
  ./scripts/bump-version.ps1 -Set 1.4.2
#>
param(
    [ValidateSet('major', 'minor', 'patch')][string]$Part = 'patch',
    [string]$Set
)

$ErrorActionPreference = 'Stop'
$file = Join-Path (Split-Path -Parent $PSScriptRoot) 'version.properties'
$text = Get-Content -Raw $file
$current = [regex]::Match($text, '(?m)^versionName=(\d+)\.(\d+)\.(\d+)')
if (-not $current.Success) { throw 'versionName inválido em version.properties' }

if ($Set) {
    if ($Set -notmatch '^(\d+)\.(\d+)\.(\d+)$') { throw 'Use o formato MAJOR.MINOR.PATCH' }
    $major, $minor, $patch = [int]$Matches[1], [int]$Matches[2], [int]$Matches[3]
} else {
    $major, $minor, $patch = [int]$current.Groups[1].Value, [int]$current.Groups[2].Value, [int]$current.Groups[3].Value
    switch ($Part) {
        'major' { $major++; $minor = 0; $patch = 0 }
        'minor' { $minor++; $patch = 0 }
        'patch' { $patch++ }
    }
}

if ($minor -gt 99 -or $patch -gt 99) { throw 'MINOR e PATCH vão até 99 (versionCode = MAJOR*10000 + MINOR*100 + PATCH)' }
$name = "$major.$minor.$patch"
$code = $major * 10000 + $minor * 100 + $patch

$text = $text -replace '(?m)^versionName=.*$', "versionName=$name"
$text = $text -replace '(?m)^versionCode=.*$', "versionCode=$code"
Set-Content -NoNewline -Encoding utf8 $file $text
Write-Host "Versão: $name (code $code)" -ForegroundColor Green
Write-Host 'Lembre-se: CHANGELOG.md, ui/Changelog.kt e os string-arrays changelog_* (values/ e values-en/).'
