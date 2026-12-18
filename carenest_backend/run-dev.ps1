$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (-not $env:JAVA_HOME) {
    $candidates = @(
        (Get-ChildItem "$env:USERPROFILE\.vscode\extensions\redhat.java-*\jre\*" -Directory -ErrorAction SilentlyContinue | Select-Object -ExpandProperty FullName),
        "C:\Program Files\Android\Android Studio1\jbr"
    )
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path (Join-Path $candidate "bin\javac.exe"))) {
            $env:JAVA_HOME = $candidate
            break
        }
    }
}

$env:SPRING_CONFIG_IMPORT = 'file:./.env[.properties]'
$env:SPRING_PROFILES_ACTIVE = 'dev'

if (Test-Path "target\classes") {
    Get-ChildItem "target\classes" -Recurse -File -ErrorAction SilentlyContinue |
        Where-Object { $_.IsReadOnly } |
        ForEach-Object { $_.IsReadOnly = $false }
}

.\mvnw.cmd spring-boot:run
