<#
.SYNOPSIS
  Lightweight local LAN HTTP Debug Log Server (no Administrator privileges required).
  Receives diagnostic bundles from GameLauncher over private Wi-Fi and writes them to
  D:\WineAndroid\docs\test-logs\live\latest.log (+ timestamped archive file).
#>
param(
    [int]$Port = 8765,
    [string]$OutDir = "D:\WineAndroid\docs\test-logs\live",
    [int]$MaxBytes = 10485760
)

$ErrorActionPreference = 'Stop'
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$listener = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Any, $Port)
$listener.Start()

$ips = Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } |
    Select-Object -ExpandProperty IPAddress

Write-Host "=== H18 Local LAN Debug Log Server ==="
Write-Host "Listening on 0.0.0.0:$Port (no admin required)"
foreach ($ip in $ips) {
    Write-Host "  LAN URL : http://${ip}:$Port"
}
Write-Host "  Health  : GET  /health"
Write-Host "  Upload  : POST /api/logs"
Write-Host "  Output  : $OutDir\latest.log"
Write-Host "Press Ctrl+C to stop."

function Send-HttpResponse($stream, [int]$statusCode, [string]$statusText, [string]$bodyJson) {
    $bodyBytes = [System.Text.Encoding]::UTF8.GetBytes($bodyJson)
    $header = "HTTP/1.1 $statusCode $statusText`r`nContent-Type: application/json; charset=utf-8`r`nContent-Length: $($bodyBytes.Length)`r`nConnection: close`r`n`r`n"
    $headerBytes = [System.Text.Encoding]::ASCII.GetBytes($header)
    $stream.Write($headerBytes, 0, $headerBytes.Length)
    $stream.Write($bodyBytes, 0, $bodyBytes.Length)
    $stream.Flush()
}

try {
    while ($true) {
        $client = $listener.AcceptTcpClient()
        try {
            $client.ReceiveTimeout = 10000
            $client.SendTimeout = 10000
            $stream = $client.GetStream()

            # Read headers byte-by-byte until CRLFCRLF (max 16 KB)
            $ms = New-Object System.IO.MemoryStream
            $headerEnd = -1
            $one = New-Object byte[] 1
            while ($ms.Length -lt 16384) {
                $read = $stream.Read($one, 0, 1)
                if ($read -le 0) { break }
                $ms.WriteByte($one[0])
                if ($ms.Length -ge 4) {
                    $buf = $ms.GetBuffer()
                    $len = [int]$ms.Length
                    if ($buf[$len-4] -eq 13 -and $buf[$len-3] -eq 10 -and $buf[$len-2] -eq 13 -and $buf[$len-1] -eq 10) {
                        $headerEnd = $len
                        break
                    }
                }
            }

            if ($headerEnd -lt 0) {
                Send-HttpResponse $stream 400 "Bad Request" '{"ok":false,"error":"invalid headers"}'
                continue
            }

            $headerText = [System.Text.Encoding]::ASCII.GetString($ms.ToArray())
            $lines = $headerText -split "`r`n"
            $reqLine = $lines[0]
            $parts = $reqLine -split ' '
            if ($parts.Length -lt 2) {
                Send-HttpResponse $stream 400 "Bad Request" '{"ok":false,"error":"bad request line"}'
                continue
            }
            $method = $parts[0].ToUpperInvariant()
            $path = ($parts[1] -split '\?')[0]

            $contentLength = 0
            foreach ($line in $lines) {
                if ($line -match '^\s*Content-Length\s*:\s*(\d+)\s*$') {
                    $contentLength = [int]$Matches[1]
                }
            }

            if ($method -eq 'GET' -and $path -eq '/health') {
                Send-HttpResponse $stream 200 "OK" ('{"ok":true,"port":' + $Port + '}')
                continue
            }

            if ($method -eq 'POST' -and $path -eq '/api/logs') {
                if ($contentLength -lt 0 -or $contentLength -gt $MaxBytes) {
                    Send-HttpResponse $stream 413 "Payload Too Large" '{"ok":false,"error":"payload too large"}'
                    continue
                }
                $bodyBuf = New-Object byte[] $contentLength
                $offset = 0
                while ($offset -lt $contentLength) {
                    $n = $stream.Read($bodyBuf, $offset, $contentLength - $offset)
                    if ($n -le 0) { break }
                    $offset += $n
                }
                $text = [System.Text.Encoding]::UTF8.GetString($bodyBuf, 0, $offset)
                $ts = (Get-Date).ToString("yyyyMMdd-HHmmss")
                $archiveName = "$ts.log"
                $archivePath = Join-Path $OutDir $archiveName
                $latestPath = Join-Path $OutDir "latest.log"
                $utf8 = New-Object System.Text.UTF8Encoding($false)
                [System.IO.File]::WriteAllText($archivePath, $text, $utf8)
                [System.IO.File]::WriteAllText($latestPath, $text, $utf8)
                Write-Host "[$ts] Saved $archiveName ($offset bytes) from $($client.Client.RemoteEndPoint)"
                Send-HttpResponse $stream 200 "OK" ('{"ok":true,"saved":"' + $archiveName + '","bytes":' + $offset + '}')
                continue
            }

            Send-HttpResponse $stream 404 "Not Found" '{"ok":false,"error":"not found"}'
        } catch {
            Write-Host "Request error: $($_.Exception.Message)"
        } finally {
            $client.Close()
        }
    }
} finally {
    $listener.Stop()
}
