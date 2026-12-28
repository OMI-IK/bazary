/**
 * Proxy Groq pour Bazary (Cloudflare Workers, offre gratuite).
 *
 * La clé Groq reste uniquement dans le secret `GROQ_API_KEY` du Worker :
 * aucun APK ne la contient. Chaque requête est authentifiée par le jeton
 * Firebase ID du compte Google connecté, vérifié avec les clés publiques
 * de Google, puis limitée par compte et par version minimale de l'application.
 *
 * Routes autorisées (POST) :
 *   /chat/completions
 *   /audio/transcriptions
 *
 * Secrets / variables attendus :
 *   GROQ_API_KEY        (secret) : nouvelle clé générée sur console.groq.com
 *   FIREBASE_PROJECT_ID (var, défaut "bazary-mg")
 *   MIN_CLIENT_VERSION  (var, défaut "311") : versionCode minimal accepté
 */

const JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const GROQ_BASE = "https://api.groq.com/openai/v1";
const ALLOWED_PATHS = new Set(["/chat/completions", "/audio/transcriptions"]);
const RATE_LIMIT = 60; // requêtes par minute et par UID
const RATE_WINDOW_MS = 60_000;
const MAX_BODY_BYTES = 12 * 1024 * 1024;
const DEFAULT_MIN_VERSION = 311;

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, Content-Type, X-Bazary-Version",
  "Access-Control-Max-Age": "86400",
};

let cachedJwks = { keys: [], fetchedAt: 0 };

// Limite approximative par isolate (suffisante pour le foyer ; un KV ou DO
// serait nécessaire pour une limite stricte multi-isolates à grande échelle).
const buckets = new Map();

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8", ...extraHeaders },
  });
}

function base64UrlToBytes(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const pad = normalized.length % 4 ? "=".repeat(4 - (normalized.length % 4)) : "";
  const binary = atob(normalized + pad);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function decodeBase64UrlJson(segment) {
  const text = new TextDecoder().decode(base64UrlToBytes(segment));
  return JSON.parse(text);
}

async function getJwks(force = false) {
  const age = Date.now() - cachedJwks.fetchedAt;
  if (!force && age < 50 * 60_000 && cachedJwks.keys.length > 0) return cachedJwks.keys;
  const response = await fetch(JWKS_URL);
  if (!response.ok) throw new Error("Impossible de récupérer les clés publiques Firebase");
  const data = await response.json();
  cachedJwks = { keys: data.keys || [], fetchedAt: Date.now() };
  return cachedJwks.keys;
}

async function verifyFirebaseToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Jeton invalide");
  const header = decodeBase64UrlJson(parts[0]);
  if (header.alg !== "RS256" || !header.kid) throw new Error("Algorithme de jeton non autorisé");

  let keys = await getJwks();
  let jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) {
    keys = await getJwks(true);
    jwk = keys.find((k) => k.kid === header.kid);
  }
  if (!jwk) throw new Error("Clé de signature inconnue");

  const publicKey = await crypto.subtle.importKey(
    "jwk",
    { kty: jwk.kty, n: jwk.n, e: jwk.e, alg: "RS256", use: "sig" },
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const signedData = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    publicKey,
    base64UrlToBytes(parts[2]),
    signedData,
  );
  if (!valid) throw new Error("Signature du jeton invalide");

  const payload = decodeBase64UrlJson(parts[1]);
  const now = Math.floor(Date.now() / 1000);
  if (!payload.sub || payload.iss !== `https://securetoken.google.com/${projectId}` ||
      payload.aud !== projectId || !payload.exp || payload.exp <= now) {
    throw new Error("Jeton expiré ou incorrect");
  }
  return payload;
}

function checkRateLimit(uid) {
  const now = Date.now();
  const entry = buckets.get(uid);
  if (!entry || now >= entry.reset) {
    buckets.set(uid, { count: 1, reset: now + RATE_WINDOW_MS });
    // Nettoyage occasionnel pour éviter une croissance mémoire illimitée.
    if (buckets.size > 500) {
      for (const [key, value] of buckets) if (now >= value.reset) buckets.delete(key);
    }
    return true;
  }
  if (entry.count >= RATE_LIMIT) return false;
  entry.count += 1;
  return true;
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS });
    }
    if (request.method !== "POST") {
      return json({ error: "Méthode non autorisée" }, 405);
    }

    const url = new URL(request.url);
    if (!ALLOWED_PATHS.has(url.pathname)) {
      return json({ error: "Route inconnue" }, 404);
    }

    const minVersion = Number(env.MIN_CLIENT_VERSION || DEFAULT_MIN_VERSION);
    const clientVersion = Number(request.headers.get("X-Bazary-Version") || 0);
    if (clientVersion > 0 && clientVersion < minVersion) {
      return json({ error: "Mets à jour Bazary pour continuer à utiliser l'assistant." }, 426);
    }

    if (!env.GROQ_API_KEY) {
      return json({ error: "Proxy non configuré (GROQ_API_KEY manquant)" }, 503);
    }

    const authorization = request.headers.get("Authorization") || "";
    const token = authorization.startsWith("Bearer ") ? authorization.slice(7).trim() : "";
    if (!token) {
      return json({ error: "Connexion Google requise" }, 401);
    }

    let payload;
    try {
      const projectId = env.FIREBASE_PROJECT_ID || "bazary-mg";
      payload = await verifyFirebaseToken(token, projectId);
    } catch (error) {
      return json({ error: `Authentification refusée : ${error.message}` }, 401);
    }

    if (!checkRateLimit(payload.sub)) {
      return json({ error: "Trop de requêtes, réessaie dans une minute." }, 429);
    }

    const contentLength = Number(request.headers.get("Content-Length") || 0);
    if (contentLength > MAX_BODY_BYTES) {
      return json({ error: "Fichier trop volumineux" }, 413);
    }

    const headers = new Headers();
    headers.set("Authorization", `Bearer ${env.GROQ_API_KEY}`);
    const contentType = request.headers.get("Content-Type");
    if (contentType) headers.set("Content-Type", contentType);

    try {
      const groqResponse = await fetch(`${GROQ_BASE}${url.pathname}`, {
        method: "POST",
        headers,
        body: await request.arrayBuffer(),
      });
      const body = await groqResponse.arrayBuffer();
      const responseHeaders = { ...CORS };
      const responseType = groqResponse.headers.get("Content-Type");
      if (responseType) responseHeaders["Content-Type"] = responseType;
      return new Response(body, { status: groqResponse.status, headers: responseHeaders });
    } catch (error) {
      return json({ error: `Groq inaccessible : ${error.message}` }, 502);
    }
  },
};
