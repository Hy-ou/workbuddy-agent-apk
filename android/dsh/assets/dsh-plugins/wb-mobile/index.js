/**
 * @workbuddy/dsh-mobile
 *
 * Workbuddy Agent 一体化 APK 的 DSH 内核内置插件（由 App 在每次启动内核前写入 profile；
 * 源文件在 android/dsh/assets/dsh-plugins/wb-mobile，不要改手机上的副本）。
 *
 * 它解决两个问题：
 *  1. 能力：Android 上没有 GNU 用户态，官方 bash 工具 spawn "bash" 会 ENOENT/EACCES，
 *     这里提供真正可用的执行通道 —— wb_sh（/system/bin/sh）、wb_shizuku（宿主桥 → uid 2000）。
 *  2. 认知：模型不知道这台手机有什么（权限、PATH、工具链、Shizuku、npm），
 *     于是反复猜命令、反复失败。这里用 wb_env 工具 + 一段「环境手册」系统提示词把事实讲清楚。
 *
 * 设计约束（改代码时请遵守）：
 *  - 零第三方依赖：只 import node: 内置模块。profile 的 node_modules 里解析不到 @deepseek-ai/*，
 *    一旦引入就会 ERR_MODULE_NOT_FOUND 让整个插件加载失败。
 *  - 工具定义用 ctx.tools.register 的原始 JSON Schema（不用 defineTool）；schema 只允许
 *    type/properties/required/additionalProperties/items/enum/const 加注释键（description 等）。
 *  - 桥 token 只在进程内使用：子进程环境会被 harness 的凭据清洗（名字含 TOKEN 的一律剔除）。
 */
import { accessSync, constants as fsConstants, readdirSync, statSync } from "node:fs";
import { delimiter } from "node:path";

export const name = "wb-mobile";
/**
 * 只硬依赖 tools 与 systemPrompt：subprocess 是惰性获取的（见 runShell），
 * 这样即使组合里没有加载 dsh-subprocess-local，wb_env / wb_notify 仍然可用，
 * 而不是整个插件停在 pending 状态。
 */
export const inject = ["tools", "systemPrompt"];

/** Android 上唯一保证存在的 shell（mksh）。绝对路径，绕开 PATH 解析与 exec 限制。 */
const SHELL = "/system/bin/sh";
/** 宿主回环桥（LocalBridge，只监听 127.0.0.1，要求 x-wb-token）。 */
const BRIDGE = "http://127.0.0.1:7865";
const MAX_OUTPUT_BYTES = 48 * 1024;
const MAX_SPILL_BYTES = 8 * 1024 * 1024;
const DEFAULT_TIMEOUT_MS = 60000;
const MAX_TIMEOUT_MS = 300000;
const GRACE_MS = 3000;

/** 面向模型的终端环境（与 dsh-bash-local 的 ENV_OVERRIDES 同源，避免颜色/分页器污染输出）。 */
const CHILD_ENV = {
  NO_COLOR: "1",
  TERM: "dumb",
  PAGER: "cat",
  GIT_PAGER: "cat",
  LANG: "en_US.UTF-8",
};

/** 探测清单：判断哪些命令这台机器上真的能用。 */
const PROBE_COMMANDS = [
  "sh", "bash", "toybox", "busybox",
  "node", "npm", "npx", "pnpm",
  "git", "python3", "sqlite3", "ffmpeg", "magick",
  "curl", "wget", "ssh", "adb", "rg", "jq",
  "tar", "unzip", "zip", "make", "clang", "go", "java", "vim", "tmux",
];

function errText(error) {
  if (error === undefined || error === null) return "unknown error";
  if (typeof error === "string") return error;
  const message = error && error.message ? error.message : String(error);
  return message;
}

function clampTimeout(value, fallback = DEFAULT_TIMEOUT_MS, max = MAX_TIMEOUT_MS) {
  const n = Number(value);
  if (!Number.isFinite(n) || n <= 0) return fallback;
  return Math.min(Math.max(Math.round(n), 1000), max);
}

/**
 * 0.3.0 的原始 ctx.tools.register 不再替工具校验参数（只有 defineTool 会）。
 * 这里按工具自己声明的 parameters（受限 JSON Schema 子集）做一次校验，
 * 让非法参数得到清晰的错误，而不是在 spawn / JSON 序列化里炸出内部异常。
 */
