@if "%DEBUG%"=="" @echo off
@rem ##########################################################################
@rem
@rem  MQTT WoL Master/Slave - Build Release APK, SHA-256 & GitHub Release
@rem  Target: https://github.com/sergio-isidoro/Wake-On-Lan_APP_Master-Slave
@rem
@rem ##########################################################################

if "%OS%"=="Windows_NT" setlocal enabledelayedexpansion

set "APP_HOME=%~dp0"
if "%APP_HOME:~-1%"=="\" set "APP_HOME=%APP_HOME:~0,-1%"
set "REPO_OWNER=sergio-isidoro"
set "REPO_NAME=Wake-On-Lan_APP_Master-Slave"
set "REPO_URL=https://github.com/%REPO_OWNER%/%REPO_NAME%.git"
set "GRADLE_FILE=%APP_HOME%\app\build.gradle.kts"
set "DIST_DIR=%APP_HOME%\dist"

@rem Detect Explorer double-click with no CLI args
set "INTERACTIVE_PAUSE=0"
if "%~1"=="" echo %cmdcmdline% | find /i "/c " >nul && set "INTERACTIVE_PAUSE=1"

set "CLI_VERSION="
set "CLEAN_BUILD=0"
set "SKIP_BUILD=0"
set "IS_DRAFT=0"
set "RELEASE_NOTES="
set "CLI_MODE=0"

call :parse_args %*
if !ERRORLEVEL! equ 2 goto end_ok
if !ERRORLEVEL! neq 0 goto fail

if not exist "%GRADLE_FILE%" (
    echo ERROR: Could not locate app\build.gradle.kts at "%GRADLE_FILE%". 1>&2
    goto fail
)

@rem Read current versionName and versionCode from app/build.gradle.kts
set "CUR_VER="
set "CUR_CODE="
for /f "usebackq tokens=1,2 delims==" %%A in (`powershell -NoProfile -Command "$c = Get-Content -Raw '%GRADLE_FILE%'; if ($c -match 'versionName\s*=\s*\"([^\"]+)\"') { 'VER=' + $matches[1] }; if ($c -match 'versionCode\s*=\s*(\d+)') { 'CODE=' + $matches[1] }"`) do (
    if "%%A"=="VER" set "CUR_VER=%%B"
    if "%%A"=="CODE" set "CUR_CODE=%%B"
)

if not defined CUR_VER (
    echo ERROR: Could not parse versionName from app\build.gradle.kts. 1>&2
    goto fail
)
if not defined CUR_CODE set "CUR_CODE=1"

@rem Suggest next patch version
for /f "usebackq delims=" %%S in (`powershell -NoProfile -Command "$v = '%CUR_VER%'.Split('.'); if ($v.Length -eq 3 -and $v[2] -match '^\d+$') { $v[2] = [string]([int]$v[2] + 1); $v -join '.' } else { '%CUR_VER%.1' }"`) do set "SUGGESTED_VER=%%S"

set "NEW_VER=%CLI_VERSION%"
set "BUMP_VERSION=1"

if "%SKIP_BUILD%"=="1" if not defined NEW_VER (
    set "NEW_VER=%CUR_VER%"
    set "BUMP_VERSION=0"
)

if not defined NEW_VER (
    echo.
    echo Current version : %CUR_VER% ^(versionCode %CUR_CODE%^)
    echo Target repo     : https://github.com/%REPO_OWNER%/%REPO_NAME%
    echo.
    set /p "NEW_VER=Enter new release version (default: %SUGGESTED_VER%): "
    set "NEW_VER=!NEW_VER: =!"
    if not defined NEW_VER set "NEW_VER=%SUGGESTED_VER%"
)

@rem Strip leading 'v' or 'V' if typed
if /i "!NEW_VER:~0,1!"=="v" set "NEW_VER=!NEW_VER:~1!"
set "TAG_NAME=v!NEW_VER!"

set /a NEW_CODE=%CUR_CODE% + 1
if "!NEW_VER!"=="%CUR_VER%" (
    set "NEW_CODE=%CUR_CODE%"
    set "BUMP_VERSION=0"
)

echo.
echo === MQTT WoL Release ===
echo Version     : !NEW_VER! ^(tag: !TAG_NAME!, versionCode: !NEW_CODE!^)
echo Clean build : %CLEAN_BUILD%
echo Skip build  : %SKIP_BUILD%
echo Draft       : %IS_DRAFT%
echo.

