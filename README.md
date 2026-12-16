# Bazary

Application Android de suivi du budget familial, pensée pour Madagascar.
Montants en **ariary (Ar)**, interface en français.

## Fonctionnalités (v0.3.10)

- Splash vidéo au démarrage, avec son (tap pour passer) ; splash de Noël affiché du 1er décembre au 6 janvier
- Icône et thème reprenant l'identité du splash : or, vert, crème
- Saisie des dépenses et revenus, avec catégories et notes
- Tableau de bord : solde du mois, revenus, dépenses
- Budgets mensuels par catégorie avec barres de progression et alerte de dépassement
- Reprise automatique des budgets du mois précédent
- Dépenses récurrentes (loyer, abonnements, factures) générées automatiquement
- **Marché & Menus** (Budgets → *Marché & Menus*) :
  - menu familial hebdomadaire (Lundi → Dimanche, 5 adultes + 3 enfants) éditable
  - liste des courses par rayon avec cases à cocher, quantités et prix estimés/réels
  - validation directe du panier coché en dépense *Alimentation*
  - budget prévisionnel hebdomadaire par rayon
- Rapports : camembert par catégorie et évolution sur 6 mois
- **Chat** (onglet ex-Foyer) : discussion entre les membres (avec confirmation avant suppression), avec un résumé
  automatique par l'IA (décisions, montants évoqués, tâches) affiché dans un
  **casier latéral**
  - **notifications façon Messenger** : aperçu des nouveaux messages, appui pour ouvrir le chat,
    badge de non-lus sur l'onglet ; vérification en temps réel et toutes les 15 min app fermée
- Assistant IA (Groq) : questions sur les données, le menu et les courses, propositions de transaction à valider (multi-devises)
  - **recherche web gratuite** (`browser_search`) quand une info récente ou externe est nécessaire
  - **taux de change du jour** Ariary / Euro / Dollar, actualisés automatiquement chaque jour
  - rendu **Markdown** propre des réponses (gras, listes, tableaux, code…)
  - la conversation est **conservée** après redémarrage de l'application
- Export CSV partageable vers Excel / Drive / mail
- Devise réglable (MGA, EUR, USD), thème clair/sombre
- **Connexion Google obligatoire** au lancement (vrai logo + bouton Google
  officiel) ; une fois connecté, l'app reste utilisable hors ligne
