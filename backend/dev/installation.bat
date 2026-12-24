@echo off
setlocal
cd /d "%~dp0" || exit /b 1
set "WRANGLER_SEND_METRICS=false"
set "WRANGLER_HIDE_BANNER=true"
node -e "process.exit([24,26].includes(Number(process.versions.node.split('.')[0])) ? 0 : 1)"
if errorlevel 1 goto node_missing
echo Installation locale dans le dossier du Worker...
call npm.cmd ci --include=dev --include=optional --ignore-scripts --no-audit --no-fund
if errorlevel 1 goto fail
echo OK - Installation terminee. Lancer test.bat.

pause
exit /b 0
:node_missing
echo Installer Node.js 24 ou 26 puis ouvrir une nouvelle fenetre.
:fail
echo ECHEC - consulter le message ci-dessus et README.md.
pause
exit /b 1
