@echo off
setlocal DisableDelayedExpansion
cd /d "%~dp0" || exit /b 1
set "BW_UPLOAD_STORE=D:\BikeWeather-Security\bikeweather-upload.jks"
if not exist "%BW_UPLOAD_STORE%" (
  echo Cle d'envoi introuvable.
  exit /b 1
)
if not exist "src\release\google-services.json" (
  echo Configuration Firebase release absente.
  exit /b 1
)
set "BW_JDK="
if defined BW_JAVA_HOME call :candidate "%BW_JAVA_HOME%"
if defined JAVA_HOME call :candidate "%JAVA_HOME%"
call :candidate "%ProgramFiles%\Android\Android Studio\jbr"
for %%V in (21 17) do (
  for /d %%D in ("%USERPROFILE%\.jdks\*%%V*" "%ProgramFiles%\Eclipse Adoptium\jdk-%%V*" "%ProgramFiles%\Java\jdk-%%V*" "%ProgramFiles%\Microsoft\jdk-%%V*" "%ProgramFiles%\Amazon Corretto\jdk%%V*") do call :candidate "%%~fD"
)
if not defined BW_JDK (
  echo JDK 21 ou 17 introuvable. Installer Temurin JDK 21 ou definir BW_JAVA_HOME.
  exit /b 1
)
set "JAVA_HOME=%BW_JDK%"
echo JDK retenu : "%JAVA_HOME%"
"%JAVA_HOME%\bin\javac.exe" -version
call gradlew.bat "-Dorg.gradle.java.home=%JAVA_HOME%" --no-daemon --no-configuration-cache -q help
if errorlevel 1 exit /b 1
if /i "%~1"=="--check" exit /b 0
powershell.exe -NoProfile -Command "$ErrorActionPreference='Stop'; $s=Read-Host 'Mot de passe de la cle (saisie masquee)' -AsSecureString; try { $env:BW_UPLOAD_PASSWORD=[Net.NetworkCredential]::new('', $s).Password; & .\gradlew.bat ('-Dorg.gradle.java.home='+$env:JAVA_HOME) --no-daemon --no-configuration-cache -PbikeWeatherUpload bundleRelease; exit $LASTEXITCODE } finally { Remove-Item Env:BW_UPLOAD_PASSWORD -ErrorAction SilentlyContinue; $s.Dispose() }"
if errorlevel 1 exit /b 1
for %%F in ("build\outputs\bundle\release\*.aab") do (
  "%JAVA_HOME%\bin\jarsigner.exe" -J-Duser.language=en -verify "%%~fF" | findstr /C:"jar verified."
  if errorlevel 1 exit /b 1
  "%JAVA_HOME%\bin\keytool.exe" -J-Duser.language=en -printcert -jarfile "%%~fF" | findstr /C:"SHA256:"
  if errorlevel 1 exit /b 1
  echo AAB signe : %%~fF
  exit /b 0
)
echo AAB introuvable.
exit /b 1

:candidate
if defined BW_JDK exit /b 0
for %%B in (java javac jarsigner keytool) do if not exist "%~1\bin\%%B.exe" exit /b 0
"%~1\bin\javac.exe" -version 2>&1 | findstr /B /L /C:"javac 21." /C:"javac 17." >nul
if not errorlevel 1 set "BW_JDK=%~1"
exit /b 0