- ⚙️ Réglages → Connexion Google : compte, bouton « Se connecter avec Google »
  si déconnecté, « Se déconnecter », et section **Diagnostic** repliable
  (empreinte SHA-1 de l'APK, état de Google Play Services, rapport à copier)
- ⚙️ Réglages → Assistant IA : interrupteur visible, recherche web activable,
  configuration de la clé Groq et du modèle repliée sous « Configurer la clé
  de l'assistant »

## Installation sur le téléphone

1. Transfère l'APK (`Bazary-latest.apk` ou la version reçue par WhatsApp) sur
   le téléphone (câble USB, Drive, WhatsApp…).
2. Ouvre le fichier depuis le téléphone.
3. Autorise « Installer des applications inconnues » pour l'application utilisée
   (Fichiers, Chrome, etc.).
4. Lance **Bazary**.

Alternative avec ADB (débogage USB activé) :

```
adb install -r Bazary-latest.apk
```

Lien stable pour la famille (toujours la dernière version) :

```
https://github.com/OMI-IK/bazary/releases/latest/download/Bazary-latest.apk
```

Chaque release contient l'APK versionnée (`Bazary-0.3.10.apk`) et une copie
`Bazary-latest.apk`, donc ce lien ne change jamais. QR code à scanner :
`docs/qr-bazary-latest.png` (carte imprimable : `docs/Installer-Bazary-QR.pdf`).

Pour les versions suivantes, voir « Mise à jour intégrée à Bazary » (la voie
par défaut) ou « Mise à jour de l'application (Obtainium) » si tu préfères.

## Mise à jour de l'application (Obtainium, facultatif)

**Obtainium** (<https://obtainium.imranr.dev>) reste possible en complément :
il suit les Releases du dépôt et propose les nouvelles versions. Depuis la
0.3.4, Bazary sait aussi se mettre à jour tout seul (section
« Mise à jour intégrée à Bazary »), donc Obtainium n'est plus nécessaire.

Rôles de chaque service :

- **Firebase (`bazary-mg`)** : comptes Google et synchronisation des données du
  foyer entre téléphones. Ne distribue pas l'application.
- **GitHub (`OMI-IK/bazary`)** : héberge le code et les APK (Releases).
  GitHub Actions compile l'APK à chaque tag.
- **Obtainium** (sur le téléphone) : surveille les Releases, télécharge l'APK
  et la passe à l'installeur Android.

Installer sur un nouveau téléphone (une seule fois) :

1. Ouvrir <https://obtainium.imranr.dev>, télécharger et installer Obtainium
   (autoriser « Installer des applications inconnues » pour le navigateur).
2. Obtainium → « + »/Ajouter → coller `https://github.com/OMI-IK/bazary` →
   **Ajouter**.
3. Appuyer sur l'entrée **Bazary** → **Installer**.
4. Autoriser : notifications, installation d'applications inconnues pour
   Obtainium, et désactiver l'optimisation de batterie pour Obtainium.
5. Ouvrir Bazary → « Se connecter avec Google » : les données du foyer
   reviennent automatiquement.

Préparation (déjà faite le 15/12/2026) :

1. Code poussé sur <https://github.com/OMI-IK/bazary> (public).
2. Workflow `.github/workflows/release.yml` : à chaque tag `v*` poussé,
   GitHub Actions compile l'APK release et crée la release GitHub avec
   `Bazary-<version>.apk` et `Bazary-latest.apk` en pièces jointes.
   - version déduite du tag : `v0.3.2` → `versionName 0.3.2`,
     `versionCode 302` (major×10000 + minor×100 + patch) ;
   - secrets du dépôt utilisés : `RELEASE_KEYSTORE_BASE64`,
     `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`
     (clé debug actuelle, pour rester compatible avec les téléphones déjà
     installés) et `GROQ_API_KEY`.
3. Sur chaque téléphone (facultatif si tu utilises la mise à jour intégrée) :
   Obtainium installé, app ajoutée avec l'URL `https://github.com/OMI-IK/bazary`,
   vérification en arrière-plan toutes les 6 h, installation des mises à jour
   autorisée et Obtainium exempté de l'optimisation de batterie.

Publier une nouvelle version :

```
git add -A
git commit -m "Bazary 0.3.3"
git tag v0.3.3
git push origin main --tags
```

Quelques minutes plus tard la release apparaît ; chaque téléphone la reçoit
soit au lancement de Bazary (vérification intégrée, au plus une fois par 12 h),
soit à la prochaine vérification d'Obtainium (au plus 6 h, ou en ouvrant
Obtainium → « Vérifier et mettre à jour »).

### Build release local (avant publication)

Le build local doit porter le **même numéro que le futur tag** :

1. Incrémenter `versionCode` et `versionName` dans `app/build.gradle.kts`.
   Formule du code : `major × 10000 + minor × 100 + patch`
   (ex. `0.3.10` → `310`). La dernière release publiée est **`v0.3.10`** ;
   le prochain build doit donc être au minimum `0.3.11` (`311`).
2. Lancer `build-release.bat`, ou directement :
   `powershell -NoProfile -ExecutionPolicy Bypass -File tools\build-release-local.ps1`.
   Le script compile la release, lit la version dans Gradle et met à jour
   **`Bazary-<version>.apk`** et **`Bazary-latest.apk`** à la racine.
3. Vérifier avant d'envoyer :
   `aapt2 dump badging Bazary-latest.apk` (versionCode/versionName) puis
   `apksigner verify --print-certs Bazary-latest.apk`.
4. `Bazary-debug.apk` est réservé aux tests sur émulateur/téléphone : ne pas
   le confondre avec la release. Les anciens APK versionnés peuvent rester à
   la racine comme archive ; seul `Bazary-latest.apk` doit toujours pointer
   sur la dernière version.
5. Une fois la release GitHub publiée, remplacer `Bazary-<version>.apk` et
   `Bazary-latest.apk` locaux par les APK **téléchargés depuis la release** :
   ils portent alors le même SHA-256 que la version diffusée, et le dossier
   local ne peut plus induire en erreur.

À savoir :

- le `versionCode` doit augmenter, sinon Android refuse la mise à jour. Le
  tag s'en charge ; ne pas réinstaller une APK locale plus ancienne ;
- l'APK doit être signée avec **la même clé** que la version installée
  (aujourd'hui la clé de debug de cette machine, fournie à la CI via les
  secrets). Pour une diffusion durable, créer la clé release (section
  suivante) : il faudra alors une réinstallation unique sur chaque téléphone ;
- Android demande toujours une confirmation avant d'installer (sauf
  téléphone rooté) : Obtainium affiche la notification, l'utilisateur tape
  « Installer ». C'est un appui par mise à jour, pas seulement la première
  fois. Seul le Play Store peut installer silencieusement (compte
  développeur payant).

