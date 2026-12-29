@echo off
setlocal EnableExtensions
cd /d "%~dp0"

if not defined DB_HOST set "DB_HOST=localhost"
if not defined DB_PORT set "DB_PORT=3306"
if not defined DB_USERNAME set "DB_USERNAME=root"
if not defined DB_PASSWORD set "DB_PASSWORD=12345678"

set "JAR="
for /f "delims=" %%F in ('dir /b /o-d "target\coffee-shop-*.jar" 2^>nul') do if not defined JAR set "JAR=%CD%\target\%%F"

if not defined JAR (
    echo [coffee-shop] No jar found under target, building...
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
    for /f "delims=" %%F in ('dir /b /o-d "target\coffee-shop-*.jar" 2^>nul') do if not defined JAR set "JAR=%CD%\target\%%F"
)

if not defined JAR (
    echo [coffee-shop] Build finished but no runnable jar was found.
    pause
    exit /b 1
)

echo [coffee-shop] DB: %DB_USERNAME%@%DB_HOST%:%DB_PORT%/coffee_shop
echo [coffee-shop] Starting %JAR%
java -jar "%JAR%" %*
set "EXIT_CODE=%ERRORLEVEL%"
if not "%EXIT_CODE%"=="0" (
    echo [coffee-shop] Application exited with code %EXIT_CODE%.
    pause
)
exit /b %EXIT_CODE%
