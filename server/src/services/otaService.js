import crypto from 'crypto';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { db } from '../db.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const SERVER_ROOT = path.resolve(__dirname, '../..');
const REPO_ROOT = path.resolve(SERVER_ROOT, '..');

/**
 * Allowlisted static assets exposed via /api/v1/ota.
 * Keys map strictly to relative paths so user input can never traverse directories.
 */
export const OTA_ASSET_CATALOG = Object.freeze({
  nda_pharmacies: {
    relativePath: 'data/ndaPharmacies.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: ['src/data/ndaPharmacies.json'],
  },
  nda_drug_shops: {
    relativePath: 'data/ndaDrugShops.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  food_drug_interactions: {
    relativePath: 'data/localFoodDrugInteractions.csv',
    contentType: 'text/csv; charset=utf-8',
    wifiOnly: false,
    fallbacks: ['src/data/localFoodDrugInteractions.csv'],
  },
  travel_dra_database: {
    relativePath: 'data/travel_dra_database.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  htr_model_onnx: {
    relativePath: 'models/dawa_htr_int8.onnx',
    contentType: 'application/octet-stream',
    wifiOnly: true,
    fallbacks: ['public/models/dawa_htr_int8.onnx'],
  },
  htr_model_meta: {
    relativePath: 'models/dawa_htr_meta.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  // GeoJSON offline maps
  map_uganda_boundary: {
    relativePath: 'maps/ugandaBoundary.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  map_world_land: {
    relativePath: 'maps/worldLand.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  // In-app WebP visual assets
  img_logo: {
    relativePath: 'images/logo.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_dawa_gpt: {
    relativePath: 'images/dawa-gpt.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_onboarding_1: {
    relativePath: 'images/onboarding/step-1-welcome.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_onboarding_2: {
    relativePath: 'images/onboarding/step-2-scan.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_onboarding_3: {
    relativePath: 'images/onboarding/step-3-safety.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_onboarding_4: {
    relativePath: 'images/onboarding/step-4-interactions.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_onboarding_5: {
    relativePath: 'images/onboarding/step-5-reminders.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_onboarding_6: {
    relativePath: 'images/onboarding/step-6-family.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_onboarding_7: {
    relativePath: 'images/onboarding/step-7-guidance.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_onboarding_8: {
    relativePath: 'images/onboarding/step-8-ready.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_screen_care_report: {
    relativePath: 'images/screens/care-report.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_screen_family_hub: {
    relativePath: 'images/screens/family-hub.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_screen_interactions_safety: {
    relativePath: 'images/screens/interactions-safety.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_screen_med_vault: {
    relativePath: 'images/screens/med-vault.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_screen_reminders_schedule: {
    relativePath: 'images/screens/reminders-schedule.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_screen_travel_companion: {
    relativePath: 'images/screens/travel-companion.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  img_screen_wellness_tracker: {
    relativePath: 'images/screens/wellness-tracker.webp',
    contentType: 'image/webp',
    wifiOnly: false,
    fallbacks: [],
  },
  // Optional OTA JSON catalogs (omitted from manifest until provided on disk or in Firestore)
  engagement_quotes: {
    relativePath: 'data/engagement_quotes.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  wellness_pulse_quotes: {
    relativePath: 'data/wellness_pulse_quotes.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  special_days_extra: {
    relativePath: 'data/special_days_extra.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  dawagpt_suggestions: {
    relativePath: 'data/dawagpt_suggestions.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  emlu_lexicon_delta: {
    relativePath: 'data/emlu_lexicon_delta.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
  dosage_shorthand_extra: {
    relativePath: 'data/dosage_shorthand_extra.json',
    contentType: 'application/json; charset=utf-8',
    wifiOnly: false,
    fallbacks: [],
  },
});

export const DEFAULT_REMOTE_APP_CONFIG = Object.freeze({
  configVersion: 1,
  minSupportedAppVersion: null,
  maintenanceMode: false,
  maintenanceMessage: null,
  announcementBanner: null,
  announcementUrl: null,
  features: Object.freeze({
    edgeHtrEnabled: true,
    cloudVisionFallbackEnabled: true,
    dawaGptEnabled: true,
    pharmacyFinderEnabled: true,
    travelCompanionEnabled: true,
    otaModelAutoDownloadOnWifiOnly: true,
  }),
  tunables: Object.freeze({
    emluSnapThreshold: 0.78,
    otaSyncIntervalHours: 12,
    aiRequestTimeoutSec: 60,
  }),
});

const fileMetaCache = new Map();
let remoteConfigCache = { value: null, expiresAt: 0 };
let assetOverrideCache = { value: null, expiresAt: 0 };

const CACHE_TTL_MS = 60_000;
const FIRESTORE_TIMEOUT_MS = 2_500;

function isSafeRelativePath(relativePath) {
  if (typeof relativePath !== 'string' || !relativePath.trim()) return false;
  if (relativePath.startsWith('/') || relativePath.startsWith('\\')) return false;
  if (relativePath.includes('..') || relativePath.includes('\\')) return false;
  return true;
}

function isWithinRoot(candidatePath, rootPath) {
  const resolvedRoot = path.resolve(rootPath) + path.sep;
  const resolvedCandidate = path.resolve(candidatePath);
  return resolvedCandidate.startsWith(resolvedRoot);
}

/**
 * Resolves the first existing file for an allowlisted catalog entry, blocking path traversal.
 */
export function resolveAssetFilePath(entry) {
  if (!entry || !isSafeRelativePath(entry.relativePath)) return null;

  const candidates = [];

  if (process.env.OTA_ASSETS_DIR) {
    const base = path.resolve(process.env.OTA_ASSETS_DIR);
    candidates.push({ root: base, target: path.resolve(base, entry.relativePath) });
  }

  const serverOtaDir = path.resolve(SERVER_ROOT, 'ota-assets');
  candidates.push({ root: serverOtaDir, target: path.resolve(serverOtaDir, entry.relativePath) });

  const androidAssetsDir = path.resolve(REPO_ROOT, 'android/app/src/main/assets');
  candidates.push({ root: androidAssetsDir, target: path.resolve(androidAssetsDir, entry.relativePath) });

  for (const fallbackRel of entry.fallbacks || []) {
    if (!isSafeRelativePath(fallbackRel)) continue;
    candidates.push({ root: REPO_ROOT, target: path.resolve(REPO_ROOT, fallbackRel) });
  }

  for (const { root, target } of candidates) {
    if (!isWithinRoot(target, root)) continue;
    try {
      const stat = fs.statSync(target);
      if (stat.isFile()) return target;
    } catch {
      // Try next candidate
    }
  }
  return null;
}

function computeFileMeta(filePath) {
  const stat = fs.statSync(filePath);
  const cached = fileMetaCache.get(filePath);
  if (cached && cached.mtimeMs === stat.mtimeMs && cached.sizeBytes === stat.size) {
    return cached;
  }

  const hash = crypto.createHash('sha256');
  const buf = Buffer.allocUnsafe(64 * 1024);
  const fd = fs.openSync(filePath, 'r');
  try {
    let bytesRead = 0;
    while ((bytesRead = fs.readSync(fd, buf, 0, buf.length, null)) > 0) {
      hash.update(buf.subarray(0, bytesRead));
    }
  } finally {
    fs.closeSync(fd);
  }

  const meta = {
    sha256: hash.digest('hex'),
    sizeBytes: stat.size,
    mtimeMs: stat.mtimeMs,
    version: new Date(stat.mtimeMs).toISOString().slice(0, 10),
  };
  fileMetaCache.set(filePath, meta);
  return meta;
}

function withTimeout(promise, ms) {
  let timer;
  const timeout = new Promise((_, reject) => {
    timer = setTimeout(() => reject(new Error('Firestore read timeout')), ms);
  });
  return Promise.race([promise, timeout]).finally(() => clearTimeout(timer));
}

function deepMergeConfig(base, override) {
  if (!override || typeof override !== 'object' || Array.isArray(override)) {
    return structuredClone(base);
  }
  return {
    configVersion: typeof override.configVersion === 'number' ? override.configVersion : base.configVersion,
    minSupportedAppVersion:
      typeof override.minSupportedAppVersion === 'string' && override.minSupportedAppVersion.trim()
        ? override.minSupportedAppVersion.trim()
        : base.minSupportedAppVersion,
    maintenanceMode: typeof override.maintenanceMode === 'boolean' ? override.maintenanceMode : base.maintenanceMode,
    maintenanceMessage:
      typeof override.maintenanceMessage === 'string' ? override.maintenanceMessage : base.maintenanceMessage,
    announcementBanner:
      typeof override.announcementBanner === 'string' ? override.announcementBanner : base.announcementBanner,
    announcementUrl:
      typeof override.announcementUrl === 'string' ? override.announcementUrl : base.announcementUrl,
    features: {
      ...base.features,
      ...(override.features && typeof override.features === 'object' ? override.features : {}),
    },
    tunables: {
      ...base.tunables,
      ...(override.tunables && typeof override.tunables === 'object' ? override.tunables : {}),
    },
  };
}

export async function getRemoteAppConfig() {
  const now = Date.now();
  if (remoteConfigCache.value && now < remoteConfigCache.expiresAt) {
    return remoteConfigCache.value;
  }

  let merged = deepMergeConfig(DEFAULT_REMOTE_APP_CONFIG, null);
  if (db && (process.env.FIREBASE_PRIVATE_KEY || process.env.GOOGLE_APPLICATION_CREDENTIALS)) {
    try {
      const snap = await withTimeout(
        db.collection('system_config').doc('app_config').get(),
        FIRESTORE_TIMEOUT_MS,
      );
      if (snap.exists) {
        merged = deepMergeConfig(DEFAULT_REMOTE_APP_CONFIG, snap.data());
      }
    } catch {
      // Fall back to safe defaults when Firestore is unreachable or unconfigured
    }
  }

  remoteConfigCache = { value: merged, expiresAt: now + CACHE_TTL_MS };
  return merged;
}

async function getOtaAssetOverrides() {
  const now = Date.now();
  if (assetOverrideCache.value && now < assetOverrideCache.expiresAt) {
    return assetOverrideCache.value;
  }

  let overrides = {};
  if (db && (process.env.FIREBASE_PRIVATE_KEY || process.env.GOOGLE_APPLICATION_CREDENTIALS)) {
    try {
      const snap = await withTimeout(
        db.collection('system_config').doc('ota_assets').get(),
        FIRESTORE_TIMEOUT_MS,
      );
      if (snap.exists) {
        const data = snap.data();
        if (data && typeof data === 'object') {
          overrides = data;
        }
      }
    } catch {
      // Ignore override lookup errors and serve disk assets
    }
  }

  assetOverrideCache = { value: overrides, expiresAt: now + CACHE_TTL_MS };
  return overrides;
}

/**
 * Builds the deterministic OTA manifest for remote config + allowlisted data/ML assets.
 * `manifestHash` excludes `generatedAt` so ETag stays stable when nothing changed.
 */
export async function buildOtaManifest(baseUrl) {
  const cleanBase = (baseUrl || '').replace(/\/+$/, '');
  const [config, overrides] = await Promise.all([
    getRemoteAppConfig(),
    getOtaAssetOverrides(),
  ]);

  const assets = [];
  for (const [key, entry] of Object.entries(OTA_ASSET_CATALOG)) {
    const override = overrides?.[key] && typeof overrides[key] === 'object' ? overrides[key] : null;
    const filePath = resolveAssetFilePath(entry);
    const diskMeta = filePath ? computeFileMeta(filePath) : null;

    const sha256 =
      override && typeof override.sha256 === 'string' && /^[a-fA-F0-9]{64}$/.test(override.sha256)
        ? override.sha256.toLowerCase()
        : diskMeta?.sha256;
    const url =
      override && typeof override.url === 'string' && override.url.trim()
        ? override.url.trim()
        : `${cleanBase}/api/v1/ota/assets/${key}`;

    if (!sha256) continue;
    if (!override?.url && !diskMeta) continue;

    assets.push({
      key,
      relativePath: entry.relativePath,
      version:
        override && typeof override.version === 'string' && override.version.trim()
          ? override.version.trim()
          : diskMeta?.version || config.configVersion.toString(),
      sha256,
      sizeBytes:
        override && typeof override.sizeBytes === 'number' && override.sizeBytes >= 0
          ? override.sizeBytes
          : diskMeta?.sizeBytes || 0,
      url,
      wifiOnly:
        override && typeof override.wifiOnly === 'boolean' ? override.wifiOnly : Boolean(entry.wifiOnly),
      minAppVersion:
        override && typeof override.minAppVersion === 'string' && override.minAppVersion.trim()
          ? override.minAppVersion.trim()
          : null,
    });
  }

  const hashPayload = JSON.stringify({
    schemaVersion: 1,
    config,
    assets,
  });
  const manifestHash = crypto.createHash('sha256').update(hashPayload).digest('hex');

  return {
    schemaVersion: 1,
    generatedAt: new Date().toISOString(),
    manifestHash,
    config,
    assets,
  };
}

export function getAssetForDownload(key) {
  if (!Object.prototype.hasOwnProperty.call(OTA_ASSET_CATALOG, key)) {
    return null;
  }
  const entry = OTA_ASSET_CATALOG[key];
  const filePath = resolveAssetFilePath(entry);
  if (!filePath) return null;

  const meta = computeFileMeta(filePath);
  return {
    filePath,
    contentType: entry.contentType,
    sha256: meta.sha256,
    sizeBytes: meta.sizeBytes,
    fileName: path.basename(entry.relativePath),
  };
}
