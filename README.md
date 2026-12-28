# Bazary

Application Android de suivi du budget familial, pensée pour Madagascar.
Montants en **ariary (Ar)**, interface en français.

## Fonctionnalités (v0.3.13)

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
  - modèle vision `qwen/qwen3.8-27b` pour les images et PDF scannés (3 images max, 20 Mo)
- **Contribution au foyer** : chaque revenu (ponctuel ou récurrent) peut être attribué à un
  membre du foyer ; récapitulatif par membre dans les rapports, colonne *Contributeur* du CSV
  et outil `contributions_by_member` de l'assistant
- **Dictée vocale** dans le Chat et l'Assistant : reconnaissance Android par défaut, repli
  Groq Whisper (`whisper-large-v3-turbo`) si elle échoue, ou mode Whisper forçable dans les réglages
- **Pièces jointes éphémères** : jusqu'à 3 fichiers de 5 Mo par message (images compressées
  ~1280 px, PDF, texte, CSV, JSON, Markdown). Chat : le fichier reste sur le téléphone de
  l'émetteur sans date de suppression automatique ; à l'échéance de 7 jours, les copies
  partagées/cloud expirent et seules les métadonnées + descriptions Markdown sont
  synchronisées via Firestore. Assistant : 24 h en stockage local uniquement. La description
  Markdown et le texte extrait restent affichés dans la conversation
- **Mémoire de l'assistant** : mémoire personnelle privée par compte Google
  (`users/{uid}/assistant_memories`) et mémoire partagée du foyer
  (`households/main/shared_memories`), résumé roulant par compte, extraction automatique des
  souvenirs (catégories Profil, Préférences, Foyer, Finances, Projets, Documents, Autres),
  description Markdown des médias analysés, export/import Markdown depuis Réglages → Mémoire
- **Nouveautés** : pop-up unique par version après le splash et la connexion, cloche avec badge
  dans l'en-tête de l'Accueil, et entrée Réglages → Nouveautés (contenu `res/raw/whats_new.json`,
  acquittement par appareil)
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

Chaque release contient l'APK versionnée (`Bazary-0.3.13.apk`) et une copie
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
   (ex. `0.3.11` → `311`). La dernière release publiée est **`v0.3.10`** ;
   la version préparée est **`0.3.11` (`311`)** : après sa publication,
   passer à `0.3.12` (`312`).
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

Depuis la 0.3.11, ⚙️ Réglages → **Mise à jour** → « Vérifier les mises à
jour » lance la vérification immédiatement (sans attendre la limite de 12 h),
télécharge l'APK et propose l'installation ; si l'app est déjà à jour, un
message l'indique.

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

## Travailler sur deux postes (synchronisation et signature)

GitHub (`OMI-IK/bazary`) est la **source de vérité unique** : on ne s'échange pas le dossier du projet par copie, clé USB ou OneDrive. Chaque poste garde son propre clone, dans un chemin **ASCII hors OneDrive** (l'AGP refuse les chemins avec des accents, et les caches Gradle ne doivent pas être synchronisés).

Boucle quotidienne, sur chaque poste :

```powershell
git status --short --branch   # vérifier l'arbre de travail avant tout
git pull --rebase             # avant de commencer, et avant de pousser
# ... modifications, puis :
git add -A
git commit -m "..."
git push
```

Sur l'autre poste, `git pull --rebase` avant de reprendre (sans modifications non commitées). Le `push`/`pull` ne transporte **que du code source** : il ne modifie jamais la signature des APK et ne casse donc pas les mises à jour.

Fichiers locaux **non versionnés**, à copier une seule fois d'un poste à l'autre (coffre-fort ou Drive privé, jamais dans Git) :

