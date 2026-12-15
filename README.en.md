<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk">
    <img src="assets/brand/logo.png" width="116" height="116" alt="Workbuddy Agent" />
  </a>
</p>

<h1 align="center">Workbuddy Agent</h1>

<h3 align="center">A Go gateway, an account-pool panel and an agent kernel, all stuffed into one APK</h3>

<p align="center">
  <sub>One APK that bundles an OpenAI-compatible Go gateway, a native account-pool panel and the DSH agent kernel.<br/>
  No PC, no Docker, no server — install it, and the phone <i>is</i> the backend.</sub>
</p>

<p align="center">
  Embedded Go gateway · account-pool scheduling · OpenAI-compatible SSE · native assistant · DSH kernel · virtual display · Shizuku privileged channel · plugin marketplace · crash forensics
</p>

<p align="center">
  <a href="README.md">简体中文</a> · <b>English</b>
</p>

<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest"><b>⬇️ Download APK</b></a> ·
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/issues"><b>🐞 Report an issue</b></a> ·
  <a href="CHANGELOG.md"><b>📜 Changelog</b></a> ·
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases"><b>🗂 All releases</b></a>
</p>

<p align="center">
  <sub>
    <a href="android/README.md">🧱 App documentation</a> ·
    <a href="android/AGENT_SPEC.md">🧠 Agent design</a> ·
    <a href="android/DESIGN_SPEC.md">🎨 UI design</a> ·
    <a href="THIRD_PARTY.md">📦 Third-party components</a> ·
    <a href="LICENSE">⚖️ MIT license</a>
  </sub>
</p>

<!-- ─────────────────────────────  Badges: core  ───────────────────────────── -->
<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest">
    <img alt="Release" src="https://img.shields.io/github/v/release/Hy-ou/workbuddy-agent-apk?style=for-the-badge&label=RELEASE&labelColor=1E1B4B&color=6366F1&logo=android&logoColor=white" />
  </a>
  <img alt="Platform" src="https://img.shields.io/badge/PLATFORM-Android%208.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="APK size" src="https://img.shields.io/badge/APK-102.8%20MiB-0EA5E9?style=for-the-badge&logo=androidstudio&logoColor=white" />
  <img alt="License" src="https://img.shields.io/badge/LICENSE-MIT-22C55E?style=for-the-badge&logo=opensourceinitiative&logoColor=white" />
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
  <img alt="Compose" src="https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.10.01-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" />
  <img alt="Go" src="https://img.shields.io/badge/Go-1.22%20%2B%20cgo-00ADD8?style=flat-square&logo=go&logoColor=white" />
  <img alt="Node runtime" src="https://img.shields.io/badge/Node.js-Built--in%20runtime-5FA04E?style=flat-square&logo=nodedotjs&logoColor=white" />
  <img alt="DSH" src="https://img.shields.io/badge/DSH%20Kernel-0.2.1--rc.2-8B5CF6?style=flat-square" />
  <img alt="Gradle" src="https://img.shields.io/badge/Gradle-8.10.2-02303A?style=flat-square&logo=gradle&logoColor=white" />
</p>

<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/stargazers">
    <img alt="Stars" src="https://img.shields.io/github/stars/Hy-ou/workbuddy-agent-apk?style=flat&logo=github&label=Stars&color=F59E0B" />
  </a>
  <img alt="Downloads" src="https://img.shields.io/github/downloads/Hy-ou/workbuddy-agent-apk/total?style=flat&logo=github&label=Downloads&color=22C55E" />
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/commits/main">
    <img alt="Last commit" src="https://img.shields.io/github/last-commit/Hy-ou/workbuddy-agent-apk?style=flat&logo=git&label=Last%20Commit&color=64748B" />
  </a>
</p>

<p align="center">
  <img src="assets/screenshots/overview.jpg" width="42%" alt="Overview: account-pool status, remaining credits, quick actions and account health" />
  &nbsp;&nbsp;
  <img src="assets/screenshots/dsh-session.jpg" width="42%" alt="DSH kernel console: a 12-step tool-calling session" />
</p>

