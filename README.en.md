<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk">
    <img src="assets/brand/logo.png" width="108" alt="Workbuddy Agent" />
  </a>
</p>

<h1 align="center">Workbuddy Agent</h1>

<p align="center">
  <b>Turn WorkBuddy accounts into an OpenAI-compatible API for other agents.</b>
</p>

<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest">Download APK</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="CHANGELOG.md">Changelog</a> ·
  <a href="README.md">简体中文</a>
</p>

<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest">
    <img alt="Release" src="https://img.shields.io/github/v/release/Hy-ou/workbuddy-agent-apk?style=for-the-badge&label=RELEASE&labelColor=1E1B4B&color=6366F1&logo=android&logoColor=white" />
  </a>
  <img alt="Platform" src="https://img.shields.io/badge/PLATFORM-Android%207.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="APK size" src="https://img.shields.io/badge/APK-116.9%20MiB-0EA5E9?style=for-the-badge&logo=androidstudio&logoColor=white" />
  <img alt="License" src="https://img.shields.io/badge/LICENSE-MIT%20%2B%20AGPL--3.0-22C55E?style=for-the-badge&logo=opensourceinitiative&logoColor=white" />
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
  <img alt="Compose" src="https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.10.01-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" />
  <img alt="Go" src="https://img.shields.io/badge/Go-1.26%20%2B%20cgo-00ADD8?style=flat-square&logo=go&logoColor=white" />
  <img alt="Node runtime" src="https://img.shields.io/badge/Node.js-Built--in%20runtime-5FA04E?style=flat-square&logo=nodedotjs&logoColor=white" />
  <img alt="DSH" src="https://img.shields.io/badge/DSH%20Kernel-0.3.0--rc.2-8B5CF6?style=flat-square" />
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

