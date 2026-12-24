@echo off
setlocal
cd /d "%~dp0" || exit /b 1
set "WRANGLER_SEND_METRICS=false"
set "WRANGLER_HIDE_BANNER=true"
node -e "process.exit([24,26].includes(Number(process.versions.node.split('.')[0])) ? 0 : 1)"
if errorlevel 1 goto node_missing
if not exist "node_modules\.bin\wrangler.cmd" goto missing
node test.mjs
if errorlevel 1 goto fail
call node_modules\.bin\wrangler.cmd deploy --config wrangler.toml --name bike-weather-api-dev --dry-run
if errorlevel 1 goto fail
call node_modules\.bin\wrangler.cmd deploy --config wrangler.prod.toml --name bike-weather-api-prod --dry-run
if errorlevel 1 goto fail
echo OK - Simulation terminee. Aucun deploiement pendant les tests.

pause
exit /b 0
:node_missing
echo Installer Node.js 24 ou 26 puis ouvrir une nouvelle fenetre.
:fail
echo ECHEC - consulter le message ci-dessus et README.md.
pause
exit /b 1
:missing
echo Lancer installation.bat avant ce script.
goto fail
