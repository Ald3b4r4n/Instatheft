<#
.SYNOPSIS
  Gera o APK de release assinado do Instatheft, só pelo terminal (sem Android Studio, sem emulador).

.DESCRIPTION
  1. Roda os testes unitários.
  2. Executa :app:assembleRelease (R8 + shrink de recursos).
  3. Copia para dist/ um APK por arquitetura (Instatheft-v<versão>-<abi>.apk) e o
     universal (Instatheft-v<versão>.apk), cada um com o SHA-256 ao lado.

  Requer JDK 17+, Android SDK (ANDROID_HOME) e keystore.properties na raiz.
#>
param(
    [switch]$SkipTests
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not (Test-Path 'keystore.properties') -and -not $env:INSTATHEFT_STORE_FILE) {
    throw 'keystore.properties não encontrado: o APK de release precisa ser assinado.'
}

$props = ConvertFrom-StringData (Get-Content -Raw 'version.properties' | ForEach-Object { $_ -replace '(?m)^#.*$', '' })
$version = $props.versionName
Write-Host "==> Instatheft v$version (code $($props.versionCode))" -ForegroundColor Magenta

$tasks = @(':app:assembleRelease')
if (-not $SkipTests) { $tasks = @(':app:testDebugUnitTest') + $tasks }

& .\gradlew.bat @tasks --console=plain
if ($LASTEXITCODE -ne 0) { throw "Gradle falhou ($LASTEXITCODE)" }

New-Item -ItemType Directory -Force dist | Out-Null
$variants = [ordered]@{ 'universal' = ''; 'arm64-v8a' = '-arm64-v8a'; 'armeabi-v7a' = '-armeabi-v7a'; 'x86_64' = '-x86_64' }
foreach ($variant in $variants.Keys) {
    $apk = Get-ChildItem "app/build/outputs/apk/release/*-$variant-release*.apk" | Select-Object -First 1
    if (-not $apk) { throw "APK de release ($variant) não encontrado." }
    if ($apk.Name -like '*unsigned*') { throw "APK $variant saiu sem assinatura." }
    $name = "Instatheft-v$version$($variants[$variant]).apk"
    $out = "dist/$name"
    Copy-Item $apk.FullName $out -Force
    $hash = (Get-FileHash $out -Algorithm SHA256).Hash.ToLower()
    "$hash  $name" | Set-Content -Encoding ascii "$out.sha256"
    $sizeMb = [math]::Round((Get-Item $out).Length / 1MB, 2)
    Write-Host "==> $out ($sizeMb MB)" -ForegroundColor Green
    Write-Host "    SHA-256: $hash"
}
