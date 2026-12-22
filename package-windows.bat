@echo off
REM Сборка YouBlock.exe для Windows.
REM Нужен JDK 17 (полный, с утилитой jpackage) в PATH.
REM Результат: desktop\build\jpackage\output\YouBlock\YouBlock.exe

call gradlew.bat -c settings-desktop.gradle.kts :desktop:packageWindows
if errorlevel 1 (
    echo Сборка не удалась.
    exit /b 1
)
echo.
echo Готово: desktop\build\jpackage\output\YouBlock\YouBlock.exe
pause
