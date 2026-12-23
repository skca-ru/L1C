@echo off
REM Запуск приложения launcher1c
REM Требуется Java 21+ с модулями JavaFX
REM Скачайте JavaFX SDK с: https://gluonhq.com/products/javafx/

set JAVAFX_PATH=%JAVAFX_HOME%
if "%JAVAFX_PATH%"=="" set JAVAFX_PATH=lib\javafx

REM Имя JAR содержит версию — находим актуальный файл, не хардкодим его
set "APP_JAR="
for /f "delims=" %%f in ('dir /b /o-d "app\build\libs\launcher1c-*.jar" 2^>nul') do (
    if not defined APP_JAR set "APP_JAR=app\build\libs\%%f"
)
if not defined APP_JAR (
    echo ОШИБКА: JAR не найден. Соберите проект: .\gradlew.bat jar
    pause
    exit /b 1
)

echo Запуск: %APP_JAR%
java --module-path "%JAVAFX_PATH%\lib" --add-modules javafx.controls -jar "%APP_JAR%"
pause