function checkArgs(schema, value, path, violations) {
  if (!schema || typeof schema !== "object") return;
  const where = path.length > 0 ? path : "arguments";
  if (Array.isArray(schema.enum) && !schema.enum.includes(value)) {
    violations.push(where + " must be one of " + schema.enum.map(function (v) { return JSON.stringify(v); }).join("/"));
    return;
  }
  if (schema.type === "object") {
    if (value === null || typeof value !== "object" || Array.isArray(value)) {
      violations.push(where + " must be an object");
      return;
    }
    const props = schema.properties || {};
    const required = schema.required || [];
    for (let i = 0; i < required.length; i++) {
      const name = required[i];
      if (!Object.prototype.hasOwnProperty.call(value, name) || value[name] === undefined) {
        violations.push("missing required property \"" + (path.length > 0 ? path + "." + name : name) + "\"");
      }
    }
    const keys = Object.keys(value);
    for (let i = 0; i < keys.length; i++) {
      const key = keys[i];
      const childPath = path.length > 0 ? path + "." + key : key;
      if (!Object.prototype.hasOwnProperty.call(props, key)) {
        if (schema.additionalProperties === false) violations.push("\"" + childPath + "\" is not a declared property");
      } else if (value[key] !== undefined) {
        checkArgs(props[key], value[key], childPath, violations);
      }
    }
    return;
  }
  if (schema.type === "array") {
    if (!Array.isArray(value)) {
      violations.push(where + " must be an array");
      return;
    }
    if (schema.items) {
      for (let i = 0; i < value.length; i++) checkArgs(schema.items, value[i], where + "[" + i + "]", violations);
    }
    return;
  }
  if (schema.type === "string") {
    if (typeof value !== "string") violations.push(where + " must be a string");
    return;
  }
  if (schema.type === "integer") {
    if (!Number.isInteger(value)) violations.push(where + " must be an integer");
    return;
  }
  if (schema.type === "number") {
    if (typeof value !== "number" || !Number.isFinite(value)) violations.push(where + " must be a number");
    return;
  }
  if (schema.type === "boolean") {
    if (typeof value !== "boolean") violations.push(where + " must be a boolean");
  }
}

/** 包装一次注册：先校验参数，再走工具自己的 execute（不改变 schema 与 output 声明）。 */
function withArgumentValidation(tool) {
  return {
    ...tool,
    async execute(args, exec) {
      const violations = [];
      checkArgs(tool.parameters, args, "", violations);
      if (violations.length > 0) throw new Error(tool.name + ": invalid arguments: " + violations.join("; "));
      return tool.execute(args, exec);
    },
  };
}

function bridgeToken() {
  return process.env.WB_BRIDGE_TOKEN || "";
}

function workspaceDir() {
  return process.env.DSH_WORKSPACE || process.cwd();
}

/** 在 PATH 里找可执行文件（只判断权限位，不真正执行）。 */
function findExecutable(command) {
  const dirs = (process.env.PATH || "").split(delimiter).filter(function (d) { return d.length > 0; });
  for (let i = 0; i < dirs.length; i++) {
    const candidate = dirs[i] + "/" + command;
    try {
      accessSync(candidate, fsConstants.X_OK);
      return candidate;
    } catch (error) { /* 继续找下一个 */ }
  }
  return "";
}

function listDir(dir) {
  try {
    if (!statSync(dir).isDirectory()) return [];
    return readdirSync(dir).filter(function (n) { return n.indexOf(".") !== 0; }).sort();
  } catch (error) {
    return [];
  }
}

function canAccess(target, mode) {
  try {
    accessSync(target, mode);
    return true;
  } catch (error) {
    return false;
  }
}

