$ErrorActionPreference = "Stop"

$PluginDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RepoRoot = Resolve-Path (Join-Path $PluginDir "..\..")
$ApiSrc = Join-Path $RepoRoot "app\src\main\java\com\glimpse\plugin\api"
$PluginSrc = Join-Path $PluginDir "src"
$Manifest = Join-Path $PluginDir "manifest.json"
$Config = Join-Path $PluginDir "config.json"
$OutFile = Join-Path $PluginDir "video_episodes_local.videoexclusive"

$SdkRoot = Join-Path $env:LOCALAPPDATA "Android\Sdk"
$BuildTools = Get-ChildItem (Join-Path $SdkRoot "build-tools") -Directory | Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
$PlatformJar = Get-ChildItem (Join-Path $SdkRoot "platforms") -Directory | Sort-Object Name -Descending | ForEach-Object { Join-Path $_.FullName "android.jar" } | Where-Object { Test-Path $_ } | Select-Object -First 1
$D8 = Join-Path $BuildTools "d8.bat"

$BuildDir = Join-Path $PluginDir "build_tmp"
$ApiClasses = Join-Path $BuildDir "api_classes"
$PluginClasses = Join-Path $BuildDir "plugin_classes"
$DexDir = Join-Path $BuildDir "dex"
$StageDir = Join-Path $BuildDir "stage"

if (Test-Path $BuildDir) { Remove-Item $BuildDir -Recurse -Force }
New-Item -ItemType Directory -Path $ApiClasses, $PluginClasses, $DexDir, $StageDir | Out-Null

$ApiSources = Get-ChildItem $ApiSrc -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName
$PluginSources = Get-ChildItem $PluginSrc -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName

javac -encoding UTF-8 --release 11 -d $ApiClasses $ApiSources
if ($LASTEXITCODE -ne 0) { throw "javac api failed" }
javac -encoding UTF-8 --release 11 -cp "$ApiClasses;$PlatformJar" -d $PluginClasses $PluginSources
if ($LASTEXITCODE -ne 0) { throw "javac plugin failed" }

$PluginClassFiles = Get-ChildItem $PluginClasses -Recurse -Filter "*.class" | Select-Object -ExpandProperty FullName
& $D8 --lib $PlatformJar --classpath $ApiClasses --output $DexDir $PluginClassFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Copy-Item $Manifest (Join-Path $StageDir "manifest.json")
Copy-Item $Config (Join-Path $StageDir "config.json")
Copy-Item (Join-Path $DexDir "classes.dex") (Join-Path $StageDir "classes.dex")

if (Test-Path $OutFile) { Remove-Item $OutFile -Force }
$ZipTmp = "$OutFile.zip"
if (Test-Path $ZipTmp) { Remove-Item $ZipTmp -Force }
Compress-Archive -Path (Join-Path $StageDir "*") -DestinationPath $ZipTmp -CompressionLevel Optimal
Move-Item $ZipTmp $OutFile

Remove-Item $BuildDir -Recurse -Force
Write-Host "Built $OutFile ($((Get-Item $OutFile).Length) bytes)"
