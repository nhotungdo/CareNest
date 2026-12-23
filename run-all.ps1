$root = $PSScriptRoot
Start-Process powershell -WorkingDirectory (Join-Path $root 'carenest_backend') -ArgumentList '-NoExit', '-Command', '.\run-dev.ps1'
Start-Process powershell -WorkingDirectory (Join-Path $root 'carenest_web\carenest_web') -ArgumentList '-NoExit', '-Command', 'npm run dev'
