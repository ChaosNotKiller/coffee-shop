@echo off
setlocal EnableExtensions
cd /d "%~dp0"

rem ---------- Database defaults ----------
if not defined DB_HOST set "DB_HOST=localhost"
if not defined DB_PORT set "DB_PORT=3306"
if not defined DB_USERNAME set "DB_USERNAME=root"
if not defined DB_PASSWORD set "DB_PASSWORD=12345678"

rem ---------- AI assistant config (optional) ----------
if not defined OPENAI_BASE_URL set "OPENAI_BASE_URL=https://dashscope.aliyuncs.com/compatible-mode/v1"
if not defined OPENAI_API_KEY set "OPENAI_API_KEY="
if not defined OPENAI_MODEL set "OPENAI_MODEL=deepseek-v4.1-flash-1214"

rem ---------- Find the jar matching the version declared in pom.xml ----------
set "APP_VERSION="
for /f "tokens=2 delims=<> " %%V in ('findstr /r /c:"<version>v" pom.xml 2^>nul') do if not defined APP_VERSION set "APP_VERSION=%%V"

set "JAR="
if defined APP_VERSION if exist "target\coffee-shop-%APP_VERSION%.jar" set "JAR=%CD%\target\coffee-shop-%APP_VERSION%.jar"

if not defined JAR (
    if defined APP_VERSION (
        echo [coffee-shop] target\coffee-shop-%APP_VERSION%.jar not found, building...
    ) else (
        echo [coffee-shop] No runnable jar found under target, building...
    )
    where mvn >nul 2>nul
    if errorlevel 1 (
        echo [coffee-shop] Maven not found. Package the project in IDEA first ^(Maven -^> package^), or install Maven and add it to PATH.
        pause
        exit /b 1
    )
    call mvn -q -DskipTests package
    if errorlevel 1 (
        echo [coffee-shop] Build failed. See the Maven output above.
        pause
        exit /b 1
    )
    if defined APP_VERSION if exist "target\coffee-shop-%APP_VERSION%.jar" set "JAR=%CD%\target\coffee-shop-%APP_VERSION%.jar"
    if not defined JAR (
        for /f "delims=" %%F in ('dir /b /o-d "target\coffee-shop-*.jar" 2^>nul') do if not defined JAR set "JAR=%CD%\target\%%F"
    )
)

if not defined JAR (
    echo [coffee-shop] Build finished but no runnable jar was found.
    pause
    exit /b 1
)

set "AI_KEY_STATE=not set"
if defined OPENAI_API_KEY if not "%OPENAI_API_KEY%"=="" set "AI_KEY_STATE=set"

echo [coffee-shop] DB: %DB_USERNAME%@%DB_HOST%:%DB_PORT%/coffee_shop
echo [coffee-shop] AI: model=%OPENAI_MODEL%, api-key=%AI_KEY_STATE%
if not "%AI_KEY_STATE%"=="set" echo [coffee-shop] AI key is not set: AI chat returns 503, normal ordering still works.
echo [coffee-shop] Starting %JAR%
java -jar "%JAR%" %*
set "EXIT_CODE=%ERRORLEVEL%"
if not "%EXIT_CODE%"=="0" (
    echo [coffee-shop] Application exited with code %EXIT_CODE%.
    pause
)
exit /b %EXIT_CODE%
