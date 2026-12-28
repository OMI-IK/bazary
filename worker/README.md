# Proxy Groq de Bazary (Cloudflare Worker)

L'APK de Bazary ne contient **aucune clé Groq**. Toutes les requêtes de
l'assistant, du résumé, de l'analyse d'images et de la dictée Whisper passent
par ce Worker, qui garde la clé dans un secret Cloudflare.

## Déploiement (offre gratuite Cloudflare)

1. Créer un compte sur <https://dash.cloudflare.com> puis un Worker
   (`Workers & Pages` → `Create` → `Hello World` → nom : `bazary-groq`).
2. Remplacer le code du Worker par `worker/groq-proxy.js` (ou déployer avec
   Wrangler : `npx wrangler deploy worker/groq-proxy.js --name bazary-groq`).
3. Ajouter le secret avec la **nouvelle clé** générée sur <https://console.groq.com> :
   ```powershell
   npx wrangler secret put GROQ_API_KEY --name bazary-groq
   ```
4. Variables facultatives : `FIREBASE_PROJECT_ID=bazary-mg`,
   `MIN_CLIENT_VERSION=311` (versionCode minimal autorisé ; passer à 312
   quand la 0.3.12 sera publiée pour forcer la mise à jour après la rotation).
5. Noter l'URL du Worker, par exemple `https://bazary-groq.<sous-domaine>.workers.dev`.

## Configuration du build Android

L'URL du proxy est injectée dans `BuildConfig.GROQ_PROXY_URL` :

- localement : `groq.proxy.url=https://bazary-groq.<...>.workers.dev` dans
  `local.properties` (ignoré par Git), ou `.\gradlew.bat -PgroqProxyUrl=...` ;
- dans GitHub : variable de dépôt `GROQ_PROXY_URL` (Settings → Secrets and
  variables → Variables), lue par `.github/workflows/release.yml` et
  `build-test-signe.yml`.

## Sécurité et transition

- Le Worker vérifie le **jeton Firebase ID** du compte Google connecté
  (signature RS256 avec les clés publiques de Google, `aud`/`iss` du projet
  `bazary-mg`), limite à 60 requêtes/minute par compte et peut exiger un
  `versionCode` minimal via l'en-tête `X-Bazary-Version`.
- La limitation de débit est en mémoire par isolate : suffisante pour les 5
  comptes de la famille, pas pour une exposition publique à grande échelle.
- Pendant la transition, **ne pas révoquer l'ancienne clé Groq** tant que les
  5 téléphones n'ont pas reçu la version 0.3.12 (7 jours maximum). Ensuite,
  supprimer l'ancienne clé dans la console Groq : les versions obsolètes
  perdent uniquement l'IA, le reste de l'application continue de fonctionner.
