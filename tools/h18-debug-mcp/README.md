# H18 Debug MCP (`h18-debug-mcp`)

Zero-dependency local **stdio MCP server** (Node.js) that lets Antigravity read full, untruncated H18 Player / PC Runtime session logs and live Wine/Box64 status directly from your Android phone — **no GitHub Issue uploads required**.

## How it works

1. **H18 Player v1.3.3+** automatically mirrors every session diagnostic log into:
   - `/storage/emulated/0/Documents/H18Logs/` (`index.json`, `latest.log`, and up to 30 recent `*.log` files)
2. **H18 Player v1.3.3+** also runs a lightweight **read-only, private-LAN-only HTTP API** on port `8766` while H18 Player is open:
   - `GET /health`
   - `GET /api/sessions`
   - `GET /api/latest`
   - `GET /api/sessions/<sessionId>/log`
3. This MCP server tries **USB ADB first** (fastest, works even if H18 Player is closed), and automatically falls back to **Wi-Fi LAN HTTP** if configured.

## Available MCP Tools

- `h18_check_connection` — Check ADB device + `/Documents/H18Logs` + optional LAN API `/health`
- `h18_list_logs` — List recent session logs from `index.json`
- `h18_read_log` — Read full/filtered/tailed session log (no GitHub truncation)
- `h18_live_status` — Inspect running `com.h18.pcrt` / `box64` / `wine` / `.exe` processes, top activity, versions, and filtered `logcat`
- `h18_analyze_latest_log` — Extract device info, config, `exitCode`, matched crash/error lines, and tail of `PCRUNTIME SESSION LOG`

## Optional Wi-Fi LAN Configuration

Either pass `lan_url` in a tool call, set `H18_LAN_URL` in `mcp_config.json`, or create `tools/h18-debug-mcp/config.json`:

```json
{
  "lanUrl": "http://192.168.1.50:8766"
}
```

The exact Wi-Fi URL is displayed inside **H18 Player → Cài đặt → MCP Đọc Log Trực Tiếp**.
Only private LAN/loopback addresses are accepted.