@rem Update versionName & versionCode in app/build.gradle.kts (UTF-8 without BOM)
if "%BUMP_VERSION%"=="1" (
    echo Updating app\build.gradle.kts to versionName="!NEW_VER!", versionCode=!NEW_CODE!...
    powershell -NoProfile -ExecutionPolicy Bypass -Command "$p = '%GRADLE_FILE%'; $c = [System.IO.File]::ReadAllText($p); $c = [regex]::Replace($c, 'versionCode\s*=\s*\d+', 'versionCode = %NEW_CODE%'); $c = [regex]::Replace($c, 'versionName\s*=\s*\"[^\"]+\"', 'versionName = \"%NEW_VER%\"'); $enc = New-Object System.Text.UTF8Encoding($false); [System.IO.File]::WriteAllText($p, $c, $enc)"
    if !ERRORLEVEL! neq 0 (
        echo ERROR: Failed to update version in app\build.gradle.kts. 1>&2
        goto fail
    )
)

@rem Build release APK + .sha256 using gradlew.bat
if "%SKIP_BUILD%"=="0" (
    if "%CLEAN_BUILD%"=="1" (
        call "%APP_HOME%\gradlew.bat" -p "%APP_HOME%" clean :app:assembleRelease --rerun-tasks --no-configuration-cache --stacktrace
    ) else (
        call "%APP_HOME%\gradlew.bat" -p "%APP_HOME%" :app:assembleRelease --no-configuration-cache --stacktrace
    )
    if !ERRORLEVEL! neq 0 (
        echo ERROR: Gradle release build failed. 1>&2
        goto fail
    )
)

set "APK_PATH=%DIST_DIR%\MQTT_WoL_V!NEW_VER!.apk"
set "SHA_PATH=%APK_PATH%.sha256"

if not exist "%APK_PATH%" (
    for %%F in ("%DIST_DIR%\MQTT_WoL_V*.apk") do (
        if exist "%%~fF" set "APK_PATH=%%~fF"
    )
    set "SHA_PATH=!APK_PATH!.sha256"
)

if not exist "!APK_PATH!" (
    echo ERROR: Release APK not found in "%DIST_DIR%". Run without --skip-build. 1>&2
    goto fail
)

if not exist "!SHA_PATH!" (
    set "TARGET_HASH="
    for /f "skip=1 tokens=1" %%H in ('certutil -hashfile "!APK_PATH!" SHA256') do (
        if not defined TARGET_HASH set "TARGET_HASH=%%H"
    )
    if not defined TARGET_HASH (
        echo ERROR: Failed to compute SHA-256 for "!APK_PATH!". 1>&2
        goto fail
    )
    for %%F in ("!APK_PATH!") do set "APK_NAME=%%~nxF"
    >"!SHA_PATH!" echo !TARGET_HASH!  !APK_NAME!
)

set "SHA_VALUE="
for /f "usebackq tokens=1" %%H in ("!SHA_PATH!") do (
    if not defined SHA_VALUE set "SHA_VALUE=%%H"
)
for %%F in ("!APK_PATH!") do set "APK_FILE_NAME=%%~nxF"

echo Artifact    : !APK_PATH!
echo SHA-256     : !SHA_VALUE!
echo.

@rem Prepare release notes
if not defined RELEASE_NOTES (
    set "RELEASE_NOTES=MQTT WoL Master/Slave release !TAG_NAME!"
)

@rem Ensure git repository, commit version bump, create annotated tag, and push
where git >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo ERROR: 'git' is not installed or not in PATH. 1>&2
    goto fail
)

pushd "%APP_HOME%" || goto fail

if not exist ".git" (
    echo Initializing git repository and adding origin %REPO_URL%...
    git init -b main
    git remote add origin "%REPO_URL%"
)

git remote get-url origin >nul 2>&1
if !ERRORLEVEL! neq 0 (
    git remote add origin "%REPO_URL%"
)

if "%BUMP_VERSION%"=="1" (
    git add app/build.gradle.kts
    git diff --cached --quiet
    if !ERRORLEVEL! neq 0 (
        git commit -m "chore(release): !TAG_NAME!"
    )
)

git tag -f -a "!TAG_NAME!" -m "Release !TAG_NAME!"
if !ERRORLEVEL! neq 0 (
    popd
    echo ERROR: Failed to create git tag !TAG_NAME!. 1>&2
    goto fail
)

for /f "delims=" %%B in ('git rev-parse --abbrev-ref HEAD') do set "CUR_BRANCH=%%B"
echo Pushing branch !CUR_BRANCH! and tag !TAG_NAME! to origin...
git push origin "!CUR_BRANCH!"
git push origin "!TAG_NAME!" --force
if !ERRORLEVEL! neq 0 (
    echo WARNING: git push failed ^(check auth/network^). Continuing to GitHub Release step...
)

popd

