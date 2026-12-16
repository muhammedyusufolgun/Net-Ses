# Run in PowerShell on your own trusted Windows PC, not on a CI runner.
# Requires Java keytool and authenticated GitHub CLI (gh auth login).
param([switch]$StartBuild)
$ErrorActionPreference = 'Stop'
$repo = 'muhammedyusufolgun/Net-Ses'
$alias = 'net-ses'
$dir = Join-Path $env:USERPROFILE 'Net-Ses-signing'
$path = Join-Path $dir 'Net-Ses-release.p12'
Get-Command keytool, gh -ErrorAction Stop | Out-Null
& gh auth status
if ($LASTEXITCODE -ne 0) { throw 'GitHub CLI: gh auth login ile oturum açın.' }
$existing = & gh secret list --repo $repo --json name --jq '.[].name'
if ($LASTEXITCODE -ne 0) { throw 'Depo gizli değerleri okunamadı. Yönetim yetkisini kontrol edin.' }
if ($existing -match '^NETSES_(KEYSTORE_B64|KEYSTORE_PASSWORD|KEY_ALIAS|KEY_PASSWORD)$') {
    throw 'İmzalama gizli değerleri zaten var. Önce mevcut anahtarı doğrulayın; otomatik üzerine yazma engellendi.'
}
New-Item -ItemType Directory -Path $dir -Force | Out-Null
if (-not (Test-Path -LiteralPath $path)) {
  Write-Host 'Anahtarı kendi bilgisayarınızda oluşturun. Güçlü bir parola seçin ve güvenli yedekleyin.'
  & keytool -genkeypair -keystore $path -storetype PKCS12 -alias $alias -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Net Ses, O=Net Ses, C=TR'
  if ($LASTEXITCODE -ne 0) { throw 'Anahtar oluşturulamadı.' }
} else { Write-Host 'Mevcut yerel anahtar kullanılacak; üzerine yazılmayacak.' }
$secure = Read-Host 'PKCS12 anahtar parolası (gizli)' -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
  $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
  if ($password.Length -lt 16) { throw 'En az 16 karakterli güçlü bir parola kullanın. Önce anahtar parolasını güvenli biçimde değiştirin.' }
  $env:NETSES_LOCAL_PASS = $password
  & keytool -list -v -keystore $path -storetype PKCS12 -alias $alias -storepass:env NETSES_LOCAL_PASS
  if ($LASTEXITCODE -ne 0) { throw 'Anahtar ya da parola doğrulanamadı.' }
  if ((Read-Host 'Bu sertifika parmak izini sakladınız ve anahtarı yedeklediniz mi? (EVET)') -cne 'EVET') { throw 'İşlem durduruldu.' }
  function Set-RepoSecret([string]$name,[string]$value) {
    $p = New-Object System.Diagnostics.ProcessStartInfo
    $p.FileName = (Get-Command gh).Source
    $p.Arguments = "secret set $name --repo $repo"
    $p.UseShellExecute = $false
    $p.RedirectStandardInput = $true
    $proc = [System.Diagnostics.Process]::Start($p)
    try {
      $proc.StandardInput.Write($value)
      $proc.StandardInput.Close()
      $proc.WaitForExit()
      if ($proc.ExitCode -ne 0) { throw "Gizli değer tanımlanamadı: $name" }
    } finally { $proc.Dispose() }
  }
  # Passwords are not passed as process arguments or printed.
  Set-RepoSecret 'NETSES_KEYSTORE_PASSWORD' $password
  Set-RepoSecret 'NETSES_KEY_ALIAS' $alias
  Set-RepoSecret 'NETSES_KEY_PASSWORD' $password
  Set-RepoSecret 'NETSES_KEYSTORE_B64' ([Convert]::ToBase64String([IO.File]::ReadAllBytes($path)))
  Write-Host 'Dört GitHub Actions secret tanımlandı. Anahtarı ve parolayı çevrimdışı güvenli biçimde yedekleyin.'
  if ($StartBuild) {
    & gh workflow run build.yml --repo $repo --ref main -f require_release=true
    if ($LASTEXITCODE -ne 0) { throw 'Derleme tetiklenemedi.' }
  }
} finally {
  Remove-Item Env:NETSES_LOCAL_PASS -ErrorAction SilentlyContinue
  [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
  $password = $null
  $secure.Dispose()
}
