$ErrorActionPreference = 'Stop'
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$gcc = 'C:\Users\Hieu\tools\w64devkit\bin\gcc.exe'
$objdump = 'C:\Users\Hieu\tools\w64devkit\bin\objdump.exe'
if (-not (Test-Path $gcc)) {
    $cmd = Get-Command gcc.exe -ErrorAction SilentlyContinue
    if ($cmd) { $gcc = $cmd.Source } else { throw "gcc.exe not found. Install w64devkit to C:\Users\Hieu\tools\w64devkit." }
}
if (-not (Test-Path $objdump)) {
    $cmd = Get-Command objdump.exe -ErrorAction SilentlyContinue
    if ($cmd) { $objdump = $cmd.Source }
}

$outDir = Join-Path $scriptDir '..\..\app\src\main\assets\unity_fixes'
if (-not (Test-Path $outDir)) {
    New-Item -ItemType Directory -Path $outDir -Force | Out-Null
}
$outDll = Join-Path $outDir 'h18_ptrshim_x64.dll'

Push-Location $scriptDir
try {
    & $gcc -O2 -s -shared -Wall -Wextra -static-libgcc -o $outDll h18_ptrshim.c version.def -lkernel32 -luser32 -lgdi32
    if ($LASTEXITCODE -ne 0) { throw "gcc failed with exit code $LASTEXITCODE" }
} finally {
    Pop-Location
}

Write-Output "Built: $outDll ($((Get-Item $outDll).Length) bytes)"
if (Test-Path $objdump) {
    Write-Output "--- PE FORMAT & IMPORTED DLLS ---"
    & $objdump -p $outDll | Select-String -Pattern 'file format|DLL Name:'
    Write-Output "--- EXPORTED SYMBOLS ---"
    & $objdump -p $outDll | Select-String -Pattern '^\s+\[\s*\d+\]\s+'
}
$bytes = [System.IO.File]::ReadAllBytes($outDll)
$ascii = [System.Text.Encoding]::ASCII.GetString($bytes)
Write-Output "MARKER_PRESENT=$($ascii.Contains('H18_PTRSHIM_MARKER_V1'))"