@rem Try GitHub CLI ('gh') first if installed and authenticated
set "USED_GH=0"
where gh >nul 2>&1
if %ERRORLEVEL% equ 0 (
    gh auth status >nul 2>&1
    if !ERRORLEVEL! equ 0 (
        set "USED_GH=1"
        set "DRAFT_FLAG="
        if "%IS_DRAFT%"=="1" set "DRAFT_FLAG=--draft"
        echo Publishing release !TAG_NAME! via GitHub CLI ^(gh^)...
        gh release view "!TAG_NAME!" --repo "%REPO_OWNER%/%REPO_NAME%" >nul 2>&1
        if !ERRORLEVEL! equ 0 (
            gh release upload "!TAG_NAME!" "!APK_PATH!" "!SHA_PATH!" --repo "%REPO_OWNER%/%REPO_NAME%" --clobber
            if !ERRORLEVEL! neq 0 goto fail
        ) else (
            gh release create "!TAG_NAME!" "!APK_PATH!" "!SHA_PATH!" --repo "%REPO_OWNER%/%REPO_NAME%" --title "MQTT WoL !TAG_NAME!" --notes "!RELEASE_NOTES! (SHA-256: !SHA_VALUE!)" !DRAFT_FLAG!
            if !ERRORLEVEL! neq 0 goto fail
        )
    )
)

@rem Fallback to PowerShell GitHub REST API when 'gh' is not installed or not authenticated
if "%USED_GH%"=="0" (
    echo Publishing release !TAG_NAME! via GitHub REST API...
    set "MQTT_WOL_REPO_OWNER=%REPO_OWNER%"
    set "MQTT_WOL_REPO_NAME=%REPO_NAME%"
    set "MQTT_WOL_TAG=!TAG_NAME!"
    set "MQTT_WOL_APK=!APK_PATH!"
    set "MQTT_WOL_SHA=!SHA_PATH!"
    set "MQTT_WOL_SHA_VAL=!SHA_VALUE!"
    set "MQTT_WOL_APK_NAME=!APK_FILE_NAME!"
    set "MQTT_WOL_NOTES=!RELEASE_NOTES!"
    set "MQTT_WOL_DRAFT=%IS_DRAFT%"
    set "MQTT_WOL_ENV_FILE=%APP_HOME%\.env"

    powershell -NoProfile -ExecutionPolicy Bypass -Command ^
        "$ErrorActionPreference = 'Stop'; " ^
        "$owner = $env:MQTT_WOL_REPO_OWNER; " ^
        "$repo = $env:MQTT_WOL_REPO_NAME; " ^
        "$tag = $env:MQTT_WOL_TAG; " ^
        "$apk = $env:MQTT_WOL_APK; " ^
        "$sha = $env:MQTT_WOL_SHA; " ^
        "$shaVal = $env:MQTT_WOL_SHA_VAL; " ^
        "$apkName = $env:MQTT_WOL_APK_NAME; " ^
        "$draft = ($env:MQTT_WOL_DRAFT -eq '1'); " ^
        "$bodyText = $env:MQTT_WOL_NOTES + [Environment]::NewLine + [Environment]::NewLine + '**SHA-256 (' + $apkName + '):** `' + $shaVal + '`'; " ^
        "$token = $env:GITHUB_TOKEN; " ^
        "if (-not $token) { $token = $env:GH_TOKEN }; " ^
        "if (-not $token -and (Test-Path $env:MQTT_WOL_ENV_FILE)) { " ^
        "  foreach ($line in Get-Content $env:MQTT_WOL_ENV_FILE) { " ^
        "    if ($line -match '^\s*GITHUB_TOKEN\s*=\s*(.+)$') { $token = $matches[1].Trim().Trim([char]34).Trim([char]39); break } " ^
        "  } " ^
        "}; " ^
        "if (-not $token) { " ^
        "  try { " ^
        "    $credInput = \"protocol=https`nhost=github.com`n`n\"; " ^
        "    $credOut = $credInput | git credential fill 2>$null; " ^
        "    foreach ($l in $credOut) { if ($l -match '^password=(.+)$') { $token = $matches[1].Trim(); break } } " ^
        "  } catch {} " ^
        "}; " ^
        "if (-not $token) { " ^
        "  $sec = Read-Host -Prompt 'Enter GitHub Personal Access Token (repo scope)' -AsSecureString; " ^
        "  $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec); " ^
        "  $token = [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr); " ^
        "  [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr); " ^
        "}; " ^
        "if (-not $token) { throw 'GitHub token is required to publish a release.' }; " ^
        "$headers = @{ Authorization = ('Bearer ' + $token); Accept = 'application/vnd.github+json'; 'User-Agent' = 'MQTT-WoL-Release-Script'; 'X-GitHub-Api-Version' = '2022-11-28' }; " ^
        "$baseUrl = 'https://api.github.com/repos/' + $owner + '/' + $repo; " ^
        "$rel = $null; " ^
        "try { $rel = Invoke-RestMethod -Method Get -Uri ($baseUrl + '/releases/tags/' + $tag) -Headers $headers } catch { if ($_.Exception.Response.StatusCode.value__ -ne 404) { throw } }; " ^
        "$payload = @{ tag_name = $tag; name = ('MQTT WoL ' + $tag); body = $bodyText; draft = $draft; prerelease = $false } | ConvertTo-Json; " ^
        "if ($null -eq $rel) { " ^
        "  $rel = Invoke-RestMethod -Method Post -Uri ($baseUrl + '/releases') -Headers $headers -ContentType 'application/json; charset=utf-8' -Body $payload; " ^
        "  Write-Host ('Created release: ' + $rel.html_url); " ^
        "} else { " ^
        "  $rel = Invoke-RestMethod -Method Patch -Uri ($baseUrl + '/releases/' + $rel.id) -Headers $headers -ContentType 'application/json; charset=utf-8' -Body $payload; " ^
        "  Write-Host ('Updated release: ' + $rel.html_url); " ^
        "}; " ^
        "$uploadBase = ($rel.upload_url -replace '\{\?name,label\}$', ''); " ^
        "foreach ($fileInfo in @( @{ Path = $apk; Type = 'application/vnd.android.package-archive' }, @{ Path = $sha; Type = 'text/plain; charset=utf-8' } )) { " ^
        "  $fPath = $fileInfo.Path; " ^
        "  $fName = [System.IO.Path]::GetFileName($fPath); " ^
        "  $existing = $rel.assets | Where-Object { $_.name -eq $fName }; " ^
        "  if ($existing) { Invoke-RestMethod -Method Delete -Uri ($baseUrl + '/releases/assets/' + $existing.id) -Headers $headers | Out-Null }; " ^
        "  $uploadUri = $uploadBase + '?name=' + [Uri]::EscapeDataString($fName); " ^
        "  Write-Host ('Uploading asset: ' + $fName + ' ...'); " ^
        "  Invoke-RestMethod -Method Post -Uri $uploadUri -Headers $headers -ContentType $fileInfo.Type -InFile $fPath | Out-Null; " ^
        "}; " ^
        "Write-Host ''; Write-Host ('SUCCESS! Release published: ' + $rel.html_url);"
    if !ERRORLEVEL! neq 0 goto fail
)

