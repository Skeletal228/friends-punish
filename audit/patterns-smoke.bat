@echo off
setlocal
set ROOT=%~dp0..
set OUT=%TEMP%\friends-punish-pattern-test
if exist "%OUT%" rmdir /s /q "%OUT%"
mkdir "%OUT%"
javac -encoding UTF-8 -d "%OUT%" "%ROOT%\src\client\java\net\favouritefriends\punish\ChatLinePatterns.java" "%~dp0ChatLinePatternsSmoke.java"
if errorlevel 1 exit /b 1
java -cp "%OUT%" ChatLinePatternsSmoke
endlocal
