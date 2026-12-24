$ErrorActionPreference = "Stop"

$pluginDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$manifestPath = Join-Path $pluginDir "manifest.json"
$configPath = Join-Path $pluginDir "config.json"
$outputPath = Join-Path $pluginDir "video_episodes_local.videoexclusive"

foreach ($required in @($manifestPath, $configPath)) {
    if (-not (Test-Path -LiteralPath $required)) {
        throw "Missing required plugin file: $required"
    }
}

if (Test-Path -LiteralPath $outputPath) {
    Remove-Item -LiteralPath $outputPath -Force
}

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$zip = [System.IO.Compression.ZipFile]::Open($outputPath, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
        $zip,
        $manifestPath,
        "manifest.json",
        [System.IO.Compression.CompressionLevel]::Optimal
    ) | Out-Null

    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
        $zip,
        $configPath,
        "config.json",
        [System.IO.Compression.CompressionLevel]::Optimal
    ) | Out-Null
}
finally {
    $zip.Dispose()
}

Write-Host "Built plugin archive: $outputPath"
