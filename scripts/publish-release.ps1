<#
.SYNOPSIS
  Publica o APK de dist/ como GitHub Release (tag vX.Y.Z) usando o GitHub CLI.

.DESCRIPTION
  Use depois de scripts/build-release.ps1. As notas da release saem da seção
  correspondente do CHANGELOG.md.
#>
param([switch]$Draft)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$props = ConvertFrom-StringData (Get-Content -Raw 'version.properties' | ForEach-Object { $_ -replace '(?m)^#.*$', '' })
$version = $props.versionName
$tag = "v$version"
$apk = "dist/Instatheft-v$version.apk"
if (-not (Test-Path $apk)) { throw "$apk não existe. Rode scripts/build-release.ps1 primeiro." }

# Extrai a seção "## [x.y.z]" do CHANGELOG.md
$changelog = Get-Content -Raw 'CHANGELOG.md'
$section = [regex]::Match($changelog, "(?ms)^## \[$([regex]::Escape($version))\].*?(?=^## \[|\z)").Value.Trim()
if (-not $section) { throw "Seção [$version] não encontrada no CHANGELOG.md" }
$hash = (Get-Content "$apk.sha256").Split(' ')[0]
$notes = @"
$section

---
**Download:** ``Instatheft-v$version.apk`` (Android 8.0+)
**SHA-256:** ``$hash``
"@
$notesFile = New-TemporaryFile
Set-Content -Encoding utf8 $notesFile $notes

$ghArgs = @('release', 'create', $tag, $apk, "$apk.sha256", '--title', "Instatheft $tag", '--notes-file', $notesFile.FullName)
if ($Draft) { $ghArgs += '--draft' }
gh @ghArgs
if ($LASTEXITCODE -ne 0) { throw 'gh release create falhou' }
Remove-Item $notesFile
