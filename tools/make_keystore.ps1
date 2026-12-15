# Cree la cle de signature release de Bazary (a lancer une seule fois).
# - demande les mots de passe (masques) et les infos du certificat ;
# - ecrit bazary-release.jks a la racine ;
# - ecrit keystore.properties (ignore par git) lu par app/build.gradle.kts ;
# - affiche les empreintes SHA-1 / SHA-256 a declarer dans Firebase.
# Usage : powershell -ExecutionPolicy Bypass -File tools\make_keystore.ps1
$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$keystorePath = Join-Path $root "bazary-release.jks"
$propsPath = Join-Path $root "keystore.properties"

if (Test-Path $keystorePath) {
    Write-Error "Un keystore existe deja : $keystorePath`nNe le remplace pas : les telephones deja installes ne pourraient plus recevoir de mise a jour."
    exit 1
}

$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path (Join-Path $javaHome "bin\keytool.exe"))) {
    $javaHome = "C:\Program Files\Android\Android Studio\jbr"
}
$keytool = Join-Path $javaHome "bin\keytool.exe"
if (-not (Test-Path $keytool)) {
    Write-Error "keytool introuvable. Installe Android Studio ou definis JAVA_HOME."
    exit 1
}

function Read-Password([string]$prompt) {
    $secure = Read-Host $prompt -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}

Write-Host ""
Write-Host "Cle de signature release de Bazary" -ForegroundColor Cyan
Write-Host "Evite le caractere \ dans les mots de passe (fichier .properties)."
Write-Host ""

$alias = Read-Host "Alias de la cle [bazary]"
if ([string]::IsNullOrWhiteSpace($alias)) { $alias = "bazary" }

$storePass = Read-Password "Mot de passe du keystore (8 caracteres minimum)"
if ([string]::IsNullOrEmpty($storePass) -or $storePass.Length -lt 8) {
    Write-Error "Mot de passe trop court (8 caracteres minimum)."
    exit 1
}

$keyPass = Read-Password "Mot de passe de la cle (Entree = meme que le keystore)"
if ([string]::IsNullOrEmpty($keyPass)) { $keyPass = $storePass }

$dn = Read-Host "Nom du certificat [CN=Bazary, OU=Budget familial, O=Bazary, L=Antananarivo, C=MG]"
if ([string]::IsNullOrWhiteSpace($dn)) {
    $dn = "CN=Bazary, OU=Budget familial, O=Bazary, L=Antananarivo, C=MG"
}

& $keytool -genkeypair -v `
    -keystore $keystorePath `
    -storetype PKCS12 `
    -alias $alias `
    -keyalg RSA -keysize 4096 -validity 10000 `
    -storepass $storePass -keypass $keyPass `
    -dname $dn

if ($LASTEXITCODE -ne 0) {
    Write-Error "keytool a echoue (code $LASTEXITCODE)."
    exit 1
}

$props = @"
# Signature release de Bazary - NE PAS COMMITTER, NE PAS PERDRE.
storeFile=bazary-release.jks
storePassword=$storePass
keyAlias=$alias
keyPassword=$keyPass
"@
[System.IO.File]::WriteAllText($propsPath, $props, (New-Object System.Text.UTF8Encoding($false)))

Write-Host ""
Write-Host "Keystore      : $keystorePath" -ForegroundColor Green
Write-Host "Reglages      : $propsPath" -ForegroundColor Green
Write-Host ""
Write-Host "Empreintes a declarer dans Firebase (Parametres du projet > mg.bazary.budget >" -ForegroundColor Cyan
Write-Host "Ajouter une empreinte SHA-1), puis retelecharger google-services.json :" -ForegroundColor Cyan
& $keytool -list -v -keystore $keystorePath -alias $alias -storepass $storePass |
    Select-String "SHA1:|SHA256:"
Write-Host ""
Write-Host "IMPORTANT : sauvegarde bazary-release.jks ET keystore.properties hors du PC" -ForegroundColor Yellow
Write-Host "(coffre-fort, Drive prive...). Sans eux, plus aucune mise a jour n'est possible." -ForegroundColor Yellow