- `local.properties` (`sdk.dir=…` et `groq.api.key`, ou variable d'environnement `GROQ_API_KEY`) ;
- `keystore.properties` + `bazary-release.jks` (clé release, voir section suivante) ;
- `~/.android/debug.keystore` **si** tu veux tester une installation « par-dessus » avec un APK debug compilé localement.

`app/google-services.json` est, lui, versionné dans ce dépôt : rien à recopier.

**Attention à la signature des builds locaux :** `Bazary-debug.apk` est signé avec le `debug.keystore` du poste qui compile. Sur un poste neuf, Gradle génère une clé différente de celle utilisée par les versions installées : Android refusera d'installer cet APK local en mise à jour. Ce build sert uniquement à valider la compilation. Si `build-apk.bat` / `build-release.bat` sont lancés sur un poste sans Android Studio à `C:\Program Files\Android\Android Studio\jbr`, utiliser directement `gradlew.bat` avec `JAVA_HOME` configuré (ou adapter ces scripts pour utiliser `%JAVA_HOME%`).

Pour publier une mise à jour, quel que soit le poste : incrémenter `versionCode`/`versionName` dans `app/build.gradle.kts`, pousser sur `main`, puis pousser **un seul** tag `vX.Y.Z` depuis **un seul** poste. GitHub Actions compile et signe l'APK avec les secrets du dépôt (`RELEASE_KEYSTORE_BASE64` etc.) : la signature reste identique sur tous les postes, et la mise à jour intégrée ou Obtainium fonctionne normalement.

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

### Pièces jointes, dictée et mémoire (0.3.11)

- **Dictée** : icône micro dans les deux composeurs. Mode `AUTO` (Android puis Whisper en
  repli), `SYSTEM` (Android seulement) ou `WHISPER` (Groq). Permission `RECORD_AUDIO`
  demandée à la première utilisation.
- **Pièces jointes** : trombone dans le Chat et l'Assistant (photo ou fichier). Les images
  sont recompressées en JPEG (~1280 px), les fichiers texte/CSV/JSON/Markdown sont lus
  localement, les PDF sont extraits avec PdfBox-Android et, s'ils sont scannés (sans couche
  texte), convertis en images pour le modèle vision. Avec le forfait **Spark gratuit**,
  les binaires du Chat restent locaux au téléphone émetteur : ils sont conservés tant que
  ce téléphone les garde. Le menu ⋮ de la discussion propose **Nettoyer les médias**
  (fichiers de plus de 7 jours, ou tous, avec la taille affichée) et « Vider la
  discussion ». À l'échéance de
  **7 jours**, le drapeau `expired` est propagé aux autres téléphones (qui affichent nom +
  description Markdown) et les éventuelles copies cloud sont retirées ; le binaire local de
  l'émetteur reste utilisable. Les binaires de l'Assistant sont supprimés après **24 h**.
  La description Markdown et le texte extrait restent dans la conversation et sont
  synchronisés via Firestore.
- **Mémoire** : accessible par Réglages → Mémoire de l'assistant ou par l'icône 🧠 de
  l'Assistant. Onglet *Moi (privé)* propre au compte Google connecté, onglet *Foyer
  (partagé)* visible par tous les membres. Chaque souvenir a une catégorie, un titre, un
  résumé et des détails Markdown ; ajout, modification, suppression, épinglage, export et
  import `.md`.
- **Apprentissage** : interrupteurs dans Réglages → Assistant IA (apprendre des
  conversations, partager les infos du foyer, retenir les infos des photos). L'extraction
  tourne en arrière-plan après les réponses ; seules les informations durables sont
  conservées. Le contexte de conversation est un résumé roulant daté par compte.
- **Nouveautés** : `res/raw/whats_new.json` contient la version, le titre et la liste des
  points ; la version acquittée est stockée localement (DataStore `bazary_whats_new`).

**État de la configuration Firebase (20/12/2026) :**

- Projet `bazary-mg` en forfait **Spark** (gratuit, sans carte bancaire) : Google Sign-In
  et Firestore (`africa-south1`) actifs.
