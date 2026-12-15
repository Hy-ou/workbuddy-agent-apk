#requires -Version 5.1
<#
  打包 DSH 0.3.0-rc.2 内核资产（assets/payload-dsh.zip）。

  输入：
    -KernelNodeModules  官方 0.3.0-rc.2 桌面端 resources/app/dsh/node_modules 的路径
    -BasePayloadZip     现有 payload（提供 bin/、npm/、pnpm10/、runtime/ 等非内核条目）

  流程：裁剪内核闭包（prune-kernel.cjs）→ 拷贝 @deepseek-ai/dsh 包本体与依赖 →
  覆盖 kernel-patches-0.3.0-rc.2 里的 Android 补丁 → 写入 0.3.0 出厂 dshhome 模板与清单 → 重新压缩。
#>
param(
  [Parameter(Mandatory = $true)][string]$KernelNodeModules,
  [string]$BasePayloadZip,
  [string]$OverlayDir,
  [string]$DshHomeTemplate,
  [string]$OutZip,
  [string]$KernelVersion = "0.3.0-rc.2",
  [string]$NodeExe = "node",
  [string]$StageRoot = [IO.Path]::GetTempPath()
)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$assets = Join-Path (Split-Path -Parent (Split-Path -Parent $here)) "android\app\src\main\assets"
if (-not $BasePayloadZip) { $BasePayloadZip = Join-Path $assets "payload-dsh.zip" }
if (-not $OverlayDir) { $OverlayDir = Join-Path $here "kernel-patches-0.3.0-rc.2\node_modules" }
if (-not $DshHomeTemplate) { $DshHomeTemplate = Join-Path $here "dshhome-0.3.0-rc.2" }
if (-not $OutZip) { $OutZip = Join-Path $assets "payload-dsh.zip" }
$KernelNodeModules = (Resolve-Path -LiteralPath $KernelNodeModules).Path
$BasePayloadZip = (Resolve-Path -LiteralPath $BasePayloadZip).Path
$OverlayDir = (Resolve-Path -LiteralPath $OverlayDir).Path
$DshHomeTemplate = (Resolve-Path -LiteralPath $DshHomeTemplate).Path

