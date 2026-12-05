<#
.SYNOPSIS
  Publica o APK de dist/ como GitHub Release (tag vX.Y.Z) usando o GitHub CLI.

.DESCRIPTION
  Use depois de scripts/build-release.ps1. As notas da release saem da seção
  correspondente do CHANGELOG.md.
#>
param(
    [switch]$Draft
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$props = ConvertFrom-StringData (Get-Content -Raw 'version.properties' | ForEach-Object { $_ -replace '(?m)^#.*$', '' })
$version = $props.versionName
$tag = "v$version"

# O primeiro APK enviado é o arm64-v8a: versões até a 1.10.1 baixam o primeiro .apk da release,
# e quase todo celular atual é arm64. Da 1.10.2 em diante o app escolhe pela arquitetura.
$abis = @('arm64-v8a', 'armeabi-v7a', 'x86_64')
$apks = @($abis | ForEach-Object { "dist/Instatheft-v$version-$_.apk" }) + "dist/Instatheft-v$version.apk"
foreach ($apk in $apks) {
    foreach ($asset in @($apk, "$apk.sha256")) {
        if (-not (Test-Path -LiteralPath $asset -PathType Leaf)) { throw "$asset não existe. Rode scripts/build-release.ps1 primeiro." }
    }
}

# Extrai a seção "## [x.y.z]" do CHANGELOG.md
$changelog = Get-Content -Raw 'CHANGELOG.md'
$section = [regex]::Match($changelog, "(?ms)^## \[$([regex]::Escape($version))\].*?(?=^## \[|\z)").Value.Trim()
if (-not $section) { throw "Seção [$version] não encontrada no CHANGELOG.md" }

$lines = foreach ($apk in $apks) {
    $name = Split-Path -Leaf $apk
    $hash = (Get-Content "$apk.sha256").Split(' ')[0]
    $mb = [math]::Round((Get-Item $apk).Length / 1MB, 0)
    "| ``$name`` | $mb MB | ``$hash`` |"
}
$notes = @"
$section

---
**Qual baixar (Android 8.0+):** a maioria dos celulares usa o **arm64-v8a**. O **armeabi-v7a** é para celulares antigos de 32 bits, e o **x86_64**, para emuladores e alguns Chromebooks. O APK sem sufixo é universal: serve em qualquer aparelho, mas é bem maior. A atualização pelo próprio app escolhe o arquivo certo sozinha.

| Arquivo | Tamanho | SHA-256 |
|---|---|---|
$($lines -join "`n")
"@
$notesFile = New-TemporaryFile
Set-Content -Encoding utf8 $notesFile $notes

$ghArgs = @('release', 'create', $tag, $apks[0], "$($apks[0]).sha256", '--title', "Instatheft $tag", '--notes-file', $notesFile.FullName)
if ($Draft) { $ghArgs += '--draft' }
gh @ghArgs
if ($LASTEXITCODE -ne 0) { throw 'gh release create falhou' }
Remove-Item $notesFile
foreach ($apk in $apks | Select-Object -Skip 1) {
    gh release upload $tag $apk "$apk.sha256"
    if ($LASTEXITCODE -ne 0) { throw "O envio de $apk falhou" }
}