- **Règles Firestore publiées** : `households/main/**` (transactions, budgets, chat,
  `chat_attachments`, `shared_memories`, etc.) est réservé aux 4 comptes Google du foyer
  via `isHouseholdMember()` ; `users/{uid}/**` (dont
  `users/{uid}/assistant_memories`) est réservé au propriétaire
  (`request.auth.uid == uid`). Pour ajouter un membre, compléter la liste des UID dans
  la console (Firestore → Règles).
- **Firebase Storage non activé** : la console exige le forfait Blaze (carte bancaire)
  pour créer le bucket `bazary-mg.firebasestorage.app`. Les binaires du Chat restent donc
  locaux au téléphone émetteur ; les mémoires (privées/partagées) et descriptions Markdown
  sont, elles, bien synchronisées via Firestore. Si Storage est activé plus tard, poser
  les règles Storage et la règle de cycle de vie 7 jours sur `households/main/ephemeral/`.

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
catégories, transactions, budgets, dépenses récurrentes, discussion du
foyer, métadonnées/descriptions des pièces jointes et mémoire partagée du
foyer ; la mémoire personnelle est dans `users/{uid}/assistant_memories`
(même compte Google = même mémoire après changement de téléphone). Les
modifications distantes arrivent en temps réel, les modifications locales sont
envoyées par lots.

Ne sont **pas** synchronisés via Firestore : les binaires des pièces jointes
du Chat (conservés sur le téléphone émetteur), les pièces jointes de
l'Assistant (24 h en local) et l'historique brut de conversation + résumé
roulant (DataStore local par compte). Les souvenirs durables extraits sont,
eux, dans Firestore.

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
- Coil (aperçu des images jointes), PdfBox-Android (extraction du texte des PDF)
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

### Tests JVM (sans émulateur)

Les écrans Compose se testent directement dans la JVM avec Robolectric,
sans émulateur ni téléphone (les AVD de l'émulateur ont été supprimés du PC
de dev, trop lourds ; la flotte d'appareils distants demande un abonnement) :

```
gradlew.bat :app:testDebugUnitTest
```

- `app/src/test/java/mg/bazary/budget/ui/settings/SettingsScreenTest.kt`
  monte l'écran Réglages seul, puis l'application complète (`BazaryRoot`) en
  appuyant sur l'engrenage comme sur le téléphone : c'est le harnais de
  reproduction du crash signalé à l'ouverture des Réglages. Il passe
  actuellement, donc le crash dépend de l'appareil (Play Services, compte
  connecté, certificat, données…).
- Autres tests : `StatsContributionTest` (récap des revenus par contributeur),
  `MemoryRepositoryParseTest` (export/import Markdown de la mémoire),
  `AssistantEngineMemoryTest` (extraction des souvenirs, portée privée/partagée)
  et `WhatsNewTest` (lecture de `res/raw/whats_new.json`).
- `TestApp.kt` initialise Firebase et WorkManager à la main (Robolectric ne
  lance pas leurs initialiseurs) ; `BazaryApp` est `open` pour être étendue
  par cette application de test.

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
  data/attachments/ pièces jointes éphémères (import, compression, PDF, purge locale)
  data/db/     entités et DAO Room (v4 : chat_attachments, memory_entries)
  data/prefs/  réglages DataStore (dont l'historique de l'assistant par compte)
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
                components : MarkdownText, en-tête de page, dictée vocale ;
                foyer : discussion + assistant + casier latéral du résumé IA ;
                memory : souvenirs privés/foyer et export/import Markdown ;
                update : boîte de mise à jour, téléchargement et installeur ;
                whatsnew : pop-up, cloche et boîte Nouveautés)
  res/raw/whats_new.json contenu de la boîte « Nouveautés » par version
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
- [x] **Bazary 0.3.11** :
  - contribution au foyer par membre sur les revenus et récurrents (récap rapports,
    CSV, outils IA `contributions_by_member` et `propose_transaction`) ;
  - dictée vocale hybride Android / Groq Whisper dans le Chat et l'Assistant ;
  - pièces jointes éphémères (5 Mo, 3 max, images compressées, PDF/texte extraits) :
    chat avec binaire conservé sur le téléphone émetteur, expiration 7 jours des
    copies partagées/métadonnées, assistant 24 h en local, purge au démarrage et
    toutes les 8 h, descriptions Markdown synchronisées via Firestore (Spark gratuit) ;
  - assistant multimodal (routage texte/vision, `browser_search` coupé en vision),
    historique et contexte roulant par compte Google ;
  - mémoire privée par UID et mémoire partagée du foyer, catégories, épinglage,
    auto-extraction des souvenirs, description des médias, export/import Markdown ;
  - pop-up Nouveautés unique par version, cloche avec badge sur l'Accueil et entrée
    Réglages → Nouveautés (`res/raw/whats_new.json`) ;
  - bouton Réglages → Mise à jour pour vérifier immédiatement, télécharger et
    installer une nouvelle version (la vérification de fond reste toutes les 15 h) ;
  - migration Room 3 → 4 explicite (`chat_attachments`, `memory_entries`), tests
    Robolectric préservés et version 0.3.11 (311).
