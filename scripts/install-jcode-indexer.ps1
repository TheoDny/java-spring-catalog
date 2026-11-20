# Download JCodeIndexer fat JAR (Java 21+) into tools/jcode-indexer/.
# Usage: pwsh -File scripts/install-jcode-indexer.ps1
#        pwsh -File scripts/install-jcode-indexer.ps1 -SkipIndex
param(
    [switch] $SkipIndex
)

$ErrorActionPreference = "Stop"

$VersionFile = Join-Path $PSScriptRoot "..\tools\jcode-indexer\VERSION"
$Version = (Get-Content -Raw $VersionFile).Trim()
$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$Dir = Join-Path $Root "tools\jcode-indexer"
$Jar = Join-Path $Dir "java-code-indexer.jar"
$Url = "https://github.com/Lincoln-cn/JCodeIndexer/releases/download/v$Version/java-code-indexer-$Version.jar"

New-Item -ItemType Directory -Force -Path $Dir | Out-Null
Write-Host "Downloading JCodeIndexer $Version"
Invoke-WebRequest -Uri $Url -OutFile $Jar -UseBasicParsing
Write-Host "Installed $Jar"

if ($SkipIndex) {
    return
}

if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw "java is not on PATH. Install a JDK 21+ then re-run with no -SkipIndex, or: java -jar `"$Jar`" --project-root `"$Root`" --index"
}

& java -jar $Jar --project-root $Root --index
& java -jar $Jar --project-root $Root --status
