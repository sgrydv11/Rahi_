param([ValidateSet('frontend','mobile')][string]$Project='frontend')
$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $repo $Project)
try {
    & npx.cmd --yes knip --reporter json
    $unusedCode=$LASTEXITCODE
    $entries=if($Project -eq 'mobile'){@('App.tsx','src')}else{@('src')}
    & npx.cmd --yes madge --extensions ts,tsx --ts-config tsconfig.json --circular @entries
    $cycles=$LASTEXITCODE
    if($unusedCode -ne 0 -or $cycles -ne 0){exit 1}
} finally { Pop-Location }
