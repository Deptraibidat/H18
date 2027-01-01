import { execFile } from "node:child_process";
import fs from "node:fs";
import http from "node:http";
import https from "node:https";
import path from "node:path";
import readline from "node:readline";
import { fileURLToPath } from "node:url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const DEFAULT_ADB_PATH = process.env.H18_ADB_PATH || "adb";
const MIRROR_DIR = "/storage/emulated/0/Documents/H18Logs";
const SUPPORTED_PROTOCOLS = ["2025-03-26", "2024-11-05"];
const MAX_OUTPUT_BYTES = 200 * 1024;
const ERROR_LINE_RE = /(err:|fatal|handle_syscall_fault|sigsegv|sigabrt|gladio:|box64|vk_error|nullpointerexception|assertion|0xc0000005|cannot dlopen|failed to)/i;

function loadConfigLanUrl() {
  if (process.env.H18_LAN_URL) return process.env.H18_LAN_URL.trim().replace(/\/+$/, "");
  const cfgPath = path.join(__dirname, "config.json");
  if (fs.existsSync(cfgPath)) {
    try {
      const cfg = JSON.parse(fs.readFileSync(cfgPath, "utf8"));
      if (typeof cfg.lanUrl === "string" && cfg.lanUrl.trim()) {
        return cfg.lanUrl.trim().replace(/\/+$/, "");
      }
    } catch (err) {
      console.error("[h18-debug-mcp] Failed reading config.json:", err.message);
    }
  }
  return "";
}

function resolveLanUrl(overrideUrl) {
  const raw = typeof overrideUrl === "string" && overrideUrl.trim()
    ? overrideUrl.trim()
    : loadConfigLanUrl();
  return raw.replace(/\/+$/, "");
}

function isSafePrivateUrl(rawUrl) {
  let u;
  try {
    u = new URL(rawUrl);
  } catch {
    return false;
  }
  if (u.protocol !== "http:" && u.protocol !== "https:") return false;
  const h = u.hostname.toLowerCase();
  if (h === "localhost" || h === "127.0.0.1") return true;
  const parts = h.split(".");
  if (parts.length !== 4) return false;
  const nums = parts.map((p) => Number.parseInt(p, 10));
  if (nums.some((n) => Number.isNaN(n) || n < 0 || n > 255)) return false;
  return (
    nums[0] === 10 ||
    (nums[0] === 192 && nums[1] === 168) ||
    (nums[0] === 172 && nums[1] >= 16 && nums[1] <= 31)
  );
}

function sanitizeSessionId(raw) {
  const cleaned = String(raw || "latest")
    .trim()
    .replace(/\.\./g, "_")
    .replace(/[^a-zA-Z0-9._-]/g, "_")
    .replace(/^_+|_+$/g, "");
  return cleaned || "latest";
}

let adbInitPromise = null;

function runAdbRaw(args, timeoutMs = 10000) {
  return new Promise((resolve) => {
    execFile(
      DEFAULT_ADB_PATH,
      args,
      { timeout: timeoutMs, maxBuffer: 8 * 1024 * 1024, encoding: "utf8" },
      (error, stdout, stderr) => {
        resolve({
          ok: !error,
          code: error?.code ?? 0,
          stdout: (stdout || "").replace(/\r\n/g, "\n"),
          stderr: (stderr || "").replace(/\r\n/g, "\n"),
          error: error ? error.message : null,
        });
      }
    );
  });
}

async function runAdb(args, timeoutMs = 10000) {
  let res = await runAdbRaw(args, timeoutMs);
  if (!res.ok && /cannot connect to daemon|daemon not running|protocol fault/i.test(`${res.stderr} ${res.error || ""}`)) {
    if (!adbInitPromise) {
      adbInitPromise = runAdbRaw(["start-server"], 10000).finally(() => {
        adbInitPromise = null;
      });
    }
    await adbInitPromise;
    res = await runAdbRaw(args, timeoutMs);
  }
  return res;
}