/** 宿主桥健康检查（顺带拿到 Shizuku 授权状态）。 */
async function bridgeHealth() {
  const controller = new AbortController();
  const timer = setTimeout(function () { controller.abort(); }, 1500);
  try {
    const response = await fetch(BRIDGE + "/health", {
      method: "POST",
      headers: { "content-type": "application/json", "x-wb-token": bridgeToken() },
      body: "{}",
      signal: controller.signal,
    });
    const json = await response.json();
    return json && json.ok === true ? json : null;
  } catch (error) {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

/** POST 到宿主桥；非 2xx 或 ok!=true 一律抛错（调用方转成工具失败结果）。 */
async function bridgePost(path, body, timeoutMs) {
  if (bridgeToken().length === 0) {
    throw new Error("宿主桥 token 缺失（WB_BRIDGE_TOKEN）：内核可能不是由 Workbuddy Agent 启动的");
  }
  const controller = new AbortController();
  const timer = setTimeout(function () { controller.abort(); }, timeoutMs);
  try {
    const response = await fetch(BRIDGE + path, {
      method: "POST",
      headers: { "content-type": "application/json", "x-wb-token": bridgeToken() },
      body: JSON.stringify(body || {}),
      signal: controller.signal,
    });
    const raw = await response.text();
    let json = null;
    try { json = JSON.parse(raw); } catch (error) { json = null; }
    if (json === null) throw new Error("宿主桥返回非 JSON 响应：" + raw.slice(0, 200));
    if (!response.ok || json.ok !== true) throw new Error(json.error || ("宿主桥 HTTP " + response.status));
    return json;
  } finally {
    clearTimeout(timer);
  }
}

// ───────────────────────────── wb_sh：POSIX shell ─────────────────────────────

async function runShell(ctx, args, exec) {
  const cwd = typeof args.workdir === "string" && args.workdir.length > 0 ? args.workdir : workspaceDir();
  const timeoutMs = clampTimeout(args.timeoutMs);
  const controller = new AbortController();
  const timer = setTimeout(function () { controller.abort(); }, timeoutMs);
  let signal = controller.signal;
  if (exec && exec.signal && typeof AbortSignal.any === "function") {
    signal = AbortSignal.any([controller.signal, exec.signal]);
  }
  const subprocess = typeof ctx.get === "function" ? ctx.get("subprocess") : undefined;
  if (!subprocess) {
    clearTimeout(timer);
    throw new Error("wb_sh: 当前组合没有 subprocess 服务（dsh-subprocess-local 未加载），无法执行命令");
  }
  let handle;
  try {
    handle = subprocess.spawn({
      argv: [SHELL, "-c", args.command],
      cwd: cwd,
      stdio: {
        stdin: "ignore",
        stdout: { maxBytes: MAX_OUTPUT_BYTES, spill: { maxBytes: MAX_SPILL_BYTES } },
        stderr: { maxBytes: MAX_OUTPUT_BYTES, spill: { maxBytes: MAX_SPILL_BYTES } },
      },
      graceMs: GRACE_MS,
      signal: signal,
      env: CHILD_ENV,
    });
  } catch (error) {
    clearTimeout(timer);
    throw new Error("wb_sh: 无法启动 " + SHELL + "（" + errText(error) + "）；若 workdir 不存在请改用绝对路径重试");
  }
  let outcome = null;
  let failure = "";
  try {
    outcome = await handle.done;
  } catch (error) {
    failure = errText(error);
  } finally {
    clearTimeout(timer);
  }
  const out = handle.collected.stdout.readFrom(0);
  const err = handle.collected.stderr.readFrom(0);
  const stderr = [err.text, failure].filter(function (s) { return s && s.length > 0; }).join("\n");
  return {
    exitCode: outcome && typeof outcome.exitCode === "number" ? outcome.exitCode : -1,
    stdout: out.text,
    stderr: stderr,
    timedOut: controller.signal.aborted === true,
    signal: outcome && outcome.signal ? String(outcome.signal) : "",
    truncated: out.lossy === true || err.lossy === true,
    timeoutMs: timeoutMs,
    cwd: cwd,
  };
}

function shellTool(ctx) {
  return {
    name: "wb_sh",
    description: "Run a POSIX shell command through /system/bin/sh (Android mksh). Call directly in native tool mode, or as await tools.wb_sh({ command, description }) inside run_code in PTC mode; never use child_process/execSync there.",
    parameters: {
      type: "object",
      additionalProperties: false,
      required: ["command", "description"],
      properties: {
        command: {
          type: "string",
          description: "POSIX shell script body, executed by /system/bin/sh -c. No bash-only syntax (no [[ ]], arrays, or brace expansion).",
        },
        description: {
          type: "string",
          description: "Short active-voice summary of the call, shown in the UI (5-10 words).",
        },
        workdir: {
          type: "string",
          description: "Absolute working directory for this call. Defaults to the session workspace.",
        },
        timeoutMs: {
          type: "integer",
          description: "Timeout in milliseconds (default 60000, max 300000).",
        },
      },
    },
    output: {
      schema: {
        type: "object",
        additionalProperties: false,
        required: ["exitCode", "stdout", "stderr", "timedOut", "signal", "truncated", "timeoutMs", "cwd"],
        properties: {
          exitCode: { type: "integer" },
          stdout: { type: "string" },
          stderr: { type: "string" },
          timedOut: { type: "boolean" },
          signal: { type: "string" },
          truncated: { type: "boolean" },
          timeoutMs: { type: "integer" },
          cwd: { type: "string" },
        },
      },
      render: function (_args, value) {
        const lines = [];
        lines.push(value.stdout && value.stdout.length > 0 ? value.stdout : "(no output)");
        if (value.stderr && value.stderr.length > 0) lines.push("[stderr]\n" + value.stderr);
        if (value.truncated) lines.push("[output truncated; only the tail is shown]");
        if (value.timedOut) lines.push("[timed out after " + value.timeoutMs + "ms]");
        if (value.signal) lines.push("[killed by signal: " + value.signal + "]");
        lines.push("[exit code: " + value.exitCode + "]");
        return [{ type: "text", text: lines.join("\n") }];
      },
    },
    async execute(args, exec) {
      return await runShell(ctx, args, exec);
    },
  };
}

// ───────────────────────────── wb_env：环境体检 ─────────────────────────────

function environmentFacts() {
  const available = [];
  const missing = [];
  const located = {};
  for (let i = 0; i < PROBE_COMMANDS.length; i++) {
    const command = PROBE_COMMANDS[i];
    const found = findExecutable(command);
    if (found.length > 0) {
      available.push(command);
      located[command] = found;
    } else {
      missing.push(command);
    }
  }
  const toolchainBin = process.env.WB_TOOLCHAIN_BIN || "";
  const toolsBin = process.env.WB_TOOLS_BIN || "";
  const storageRoot = "/storage/emulated/0";
  return {
    workspace: workspaceDir(),
    shell: SHELL,
    path: (process.env.PATH || "").split(delimiter).filter(function (d) { return d.length > 0; }),
    available: available,
    missing: missing,
    located: located,
    toolchain: listDir(toolchainBin),
    tools: listDir(toolsBin),
    storageRoot: storageRoot,
    storageWritable: canAccess(storageRoot, fsConstants.W_OK),
    workspaceWritable: canAccess(workspaceDir(), fsConstants.W_OK),
    notifyScript: process.env.WB_NOTIFY || "",
  };
}

function envTool() {
  return {
    name: "wb_env",
    description: "Report this Android device's real environment: available commands, storage permissions, host bridge and Shizuku status. Call it first when unsure what exists; in PTC mode call it as await tools.wb_env({}) inside run_code.",
    parameters: {
      type: "object",
      additionalProperties: false,
      properties: {},
    },
    output: {
      schema: {
        type: "object",
        additionalProperties: false,
        required: [
          "summary", "workspace", "shell", "available", "missing", "toolchain",
          "storageWritable", "workspaceWritable", "bridge", "shizuku", "notify",
        ],
        properties: {
          summary: { type: "string" },
          workspace: { type: "string" },
          shell: { type: "string" },
          available: { type: "array", items: { type: "string" } },
          missing: { type: "array", items: { type: "string" } },
          toolchain: { type: "array", items: { type: "string" } },
          storageWritable: { type: "boolean" },
          workspaceWritable: { type: "boolean" },
          bridge: { type: "boolean" },
          shizuku: { type: "boolean" },
          notify: { type: "boolean" },
        },
      },
      render: function (_args, value) {
        return [{ type: "text", text: value.summary }];
      },
    },
    async execute() {
      const facts = environmentFacts();
      const health = await bridgeHealth();
      const shizuku = !!(health && health.shizuku && health.shizuku.granted === true);
      const shizukuInstalled = !!(health && health.shizuku && health.shizuku.available === true);
      const notify = facts.notifyScript.length > 0 || health !== null;
      const lines = [];
      lines.push("Android 环境体检");
      lines.push("- 工作区：" + facts.workspace + (facts.workspaceWritable ? "（可写）" : "（不可写！）"));
      lines.push("- 共享存储 " + facts.storageRoot + "：" + (facts.storageWritable ? "可写（已授予「所有文件访问」）" : "不可写（未授予「所有文件访问」，只能访问应用私有目录）"));
      lines.push("- shell：" + facts.shell + "（mksh；无 GNU 工具集，只有 toybox）");
      lines.push("- PATH：" + facts.path.join(" : "));
      lines.push("- 可用命令：" + (facts.available.length > 0 ? facts.available.join(", ") : "（无）"));
      lines.push("- 不可用命令：" + (facts.missing.length > 0 ? facts.missing.join(", ") : "（无）"));
      if (facts.toolchain.length > 0) lines.push("- 已装工具链（home/toolchain/usr/bin）：" + facts.toolchain.join(", "));
      else lines.push("- 已装工具链：无（需要时让用户去「设置 → 扩展能力 → 系统工具链」安装）");
      if (facts.tools.length > 0) lines.push("- 已装 npm CLI（home/tools）：" + facts.tools.join(", "));
      lines.push("- node/npm/pnpm：" + (facts.located["node"] ? "node=" + facts.located["node"] : "node 缺失") + "；" + (facts.available.indexOf("npm") >= 0 ? "npm 可用" : "npm 缺失") + "；" + (facts.available.indexOf("pnpm") >= 0 ? "pnpm 可用" : "pnpm 缺失"));
      lines.push("- 宿主桥：" + (health !== null ? "在线" : "离线（通知/Shizuku 通道不可用）"));
      lines.push("- Shizuku：" + (shizuku ? "已授权（可用 wb_shizuku 以 shell 身份执行）" : (shizukuInstalled ? "已安装未授权（让用户到「设置 → 扩展能力」授权）" : "未安装/未启动（wb_shizuku 不可用）")));
      return {
        summary: lines.join("\n"),
        workspace: facts.workspace,
        shell: facts.shell,
        available: facts.available,
        missing: facts.missing,
        toolchain: facts.toolchain,
        storageWritable: facts.storageWritable,
        workspaceWritable: facts.workspaceWritable,
        bridge: health !== null,
        shizuku: shizuku,
        notify: notify,
      };
    },
  };
}

// ───────────────────────────── wb_shizuku：uid 2000 ─────────────────────────────

function shizukuTool() {
  return {
    name: "wb_shizuku",
    description: "Run a privileged Android command through Shizuku (shell uid 2000, or root when Shizuku runs as root): pm, input, screencap, settings, dumpsys. Call directly in native tool mode, or as await tools.wb_shizuku({ command, description }) inside run_code in PTC mode.",
    parameters: {
      type: "object",
      additionalProperties: false,
      required: ["command", "description"],
      properties: {
        command: {
          type: "string",
          description: "Command line executed by sh -c as uid 2000, e.g. pm list packages -3 or input tap 540 1200.",
        },
        description: {
          type: "string",
          description: "Short active-voice summary of the call, shown in the UI (5-10 words).",
        },
        timeoutMs: {
          type: "integer",
          description: "Timeout in milliseconds (default 25000, max 120000).",
        },
      },
    },
    output: {
      schema: {
        type: "object",
        additionalProperties: false,
        required: ["ok", "exitCode", "output", "error"],
        properties: {
          ok: { type: "boolean" },
          exitCode: { type: "integer" },
          output: { type: "string" },
          error: { type: "string" },
        },
      },
      render: function (_args, value) {
        if (!value.ok) return [{ type: "text", text: "[shizuku unavailable] " + value.error }];
        const lines = [];
        lines.push(value.output && value.output.length > 0 ? value.output : "(no output)");
        lines.push("[exit code: " + value.exitCode + "]");
        return [{ type: "text", text: lines.join("\n") }];
      },
    },
    async execute(args) {
      const timeoutMs = clampTimeout(args.timeoutMs, 25000, 120000);
      try {
        const json = await bridgePost("/shell", { command: args.command, timeoutMs: timeoutMs }, timeoutMs + 15000);
        return {
          ok: true,
          exitCode: typeof json.code === "number" ? json.code : -1,
          output: typeof json.output === "string" ? json.output : "",
          error: "",
        };
      } catch (error) {
        return { ok: false, exitCode: -1, output: "", error: errText(error) };
      }
    },
  };
}

// ───────────────────────────── wb_notify：系统通知 ─────────────────────────────

function notifyTool() {
  return {
    name: "wb_notify",
    description: "Push a notification to the phone's notification shade, e.g. when a long task finishes. Call directly in native tool mode, or as await tools.wb_notify({ title, text }) inside run_code in PTC mode.",
    parameters: {
      type: "object",
      additionalProperties: false,
      required: ["text"],
      properties: {
        title: { type: "string", description: "Short notification title (defaults to Workbuddy Agent)." },
        text: { type: "string", description: "Notification body text." },
      },
    },
    output: {
      schema: {
        type: "object",
        additionalProperties: false,
        required: ["ok", "error"],
        properties: {
          ok: { type: "boolean" },
          error: { type: "string" },
        },
      },
      render: function (_args, value) {
        return [{ type: "text", text: value.ok ? "notification posted" : "[notify failed] " + value.error }];
      },
    },
    async execute(args) {
      try {
        await bridgePost("/notify", { title: args.title || "Workbuddy Agent", text: args.text }, 10000);
        return { ok: true, error: "" };
      } catch (error) {
        return { ok: false, error: errText(error) };
      }
    },
  };
}

// ───────────────────────────── 虚拟屏（App-owned VirtualDisplay） ─────────────────────────────

/**
 * 虚拟屏：由 Workbuddy Agent 宿主侧的 vds 服务持有一块 off-screen VirtualDisplay。
 * 目标 App 用 ActivityOptions.setLaunchDisplayId 启动到这块屏上，Agent 用 input -d 操作，
 * 画面由服务直接取帧，完全不影响用户的真实屏幕。
 * 创建/销毁、找 displayId、截图落盘都由宿主（LocalBridge /vdisplay）完成，这里只做工具封装。
 * 依赖以 app 端 VirtualScreen.kt 为准：start/stop/launch 和输入注入需要 Shizuku 已授权；
 * 查询状态、列 apps、读取已运行虚拟屏的最新帧（shot，即 wb_vscreen）不需要再调用 Shizuku。
 */
function vdisplayTool() {
  return {
    name: "wb_vdisplay",
    description:
      "Manage an Android off-screen virtual display so apps can be launched and driven without touching the user's real screen. " +
      "Actions: status | start | stop | apps | launch. Requires Android 8+. start/stop/launch need Shizuku authorization (the virtual display is hosted by a shell/root app_process service); status and apps work without it.",
    parameters: {
      type: "object",
      additionalProperties: false,
      required: ["action", "description"],
      properties: {
        action: {
          type: "string",
          enum: ["status", "start", "stop", "apps", "launch"],
          description: "status: query; start: create (default 720x1280/320); stop: release the app-owned virtual display; apps: list launchable packages; launch: start a package on the virtual display.",
        },
        package: {
          type: "string",
          description: "Package name, required for action=launch (take it from action=apps).",
        },
        width: { type: "integer", description: "Virtual display width in px (default 720, max 2560)." },
        height: { type: "integer", description: "Virtual display height in px (default 1280, max 2560)." },
        dpi: { type: "integer", description: "Virtual display density dpi (default 320)." },
        description: { type: "string", description: "Short active-voice summary of the call, shown in the UI (5-10 words)." },
      },
    },
    output: {
      schema: {
        type: "object",
        additionalProperties: false,
        required: ["ok", "output", "error"],
        properties: {
          ok: { type: "boolean" },
          output: { type: "string" },
          error: { type: "string" },
        },
      },
      render: function (_args, value) {
        if (!value.ok) return [{ type: "text", text: "[virtual display unavailable] " + value.error }];
        return [{ type: "text", text: value.output }];
      },
    },
    async execute(args) {
      const body = { action: args.action };
      if (typeof args.package === "string" && args.package.length > 0) body.package = args.package;
      if (Number.isFinite(args.width)) body.width = Math.round(args.width);
      if (Number.isFinite(args.height)) body.height = Math.round(args.height);
      if (Number.isFinite(args.dpi)) body.dpi = Math.round(args.dpi);
      try {
        const json = await bridgePost("/vdisplay", body, 60000);
        return { ok: true, error: "", output: JSON.stringify(json) };
      } catch (error) {
        return { ok: false, error: errText(error), output: "" };
      }
    },
  };
}

function vscreenTool() {
  return {
    name: "wb_vscreen",
    description:
      "Capture the virtual display's current frame to a PNG in the app cache and return its path; works for an already-running display without Shizuku. " +
      "Use it to inspect what the virtual screen shows before tapping (open the path with read if the model supports images).",
    parameters: {
      type: "object",
      additionalProperties: false,
      required: ["description"],
      properties: {
        description: { type: "string", description: "Short active-voice summary of the call (5-10 words)." },
      },
    },
    output: {
      schema: {
        type: "object",
        additionalProperties: false,
        required: ["ok", "path", "width", "height", "displayId", "output", "error"],
        properties: {
          ok: { type: "boolean" },
          path: { type: "string" },
          width: { type: "integer" },
          height: { type: "integer" },
          displayId: { type: "integer" },
          output: { type: "string" },
          error: { type: "string" },
        },
      },
      render: function (_args, value) {
        if (!value.ok) return [{ type: "text", text: "[virtual screen capture failed] " + value.error }];
        return [{
          type: "text",
          text: "virtual screen capture: " + value.path + " (" + value.width + "x" + value.height +
            ", displayId=" + value.displayId + ")\n" + value.output,
        }];
      },
    },
    async execute() {
      try {
        const json = await bridgePost("/vdisplay", { action: "shot" }, 30000);
        const display = json && json.display ? json.display : {};
        return {
          ok: true,
          path: typeof json.path === "string" ? json.path : "",
          width: typeof json.width === "number" ? json.width : 0,
          height: typeof json.height === "number" ? json.height : 0,
          displayId: typeof display.id === "number" ? display.id : 0,
          output: JSON.stringify(json),
          error: "",
        };
      } catch (error) {
        return { ok: false, path: "", width: 0, height: 0, displayId: 0, output: "", error: errText(error) };
      }
    },
  };
}

function vinputTool() {
  return {
    name: "wb_vinput",
    description:
      "Inject touch/text/key events into the virtual display (does not move the user's real screen cursor). Requires Shizuku (INJECT_EVENTS). " +
      "Coordinates use the virtual display's pixels, as returned by wb_vdisplay status / wb_vscreen.",
    parameters: {
      type: "object",
      additionalProperties: false,
      required: ["action", "description"],
      properties: {
        action: { type: "string", enum: ["tap", "swipe", "key", "text"], description: "Input kind." },
        x: { type: "integer", description: "Tap X (px)." },
        y: { type: "integer", description: "Tap Y (px)." },
        x1: { type: "integer", description: "Swipe start X." },
        y1: { type: "integer", description: "Swipe start Y." },
        x2: { type: "integer", description: "Swipe end X." },
        y2: { type: "integer", description: "Swipe end Y." },
        durationMs: { type: "integer", description: "Swipe duration in ms (default 300)." },
        code: { type: "integer", description: "Android keycode for action=key: 4 BACK, 3 HOME, 66 ENTER, 187 RECENTS." },
        text: { type: "string", description: "Text for action=text (ASCII direct; CJK best-effort via clipboard paste)." },
        description: { type: "string", description: "Short active-voice summary of the call (5-10 words)." },
      },
    },
    output: {
      schema: {
        type: "object",
        additionalProperties: false,
        required: ["ok", "output", "error"],
        properties: {
          ok: { type: "boolean" },
          output: { type: "string" },
          error: { type: "string" },
        },
      },
      render: function (args, value) {
        if (!value.ok) return [{ type: "text", text: "[virtual input failed] " + value.error }];
        return [{ type: "text", text: "virtual input ok: " + args.action + " " + value.output }];
      },
    },
    async execute(args) {
      const body = { action: args.action };
      if (args.action === "tap") { body.x = args.x; body.y = args.y; }
      if (args.action === "swipe") {
        body.x1 = args.x1; body.y1 = args.y1; body.x2 = args.x2; body.y2 = args.y2;
        if (Number.isFinite(args.durationMs)) body.durationMs = Math.round(args.durationMs);
      }
      if (args.action === "key") body.code = Number.isFinite(args.code) ? Math.round(args.code) : 4;
      if (args.action === "text") body.text = typeof args.text === "string" ? args.text : "";
      try {
        const json = await bridgePost("/vdisplay", body, 30000);
        return { ok: true, output: JSON.stringify(json), error: "" };
      } catch (error) {
        return { ok: false, output: "", error: errText(error) };
      }
    },
  };
}

// ───────────────────────────── 环境手册（系统提示词段） ─────────────────────────────

function environmentManual() {
  return [
    "## Android 运行环境（Workbuddy Agent 一体化 APK 内的 DSH 内核）",
    "",
    "你在一台 Android 手机里运行：Node 内核进程以 Workbuddy Agent 应用的 uid 执行。",
    "下面的环境事实来自实测配置，不要按 Linux 桌面/服务器的习惯假设。",
    "",
    "### 调用方式（先看你的工具列表，两种模式都适用）",
    "- 工具列表里只有 run_code：这是 PTC 模式。先写 run_code，其它工具都在代码里调用：await tools.工具名({ ... })，返回值就是工具的 output。",
    "- 工具直接列出（wb_sh / wb_env / … 不在 tools 命名空间下）：这是原生工具模式（standard / minimal / chat 等 preset 或自定义 preset）。直接调用它们，参数相同；本会话没有 run_code。",
    "- 不要把工具名当命令去执行（例如 sh('wb_env') 一定失败），也不要在 run_code 里用 child_process / execSync / spawn / spawnSync：",
    "  内核里的 node 是 Termux 构建，默认 shell 被硬编码成 /data/data/com.termux/files/usr/bin/sh，这台机器上并不存在，",
    "  因此每次调用都是 spawnSync ... ENOENT。执行命令只有两条路：wb_sh 或 bash 工具（PTC 模式下是 tools.wb_sh / tools.bash）。",
    "- PTC 模式常用调用（原生模式去掉 await tools. 前缀，直接调用同名工具）：",
    "    const env = await tools.wb_env({});                 // 环境体检，summary 里是给人看的报告",
    "    const r = await tools.wb_sh({ command: \"ls /sdcard/Download | head\", description: \"list downloads\" });",
    "    console.log(r.exitCode, r.stdout, r.stderr);",
    "    const p = await tools.wb_shizuku({ command: \"pm list packages -3\", description: \"list user apps\" });",
    "    const vd = await tools.wb_vdisplay({ action: \"status\", description: \"check virtual display\" });",
    "    await tools.wb_notify({ title: \"Workbuddy Agent\", text: \"任务完成\" });",
    "- run_code 自己的沙箱：cwd 是会话工作区，process.env 初始为空（没有 PATH / HOME）；",
    "  fs / path 可以正常用（读写手机文件没问题），但沙箱里不能执行外部命令 —— 真正带 PATH（home/bin、toolchain）的环境只在 wb_sh / bash 工具里。",
    "",
    "### 文件",
    "- 会话工作区：" + workspaceDir() + "；已授予「所有文件访问」时应用默认使用 /storage/emulated/0/WorkBuddy/workspace。",
    "- 已授予「所有文件访问」（MANAGE_EXTERNAL_STORAGE）：/storage/emulated/0 下的用户文件（Download、Documents、DCIM、Pictures、Android/media 等）可直接用 read / write / edit / glob / grep 或 run_code 里的 fs 读写，无需审批。",
    "- 优先用文件工具（read/write/edit/glob/grep）而不是 shell 的 cat/sed/find/awk：更快、不依赖二进制、结果结构化。",
    "- 路径一律写绝对路径；Android 文件系统区分大小写。",
    "- /sdcard 是 FUSE 挂载且带 noexec：不要在那里执行任何二进制或脚本；chmod 与文件所有者语义也不生效。",
    "- 应用私有目录同样不可 exec（SELinux）：不要直接执行 files/ 下的文件。",
    "",
    "### Shell（在 wb_sh / bash 工具里执行）",
    "- Android 没有 GNU 用户态：系统只有 /system/bin/sh（mksh）与 toybox。",
    "- wb_sh 直接跑 /system/bin/sh -c；bash 工具走同一个 shell（启动器把 bash 映射到 mksh），两者都只支持 POSIX 语法 —— 没有双方括号条件、数组、ANSI-C 引号、花括号展开、local -n、进程替换。",
    "- 先试 wb_sh；它报错（ENOENT / spawn 失败 / 语法错误）时读 stderr 换写法，不要原样重复。",
    "- 已有命令（toybox）：ls cat cp mv rm mkdir ln touch head tail find grep sed awk cut sort uniq xargs tar gzip unzip date stat du df ps kill sleep printf readlink which id getprop。",
    "- toybox 与 GNU 有差异：grep 没有 -P、sed 的 -i 不接受备份后缀、find 的部分谓词不同；复杂文本处理优先在 run_code 里用 JS 写（fs + 字符串处理）。",
    "- 已内置 node / npm / pnpm（home/bin 里是指向 jniLibs 启动器的符号链接）：在 wb_sh 里直接写命令名，不要写绝对路径，也不要自己拼接 exec。",
    "- npm/pnpm：pnpm add 包名（registry 已指向 npmmirror）；CLI 工具装到 home/tools，其 .bin 已在 PATH。",
    "",
    "### 工具链（按需安装，不要假设存在）",
    "- git / python3 / sqlite3 / ffmpeg / magick / clang / go / java / ssh / adb / vim / tmux / make 需要用户先在「设置 → 扩展能力 → 系统工具链」安装；装在 home/toolchain/usr 且已进 PATH，装好后在 wb_sh 里直接写命令名。",
    "- 不确定某命令是否存在：先调用 wb_env（PTC 下 await tools.wb_env({})），不要靠猜。",
    "",
    "### 提权（Shizuku）",
    "- 需要特权身份的动作走 wb_shizuku：pm install/uninstall、input tap/text/swipe、screencap、settings put、dumpsys、am start、wm size、cmd。",
    "- 它经宿主回环桥（127.0.0.1:7865）转发，要求用户已安装并授权 Shizuku；返回 shizuku unavailable 时降级到 wb_sh 或无障碍能力，不要反复重试。",
    "- 真实身份因设备而异：普通设备是 shell（uid 2000）；如果 Shizuku 以 root 运行则是 root。第一次使用先执行 id -un 确认，再决定是否执行破坏性操作；删除系统文件、卸载系统应用这类动作必须先得到用户明确同意。",
    "",
    "### 虚拟屏（不打扰用户当前屏幕，优先用它）",
    "- 默认策略：需要点击/输入 App 界面时，优先在虚拟屏里做，用户仍可正常使用真机；只有用户明确要求「操作我现在这个屏幕」时才直接动真机。",
    "- 用户说「别动我手机 / 后台帮我操作 / 用虚拟屏」时，必须先 start 虚拟屏，再启动目标 App 操作。",
    "- 创建：先调用 wb_vdisplay({ action: \"status\" }) 看是否已经 on；未开启再 { action: \"start\" }。默认 720x1280/320，可传 width/height/dpi；返回 JSON 里的 display.id / display.width / display.height 是后续坐标基准。",
    "- 状态与关闭：{ action: \"status\" }、{ action: \"stop\" }。虚拟屏由 App 自己持有，stop 只是释放它（不改系统设置）；任务结束先问用户要不要关。",
    "- 列出可启动应用：{ action: \"apps\" }（返回 package + label，最多 400 个）。启动：{ action: \"launch\", package: \"com.xxx\" }。启动要求 Workbuddy Agent 在前台（后台启动会被 Android 拦下），失败时先让用户打开 App。",
    "- 看画面：调用 wb_vscreen({ description: \"capture virtual screen\" }) → path（PNG，应用缓存 vdisplay/latest.png）。如果模型支持图像，用 read 打开这个路径再决定坐标；不支持就按用户描述/已知布局点。",
    "- 操作：调用 wb_vinput({ action: \"tap\", x: 360, y: 640, description: \"tap login\" })；swipe 传 x1/y1/x2/y2/durationMs；key 传 code（4 返回、3 桌面、66 回车、187 最近任务）；text 传 text。",
    "- 文字：ASCII 走 input text 最可靠；中文/emoji 走「剪贴板 + KEYCODE_PASTE」兜底，个别 App 会拦截粘贴，失败就换成点击候选词/键盘输入。",
    "- 依赖：start / stop / launch 和输入注入需要 Shizuku 已授权（虚拟屏由 shell/root 侧的 app_process 服务持有；普通设备身份是 shell uid 2000，Shizuku 以 root 运行时是 root）；只看状态、列 apps、以及对已运行的虚拟屏截图（wb_vscreen）不需要额外调用 Shizuku。Android 8 以下不支持虚拟屏。",
    "- 失败语义：wb_vinput 返回 shizuku unavailable / 输入注入需要 Shizuku 授权 → 让用户到「设置 → 扩展能力」授权 Shizuku；wb_vdisplay 返回 needs Android 8+ 或「不支持」→ 这台机器不支持。",
    "- 虚拟屏启动失败（尤其是后台启动限制）时不要卡住：让用户先把 Workbuddy Agent 切到前台，或询问是否改用真机操作（无障碍通道）。",
    "- 注意：虚拟屏与真机是同一套应用数据（同一个 App、同一个账号）。单实例应用可能把已有窗口从真机移到虚拟屏，动手前先提醒用户；不要用虚拟屏做支付、转账等敏感操作。",
    "",
    "### 其它",
    "- 通知用户：wb_notify（标题 + 正文）；长任务完成或需要用户确认时用。",
    "- 批量/复杂处理：PTC 模式下可以在一段 run_code 里组合多个调用（可用 Promise.all 组织，但 wb_* 工具默认独占调度、按提交顺序依次执行，不要指望它们真正并行）；原生模式直接依次调用即可。",
    "",
    "### 排错约定",
    "- 任何工具报错：先读 stderr 与错误文本，再决定换工具、换语法还是先 wb_env；禁止原样重复同一条失败命令。",
    "- 非零退出码是命令结果而不是工具故障：解释它，不要当成重试理由。",
    "- 改文件用 edit/write 而不是 shell 重定向。",
  ].join("\n");
}

export function apply(ctx) {
  // 0.3.0 原始注册不校验参数（defineTool 才校验）；统一在入口校验声明的 parameters。
  ctx.tools.register(withArgumentValidation(shellTool(ctx)));
  ctx.tools.register(withArgumentValidation(envTool()));
  ctx.tools.register(withArgumentValidation(shizukuTool()));
  ctx.tools.register(withArgumentValidation(notifyTool()));
  ctx.tools.register(withArgumentValidation(vdisplayTool()));
  ctx.tools.register(withArgumentValidation(vscreenTool()));
  ctx.tools.register(withArgumentValidation(vinputTool()));
  try {
    ctx.systemPrompt.section({
      name: "workbuddy:android-environment",
      order: 1050,
      interpolate: false,
      text: environmentManual(),
    });
  } catch (error) {
    try { ctx.logger.warn("wb-mobile: 环境手册注入失败：" + errText(error)); } catch (ignored) { /* 无 logger 时忽略 */ }
  }
}
