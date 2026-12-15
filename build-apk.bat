@echo off
setlocal
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
call gradlew.bat :app:assembleDebug %*
if errorlevel 1 goto :error
copy /Y "app\build\outputs\apk\debug\app-debug.apk" "Bazary-debug.apk" >nul
echo.
echo APK genere : %CD%\Bazary-debug.apk
goto :eof
:error
echo.
echo Echec de la compilation.
exit /b 1
