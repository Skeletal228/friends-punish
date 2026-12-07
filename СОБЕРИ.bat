@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo Friends Punish 2.1.0
echo Авторы: MrRiving, SaSha_SaSha_3089
echo.
java -version 2>&1 | findstr /C:"25." >nul
if errorlevel 1 (
  echo ОШИБКА: для Minecraft 26.3 нужен JDK 25.
  echo Проверь JAVA_HOME и PATH, затем запусти файл снова.
  pause
  exit /b 1
)
call gradlew.bat --stop
if errorlevel 1 goto failed
call gradlew.bat clean build
if errorlevel 1 goto failed
if exist "build\libs\friends-punish-2.1.0.jar" (
  echo.
  echo СБОРКА УСПЕШНА.
  echo Файл: build\libs\friends-punish-2.1.0.jar
  echo Положи его в папку mods Minecraft 26.3.
  explorer build\libs
  pause
  exit /b 0
)
:failed
echo.
echo Сборка не завершилась успешно. Сохрани полный текст ошибки Gradle.
pause
exit /b 1
