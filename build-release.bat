@echo off
setlocal
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
call gradlew.bat :app:assembleRelease %*
if errorlevel 1 goto :error
copy /Y "app\build\outputs\apk\release\app-release.apk" "Bazary-release.apk" >nul
echo.
echo APK release genere : %CD%\Bazary-release.apk
if not exist "keystore.properties" (
  echo.
  echo ATTENTION : keystore.properties absent, l'APK est signee avec la cle debug.
  echo Lance tools\make_keystore.ps1 avant de diffuser une mise a jour.
)
goto :eof
:error
echo.
echo Echec de la compilation.
exit /b 1
