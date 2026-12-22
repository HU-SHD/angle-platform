param(
    [switch]$SkipTests,
    [switch]$Installer
)

$ErrorActionPreference = "Stop"
$Root = $PSScriptRoot
Set-Location $Root

function Require-Tool($Name, $Hint) {
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "未找到 $Name。$Hint"
    }
}

Write-Host "==> 检查构建环境" -ForegroundColor Cyan
Require-Tool "java" "请安装 JDK 17 或更高版本，并把 bin 加入 PATH。"
Require-Tool "mvn" "请安装 Apache Maven 3.9+。"
Require-Tool "jpackage" "请安装带 jpackage 的 JDK 17+（Oracle JDK / Temurin 均可）。"
java -version
jpackage --version

$MvnArgs = @("clean", "package")
if ($SkipTests) {
    $MvnArgs += "-DskipTests"
}
Write-Host "==> Maven 构建" -ForegroundColor Cyan
& mvn @MvnArgs
if ($LASTEXITCODE -ne 0) {
    throw "Maven 构建失败。"
}

$Jar = Join-Path $Root "target\angle-platform.jar"
if (-not (Test-Path $Jar)) {
    throw "没有生成 $Jar"
}

$Dist = Join-Path $Root "dist"
$Stage = Join-Path $Root "build\jpackage-input"
if (Test-Path $Dist) {
    Remove-Item $Dist -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $Stage | Out-Null
Copy-Item $Jar (Join-Path $Stage "angle-platform.jar") -Force

$Common = @(
    "--name", "AnglePlatform",
    "--app-version", "1.1.0",
    "--vendor", "Angle Platform",
    "--description", "项目目录扫描、YAML 空结构生成与常用格式转换工具",
    "--copyright", "Copyright (c) 2026 Angle Platform contributors",
    "--input", $Stage,
    "--main-jar", "angle-platform.jar",
    "--main-class", "com.angleplatform.AnglePlatformApp",
    "--icon", (Join-Path $Root "packaging\angle.ico"),
    "--java-options", "-Dfile.encoding=UTF-8",
    "--add-modules", "java.desktop,java.logging,java.xml,java.naming,java.sql,jdk.charsets",
    "--dest", $Dist
)

Write-Host "==> 生成便携版 app-image（自带 Java 运行时）" -ForegroundColor Cyan
& jpackage @Common --type app-image
if ($LASTEXITCODE -ne 0) {
    throw "jpackage app-image 失败。"
}

$AppDir = Join-Path $Dist "AnglePlatform"
$Exe = Join-Path $AppDir "AnglePlatform.exe"
if (-not (Test-Path $Exe)) {
    throw "没有生成启动器：$Exe"
}
$Zip = Join-Path $Dist "AnglePlatform-1.1.0-portable.zip"
if (Test-Path $Zip) {
    Remove-Item $Zip -Force
}
Write-Host "==> 压缩便携版" -ForegroundColor Cyan
Compress-Archive -Path $AppDir -DestinationPath $Zip -CompressionLevel Optimal
Write-Host "便携版：$Zip" -ForegroundColor Green

if ($Installer) {
    Write-Host "==> 生成 Windows EXE 安装包（需要 WiX 3.x）" -ForegroundColor Cyan
    $InstallerArgs = $Common + @(
        "--type", "exe",
        "--win-dir-chooser",
        "--win-menu",
        "--win-shortcut",
        "--win-per-user-install",
        "--install-dir", "AnglePlatform"
    )
    & jpackage @InstallerArgs
    if ($LASTEXITCODE -ne 0) {
        throw "jpackage installer 失败。请安装 WiX Toolset 3.x（candle.exe / light.exe）后重试。"
    }
    Write-Host "安装包已输出到 $Dist" -ForegroundColor Green
}

Write-Host ""
Write-Host "完成。可双击运行：" -ForegroundColor Green
Write-Host "  $Exe"
Write-Host "或分发压缩包：" -ForegroundColor Green
Write-Host "  $Zip"