> Free and open source under the MIT license. The only official download is [GitHub Releases](https://github.com/Hy-ou/workbuddy-agent-apk/releases). If you paid for it, ask the seller for a refund.

## What it does

WorkBuddy accounts and quota normally only work inside the official client. Workbuddy Agent keeps the account pool on an Android phone and exposes it as an OpenAI-compatible API through the built-in Go gateway:

1. Sign in to or import WorkBuddy accounts to build an account pool.
2. The gateway serves `/v1/models` and `/v1/chat/completions`, with SSE streaming.
3. Any agent or client that supports an OpenAI-compatible endpoint can use it with the local Base URL and API key.

No PC, Docker or server is needed. Accounts, config, logs and request history stay on the phone, and the gateway listens on `127.0.0.1` by default.

The app also includes a native assistant and a DSH console for testing the account pool and API directly, or for phone automation. They are optional if you only want the proxy.

<p align="center">
  <img src="assets/screenshots/overview.jpg" width="45%" alt="Overview: account pool, credits and recent logs" />
  &nbsp;&nbsp;
  <img src="assets/screenshots/dsh-session.jpg" width="45%" alt="DSH console" />
</p>

## Features

- **OpenAI-compatible API**: `GET /v1/models`, `POST /v1/chat/completions`, SSE streaming.
- **Account pool**: multiple accounts, sign-in/import, scheduling, cooldown and retry; check-in, balance refresh, travel, activities and keepalive.
  The native app also adds **Ant Digital MaaS, Doubao, Trae (Work / Code), Qoder and SenseTime Raccoon** accounts directly,
  with quota/model viewing, quota refresh, check-in and deletion — no web panel required.
- **Panel and logs**: account status, quota packages, task queue, runtime logs, request audit and usage stats.
- **Built-in agents**: native assistant and DSH kernel, both using the local gateway.
- **Remote mode**: connect to an existing `workbuddy2api` server instead of the embedded one.
- **Optional extras**: accessibility phone control, Shizuku, virtual display, DSH plugins and Termux toolchain (grouped under **Settings → Extensions & Tools**).

## Sponsorship

<p align="center">
  <a href="https://www.ipwo.net/?ref=githubagentapk" target="_blank">
    <img src="assets/sponsor/ipwo-banner.jpg" alt="IPWO Residential Proxies" width="100%" />
  </a>
</p>

For AI developers and cross-border users, IPWO provides rotating residential proxies, static residential proxies, and unlimited residential proxies, with residential proxy resources covering 195+ regions. Supporting HTTP(S) and SOCKS5, IPWO is ideal for accessing overseas AI services, API connections, and multi-region network testing. Rotating proxies include a free 2GB trial, and static proxies start as low as ¥9.9/month per IP. Discount code: **0202**

<a href="https://www.ipwo.net/?ref=githubagentapk" target="_blank">Click here to visit the official website</a>

## Quick start

### 1. Install

Download `Workbuddy-Agent-*.apk` from [Releases](https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest); `SHA256SUMS` is on the same page. Or run:

```bash
adb install -r Workbuddy-Agent-*.apk
```

Requires Android 7.0+ (API 24). The debug build is mainly for logs and debugging.

### 2. Add an account

Open the app, go to **Accounts**, and tap **Add account**; choose the product and region first:

- **WorkBuddy CN / Global**: browser authorization, or **Import JSON** for a cockpit tools account array / previously exported credentials JSON.
- **Ant Digital MaaS**: paste an API key (`sk-...`, one per line for batch import), optionally with a console cookie for quota queries.
- **Doubao**: paste a Cookie (`sessionid=...; sid_tt=...; uid_tt=...`) or session JSON. Local desktop import and Chrome QR login are only available on a desktop gateway.
- **TraeWork / Trae Code / Qoder / SenseTime Raccoon**: browser authorization (paste the callback URL if needed) or paste credential JSON / Qoder PAT.

Added accounts appear under **Accounts → Other platforms**, where you can view quota and models, refresh them, check in or delete — without opening the web panel.

The gateway starts with the app. It listens on `http://127.0.0.1:7863` by default; if the port is busy, it moves to the next free one. Use the port shown in the app.

### 3. Use it from another agent

In an agent or client that supports OpenAI-compatible APIs, select the OpenAI-compatible or custom provider and fill:

```text
Base URL: http://127.0.0.1:7863/v1    # use the actual port shown in the app
API Key:  sk-...                      # copy from the info button at the top right of the DSH page
Model:    pick one from GET /v1/models
```

You can also find `api_key` under Settings → Server → Server config.

- For agents on the same phone, use the local URL above.
- For agents on a computer, run `adb forward tcp:7863 tcp:<actual-phone-port>` and use `http://127.0.0.1:7863/v1`.
- The built-in assistant and DSH console are already connected to the local gateway.

The gateway binds to loopback only, so LAN devices cannot reach it by default. Use `adb forward` or your own forwarding layer for other devices.

## Build

Requires JDK 17+, Android SDK 35, Android NDK, Go 1.26+ and PowerShell 7. Before building the gateway, have the Go source of `workbuddy2api-panel` next to this repo (or pass `-SourceRoot`). See [android/README.md](android/README.md) for details.

```powershell
pwsh android/build_gateway.ps1
pwsh android/dsh/pack_dsh.ps1
pwsh android/dsh/pack_kernel.ps1 -KernelNodeModules <path to extracted dsh/node_modules>

cd android
./gradlew testDebugUnitTest assembleRelease
```

The APK is written to `android/app/build/outputs/apk/release/app-release.apk`.

## Limitations

- The release APK is about 117 MiB (debug about 130 MiB); the first DSH launch unpacks about 188 MB of files.
- The DSH kernel is `arm64-v8a` only. `x86_64` devices can still use the gateway and native assistant.
- The release APK is currently debug-signed; use your own keystore for public distribution.
- The gateway listens on `127.0.0.1` only. Virtual display depends on Shizuku and the Android version, and some apps refuse to start on a secondary display.

## More

- [App documentation](android/README.md): build, permissions, architecture and debug entry points
- [Changelog](CHANGELOG.md)
- [Third-party components and licenses](THIRD_PARTY.md)
- When opening an issue, include the device model, Android version, app version and reproduction steps.

## Credits

The bundled gateway and panel are based on [yreidev/workbuddy2api-panel](https://github.com/yreidev/workbuddy2api-panel) v1.16.2 with local modifications from this project (1.17.0-beta.1: Ant Digital MaaS, Doubao and cross-channel model relay); earlier prototypes came from [Sliverkiss/workbuddy2api](https://github.com/Sliverkiss/workbuddy2api) and [linguo2625469/workbuddy2api-panel](https://github.com/linguo2625469/workbuddy2api-panel). The Doubao integration draws on [XDTrees/dsh-xdpool](https://github.com/XDTrees/dsh-xdpool) (MIT). The agent kernel comes from [deepseek-ai/deepseek-harness](https://github.com/deepseek-ai/deepseek-harness); the Android integration draws on [woaiys3/deepseek-harness-android-app](https://github.com/woaiys3/deepseek-harness-android-app). This project's original code is MIT-licensed (see [LICENSE](LICENSE)); the bundled workbuddy2api-panel derivative is provided under **AGPL-3.0-only**, with notices in [third_party/workbuddy2api-panel/NOTICE](third_party/workbuddy2api-panel/NOTICE) and [THIRD_PARTY.md](THIRD_PARTY.md).
