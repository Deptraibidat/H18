<#
.SYNOPSIS
  Creates, updates, disables, or re-enables the local, git-ignored App Lock config (keys/applock.properties).
  Disabling the password prompt keeps R8 obfuscation and JNI anti-tamper checks active.
  NEVER commit keys/applock.properties or share your passphrase in chat/Git.
#>
param(
    [string]$Passphrase,
    [int]$Iterations = 210000,
    [string]$ExpectedCertSha256 = "9a15cde1afc728e823e87344c91cf557aa905328f02e2c0567cf1fea5c9b93b7",
    [switch]$Disable,
    [switch]$Enable
)

$ErrorActionPreference = 'Stop'

if ($Disable -and $Enable) {
    throw "Specify either -Disable or -Enable, not both."
}

$keysDir = 'D:\WineAndroid\keys'
New-Item -ItemType Directory -Force -Path $keysDir | Out-Null
$outPath = Join-Path $keysDir 'applock.properties'

if ($Disable -or $Enable) {
    if (-not (Test-Path $outPath)) {
        throw "Missing $outPath. Run without -Disable/-Enable first to create it."
    }
    $targetValue = if ($Disable) { "false" } else { "true" }
    $lines = Get-Content -Path $outPath -Encoding UTF8
    $found = $false
    $updated = foreach ($line in $lines) {
        if ($line -match '^\s*enabled\s*=') {
            $found = $true
            "enabled=$targetValue"
        } else {
            $line
        }
    }
    if (-not $found) {
        $result = @()
        $inserted = $false
        foreach ($line in $updated) {
            $result += $line
            if (-not $inserted -and $line -match '^#') {
                $result += "enabled=$targetValue"
                $inserted = $true
            }
        }
        if (-not $inserted) { $result = @("enabled=$targetValue") + $result }
        $updated = $result
    }
    [System.IO.File]::WriteAllText($outPath, ($updated -join "`n") + "`n", (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "Set enabled=$targetValue in $outPath (existing passphrase preserved; R8 & JNI anti-tamper remain active)."
    Write-Host "Rebuild GameLauncher to apply."
    exit 0
}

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

$content = @(
    "# Local-only GameLauncher App Lock configuration (DO NOT COMMIT OR SHARE)"
    "enabled=true"
    "passphrase=$Passphrase"
    "saltHex=$saltHex"
    "iterations=$Iterations"
    "expectedCertSha256=$($ExpectedCertSha256.ToLowerInvariant().Replace(':',''))"
) -join "`n"

[System.IO.File]::WriteAllText($outPath, $content + "`n", (New-Object System.Text.UTF8Encoding($false)))
Write-Host "Updated $outPath with enabled=true and a fresh 32-byte salt ($Iterations PBKDF2-HMAC-SHA256 iterations)."
Write-Host "Rebuild GameLauncher to embed the new PBKDF2 hash."
