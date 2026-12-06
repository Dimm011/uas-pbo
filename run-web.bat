@echo off
setlocal
cd /d "%~dp0"
if not exist out mkdir out
if not exist out\web mkdir out\web
if not exist lib mkdir lib
dir /s /b src\*.java > "%TEMP%\smartfood_sources.txt"
javac -encoding UTF-8 -d out @"%TEMP%\smartfood_sources.txt"
if errorlevel 1 exit /b 1
copy /Y web\index.html out\web\index.html >nul
java -cp "out;lib\*" smartfood.web.SmartFoodWebApp %*
