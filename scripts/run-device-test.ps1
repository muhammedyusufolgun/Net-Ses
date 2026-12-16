# Run with Android platform-tools (adb) and a connected, USB-debugging-enabled test phone.
# This script NEVER uninstalls apps or clears data.
param(
 [Parameter(Mandatory=$true)][string]$DebugApk,
 [Parameter(Mandatory=$true)][string]$TestApk
)
$ErrorActionPreference='Stop'
Get-Command adb -ErrorAction Stop | Out-Null
if (!(Test-Path -LiteralPath $DebugApk) -or !(Test-Path -LiteralPath $TestApk)){throw 'APK dosyaları bulunamadı.'}
& adb devices
& adb shell getprop ro.build.version.sdk
if ($LASTEXITCODE -ne 0){throw 'Telefon bağlı değil.'}
Write-Host 'Uyarı: Bu test geliştirme imzalı APK ile çalışır. İmza farklıysa mevcut uygulamayı kaldırmayın.'
& adb install -r $DebugApk
if ($LASTEXITCODE -ne 0){throw 'Kurulum başarısız. İmza uyuşmuyorsa mevcut kayıtlarınızı silmeyin.'}
& adb install -r $TestApk
if ($LASTEXITCODE -ne 0){throw 'Test APK yüklenemedi.'}
$result = & adb shell am instrument -w -r com.olgun.netses.test/androidx.test.runner.AndroidJUnitRunner
$result | Write-Output
if ($LASTEXITCODE -ne 0 -or (($result -join "`n") -notmatch 'OK \(\d+ tests?\)')){throw 'Cihaz testi geçmedi.'}
