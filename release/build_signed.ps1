$ErrorActionPreference = 'Stop'
$projectDir = Split-Path -Parent $PSScriptRoot
$keyDir = Join-Path $env:USERPROFILE '.android'
$keyPath = Join-Path $keyDir 'ShiftLimit-upload.jks'
$encryptedPasswordPath = Join-Path $keyDir 'ShiftLimit-upload-password.dpapi'
$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Java\jdk-21.0.12' }
$keytool = Join-Path $javaHome 'bin\keytool.exe'
$jarsigner = Join-Path $javaHome 'bin\jarsigner.exe'

if (-not (Test-Path -LiteralPath $keyPath)) {
    New-Item -ItemType Directory -Path $keyDir -Force | Out-Null
    $bytes = [Security.Cryptography.RandomNumberGenerator]::GetBytes(32)
    $password = [Convert]::ToHexString($bytes)
    $password | ConvertTo-SecureString -AsPlainText -Force |
        ConvertFrom-SecureString | Set-Content -LiteralPath $encryptedPasswordPath
    $env:SHIFTLIMIT_UPLOAD_PASSWORD = $password
    & $keytool -genkeypair -alias shiftlimit-upload -keyalg RSA -keysize 4096 -validity 10000 `
        -keystore $keyPath -storetype PKCS12 -storepass:env SHIFTLIMIT_UPLOAD_PASSWORD `
        -keypass:env SHIFTLIMIT_UPLOAD_PASSWORD -dname 'CN=ShiftLimit, O=ShiftLimit, C=FR'
    if ($LASTEXITCODE -ne 0) { throw 'Création de la clé de téléversement impossible.' }
} else {
    if (-not (Test-Path -LiteralPath $encryptedPasswordPath)) { throw 'Mot de passe chiffré introuvable.' }
    $secure = Get-Content -LiteralPath $encryptedPasswordPath | ConvertTo-SecureString
    $env:SHIFTLIMIT_UPLOAD_PASSWORD = [System.Net.NetworkCredential]::new('', $secure).Password
}

try {
    Push-Location $projectDir
    & (Join-Path $projectDir 'gradlew.bat') :app:bundleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'La compilation de publication a échoué.' }
    $unsigned = Join-Path $projectDir 'app\build\outputs\bundle\release\app-release.aab'
    $signed = Join-Path $projectDir 'app\build\outputs\bundle\release\ShiftLimit-release-signed.aab'
    & $jarsigner -keystore $keyPath -storepass:env SHIFTLIMIT_UPLOAD_PASSWORD `
        -keypass:env SHIFTLIMIT_UPLOAD_PASSWORD -signedjar $signed $unsigned shiftlimit-upload
    if ($LASTEXITCODE -ne 0) { throw 'La signature du bundle a échoué.' }
    & $jarsigner -verify $signed
    if ($LASTEXITCODE -ne 0) { throw 'La vérification de signature a échoué.' }
    Write-Output "Bundle signé : $signed"
} finally {
    Pop-Location
    Remove-Item Env:\SHIFTLIMIT_UPLOAD_PASSWORD -ErrorAction SilentlyContinue
}
