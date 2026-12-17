param([switch]$Export)
$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $repo 'mobile')
try {
    & npm.cmd run typecheck
    if($LASTEXITCODE -ne 0){throw 'Mobile TypeScript failed'}
    & npm.cmd test
    if($LASTEXITCODE -ne 0){throw 'Mobile tests failed'}
    & npx.cmd expo install --check
    if($LASTEXITCODE -ne 0){throw 'Expo dependency compatibility failed'}
    & npx.cmd --yes expo-doctor
    if($LASTEXITCODE -ne 0){throw 'Expo Doctor failed'}
    if($Export){
        & npm.cmd run bundle:check
        if($LASTEXITCODE -ne 0){throw 'Metro export failed'}
    }
} finally { Pop-Location }