### Mise à jour intégrée à Bazary (sans Obtainium)

Depuis la 0.3.4, Bazary vérifie lui-même la dernière release de
`OMI-IK/bazary` au lancement (au plus une fois par 12 h) : si une version
plus récente existe, il affiche « Mise à jour disponible », télécharge l'APK
et ouvre l'installeur Android.

Depuis la 0.3.8, la vérification tourne aussi **en arrière-plan toutes les
15 heures** : si une nouvelle release existe, une notification « Mise à jour
disponible » apparaît même quand l'app est fermée ; un appui ouvre directement
la boîte de mise à jour. Le rythme de 15 h est volontairement espacé pour ne
pas déranger le foyer (et pour ménager la limite de requêtes de GitHub).

Une même version ne peut pas se mettre à jour « toute seule » : Android exige
l'installation d'un APK dès qu'une ligne de code ou une ressource change. Les
applications comme Messenger semblent changer sans mise à jour parce que le
Play Store installe les nouvelles versions en arrière-plan et parce qu'une
partie de leur contenu vient du serveur. Ici, sans Play Store, chaque mise à
jour demande un appui sur « Installer » (sauf téléphone rooté). Réinstaller un
APK portant le **même** `versionCode` est techniquement accepté en sideload,
mais l'app ne peut pas savoir qu'il est plus récent sans identifiant de build :
ce n'est pas recommandé.

C'est la voie la plus simple pour la famille, Obtainium devient facultatif :

1. installer Bazary une première fois à la main (APK reçue par WhatsApp ou
   depuis la page Releases) ;
2. à la première mise à jour, autoriser Bazary à installer des applications
   (Réglages → Applications → Bazary → Installer des applications inconnues) ;
3. ensuite, un appui sur « Mettre à jour » à chaque nouvelle version.

## Clé de signature release

Aujourd'hui l'APK est signée avec la clé **debug**. Elle suffit pour tester,
mais une clé release dédiée est nécessaire pour des mises à jour durables.

### 1. Créer la clé (une seule fois)

```
powershell -ExecutionPolicy Bypass -File tools\make_keystore.ps1
```

Le script utilise le `keytool` d'Android Studio et :

- crée `bazary-release.jks` à la racine ;
- demande les mots de passe (masqués) et le nom du certificat ;
- écrit `keystore.properties` (ignoré par git, lu par la build) ;
- affiche les empreintes SHA-1 / SHA-256 à déclarer dans Firebase.

⚠️ Sauvegarder `bazary-release.jks` **et** `keystore.properties` hors du PC
(coffre, Drive privé…). Sans eux, les installations existantes ne peuvent plus
être mises à jour.

### 2. Compiler en release

```
build-release.bat
```

ou `gradlew.bat :app:assembleRelease`. Le résultat est copié dans
`Bazary-release.apk`. Si `keystore.properties` est absent, la build retombe sur
la clé debug (pratique pour tester, à éviter pour diffuser).

### 3. Déclarer l'empreinte release dans Firebase

1. Récupérer le SHA-1 : sortie de `make_keystore.ps1`, ou
   `keytool -list -v -keystore bazary-release.jks -alias bazary`.
