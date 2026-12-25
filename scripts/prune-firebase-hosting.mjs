#!/usr/bin/env node
import { createSign } from "node:crypto";
import { readFileSync } from "node:fs";

const SITES = ["dawalens", "medicine-d3ba2", "dawalens-admin"];
const API_BASE = "https://firebasehosting.googleapis.com/v1beta1";
const TOKEN_URL = "https://oauth2.googleapis.com/token";
const SCOPE = "https://www.googleapis.com/auth/firebase.hosting";
const DELETE_CONCURRENCY = 5;

function loadServiceAccount() {
  const inline = process.env.FIREBASE_SERVICE_ACCOUNT?.trim();
  if (inline) {
    return JSON.parse(inline);
  }
  const credPath = process.env.GOOGLE_APPLICATION_CREDENTIALS?.trim();
  if (credPath) {
    return JSON.parse(readFileSync(credPath, "utf8"));
  }
  return null;
}

function base64Url(input) {
  return Buffer.from(input)
    .toString("base64")
    .replaceAll("+", "-")
    .replaceAll("/", "_")
    .replaceAll("=", "");
}

async function getAccessToken(sa) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = base64Url(
    JSON.stringify({
      iss: sa.client_email,
      sub: sa.client_email,
      aud: TOKEN_URL,
      scope: SCOPE,
      iat: now,
      exp: now + 3600,
    }),
  );
  const unsigned = `${header}.${payload}`;
  const signer = createSign("RSA-SHA256");
  signer.update(unsigned);
  signer.end();
  const signature = signer
    .sign(sa.private_key, "base64")
    .replaceAll("+", "-")
    .replaceAll("/", "_")
    .replaceAll("=", "");
  const assertion = `${unsigned}.${signature}`;

  const body = new URLSearchParams({
    grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
    assertion,
  });

  const res = await fetch(TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body,
  });
  if (!res.ok) {
    throw new Error(`OAuth2 token exchange failed with HTTP ${res.status}`);
  }
  const data = await res.json();
  if (!data.access_token) {
    throw new Error("OAuth2 token response did not include access_token");
  }
  return data.access_token;
}

async function apiFetch(url, accessToken, options = {}) {
  const res = await fetch(url, {
    ...options,
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
      ...(options.headers || {}),
    },
  });
  return res;
}

async function listAllVersions(site, accessToken) {
  const versions = [];
  let pageToken = "";
  do {
    const qs = new URLSearchParams({ pageSize: "100" });
    if (pageToken) qs.set("pageToken", pageToken);
    const res = await apiFetch(`${API_BASE}/sites/${site}/versions?${qs}`, accessToken);
    if (res.status === 404) {
      return { notFound: true, versions: [] };
    }
    if (!res.ok) {
      const errText = await res.text();
      throw new Error(`List versions for ${site} failed (HTTP ${res.status}): ${errText.slice(0, 300)}`);
    }
    const data = await res.json();
    if (Array.isArray(data.versions)) {
      versions.push(...data.versions);
    }
    pageToken = data.nextPageToken || "";
  } while (pageToken);
  return { notFound: false, versions };
}

function getVersionTimestamp(v) {
  const raw = v.finalizeTime || v.createTime || "";
  const ms = Date.parse(raw);
  return Number.isNaN(ms) ? 0 : ms;
}

async function pruneSite(site, accessToken) {
  const retainedReleaseCount = site === "dawalens-admin" ? 1 : 5;
  const keepOldCount = site === "dawalens-admin" ? 0 : 2;

  const channelRes = await apiFetch(`${API_BASE}/sites/${site}/channels/live`, accessToken);
  if (channelRes.status === 404) {
    console.log(`[${site}] Site or live channel not found; skipping.`);
    return;
  }
  if (!channelRes.ok) {
    const errText = await channelRes.text();
    throw new Error(`Get live channel for ${site} failed (HTTP ${channelRes.status}): ${errText.slice(0, 300)}`);
  }
  const channel = await channelRes.json();
  const activeVersionName = channel?.release?.version?.name || null;

  let retentionUpdated = false;
  if (channel.retainedReleaseCount !== retainedReleaseCount) {
    const patchRes = await apiFetch(
      `${API_BASE}/sites/${site}/channels/live?updateMask=retainedReleaseCount`,
      accessToken,
      {
        method: "PATCH",
        body: JSON.stringify({ retainedReleaseCount }),
      },
    );
    if (!patchRes.ok) {
      const errText = await patchRes.text();
      console.log(`::warning::[${site}] Failed to set retainedReleaseCount=${retainedReleaseCount} (HTTP ${patchRes.status}): ${errText.slice(0, 200)}`);
    } else {
      retentionUpdated = true;
    }
  }

  const { notFound, versions } = await listAllVersions(site, accessToken);
  if (notFound) {
    console.log(`[${site}] Versions endpoint returned 404; skipping.`);
    return;
  }

  const candidates = versions
    .filter((v) => (v.status === "FINALIZED" || v.status === "CREATED") && v.name !== activeVersionName)
    .sort((a, b) => getVersionTimestamp(b) - getVersionTimestamp(a));

  const toDelete = candidates.slice(keepOldCount);
  let deletedCount = 0;
  let failedCount = 0;
  let deletedBytes = 0;

  for (let i = 0; i < toDelete.length; i += DELETE_CONCURRENCY) {
    const batch = toDelete.slice(i, i + DELETE_CONCURRENCY);
    const results = await Promise.all(
      batch.map(async (v) => {
        const res = await apiFetch(`${API_BASE}/${v.name}`, accessToken, { method: "DELETE" });
        if (res.ok || res.status === 404) {
          return { ok: true, bytes: Number(v.versionBytes || 0) };
        }
        const errText = await res.text();
        return {
          ok: false,
          status: res.status,
          name: v.name,
          errText: errText.slice(0, 200),
        };
      }),
    );

    for (const r of results) {
      if (r.ok) {
        deletedCount += 1;
        deletedBytes += r.bytes;
      } else {
        failedCount += 1;
        if (failedCount <= 3) {
          console.log(`::warning::[${site}] Failed to delete ${r.name} (HTTP ${r.status}): ${r.errText}`);
        }
      }
    }
  }

  const deletedMB = (deletedBytes / (1024 * 1024)).toFixed(2);
  console.log(
    `[${site}] active=${activeVersionName || "none"} | retainedReleaseCount=${retainedReleaseCount} (updated=${retentionUpdated}) | totalVersions=${versions.length} | candidates=${candidates.length} | keptRollback=${Math.min(keepOldCount, candidates.length)} | deleted=${deletedCount} (${deletedMB} MB) | failed=${failedCount}`,
  );
}

async function main() {
  const sa = loadServiceAccount();
  if (!sa) {
    console.log("::warning::Neither FIREBASE_SERVICE_ACCOUNT nor GOOGLE_APPLICATION_CREDENTIALS is set; skipping Firebase Hosting version pruning.");
    return;
  }
  if (!sa.client_email || !sa.private_key) {
    console.log("::warning::Service account JSON is missing client_email or private_key; skipping pruning.");
    return;
  }

  const accessToken = await getAccessToken(sa);
  for (const site of SITES) {
    try {
      await pruneSite(site, accessToken);
    } catch (err) {
      console.log(`::warning::[${site}] ${err.message}`);
    }
  }
}

main().catch((err) => {
  console.log(`::warning::Firebase Hosting prune script error: ${err.message}`);
});