- [x] **Mention du créateur et outillage Git (2026-12-28)** : la carte « À propos »
  des Réglages indique « Créé par LAHINIRIKO Odilon Michel — créateur des
  applications Bazary et KINTANA. ». Git for Windows 2.56.1 installé et configuré
  globalement (`Odilon Michel Lahiniriko <258292906+OMI-IK@users.noreply.github.com>`,
  `init.defaultBranch=main`, `pull.rebase=true`), GitHub CLI installé, workflow
  manuel `.github/workflows/build-test-signe.yml` pour des APK de test signés par
  la clé CI sans publication de release. `:app:compileDebugKotlin` et
  `:app:testDebugUnitTest` verts depuis une copie à chemin ASCII.
- [x] **Bazary 0.3.12** (`v0.3.12`, `57cbdba`) :
  - assistant sécurisé par proxy Cloudflare Worker `bazary-groq` (plus aucune
    clé API Groq dans l'APK, secret vérifié de bout en bout sur le téléphone) ;
  - journal de crash local (`core/CrashLog.kt`) copiable depuis Réglages →
    Diagnostic ;
  - mention du créateur dans « À propos ».
- [x] **Bazary 0.3.13** (`v0.3.13`, `e0c3d99`) :
  - synchronisation des réglages du foyer et du résumé IA (`households/main/meta/settings`) ;
  - verrouillage biométrique natif (`BiometricLockGate`, sans `androidx.fragment`) ;
  - import des notifications bancaires & SMS (`BankMessageParser`,
    `BankNotificationListenerService` opt-in, collage manuel dans Réglages) ;
  - scan de reçus OCR hors ligne via ML Kit (`ReceiptParser`, `ReceiptScanner`) ;
  - bascule **Français / Malagasy** en direct (`core/AppStrings.kt`,
    `res/values-mg/strings.xml`) ;
  - tests unitaires `ParsersTest` et `WhatsNewTest` mis à jour et verts.

## Prochaines étapes

- [x] **Crash à l'ouverture des Réglages (résolu)** : ne se reproduit plus
  sur le téléphone (2026-12-28). Le journal local `core/CrashLog.kt` reste en
  place dans Réglages → Diagnostic pour capturer toute erreur future.
- [ ] **Sécurité — clé Groq exposée (proxy implémenté, rotation en cours)** :
  `GROQ_API_KEY` était compilée dans `BuildConfig` jusqu'à la 0.3.11 et se
  retrouvait dans l'APK public (`Bazary-0.3.10.apk` : `gsk_…` dans les `.dex`).
  Le code ne l'embarque plus : `worker/groq-proxy.js` (Cloudflare Worker, offre
  gratuite) garde la clé côté serveur, vérifie le jeton Firebase du compte
  Google connecté, limite à 60 requêtes/minute par compte et peut exiger un
  `versionCode` minimal. L'APK reçoit seulement `BuildConfig.GROQ_PROXY_URL`
  (variable de dépôt `GROQ_PROXY_URL`), et une clé personnelle reste facultative
  dans les Réglages. Voir `worker/README.md`.
  Reste à faire (2026-12-28) :
  1. ~~créer la **nouvelle clé** sur <https://console.groq.com> et déployer le
     Worker avec `GROQ_API_KEY` en secret Cloudflare~~ (fait : Worker déployé sur
     `https://bazary-groq.bazary-groq-mg.workers.dev`, `observability.logs.enabled`
     ajouté dans `wrangler.jsonc`) ;
  2. ~~**corriger le secret `GROQ_API_KEY` du proxy `bazary-groq`**~~ (**résolu et
     vérifié le 2026-12-28**) :
     - cause trouvée grâce au diagnostic temporaire :
       `groq-key len=1 prefix=\u0016` (`Ctrl+V` / ASCII 22 enregistré par le
       prompt masqué PowerShell au lieu de la clé), ce qui provoquait un `400`
       vide (`connection=close`) sur `GET /models` et `POST /chat/completions` ;
     - code de diagnostic retiré de `worker/groq-proxy.js`, Worker propre
       redéployé (`a5b4bb73-c236-446c-8631-c6760a0d58ad`), vraie clé
       réenregistrée et **réponse de l'Assistant vérifiée de bout en bout sur le
       téléphone** (« Bonjour ! Comment puis-je vous aider aujourd’hui avec votre
       suivi de budget ? »).
  3. ~~déclarer la variable de dépôt `GROQ_PROXY_URL`~~ (fait :
     `https://bazary-groq.bazary-groq-mg.workers.dev`), publier la **0.3.12** et
     faire mettre à jour les 5 téléphones de la famille ;
  4. passer `MIN_CLIENT_VERSION=312` puis **révoquer l'ancienne clé** au plus
     tard après 7 jours (ou immédiatement en cas d'abus). Les versions
     obsolètes perdront seulement l'IA, jamais les données ni le budget.
  Ne jamais écrire de clé dans un fichier versionné ni dans un APK distribué.
- [x] Restreindre les règles Firestore aux comptes Google de la famille (dont
  `users/{uid}/**` réservé au propriétaire et `households/main/**` au foyer)
- [ ] Optionnel (nécessite Blaze + carte bancaire) : activer Firebase Storage
  (`bazary-mg.firebasestorage.app`) pour partager les binaires du chat entre
  téléphones, avec règles Storage et cycle de vie 7 jours sur
  `households/main/ephemeral/`
- [x] **Synchroniser aussi les réglages du foyer et le résumé IA** : document
  Firestore `households/main/meta/settings` (nom du foyer, devise, membres,
  `chatSummary`/`chatSummaryUpTo`) avec fusion par horodatage.
- [x] **Import des notifications bancaires et SMS** : `BankMessageParser`
  (MVola, Orange Money, Airtel Money, BNI, BOA, SG, BMOI), service opt-in
  `BankNotificationListenerService` et import manuel par collage dans les
  Réglages.
- [x] **Scan de reçus (OCR ML Kit)** : reconnaissance hors ligne via
  `com.google.mlkit:text-recognition:16.0.1` (`ReceiptParser`,
  `ReceiptScanner`) et bouton « Scanner un reçu (OCR) » dans l'écran de
  transaction.
- [x] **Verrouillage biométrique** : `BiometricLockGate` natif
  (`android.hardware.biometrics.BiometricPrompt`, sans dépendance
  `androidx.fragment`), interrupteur dans Réglages → Sécurité.
- [x] **Traduction malgache** : sélecteur **Français / Malagasy** en direct
  dans les Réglages (`core/AppStrings.kt`, `res/values-mg/strings.xml`).
- [x] **Tests unitaires et APK release signé** : tests JVM/Robolectric verts
  (dont `ParsersTest` pour SMS/OCR/i18n).