> **This is free and open-source software.** The project is released under the MIT license; the author charges nothing and has authorized no third party to resell it.
> If you **paid** for it (an "activation code", "lifetime membership" or a "purchase-and-package" deal all count), contact the seller for a refund right away —
> the only official distribution point is [github.com/Hy-ou/workbuddy-agent-apk/releases](https://github.com/Hy-ou/workbuddy-agent-apk/releases).

| Contents | | | |
|:--|:--|:--|:--|
| [What it is](#what-it-is) | [Core capabilities](#core-capabilities) | [Screenshots](#screenshots) | [Quick start](#quick-start) |
| [Tech stack](#tech-stack) | [Architecture and runtime](#architecture-and-runtime) | [Repository layout](#repository-layout) | [Permissions](#permissions) |
| [Usage notes](#usage-notes) | [Tests and quality](#tests-and-quality) | [Version history](#version-history) | [Known limitations](#known-limitations) |
| [Downloads and releases](#downloads-and-releases) | [Contributing](#contributing) | [Credits and license](#credits-and-license) | [⬆ Back to top](#workbuddy-agent) |

---

## What it is

The Go gateway from [workbuddy2api-panel](https://github.com/linguo2625469/workbuddy2api-panel), a native Android panel, and the
[DeepSeek Harness (DSH)](https://github.com/deepseek-ai/deepseek-harness) kernel, packaged into **a single APK that runs on a phone by itself**:

- **No PC required**: the gateway runs inside the phone on `127.0.0.1:7863` with a random `sk-` key, invisible from the outside;
- **No Docker required**: the Go server is cross-compiled into `libwb2api.so` and hosted by the app as a child process;
- **No server required**: account pool, check-in, tasks, logs and audit all live on the device; attaching to an existing remote instance is supported too;
- **Agent included**: pick the native assistant (lightweight SSE) or the DSH kernel (full console: sessions / tools / terminal / browser).

```mermaid
flowchart LR
  subgraph P["One phone · com.workbuddy2api.panel"]
    direction TB
    UI["Control panel (Compose)<br/>6 top-level tabs + 6 secondary pages"]
    GW["Embedded Go gateway<br/>127.0.0.1:7863"]
    AG["Native assistant<br/>direct SSE streaming"]
    DK["DSH kernel<br/>Node process :8300+"]
    VD["Virtual display / accessibility<br/>Shizuku privileged channel"]
  end
  UP[("Upstream account pool")]
  UI -->|"/panel/api/*"| GW
  UI -->|"/v1/*"| GW
  GW -->|"OpenAI compatible"| UP
  AG -->|"/v1/chat/completions"| GW
  AG -->|"wb_vdisplay / accessibility"| VD
  DK -->|"wb_* tools"| VD
  DK -.->|"WebView hosts the console"| UI
```

<details>
<summary><b>Plain-text architecture diagram (terminals / plain-text readers)</b></summary>

```text
[Phone · com.workbuddy2api.panel]
├─ Control panel (Compose × 6 tabs)
│   ├─▶ Embedded Go gateway libwb2api.so ── /panel/api/* · /v1/* ──▶ upstream account pool
│   └─▶ Native assistant (SSE) ── /v1/chat/completions ──▶ embedded Go gateway
├─ DSH kernel (standalone Node process 127.0.0.1:8300+)
│   └─ WebView hosts the full console: sessions / tools / terminal / browser / 16,288-file kernel tree
└─ Virtual display · accessibility · Shizuku privileged channel
    └─ read screen · tap · type · scroll · background virtual display (phone unaffected)
```

</details>

---

## Core capabilities

| Module | In one line | Key implementation |
|---|---|---|
| 🛰️ Embedded gateway | OpenAI-compatible API, account-pool scheduling, check-in / balance / travel / activity / keep-alive, request audit | Go + cgo cross-compiled to `libwb2api.so`, foreground-service keep-alive + crash self-healing |
| 🎛️ Control panel | 6 top-level tabs + 6 secondary pages, re-laid out for phone gestures and densities | Jetpack Compose + Material 3, dark and light themes |
| 💬 Native assistant | Streaming chat, multiple sessions, model selection, phone-operation tools | SSE client + accessibility service (up to 4 tool rounds) |
| 🧠 DSH kernel | The full DeepSeek Harness console: sessions, tools, terminal, browser | Standalone Node process + jniLibs + WebView, a one-time token exchanged for a cookie |
| 🖥️ Virtual display | The agent drives apps on a background display while the phone stays usable | `app_process` on the Shizuku side holds an off-screen VirtualDisplay |
| 🧩 Extension hub | One-tap install of npm packages, community plugins and the Termux toolchain | `patchelf` + prefix rewriting; plugin sources ship inside the APK |
| 🛡️ Stability engineering | Keyboard avoidance, renderer-death takeover, single kernel instance, crash forensics | Three mutually exclusive IME channels, `onRenderProcessGone` returns `true` |

### Gateway (embedded Go service)

- A full port of the workbuddy2api Go gateway, cross-compiled into an Android executable and hosted by the app as a child process.
- Listens on `127.0.0.1:7863`, generates and persists a random `sk-` API key, reachable from this device only.
- OpenAI-compatible: `/v1/models`, `/v1/chat/completions` (streaming SSE).
- Foreground-service keep-alive + crash self-healing + port-in-use rewrite + log rotation (8 MB, keeps the trailing 512 KB).
- Supports **adopting an existing gateway**: when an older instance answers `/healthz` with `workbuddy2api`, it is reused instead of being started twice.

### Control panel (Jetpack Compose)

- **6 top-level tabs**: Overview / Accounts / Assistant / Tasks / Logs / Settings.
- **Overview**: account-pool availability, concurrency and in-flight requests, credit totals, quick actions (check-in / balance / travel / activity / keep-alive), account health sorted by risk.
- **Accounts**: search and status filters, card details, per-account actions (check-in / balance / pause / resume / disable / unfreeze / remove);
  "Add account" supports browser OAuth sign-in and the same **cockpit tools JSON bulk import** as the web build
  (pick a file with the system file picker; successes / skips / errors are reported row by row).
- **Tasks**: queue progress, to-do scan, accept per account, one-tap complete, claim.
- **Logs**: runtime log (channel filter / auto-refresh / tap to copy) and request audit (metrics + details + result filter).
- **Settings**: connection, appearance, refresh interval, file access, runtime health check, extensions, virtual display, DSH tools, assistant engine, server secondary page, about.
- **Secondary pages**: server configuration, usage statistics, credit plans, model probing, campus voucher codes, virtual-display console.

### Native assistant

- Talks to the gateway's OpenAI-compatible endpoint with SSE streaming, and supports multiple sessions, model selection and system-prompt presets.
- Built-in accessibility tool calls (`screen / tap / type / scroll / back / home`), up to 4 rounds, for real phone automation.
- Accessibility reads the widget tree only — no screenshots, no uploads; tool results stay in the on-device session, persisted as JSON and kept across restarts.

### DSH kernel (separate process)

- Ships a Node runtime (47 MB) plus 10 dependency libraries as `jniLibs` (the only executable location on Android 10+).
- The kernel tree (**16,288 files**, about 188 MB extracted) is compressed into a 53.2 MB asset package and extracted in about 2-3 seconds on first launch.
- Runs `dsh web` as a standalone process, parses the one-time token URL, and hosts the full console in a WebView.
- "Settings → Assistant engine" switches between the **native assistant and the DSH kernel**; the choice is persisted.
- "Settings → File access" requests `MANAGE_EXTERNAL_STORAGE`; once granted, the workspace moves to `/storage/emulated/0/WorkBuddy`.
- **Built-in mobile plugin** `@workbuddy/dsh-mobile`: it gives the kernel execution channels that actually work
  (`wb_sh` = `/system/bin/sh`, `wb_shizuku` = Shizuku uid 2000, `wb_env` health check, `wb_notify` notifications),
  and writes "what this phone has" into the system prompt as an environment handbook, so the agent stops calling a `bash` that does not exist.
- **Two layouts**: the default standard layout (keeps the DSH top bar, the 6 bottom tabs and the system status bar); tapping "Use full screen" in the top bar enters immersive full screen
  (top bar / bottom navigation / system bars hidden, the page starts at y=0), with a floating "Exit full screen" button centered at the top to clear the camera cutout, and the back key leaves full screen first.
- **Engineering safety nets**: single-instance kernel convergence, plugin switches, safe mode, backup / restore, my patches, WebView renderer-death rebuild, crashpad dump forensics.

### Virtual display (the agent works in the background, the phone is unaffected)

- A **`app_process` service on the Shizuku side** creates and owns an off-screen VirtualDisplay (shell/root is the display owner);
  the agent launches apps onto that display and works there while the real screen stays free, the two never interfering.
- "Settings → Virtual display" offers a console: enable / disable, three preset resolutions, live view (auto-refreshes every 1.5 s, can be turned off),
  tap the view to tap remotely, text / back / home injection, app search and one-tap launch.
- DSH tools: `wb_vdisplay` (status/start/stop/apps/launch), `wb_vscreen` (screenshot), `wb_vinput` (tap/swipe/key/text);
  the native assistant exposes the same capabilities.
- Launching first kills the app's instance on the real display, reopens it on the virtual display, then checks 2 seconds later where the task actually landed;
  apps that reject secondary displays (WeChat and friends) now fail with an explicit error instead of a fake success.
- Prerequisites: Android 8+ with Shizuku authorized (create / screenshot / launch / input all go through it).

### Extensions and toolchain

| Capability | Description |
|---|---|
| npm package management | npm is bundled, so the extension hub installs / removes community plugins directly |
| Community plugin catalog | A plugin directory refreshed with every release, installed into `dshhome` in one tap |
| Termux toolchain | 19 system tools installed with relocated prefixes (`patchelf` + prefix rewriting), filling in `git` / `python` and friends |
| Launcher shim | `home/bin` is pinned first in PATH; `node` / `npm` / `pnpm` / toolchain / `bash` fall back to mksh |
| AI notifications | The `wb_notify` tool plus a notification channel, so the agent can push task results proactively |

---

## Screenshots

<p align="center">
  <img src="assets/screenshots/accounts.jpg" width="31%" alt="Accounts: search, status filters and quota cards" />
  &nbsp;
  <img src="assets/screenshots/assistant.jpg" width="31%" alt="Native assistant: streaming chat and session list" />
  &nbsp;
  <img src="assets/screenshots/tasks.jpg" width="31%" alt="Tasks: queue progress and to-do scan" />
</p>

<p align="center">
  <img src="assets/screenshots/logs.jpg" width="31%" alt="Logs: runtime log and request audit" />
  &nbsp;
  <img src="assets/screenshots/settings.jpg" width="31%" alt="Settings: connection, file access, runtime health check and extensions" />
  &nbsp;
  <img src="assets/screenshots/settings-files.jpg" width="31%" alt="Settings secondary page: file access and extensions" />
</p>

| Page | What to look at |
|---|---|
| Overview | Account-pool availability, remaining credits, quick actions (check in all / refresh balances / travel all / activity all / keep-alive all), account health and recent logs |
| Accounts | Status filters and search, quota progress, request / token / latency metrics, bottom-sheet details and per-account actions |
| Assistant | Streaming output, multiple sessions, model switching; a persistent local-gateway status bar at the top |
| DSH kernel | A standalone Node process carrying the full console: a 12-step tool-calling session, a 213K-token context, chat / trace switching |
| Tasks | Queue progress, to-do scan, accept per account and one-tap complete |
| Logs | Runtime-log channel filter, request-audit metrics and result filter |
| Settings | Connection, appearance, refresh, file access, runtime health check, extensions, virtual display, DSH tools, assistant engine |

> Screenshots come from a real device; account identifiers and quotas are redacted (`NULL` / `90985b0b`). Exact styling and values depend on the installed version.

---

## Quick start

### Install directly

```bash
# Download the matching APK from the Releases page, then install it
adb install -r Workbuddy-Agent-3.15.0.apk
```

On first launch the embedded gateway starts automatically (`127.0.0.1:7863`); sign in on the "Accounts" page to add accounts
(you can also pick an account array exported by cockpit tools under "Add account → Import JSON", or the credential JSON from this panel's "Export / Bulk export"),
and you are ready to go. The "Assistant" page defaults to native chat; switch to the DSH kernel under "Settings → Assistant engine".

### Build from source

#### Prerequisites

| Dependency | Version | Notes |
|---|---|---|
| JDK | 17+ | Required by Gradle / AGP |
| Android SDK | Platform 35 + Build-Tools 35 | `ANDROID_HOME` points at the SDK |
| Android NDK | r27 (27.3.x) | Cross-compiles the Go binary (cgo) |
| Go | 1.22+ | Builds the embedded gateway |
| PowerShell | 7+ | Build scripts (verified on Windows) |

> The repository does not ship the large binaries (`libwb2api.so`, `libdshnode.so`, `payload-dsh.zip`); generate them with the steps below.

#### Build steps

```powershell
# 1) Cross-compile the Go gateway → app/src/main/jniLibs/{arm64-v8a,x86_64}/libwb2api.so
#    Needs the Go sources of workbuddy2api-panel: by default it takes the sibling repo
#    (..\workbuddy2api-panel); pass -SourceRoot <panel repo root> to point it elsewhere.
#    The script records the source rev in the log for traceability.
#    Note: upstream main has dropped the DSH fingerprint sanitizing (sanitizeHarnessRewrites);
#    this project builds against a locally patched panel repo — building straight from upstream
#    sources brings the "content blocked" WARN back.
pwsh android/build_gateway.ps1

# 2) Pack the DSH runtime: rewrite ELF dependency names → jniLibs; kernel tree → assets/payload-dsh.zip
#    The official payload (154 MB) is downloaded automatically on the first run
pwsh android/dsh/pack_dsh.ps1

# 2.1) Current 0.3.0-rc.2 kernel: regenerate the payload from the official desktop 0.3.0-rc.2 dsh/node_modules
#      (applies the Android patches in android/dsh/kernel-patches-0.3.0-rc.2 and prunes dev/platform files)
pwsh android/dsh/pack_kernel.ps1 -KernelNodeModules <path to extracted dsh/node_modules>

# 3) Build the APK (the release build is signed with the debug key, so it installs directly)
cd android
./gradlew testDebugUnitTest lintDebug assembleRelease
```

Output: `android/app/build/outputs/apk/release/app-release.apk` (about 103 MiB).

#### Size breakdown

| Component | Size |
|---|---|
| Node runtime + dependency libraries (jniLibs) | about 90 MB uncompressed (about 40 MB inside the APK) |
| DSH kernel tree (`assets/payload-dsh.zip`) | 53.2 MB |
| Everything else (Kotlin / Compose / resources) | about 5 MB |

The first launch extracts the kernel tree into `files/dsh` (about 188 MB of internal storage); later launches reuse it directly.

---

## Tech stack

| Item | Version |
|---|---|
| App package | `com.workbuddy2api.panel` |
| App version | **3.15.0** (versionCode 40) |
| minSdk / targetSdk / compileSdk | 24 / 35 / 35 |
| ABI | `arm64-v8a`, `x86_64` |
| Kotlin | 2.0.21 |
| AGP / Gradle | 8.7.3 / 8.10.2 |
| Compose | BOM 2024.10.01 (Material3 1.3.1) |
| Coroutines / Serialization | 1.9.0 / 1.7.3 |
| OkHttp / DataStore | 4.12 / 1.1.1 |
| DSH kernel | 0.3.0-rc.2 (Node 26.4.0 runtime from the official Android payload) |
| Embedded gateway | workbuddy2api (Go, cgo, `-tags timetzdata`) |

---

## Architecture and runtime

| Component | Process / carrier | Address | Notes |
|---|---|---|---|
| Control panel | App main process (Compose) | — | Talks to the on-device gateway directly |
| Embedded gateway | `libwb2api.so` child process | `127.0.0.1:7863` | Started by `LocalGatewayManager`, kept alive by `GatewayService` |
| Native assistant | App main process | `127.0.0.1:7863/v1` | SSE straight to the gateway; the accessibility service provides phone operations |
| DSH kernel | `libdshnode.so` child process | `127.0.0.1:8300+` | Started by `DshManager`; port conflicts roll over automatically |
| DSH console | WebView | one-time token URL | the token is loaded once, then the cookie takes over |
| Virtual-display service | `app_process` on the Shizuku side | — | Owns the off-screen VirtualDisplay, independent of the app lifecycle |

Gateway working directory: `files/gateway/` (`config.json`, auth cache, `data/`, `gateway.log`, `cacert.pem`).
DSH directory: `files/dsh/` (kernel tree, `dshhome`, `dsh-web.log`, `dsh-node.pid`).

---

## Repository layout

```text
workbuddy-agent-apk/
├── README.md                     ← Chinese documentation
├── README.en.md                  ← this document (English)
├── CHANGELOG.md                  ← release development log
├── THIRD_PARTY.md                ← third-party components and licenses
├── assets/
│   ├── brand/logo.png            ← brand icon (same source as the app icon)
│   └── screenshots/              ← UI previews
└── android/
    ├── build_gateway.ps1         ← Go gateway cross-compile script
    ├── README.md                 ← app-level detailed documentation
    ├── AGENT_SPEC.md             ← assistant / agent design spec
    ├── DESIGN_SPEC.md            ← UI design spec
    ├── dsh/pack_dsh.ps1          ← legacy 0.2.1 DSH packing script (includes the ELF patcher)
    ├── dsh/pack_kernel.ps1       ← 0.3.0-rc.2 kernel payload packer (prune + Android patches)
    ├── dsh/shim.c                ← home/bin launcher (node/npm/pnpm/toolchain/bash)
    ├── dsh/assets/dsh-plugins/   ← DSH plugin sources shipped in the APK (wb-mobile)
    ├── dsh/tests/                ← offline plugin self-test (node …selftest.mjs)
    └── app/src/
        ├── main/java/com/workbuddy2api/panel/
        │   ├── MainActivity.kt           ← entry point (edge-to-edge, notification permission, tab/mode extras for debugging)
        │   ├── WbApplication.kt
        │   ├── gateway/                  ← embedded gateway management + foreground service
        │   ├── data/                     ← data layer (DataStore, repositories, native assistant SSE client)
        │   ├── agent/                    ← accessibility service and phone tools
        │   ├── dsh/                      ← DSH process, plugins, backup, patches, toolchain, notifications
        │   ├── vdisplay/                 ← virtual display (Shizuku-side service + PNG frames)
        │   ├── util/                     ← formatting, URL and other helpers
        │   └── ui/
        │       ├── theme/ components/ state/
        │       ├── shell/                ← bottom navigation + routing + IME state
        │       ├── overview/ accounts/ tasks/ logs/ connect/
        │       ├── settings/             ← settings page and secondary pages (config/usage/plans/probe/vouchers)
        │       ├── assistant/            ← native assistant UI
        │       ├── dsh/                  ← DSH console (WebView)
        │       └── vdisplay/             ← virtual-display console
        ├── main/res/                     ← themes, icons, accessibility configuration
        └── test/                         ← 76 unit tests + on-device live fixture
```

---

## Permissions

| Permission | Purpose |
|---|---|
| `INTERNET` / `ACCESS_NETWORK_STATE` | Reach the gateway and the upstream |
| `FOREGROUND_SERVICE`(+`SPECIAL_USE`) / `WAKE_LOCK` | Keep the gateway alive in the foreground (specialUse has no 6-hour quota; the wakelock stops the CPU from sleeping while the screen is locked) |
| `POST_NOTIFICATIONS` | Gateway / kernel run notifications |
| `MANAGE_EXTERNAL_STORAGE` | Lets DSH search, read and write phone files (requested on the settings page) |
| `READ/WRITE_EXTERNAL_STORAGE` (maxSdk 32/29) | The equivalent capability on Android 10 and below |
| Accessibility service (optional) | The native assistant's `screen / tap / type / scroll …` tools |
| Shizuku authorization (optional) | Virtual-display create / screenshot / launch / input, and the privileged channel `wb_shizuku` |

> `MANAGE_EXTERNAL_STORAGE` needs a separate declaration to ship on Google Play; sideloading is unaffected.

---

## Usage notes

### Connection modes

- **On-device mode (default)**: the app starts the gateway itself, and the API key lives in `files/gateway/config.json`.
- **Remote mode**: enter the server address and key under "Settings → Connection" to attach to a workbuddy2api instance on the LAN or the internet.

### Pointing DSH at the local gateway

1. Grant "All files access" under "Settings → File access";
2. Start the kernel via "Assistant → DSH kernel" and open the console;
3. The ⓘ in the top-right corner shows the **Base URL** (`http://127.0.0.1:7863/v1`) and the **API Key**, both copyable;
4. In the DSH console → Settings → Models → Add provider (OpenAI-compatible), with the model ID set to `cn:*` / `global:*`.

### Virtual display

1. Install and start [Shizuku](https://shizuku.rikka.app/), then authorize it under "Settings → Extensions";
2. Open "Settings → Virtual display → Virtual-display console", pick a resolution and tap "Enable virtual display";
3. The view area gives a live preview and accepts taps; you can also just tell DSH "drive app XX on the virtual display for me";
4. "Disable virtual display" ends the shell/root-side service (no system settings are touched); the service is independent of the app, so the virtual display survives the app exiting.

### Debug entry points (debug build)

```bash
# Jump straight to any tab (0..5)
adb shell am start -n com.workbuddy2api.panel/.MainActivity --ei tab 2 --es mode dsh

# Keyboard-avoidance diagnostics (3.13.5+)
adb logcat -s WbIme
```

---

## Tests and quality

```bash
cd android
./gradlew testDebugUnitTest lintDebug
```

| Item | Result |
|---|---|
| Unit tests | 76 `@Test` / 13 test classes: JSON decoding (including an on-device live fixture), URL handling, formatting, gateway API, SSE client (MockWebServer), Loader refresh semantics, IME padding, single kernel instance |
| Static analysis | `lintDebug` 0 error (a handful of pre-existing warnings) |
| Device verification | Android 10 (keyboard / IME issues) and Android 17 (virtual-display issues) reproduced and verified |
| Release check | `tools/publish-release.ps1` computes the SHA-256 → `gh release create/upload` |

---

## Version history

Full changes in [CHANGELOG.md](CHANGELOG.md); per-release notes under [`release/`](release).

| Version | Contents |
|---|---|
| 2.0.0 | Rebuilt from a web panel into an Android app: Compose mobile UI, embedded gateway, native assistant |
| 3.0.0 | Attached the DSH kernel as a standalone Node process (jniLibs + ELF patch + asset package + WebView) |
| 3.2.0 | Requested "all files access"; the DSH workspace moved onto shared storage |
| 3.3.0 | Host-layer hardening: system CA, WebView self-check, status-bar following, battery allowlist, update check, kernel tree split out externally, runtime health check |
| 3.5.0 | AI notifications, Shizuku privileged channel, extensions panel (toolchain status + community plugin catalog) |
| 3.6.0 | Bundled npm, one-tap community plugin install, DSH notification tool, extension hub (npm CLI) |
| 3.8.0 | Extension hub: the Termux system toolchain (19 items) installed with relocated prefixes (`patchelf` + prefix rewriting) |
| 3.9.3 | Fixed `spawn pnpm EACCES` (`home/bin` pinned first in PATH) |
| 3.10.0 | Built-in DSH plugin `@workbuddy/dsh-mobile`: `wb_sh` / `wb_env` / `wb_shizuku` / `wb_notify` + an Android environment handbook |
| 3.12.0 | Immersive full-screen DSH console; fewer dropped frames in the WebView and the polling layer |
| 3.13.0 | First Android virtual display: launch / drive apps on a background display, console preview and taps, DSH / native assistant tools |
| 3.13.1 | Virtual display moved to a Shizuku-side `app_process` service (fixes Android 17 being unable to launch other apps on a self-made virtual display, and wrong screenshot IDs) |
| 3.13.2 | Fixed "launching an app on the virtual display does nothing": rebuild the task after force-stop and verify where it landed; apps that reject secondary displays now report an explicit error |
| 3.13.3 | Two DSH layouts: standard by default (top bar / bottom navigation / system bars); the top-bar full-screen button enters immersive full screen |
| 3.13.4 | Fixed both soft-keyboard API branches, WebView renderer-death takeover (`onRenderProcessGone`), crash forensics, credential export |
| 3.13.5 | Fixed the immersive-full-screen plus soft-keyboard combination (manual padding below API 30 + `WbIme` diagnostic logs) |
| 3.13.6 | Fixed double keyboard avoidance (compare against the content view instead); kernel single-instance convergence, so duplicate launches stop corrupting session history |
| 3.13.7 | First-launch "open source and free · please do not pay for it" notice; follow-up review of issue #5 / #6 |
| **3.13.8** | Three-layer fix for silent refreshes: the Loader dropping requests, the indicator not drawn for a frame, pull-to-refresh misused as a silent refresh |

---

## Known limitations

- **Size**: the APK is about 103 MiB and takes about 188 MB of internal storage after the first-launch extraction (DSH kernel tree).
- **Architecture**: the Node runtime ships for `arm64-v8a` only; `x86_64` devices get the native assistant and the gateway only.
- **WebView**: on some devices (the test unit's Chromium 149, for instance) `vh/dvh` resolve to 0; a fix is injected after the page loads.
- **DSH official payload**: the bundled `restructure` package is missing its ESM sources, so the `office-to-pdf` plugin is disabled in the patch.
- **Virtual display**: single-instance apps, `FLAG_SECURE` black screens and service-lifecycle limits are documented in the class comment of `vdisplay/VirtualScreen.kt`.
- **Store distribution**: `MANAGE_EXTERNAL_STORAGE` and the embedded Node runtime are not a good fit for a direct Google Play release.

---

## Downloads and releases

The APK is about 103 / 114 MiB (over GitHub's 100 MB per-file limit), so it is **not committed** to the repository and is published as a
[GitHub Releases](https://github.com/Hy-ou/workbuddy-agent-apk/releases) asset; the repo keeps only the checksums and the release notes.

| Asset | Size | Notes |
|---|---|---|
| `Workbuddy-Agent-3.15.0.apk` | 102.9 MiB | Release build, `adb install -r` is all it takes |
| `Workbuddy-Agent-3.15.0-debug.apk` | 114.3 MiB | Debug build (`run-as`, WebView remote debugging) |
| `SHA256SUMS` | — | Checksums |

```bash
# Download (either way)
gh release download -R Hy-ou/workbuddy-agent-apk -p "*.apk"
# or open https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest in a browser

sha256sum -c SHA256SUMS
adb install -r Workbuddy-Agent-3.15.0.apk
```

The release process is described in [release/README.md](release/README.md); the upload script is
[tools/publish-release.ps1](tools/publish-release.ps1) (SHA-256 → `gh release create/upload`).

---

## Contributing

- **Report a bug**: include the device model, Android version, app version, reproduction steps and the relevant logs (such as `adb logcat -s WbIme`);
- **Send a PR**: agree on the approach in an issue first, and make `./gradlew testDebugUnitTest lintDebug` pass before submitting;
- **Improve the docs**: `README.md` and `README.en.md` have to change together so the two languages do not drift apart;
- **Not accepted**: paid / activation-code / closed-source distribution logic, or replacing this project's open-source license.

---

## Credits and license

- Gateway and panel prototype: [Sliverkiss/workbuddy2api](https://github.com/Sliverkiss/workbuddy2api),
  [linguo2625469/workbuddy2api-panel](https://github.com/linguo2625469/workbuddy2api-panel) (MIT).
- Agent kernel: [deepseek-ai/deepseek-harness](https://github.com/deepseek-ai/deepseek-harness) (MIT).
- Android integration reference: [woaiys3/deepseek-harness-android-app](https://github.com/woaiys3/deepseek-harness-android-app)
  (MIT; this project reuses its packaging approach and Android compatibility patches).
- Node.js / OpenSSL / ICU and other runtime components follow their own licenses; see [THIRD_PARTY.md](THIRD_PARTY.md) for details.

This project's code is released under the MIT license; see [LICENSE](LICENSE).

<p align="center">
  <sub>If this project saved you a server, a ⭐ or an issue would be very welcome.</sub>
</p>