function httpGetText(urlStr, timeoutMs = 5000) {
  if (!isSafePrivateUrl(urlStr)) {
    return Promise.reject(new Error(`Only private LAN/localhost URLs are allowed: ${urlStr}`));
  }
  return new Promise((resolve, reject) => {
    const client = urlStr.startsWith("https:") ? https : http;
    const req = client.get(urlStr, { timeout: timeoutMs }, (res) => {
      const chunks = [];
      let total = 0;
      res.on("data", (chunk) => {
        total += chunk.length;
        if (total <= 12 * 1024 * 1024) chunks.push(chunk);
      });
      res.on("end", () => {
        const text = Buffer.concat(chunks).toString("utf8");
        resolve({ status: res.statusCode || 0, text });
      });
    });
    req.on("timeout", () => {
      req.destroy(new Error(`HTTP timeout after ${timeoutMs}ms`));
    });
    req.on("error", reject);
  });
}

async function getAdbDeviceState() {
  const res = await runAdb(["devices", "-l"], 8000);
  if (!res.ok) {
    return { connected: false, devices: [], error: res.error || res.stderr.trim() };
  }
  const lines = res.stdout
    .split("\n")
    .map((l) => l.trim())
    .filter((l) => l && !l.startsWith("List of devices") && !l.startsWith("*"));
  const devices = lines.map((line) => {
    const parts = line.split(/\s+/);
    return { serial: parts[0], state: parts[1] || "unknown", info: parts.slice(2).join(" ") };
  });
  const ready = devices.find((d) => d.state === "device");
  return { connected: Boolean(ready), serial: ready?.serial || null, devices, error: null };
}

function clampOutput(text) {
  const buf = Buffer.from(text, "utf8");
  if (buf.length <= MAX_OUTPUT_BYTES) return text;
  const tail = buf.subarray(buf.length - MAX_OUTPUT_BYTES).toString("utf8");
  return `[...TRUNCATED TO LAST 200KB...]\n${tail}`;
}

async function fetchIndex(lanUrl) {
  const adb = await getAdbDeviceState();
  if (adb.connected) {
    const idx = await runAdb(["shell", `cat ${MIRROR_DIR}/index.json 2>/dev/null`], 8000);
    if (idx.ok && idx.stdout.trim().startsWith("[")) {
      try {
        return { source: `adb:${adb.serial}`, entries: JSON.parse(idx.stdout) };
      } catch {
        // Fallback to ls below.
      }
    }
    const ls = await runAdb(["shell", `ls -1t ${MIRROR_DIR}/*.log 2>/dev/null`], 8000);
    if (ls.ok && ls.stdout.trim()) {
      const files = ls.stdout
        .split("\n")
        .map((s) => s.trim())
        .filter((s) => s && !s.endsWith("/latest.log"));
      return {
        source: `adb:${adb.serial}:ls`,
        entries: files.map((f) => ({
          sessionId: path.basename(f, ".log"),
          fileName: path.basename(f),
        })),
      };
    }
  }

  const base = resolveLanUrl(lanUrl);
  if (base) {
    const res = await httpGetText(`${base}/api/sessions`, 5000);
    if (res.status === 200) {
      return { source: `lan:${base}`, entries: JSON.parse(res.text || "[]") };
    }
    throw new Error(`LAN API /api/sessions returned HTTP ${res.status}`);
  }
  throw new Error(
    adb.connected
      ? `No logs found in ${MIRROR_DIR} on device ${adb.serial} yet.`
      : "No ADB device connected and no H18 LAN URL configured (pass lan_url or set H18_LAN_URL)."
  );
}

