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
call node_modules\.bin\wrangler.cmd deploy --config wrangler.prod.toml --name bike-weather-api-prod --dry-run
if errorlevel 1 goto fail
echo OK - Simulation terminee. Aucun deploiement pendant les tests.
echo Connexion au compte Cloudflare de production.
call node_modules\.bin\wrangler.cmd whoami
if errorlevel 1 goto login
choice /c ON /n /m "Le bon compte est-il affiche ? O=oui N=connexion navigateur "
if errorlevel 2 goto login
if errorlevel 1 goto confirm
goto fail
:login
call node_modules\.bin\wrangler.cmd login
if errorlevel 1 goto fail
call node_modules\.bin\wrangler.cmd whoami
if errorlevel 1 goto fail
:confirm
echo Verifier le compte et le forfait Free avant de confirmer.
echo PROD - verifier Firebase Production, quotas et compte Cloudflare.
echo Aucune action sur le Worker DEV.
choice /c PN /n /m "P=publier bike-weather-api-prod uniquement N=annuler "
if errorlevel 2 goto cancel
if not errorlevel 1 goto cancel
call node_modules\.bin\wrangler.cmd deploy --config wrangler.prod.toml --name bike-weather-api-prod
if errorlevel 1 goto fail
echo OK - Publication PROD. Au premier deploiement, ajouter HEIGIT_API_KEY dans Cloudflare.
goto done
:cancel
echo Publication annulee.
:done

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
