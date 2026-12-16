@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ==========================================
echo       PaintballPlus - Maven Build
echo ==========================================
echo.
where mvn >nul 2>nul
if %errorlevel% neq 0 (
    echo [BLAD] Nie znaleziono Maven w PATH.
    echo Zainstaluj Maven albo dodaj mvn do zmiennej PATH.
    pause
    exit /b 1
)

echo Uruchamianie: mvn clean package
call mvn clean package
if %errorlevel% neq 0 (
    echo.
    echo [BLAD] Build zakonczyl sie niepowodzeniem.
    pause
    exit /b 1
)

echo.
echo [OK] Build zakonczony sukcesem!
echo Gotowy plugin znajduje sie w folderze: target\
echo.
pause