$stage = Join-Path $StageRoot ("dsh-payload-" + $KernelVersion + "-" + [Guid]::NewGuid().ToString("N"))
$keepFile = Join-Path $stage "keep-list.txt"
New-Item -ItemType Directory -Force $stage | Out-Null
try {
  # 1) 裁剪清单
  & $NodeExe (Join-Path $here "prune-kernel.cjs") $KernelNodeModules list $keepFile
  if ($LASTEXITCODE -ne 0) { throw "prune-kernel.cjs failed" }

  # 2) 基础 payload 的非内核部分（跳过 dshroot/ 与旧 dshhome/）
  $zip = [IO.Compression.ZipFile]::OpenRead($BasePayloadZip)
  try {
    $n = 0
    foreach ($e in $zip.Entries) {
      if ($e.FullName.EndsWith("/")) { continue }
      if ($e.FullName.StartsWith("dshroot/") -or $e.FullName.StartsWith("dshhome/")) { continue }
      if ($e.FullName -eq "PAYLOAD-MANIFEST.json") { continue }
      $dest = Join-Path $stage ($e.FullName -replace "/", "\")
      New-Item -ItemType Directory -Force (Split-Path -Parent $dest) | Out-Null
      [IO.Compression.ZipFileExtensions]::ExtractToFile($e, $dest, $true)
      $n++
    }
    Write-Host "base entries: $n"
  } finally { $zip.Dispose() }

  # 3) 0.3.0 出厂 dshhome 模板
  $dshHomeStage = Join-Path $stage "dshhome"
  New-Item -ItemType Directory -Force $dshHomeStage | Out-Null
  Copy-Item -Path (Join-Path $DshHomeTemplate "*") -Destination $dshHomeStage -Recurse -Force

  # 4) dsh 包本体（lib/bin.js、package.json、LICENSE…）
  $dshOuter = Join-Path $stage "dshroot\lib\node_modules\@deepseek-ai\dsh"
  $target = Join-Path $dshOuter "node_modules"
  New-Item -ItemType Directory -Force $target | Out-Null
  $dshPkgSrc = Join-Path $KernelNodeModules "@deepseek-ai\dsh"
  $pkgFiles = Get-ChildItem -LiteralPath $dshPkgSrc -Recurse -File | Where-Object {
    $relp = $_.FullName.Substring($dshPkgSrc.Length + 1)
    if ($relp -match '^(node_modules|src|docs)[\\/]') { return $false }
    if ($_.Name -match '\.(map|d\.ts|d\.mts|d\.cts)$') { return $false }
    if (($relp -notmatch '[\\/]') -and ($_.Name -match '^(README.*\.md|CHANGELOG\.md)$')) { return $false }
    return $true
  }
  foreach ($pf in $pkgFiles) {
    $relp = $pf.FullName.Substring($dshPkgSrc.Length + 1)
    $dst = Join-Path $dshOuter $relp
    New-Item -ItemType Directory -Force (Split-Path -Parent $dst) | Out-Null
    Copy-Item -LiteralPath $pf.FullName -Destination $dst -Force
  }
  Write-Host "dsh package files: $($pkgFiles.Count)"

  # 5) 依赖闭包（排除嵌套的 @deepseek-ai/dsh 自身）
  $n = 0
  foreach ($rel in (Get-Content -LiteralPath $keepFile)) {
    if (-not $rel) { continue }
    if ($rel.StartsWith("@deepseek-ai/dsh/")) { continue }
    $src = Join-Path $KernelNodeModules ($rel -replace "/", "\")
    $dst = Join-Path $target ($rel -replace "/", "\")
    New-Item -ItemType Directory -Force (Split-Path -Parent $dst) | Out-Null
    Copy-Item -LiteralPath $src -Destination $dst -Force
    $n++
  }
  Write-Host "kernel dependencies: $n"

  # 6) Android 兼容补丁 overlay
  $overlayFiles = Get-ChildItem -LiteralPath $OverlayDir -Recurse -File
  foreach ($f in $overlayFiles) {
    $rel = $f.FullName.Substring($OverlayDir.Length + 1)
    if ($rel -eq "README.md") { continue }
    $dst = Join-Path $target $rel
    New-Item -ItemType Directory -Force (Split-Path -Parent $dst) | Out-Null
    Copy-Item -LiteralPath $f.FullName -Destination $dst -Force
  }
  Write-Host "overlay files: $($overlayFiles.Count)"

  # 7) 清单
  $files = @(Get-ChildItem -LiteralPath $stage -Recurse -File | Where-Object { $_.Name -ne "PAYLOAD-MANIFEST.json" -and $_.FullName -notlike "$keepFile" })
  $manifest = [ordered]@{
    kernel = $KernelVersion
    revision = (Get-Date -Format "yyyyMMddHHmmss")
    source = "DeepSeek Harness $KernelVersion desktop kernel (win-x64 payload) + Workbuddy Agent Android compatibility patches"
    entries = $files.Count
    nodeInJniLibs = $true
  }
  [IO.File]::WriteAllText((Join-Path $stage "PAYLOAD-MANIFEST.json"), ($manifest | ConvertTo-Json -Depth 4), (New-Object System.Text.UTF8Encoding($false)))

  # 8) 压缩：清单条目放最前，DshManager 顺序扫描可立即命中
  $tmpOut = "$OutZip.tmp"
  if (Test-Path -LiteralPath $tmpOut) { Remove-Item -LiteralPath $tmpOut -Force }
  $fs = [IO.File]::Open($tmpOut, 'Create')
  $archive = New-Object System.IO.Compression.ZipArchive($fs, [System.IO.Compression.ZipArchiveMode]::Create, $false)
  try {
    $all = @(Get-Item -LiteralPath (Join-Path $stage "PAYLOAD-MANIFEST.json"))
    $all += @(Get-ChildItem -LiteralPath $stage -Recurse -File | Where-Object { $_.FullName -ne $keepFile -and $_.Name -ne "PAYLOAD-MANIFEST.json" -and $_.FullName -notlike "*\dshroot\*" })
    $all += @(Get-ChildItem -LiteralPath $stage -Recurse -File | Where-Object { $_.FullName -ne $keepFile -and $_.Name -ne "PAYLOAD-MANIFEST.json" -and $_.FullName -like "*\dshroot\*" })
    foreach ($f in $all) {
      $rel = $f.FullName.Substring($stage.Length).TrimStart('\', '/') -replace '\\', '/'
      $entry = $archive.CreateEntry($rel, [System.IO.Compression.CompressionLevel]::Optimal)
      $es = $entry.Open(); $s = [IO.File]::OpenRead($f.FullName)
      try { $s.CopyTo($es) } finally { $s.Dispose(); $es.Dispose() }
    }
  } finally { $archive.Dispose(); $fs.Dispose() }
  Move-Item -LiteralPath $tmpOut -Destination $OutZip -Force
  Write-Host ("==> {0}: {1} files, {2:N1} MB ({3:N1} MiB)" -f $OutZip, $files.Count, ((Get-Item -LiteralPath $OutZip).Length / 1MB), ((Get-Item -LiteralPath $OutZip).Length / 1MB))
} finally {
  Remove-Item -LiteralPath $stage -Recurse -Force -ErrorAction SilentlyContinue
}
