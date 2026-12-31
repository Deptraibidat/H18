<#
.SYNOPSIS
  Creates or updates the local, git-ignored App Lock config (keys/applock.properties).
  NEVER commit keys/applock.properties or share your passphrase in chat/Git.
#>
param(
    [string]$Passphrase,
    [int]$Iterations = 210000,
    [string]$ExpectedCertSha256 = "9a15cde1afc728e823e87344c91cf557aa905328f02e2c0567cf1fea5c9b93b7"
)

$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrWhiteSpace($Passphrase)) {
    $sec = Read-Host -Prompt "Enter new GameLauncher passphrase (min 6 chars)" -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec)
    try {
        $Passphrase = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    }
}

if ($Passphrase.Length -lt 6) {
    throw "Passphrase must be at least 6 characters."
}

$saltBytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($saltBytes)
$saltHex = ($saltBytes | ForEach-Object { $_.ToString("x2") }) -join ""

$keysDir = 'D:\WineAndroid\keys'
New-Item -ItemType Directory -Force -Path $keysDir | Out-Null
$outPath = Join-Path $keysDir 'applock.properties'

$content = @(
    "# Local-only GameLauncher App Lock configuration (DO NOT COMMIT OR SHARE)"
    "passphrase=$Passphrase"
    "saltHex=$saltHex"
    "iterations=$Iterations"
    "expectedCertSha256=$($ExpectedCertSha256.ToLowerInvariant().Replace(':',''))"
) -join "`n"

[System.IO.File]::WriteAllText($outPath, $content + "`n", (New-Object System.Text.UTF8Encoding($false)))
Write-Host "Updated $outPath with a fresh 32-byte salt ($Iterations PBKDF2-HMAC-SHA256 iterations)."
Write-Host "Rebuild GameLauncher to embed the new PBKDF2 hash."
