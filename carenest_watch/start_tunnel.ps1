param(
    [int]$Port = 8080,
    [ValidateSet("auto", "cloudflared", "pinggy")]
    [string]$Provider = "auto"
)

$ErrorActionPreference = "Stop"
$Cloudflared = "C:\Program Files (x86)\cloudflared\cloudflared.exe"
if (-not (Test-Path $Cloudflared)) {
    $CloudflaredCmd = Get-Command cloudflared -ErrorAction SilentlyContinue
    if ($CloudflaredCmd) {
        $Cloudflared = $CloudflaredCmd.Source
    } else {
        $Cloudflared = $null
    }
}

$UseCloudflared = ($Provider -eq "cloudflared") -or ($Provider -eq "auto" -and $null -ne $Cloudflared)

if ($UseCloudflared -and $Cloudflared) {
    Write-Host "Đang mở Cloudflare Tunnel tới http://localhost:$Port ..." -ForegroundColor Green
    Write-Host "Khi thấy URL https://...trycloudflare.com, hãy chạy:" -ForegroundColor Yellow
    Write-Host "  .\deploy_watch.ps1 -ApiBaseUrl `"https://<url>/api/v1`"" -ForegroundColor Cyan
    & $Cloudflared tunnel --no-autoupdate --url "http://localhost:$Port"
    exit $LASTEXITCODE
}

$AskPassBat = Join-Path $env:TEMP "pinggy_empty_pass.bat"
"@echo off`r`necho." | Set-Content -Path $AskPassBat -Encoding Ascii

$env:SSH_ASKPASS = $AskPassBat
$env:SSH_ASKPASS_REQUIRE = "force"

Write-Host "Đang mở Pinggy tunnel tới http://localhost:$Port ..." -ForegroundColor Green
Write-Host "Khi thấy URL https://...free.pinggy.net, hãy chạy:" -ForegroundColor Yellow
Write-Host "  .\deploy_watch.ps1 -ApiBaseUrl `"https://<url>/api/v1`"" -ForegroundColor Cyan

ssh -T -p 443 -o StrictHostKeyChecking=no -o TCPKeepAlive=yes -o ServerAliveInterval=15 -o ServerAliveCountMax=3 -R0:localhost:$Port a.pinggy.io