2. Console Firebase → Paramètres du projet → `mg.bazary.budget` → **Ajouter une
   empreinte SHA-1** (garder aussi l'empreinte debug pour les builds de test).
3. Retélécharger `app/google-services.json`, recompiler.
4. Vérifier dans Google Cloud → Identifiants qu'un client OAuth **Android** avec
   cette empreinte existe (voir la section suivante).

Sans cette déclaration, la connexion Google fonctionne en debug mais échoue en
release (erreur `[28444]` ou `DEVELOPER_ERROR`).

### 4. Passer les téléphones en release

La clé release étant différente de la clé debug, Android refuse l'installation
par-dessus : désinstaller Bazary, puis installer l'APK release. Les données
synchronisées avec le compte Google reviennent ; les données purement locales
sont perdues (faire un export CSV avant).

## Assistant IA et discussion du foyer

La clé Groq est **intégrée à l'application** (via `local.properties`, embarquée
dans l'APK au build). Aucune saisie n'est nécessaire au premier lancement.
Elle peut être remplacée dans ⚙️ Réglages → Assistant IA → déplier
« Configurer la clé de l'assistant » (section repliée par défaut, discrète).

Modèle par défaut : `openai/gpt-oss-120b` (compatible outils).

Dans l'onglet **Chat** :

- onglet *Discussion* : chaque membre choisit son nom au premier message et
  écrit dans le fil commun. La puce **Résumé IA** (avec le nombre de nouveaux
  messages) ouvre un **casier latéral** contenant le résumé : décisions,
  montants et tâches. L'IA le met à jour automatiquement tous les 8 nouveaux
  messages, ou sur demande avec « Résumer maintenant » ;
- onglet *Assistant* : questions sur le budget, propositions de transaction à
  valider, recherche web gratuite si une info récente est nécessaire, taux de
  change du jour (Ariary / Euro / Dollar) et rendu Markdown des réponses. La
  conversation est conservée après redémarrage.

⚠️ La clé embarquée est extractible de l'APK : ce montage convient à un APK
privé, pas à une publication sur le Play Store.

## Données et partage entre téléphones

Les données sont stockées **localement** (Room/SQLite) : transactions, budgets,
récurrents et messages du foyer.

Firebase est configuré pour le projet `bazary-mg` (app Android `mg.bazary.budget`,
Google Sign-In activé, Firestore créé en `africa-south1`,
`app/google-services.json` intégrée au build). L'empreinte SHA-1 de l'APK
installée doit figurer dans Firebase : voir « Connexion Google (erreur 28444)
— résolu ».

Juste après le splash, l'application demande la **connexion Google**
(Credential Manager + Firebase Auth) : elle est **obligatoire** pour utiliser
l'app (pas de bouton « Continuer sans compte »). Une fois connecté, le compte
est synchronisé entre les téléphones via Firestore (`households/main/...`) :
catégories, transactions, budgets, dépenses récurrentes et discussion du
foyer. Les modifications distantes arrivent en temps réel, les modifications
locales sont envoyées par lots.

Les données restent stockées localement (Room) : après la connexion, dépenses,
budgets, foyer, etc. sont accessibles **hors ligne**. La session Firebase est
conservée : au lancement hors ligne l'app s'ouvre directement. Depuis
⚙️ Réglages → Connexion Google, on peut se déconnecter (l'app revient à
l'écran de connexion obligatoire) ou se reconnecter.

## Connexion Google (erreur 28444) — résolu

`[28444] Developer console is not set up correctly` signifie que Google Play
Services refuse l'application : le couple **package + empreinte SHA-1** n'est
pas reconnu par un client OAuth **Android** du projet Google Cloud auquel
appartient le client web utilisé comme `serverClientId`.

### Cause trouvée le 15/12/2026

Le compte Google possède plusieurs projets Firebase. La même application
`mg.bazary.budget` avec la même empreinte SHA-1
(`C3:B8:…:33:58`) avait été enregistrée dans **deux** projets :

- `bazary-mg` (n° `125583567241`) : le projet réellement utilisé par l'app
  (c'est de là que vient `default_web_client_id`) ;
- `bazary-buy` (n° `437181799685`) : projet parasite qui détenait le client
  OAuth **Android** correspondant.

Firebase signalait d'ailleurs un conflit « empreinte SHA-1 + package déjà
utilisée ». Le client web de `bazary-mg` n'avait donc **aucun** client Android
associé dans son propre projet → erreur 28444.

### Correctif appliqué

1. Suppression de l'empreinte SHA-1 de l'app `mg.bazary.budget` dans
   **bazary-buy** (Firebase → Paramètres → application → certificat).
2. Suppression du client OAuth **Android** orphelin dans **bazary-buy**
   (Google Cloud → Identifiants).
3. Création du client OAuth **Android** dans **bazary-mg** :
   nom `Bazary Android`, package `mg.bazary.budget`, empreinte
   `C3:B8:DF:54:51:9F:21:5C:9D:41:07:7D:B0:37:AB:1D:52:91:33:58`.
   ID obtenu :
   `125583567241-c4cc7huni9slibfagk91lqlu6kasvr5b.apps.googleusercontent.com`.
4. `app/google-services.json` retéléchargé : il contient désormais deux
   `oauth_client` — le client **Android** (`client_type: 1`) et le client
   **Web** (`client_type: 3`, toujours `default_web_client_id`).
   Ancienne version conservée en `app/google-services.json.bak-0.3.0`.

### Procédure de contrôle (pour mémoire)

1. Console Firebase → `bazary-mg` → Paramètres → `mg.bazary.budget` :
   l'empreinte SHA-1 de l'APK installée doit y figurer (⚙️ Réglages →
   Connexion Google dans l'app pour la lire / copier le diagnostic).
2. Google Cloud → projet `bazary-mg` → **Google Auth Platform → Clients** :
   un client **Android** `mg.bazary.budget` + SHA-1, et le client **Web**
   `125583567241-bcqc6dlacvpqkn4ptsn12p4ulgb02tmg.apps.googleusercontent.com`,
   dans le **même projet**.
3. Écran de consentement : nom d'app + e-mail renseignés, portées `openid`,
   `email`, `profile`. Le projet `bazary-mg` est **en production** (pas besoin
   d'utilisateurs test).
4. API **Identity Toolkit** (Firebase Authentication) activée.
5. Logs en cas de doute :
   `adb logcat | findstr /i "28444 CredentialManager GoogleIdToken"`.

⚠️ À chaque nouvelle empreinte (clé release), répéter : ajouter le SHA-1 dans
Firebase `bazary-mg`, vérifier/créer le client Android correspondant,
retélécharger `google-services.json`, recompiler.

**Testé le 15/12/2026** sur un ZTE Blade A35 Core (Android 13) via ADB sans
fil : `Bazary-debug.apk` (0.3.0/3) → Foyer → « Qui écrit ? » → « Se connecter
avec Google » → choix du compte → consentement → « Connecté : Odilon Michel
Lahiniriko ». Compte confirmé dans ⚙️ Réglages → Connexion Google et conservé
après redémarrage de l'app. Plus aucune erreur `[28444]`.

**Version 0.3.1 (4)** : connexion obligatoire au lancement, bloc « Connexion
Google » des Réglages (compte + « Se déconnecter »), sections « Diagnostic »
et « Configurer la clé de l'assistant » repliables. Testé sur le même
téléphone : déconnexion → écran obligatoire sans « Continuer sans compte » →
reconnexion Google → retour à l'accueil, compte retrouvé, aucune erreur log.

## Technique

- Kotlin + Jetpack Compose + Material 3
- Room (SQLite), DataStore, coroutines/Flow
- WorkManager : notifications du chat, taux de change quotidiens, mises à jour
- Media3 ExoPlayer pour le splash vidéo
- OkHttp pour l'API Groq (compatible OpenAI, tool calling) et les taux de change
- AGP 9.5, Gradle 9.6, compileSdk 37, minSdk 26
- Injection de dépendances manuelle (`AppContainer`)

### Compiler

```
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
gradlew.bat :app:assembleDebug
```

ou double-cliquer `build-apk.bat`.

Pour une APK release (signée avec `keystore.properties`, voir « Clé de
signature release ») :

```
build-release.bat
```

### Icônes et logo

Le logo est **vectoriel** : source `logo-vectorise.svg` à la racine, convertie en
`res/drawable/ic_bazary_logo.xml` (logo complet), `ic_launcher_background.xml`
et `ic_launcher_foreground.xml` (icône adaptative). Aucun PNG n'est nécessaire
(minSdk 26). Les anciens scripts `tools\make_icons.ps1` et
`tools\make_logo_asset.ps1` et le fichier `logo d'app.jpg` ne servent plus
qu'à d'anciennes versions.

Le **wordmark horizontal** est `bazary-wordmark.svg` : le B-symbole (barres or,
reflet) est intégré au mot, sans tuile. Sa version fond sombre est
`bazary-wordmark-sombre.svg`. Les deux sont converties en
`res/drawable/ic_bazary_wordmark.xml` et `ic_bazary_wordmark_sombre.xml`, puis
affichées par `BrandWordmark` dans l'en-tête de l'accueil (choix automatique
selon le thème). Les pistes de recherche (tuile + mot, barres évidées, etc.)
sont conservées dans `design/` avec `design/preview.html` et
`design/mock-header.html` ; les aperçus de l'app sur émulateur sont
`design/apercu-app-clair.png` et `design/apercu-app-nuit.png`, et la maquette
initiale `design/maquette-bazary.png`.

### Structure

```
app/src/main/java/mg/bazary/budget/
  ai/          client Groq, outils financiers, moteur et résumés
  core/        montants, devises, dates
  data/auth/   connexion Google (Firebase Auth + Credential Manager),
               diagnostic de connexion (empreinte SHA-1, codes d'erreur)
  data/db/     entités et DAO Room
  data/prefs/  réglages DataStore (dont l'historique de l'assistant)
  data/rates/  taux de change du jour (EUR/USD → MGA) et worker quotidien
  data/repo/   dépôts (transactions, budgets, récurrents, chat)
  data/sync/   synchronisation du compte entre téléphones (Firestore)
  data/update/ vérification des versions GitHub, téléchargement de l'APK,
               notification de mise à jour et worker toutes les 15 h
  data/export/ export CSV
  domain/      agrégations et calculs
  notifications/ notifications du chat (canal, Messager, deep link)
  ui/          écrans Compose + ViewModels
               (auth : écran de connexion, bouton Google officiel ;
                components : MarkdownText, en-tête de page ;
                foyer : discussion + casier latéral du résumé IA)
```

## À traiter à la prochaine session

- [x] **Connexion Google** : erreur `[28444] Developer console is not set
  correctly` sur l'écran de connexion.
  - *Cause trouvée le 15/12/2026* : la même empreinte SHA-1 + package existait
    dans deux projets Firebase (`bazary-mg` et `bazary-buy`). Le client OAuth
    Android vivait dans `bazary-buy` tandis que l'app utilisait le client web
    de `bazary-mg` → conflit.
  - *Correctif appliqué* : empreinte retirée de `bazary-buy`, client Android
    orphelin supprimé, client Android `Bazary Android` créé dans `bazary-mg`
    (`125583567241-c4cc7huni9slibfagk91lqlu6kasvr5b`), `google-services.json`
    retéléchargé (contient désormais client Android + client web). Détail dans
    « Connexion Google (erreur 28444) — résolu ».
  - *Dans l'app* : message d'erreur explicite, empreinte SHA-1 de l'APK
    installée affichée avec « Copier le diagnostic » ; ⚙️ Réglages →
    Connexion Google montre compte, version, état Play Services et empreinte.
- [x] **Logo de l'application** : le vrai logo remplace le « B » de l'écran de
  connexion (`ui/auth/SignInGate.kt`), extrait de `logo d'app.jpg` avec fond
  transparent via `tools/make_logo_asset.ps1`.
- [x] **Logo Google officiel** : bouton « Continuer avec Google » conforme aux
  règles de marque (`ui/auth/GoogleSignInButton.kt`, « G » multicolore dans
  `res/drawable/ic_google_g.xml`), repris aussi dans « Qui écrit ? » du Chat.
- [x] **Résumé de l'IA** : il a sa propre section dans le Chat. La puce
  « Résumé IA » (avec compteur de nouveaux messages) ouvre un casier latéral
  avec le résumé, son état et le bouton « Résumer maintenant ».
- [x] **Mise à jour hors Play Store** : mise à jour **intégrée à Bazary**
  (vérification GitHub, téléchargement atomique, installeur) depuis la 0.3.4, testée de
  bout en bout sur le téléphone (0.3.4 → 0.3.5). Obtainium reste une
  alternative facultative. La signature release est câblée
  (`tools\make_keystore.ps1`, `build-release.bat`) : restent à lancer le script
  et à déclarer l'empreinte release dans Firebase.
- [x] **Fiabilisation & UI (0.3.6)** :
  - synchronisation Firestore non bloquante hors ligne avec gestion d'erreurs dans `SyncRepository` ;
  - identifiants déterministes des catégories par défaut (`SeedData`) ;
  - confirmation avant de vider la discussion du foyer ;
  - prise en charge des devises (`MGA`, `EUR`, `USD`) dans les outils de l'Assistant IA ;
  - harmonisation de la palette crème/sable Material 3 (`surfaceContainer*`), onglet « Journal » sur 1 ligne, puce « Résumé IA » non tronquée.
- [x] **Marché & Menus** : menu familial de la semaine (5 adultes + 3 enfants), liste de courses par rayon synchronisée, budget prévisionnel et enregistrement direct en dépense *Alimentation*.
- [x] **Bazary 0.3.7** :
  - notifications du chat façon Messenger (aperçu, tap → chat, badge non-lus), temps réel + worker 15 min app fermée ;
  - recherche web gratuite de l'IA (`browser_search` Groq) + interrupteur dans les réglages ;
  - taux de change du jour Ariary / Euro / Dollar (open.er-api.com), outil `get_exchange_rates` pour l'IA, actualisation au lancement et worker quotidien ;
  - rendu Markdown des réponses de l'IA et du résumé (gras, listes, tableaux, code) ;
  - conversation de l'assistant conservée après redémarrage (DataStore `bazary_assistant`) ;
  - splash de Noël (1er déc → 6 jan) et son du splash remis ;
  - adaptations petit écran : pendant la saisie, les rangées secondaires se retirent et l'auto-scroll se refait à la fermeture du clavier.
- [x] **Correctif 0.3.8** : la compilation release échouait sur `lintVitalRelease`
  (`registerForActivityResult` sans `androidx.fragment`, inutile en Compose) →
  remplacé par `requestPermissions` ; et le logo de l'application s'affiche
  désormais en grande icône des notifications (la petite icône reste un
  pictogramme monochrome, imposé par Android). Les deux variantes
  (`assembleDebug` et `assembleRelease`) sont vérifiées avant chaque tag.
  - vérification des mises à jour en arrière-plan toutes les 15 h + notification.
- [x] **Bazary 0.3.9** : nouveau logo vectoriel (`logo-vectorise.svg` → ressources
  `ic_bazary_logo`, `ic_launcher_background`, `ic_launcher_foreground`) ;
  tous les PNG de logo sont retirés des ressources, l'icône adaptative et
  l'écran de connexion utilisent le même SVG.
- [x] **Bazary 0.3.10** : wordmark V2 (`bazary-wordmark.svg`) intégré à l'en-tête
  de l'accueil : le B-symbole (barres or, reflet) devient la première lettre du
  mot, sans tuile, avec variante nuit `bazary-wordmark-sombre.svg`. Corrige aussi
  le titre « Bienvenue dans Bazary » illisible en thème sombre.

## Prochaines étapes

- [ ] **Sécurité — clé Groq exposée** : `GROQ_API_KEY` est compilée dans
  `BuildConfig` et se retrouve donc dans l'APK publié sur GitHub (vérifié dans
  `Bazary-0.3.10.apk` : `gsk_…` présent dans les `.dex`). Le dépôt et les
  releases étant publics, la clé est extractible par n'importe qui — d'autant
  que la 0.3.9 et les versions antérieures ont déjà été diffusées.
  À faire, par ordre de robustesse :
  1. régénérer la clé sur <https://console.groq.com> et n'utiliser l'ancienne
     que pour les tests locaux ;
  2. à terme, déplacer l'appel Groq derrière un petit proxy (Cloudflare Worker
     ou équivalent) qui garde la clé côté serveur : l'APK ne contient plus
     qu'une URL ;
  3. en attendant, surveiller la consommation du compte Groq.
  Rappel : la clé vient de `local.properties` (non versionné) ; ne jamais
  l'écrire dans un fichier suivi, ni publier un APK « démo » sans l'avoir
  vidée.
- [ ] Restreindre les règles Firestore aux comptes Google de la famille
- [ ] Synchroniser aussi les réglages du foyer et le résumé IA
- [ ] Import des notifications bancaires et SMS
- [ ] Scan de reçus (OCR ML Kit)
- [ ] Verrouillage biométrique
- [ ] Traduction malgache
- [ ] Tests unitaires et APK release signé