echo.
echo Done! Release !TAG_NAME! is live at:
echo https://github.com/%REPO_OWNER%/%REPO_NAME%/releases/tag/!TAG_NAME!

:end_ok
set "EXIT_CODE=0"
goto finish

:fail
set "EXIT_CODE=%ERRORLEVEL%"
if "%EXIT_CODE%"=="0" set "EXIT_CODE=1"
echo. 1>&2
echo Release script failed. 1>&2

:finish
if "%INTERACTIVE_PAUSE%"=="1" if "%CLI_MODE%"=="0" pause
if "%OS%"=="Windows_NT" endlocal & exit /b %EXIT_CODE%
exit /b %EXIT_CODE%

:parse_args
if "%~1"=="" exit /b 0
if /i "%~1"=="--clean" (
    set "CLEAN_BUILD=1"
    set "CLI_MODE=1"
) else if /i "%~1"=="-c" (
    set "CLEAN_BUILD=1"
    set "CLI_MODE=1"
) else if /i "%~1"=="--skip-build" (
    set "SKIP_BUILD=1"
    set "CLI_MODE=1"
) else if /i "%~1"=="--draft" (
    set "IS_DRAFT=1"
    set "CLI_MODE=1"
) else if /i "%~1"=="--notes" (
    shift
    set "RELEASE_NOTES=%~1"
    set "CLI_MODE=1"
) else if /i "%~1"=="--help" (
    set "CLI_MODE=1"
    call :usage
    exit /b 2
) else if /i "%~1"=="-h" (
    set "CLI_MODE=1"
    call :usage
    exit /b 2
) else if "%~1"=="/?" (
    set "CLI_MODE=1"
    call :usage
    exit /b 2
) else (
    set "CLI_VERSION=%~1"
    set "CLI_MODE=1"
)
shift
goto parse_args

:usage
echo Usage: release_github.bat [version] [--clean] [--skip-build] [--draft] [--notes "text"] [--help]
echo.
echo   version       New version name (e.g. 1.2.0). Prompts interactively if omitted.
echo   --clean       Runs a clean Gradle release build before uploading.
echo   --skip-build  Skips Gradle build and uploads the existing dist\APK + .sha256.
echo   --draft       Creates the GitHub Release as a draft.
echo   --notes       Custom release notes text.
echo.
echo Token lookup order (when 'gh' CLI is not installed/authenticated):
echo   1. GITHUB_TOKEN environment variable
echo   2. GH_TOKEN environment variable
echo   3. .env file (GITHUB_TOKEN=...)
echo   4. Windows Credential Manager (git credential fill)
echo   5. Interactive secure prompt
exit /b 0