async function fetchLogText(sessionId, lanUrl) {
  const safeSid = sanitizeSessionId(sessionId || "latest");
  const adb = await getAdbDeviceState();

  if (adb.connected) {
    let targetPath = `${MIRROR_DIR}/latest.log`;
    if (safeSid.toLowerCase() !== "latest") {
      // Resolve exact file name via index.json if present.
      const idx = await runAdb(["shell", `cat ${MIRROR_DIR}/index.json 2>/dev/null`], 8000);
      let resolved = null;
      if (idx.ok && idx.stdout.trim().startsWith("[")) {
        try {
          const entries = JSON.parse(idx.stdout);
          const match = entries.find(
            (e) =>
              e.sessionId === sessionId ||
              sanitizeSessionId(e.sessionId) === safeSid ||
              e.fileName === safeSid
          );
          if (match && typeof match.fileName === "string" && /^[a-zA-Z0-9._-]+\.log$/.test(match.fileName)) {
            resolved = `${MIRROR_DIR}/${match.fileName}`;
          }
        } catch {
          // ignore
        }
      }
      if (!resolved) {
        const find = await runAdb(
          ["shell", `ls -1 ${MIRROR_DIR}/*${safeSid}*.log 2>/dev/null | head -n 1`],
          8000
        );
        if (find.ok && find.stdout.trim()) resolved = find.stdout.trim();
      }
      if (!resolved) {
        throw new Error(`Session log not found on device for session_id='${safeSid}'`);
      }
      targetPath = resolved;
    }

    const cat = await runAdb(["shell", `cat '${targetPath}'`], 12000);
    if (cat.ok && cat.stdout.length > 0 && !cat.stdout.startsWith("cat: ")) {
      return { source: `adb:${adb.serial}:${targetPath}`, text: cat.stdout };
    }
  }

  const base = resolveLanUrl(lanUrl);
  if (base) {
    const endpoint =
      safeSid.toLowerCase() === "latest"
        ? `${base}/api/latest`
        : `${base}/api/sessions/${encodeURIComponent(safeSid)}/log`;
    const res = await httpGetText(endpoint, 8000);
    if (res.status === 200) {
      return { source: `lan:${endpoint}`, text: res.text };
    }
    throw new Error(`LAN API ${endpoint} returned HTTP ${res.status}`);
  }

  throw new Error(
    adb.connected
      ? `Could not read ${MIRROR_DIR}/${safeSid === "latest" ? "latest.log" : safeSid} on device.`
      : "No ADB device connected and no H18 LAN URL configured (pass lan_url or set H18_LAN_URL)."
  );
}

function extractField(text, label) {
  const re = new RegExp(`^${label}\\s*:\\s*(.*)$`, "m");
  const m = text.match(re);
  return m ? m[1].trim() : null;
}

const TOOLS = [
  {
    name: "h18_check_connection",
    description:
      "Check connectivity to the Android device running H18 Player via USB ADB (/storage/emulated/0/Documents/H18Logs) and optional Wi-Fi LAN HTTP API (port 8766).",
    inputSchema: {
      type: "object",
      properties: {
        lan_url: {
          type: "string",
          description: "Optional private LAN URL, e.g. http://192.168.1.50:8766",
        },
      },
    },
  },
  {
    name: "h18_list_logs",
    description:
      "List mirrored H18 game session logs directly from the phone (via ADB or LAN HTTP API) without uploading to GitHub.",
    inputSchema: {
      type: "object",
      properties: {
        limit: {
          type: "number",
          description: "Maximum number of sessions to return (default 15).",
        },
        lan_url: {
          type: "string",
          description: "Optional private LAN URL, e.g. http://192.168.1.50:8766",
        },
      },
    },
  },
  {
    name: "h18_read_log",
    description:
      "Read a full or filtered H18 diagnostic session log directly from the phone (no GitHub truncation).",
    inputSchema: {
      type: "object",
      properties: {
        session_id: {
          type: "string",
          description: "Session ID or 'latest' (default 'latest').",
        },
        tail_lines: {
          type: "number",
          description: "Return only the last N lines (default 300; set 0 for full log up to 200KB).",
        },
        grep: {
          type: "string",
          description: "Optional case-insensitive regex/substring filter applied before tail slicing.",
        },
        lan_url: {
          type: "string",
          description: "Optional private LAN URL, e.g. http://192.168.1.50:8766",
        },
      },
    },
  },
  {
    name: "h18_live_status",
    description:
      "Inspect live Android runtime status over ADB: installed H18 Player & PC Runtime versions, top Activity, running box64/wine/game processes, and recent filtered logcat.",
    inputSchema: {
      type: "object",
      properties: {
        logcat_lines: {
          type: "number",
          description: "Number of filtered logcat lines to return (default 80).",
        },
      },
    },
  },
  {
    name: "h18_analyze_latest_log",
    description:
      "Read an H18 session log directly and return structured diagnostic summary (device, versions, game config, exitCode, key error/crash lines, and tail of PCRUNTIME SESSION LOG).",
    inputSchema: {
      type: "object",
      properties: {
        session_id: {
          type: "string",
          description: "Session ID or 'latest' (default 'latest').",
        },
        lan_url: {
          type: "string",
          description: "Optional private LAN URL, e.g. http://192.168.1.50:8766",
        },
      },
    },
  },
];

