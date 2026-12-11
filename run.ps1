param(
    [int]$Port = 8080
)

$ErrorActionPreference = "Stop"
$ProjectDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ProjectDir

New-Item -ItemType Directory -Force -Path "out" | Out-Null

$sources = Get-ChildItem -Path "src" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
Write-Host "Compiling Java sources..." -ForegroundColor Cyan
javac -encoding UTF-8 -d out $sources
if ($LASTEXITCODE -ne 0) {
    Write-Error "Compilation failed."
    exit $LASTEXITCODE
}

Write-Host "Starting TaskFlow on http://localhost:$Port ..." -ForegroundColor Green
java -cp out todo.Main $Port