async function handleToolCall(name, args = {}) {
  switch (name) {
    case "h18_check_connection": {
      const adb = await getAdbDeviceState();
      let mirrorInfo = null;
      if (adb.connected) {
        const ls = await runAdb(
          ["shell", `ls -la ${MIRROR_DIR} 2>/dev/null | head -n 40`],
          8000
        );
        mirrorInfo = {
          exists: ls.ok && !ls.stdout.includes("No such file"),
          listing: ls.stdout.trim(),
        };
      }
      const lanBase = resolveLanUrl(args.lan_url);
      let lan = { configured: Boolean(lanBase), url: lanBase || null, ok: false };
      if (lanBase) {
        try {
          const r = await httpGetText(`${lanBase}/health`, 4000);
          lan = {
            configured: true,
            url: lanBase,
            ok: r.status === 200,
            status: r.status,
            body: r.text.slice(0, 1000),
          };
        } catch (err) {
          lan = { configured: true, url: lanBase, ok: false, error: err.message };
        }
      }
      return JSON.stringify({ adb, mirrorDir: MIRROR_DIR, mirrorInfo, lan }, null, 2);
    }

    case "h18_list_logs": {
      const limit = Math.max(1, Math.min(100, Number(args.limit) || 15));
      const { source, entries } = await fetchIndex(args.lan_url);
      return JSON.stringify(
        { source, total: entries.length, sessions: entries.slice(0, limit) },
        null,
        2
      );
    }

    case "h18_read_log": {
      const { source, text } = await fetchLogText(args.session_id, args.lan_url);
      let lines = text.split("\n");
      if (typeof args.grep === "string" && args.grep.trim()) {
        let re;
        try {
          re = new RegExp(args.grep.trim(), "i");
        } catch {
          const escaped = args.grep.trim().replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
          re = new RegExp(escaped, "i");
        }
        lines = lines.filter((l) => re.test(l));
      }
      const tailLines = args.tail_lines === undefined ? 300 : Number(args.tail_lines);
      const totalMatched = lines.length;
      if (Number.isFinite(tailLines) && tailLines > 0 && lines.length > tailLines) {
        lines = lines.slice(lines.length - Math.floor(tailLines));
      }
      const header = `[source=${source} | matchedLines=${totalMatched} | returnedLines=${lines.length}]\n`;
      return clampOutput(header + lines.join("\n"));
    }

    case "h18_live_status": {
      const adb = await getAdbDeviceState();
      if (!adb.connected) {
        return JSON.stringify({ connected: false, devices: adb.devices, error: adb.error }, null, 2);
      }
      const maxLogcat = Math.max(10, Math.min(300, Number(args.logcat_lines) || 80));
      const [pcPkg, glPkg, topAct, procs, logcat] = await Promise.all([
        runAdb(["shell", "dumpsys package com.h18.pcrt | grep -E 'versionCode|versionName' | head -n 4"]),
        runAdb(["shell", "dumpsys package com.personal.gamelauncher | grep -E 'versionCode|versionName' | head -n 4"]),
        runAdb(["shell", "dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity' | head -n 4"]),
        runAdb(["shell", "ps -A -o USER,PID,PPID,S,RSS,TIME,ARGS | grep -E 'h18\\.pcrt|gamelauncher|box64|wine|\\.exe|pulse'"]),
        runAdb(["shell", `logcat -d -v time -t 600 | grep -iE 'h18\\.pcrt|gamelauncher|XServer|LogBridge|WinHandler|ProcessHelper|box64|wine|FATAL|SIGSEGV|SIGABRT|NullPointer' | tail -n ${maxLogcat}`]),
      ]);
      return JSON.stringify(
        {
          serial: adb.serial,
          pcRuntimePackage: pcPkg.stdout.trim(),
          launcherPackage: glPkg.stdout.trim(),
          topActivity: topAct.stdout.trim(),
          processes: procs.stdout
            .split("\n")
            .filter((l) => l && !l.includes("grep -E"))
            .join("\n")
            .trim(),
          logcat: logcat.stdout.trim(),
        },
        null,
        2
      );
    }

    case "h18_analyze_latest_log": {
      const { source, text } = await fetchLogText(args.session_id, args.lan_url);
      const startMarker = "--- PCRUNTIME SESSION LOG ---";
      const endMarker = "--- LAUNCHER LOGCAT";
      const sIdx = text.indexOf(startMarker);
      const eIdx = text.indexOf(endMarker);
      const sessionSection =
        sIdx >= 0
          ? text.slice(sIdx + startMarker.length, eIdx > sIdx ? eIdx : text.length).trim()
          : "";
      const sessionLines = sessionSection ? sessionSection.split("\n") : [];
      const errorLines = sessionLines.filter((l) => ERROR_LINE_RE.test(l)).slice(-40);
      const tailSessionLines = sessionLines.slice(-40);

      const summary = {
        source,
        device: extractField(text, "Device"),
        android: extractField(text, "Android"),
        pageSize: extractField(text, "PAGESIZE"),
        gameLauncher: extractField(text, "GameLauncher"),
        pcRuntime: extractField(text, "PCRuntime"),
        engine: extractField(text, "engine"),
        graphicsDriver: extractField(text, "graphicsDriver"),
        dxWrapper: extractField(text, "dxWrapper"),
        box64Preset: extractField(text, "box64Preset"),
        execArgs: extractField(text, "execArgs"),
        extraEnvVars: extractField(text, "extraEnvVars"),
        sessionId: extractField(text, "sessionId"),
        exitCode: extractField(text, "exitCode"),
        crashed: extractField(text, "crashed"),
        durationMs: extractField(text, "durationMs"),
        errorSummary: extractField(text, "errorSummary"),
        sessionLogLineCount: sessionLines.length,
        matchedErrorLines: errorLines,
        sessionLogTail: tailSessionLines,
      };
      return JSON.stringify(summary, null, 2);
    }

    default:
      throw new Error(`Unknown tool: ${name}`);
  }
}

function send(obj) {
  process.stdout.write(`${JSON.stringify(obj)}\n`);
}

function sendError(id, code, message) {
  send({ jsonrpc: "2.0", id, error: { code, message } });
}

const rl = readline.createInterface({ input: process.stdin, crlfDelay: Infinity });

rl.on("line", async (line) => {
  const trimmed = line.trim();
  if (!trimmed) return;
  let msg;
  try {
    msg = JSON.parse(trimmed);
  } catch (err) {
    console.error("[h18-debug-mcp] Invalid JSON:", err.message);
    return;
  }

  const { id, method, params } = msg;

  // Notifications have no id and expect no reply.
  if (id === undefined || id === null) {
    return;
  }

  try {
    if (method === "initialize") {
      const requested = params?.protocolVersion;
      const protocolVersion = SUPPORTED_PROTOCOLS.includes(requested)
        ? requested
        : "2024-11-05";
      send({
        jsonrpc: "2.0",
        id,
        result: {
          protocolVersion,
          capabilities: { tools: {} },
          serverInfo: { name: "h18-debug-mcp", version: "1.0.0" },
        },
      });
    } else if (method === "ping") {
      send({ jsonrpc: "2.0", id, result: {} });
    } else if (method === "tools/list") {
      send({ jsonrpc: "2.0", id, result: { tools: TOOLS } });
    } else if (method === "tools/call") {
      const toolName = params?.name;
      const toolArgs = params?.arguments || {};
      try {
        const text = await handleToolCall(toolName, toolArgs);
        send({
          jsonrpc: "2.0",
          id,
          result: { content: [{ type: "text", text }], isError: false },
        });
      } catch (err) {
        send({
          jsonrpc: "2.0",
          id,
          result: {
            content: [{ type: "text", text: `Error: ${err.message}` }],
            isError: true,
          },
        });
      }
    } else {
      sendError(id, -32601, `Method not found: ${method}`);
    }
  } catch (err) {
    sendError(id, -32603, err.message || "Internal error");
  }
});
