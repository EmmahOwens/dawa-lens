import express from 'express';
import fs from 'fs';
import {
  buildOtaManifest,
  getAssetForDownload,
  getRemoteAppConfig,
} from '../services/otaService.js';

const router = express.Router();

function matchesIfNoneMatch(headerValue, etagValue) {
  if (!headerValue || !etagValue) return false;
  const normalizedTarget = etagValue.replace(/^W\//i, '').replace(/^"|"$/g, '');
  return headerValue
    .split(',')
    .map((part) => part.trim().replace(/^W\//i, '').replace(/^"|"$/g, ''))
    .some((candidate) => candidate === normalizedTarget || candidate === '*');
}

function resolvePublicBaseUrl(req) {
  if (process.env.PUBLIC_API_ORIGIN && process.env.PUBLIC_API_ORIGIN.trim()) {
    return process.env.PUBLIC_API_ORIGIN.trim().replace(/\/+$/, '');
  }
  const host = req.get('host') || 'localhost';
  return `${req.protocol}://${host}`;
}

/**
 * GET /api/v1/ota/manifest
 * Public read-only OTA manifest containing remote app config + versioned data/model assets.
 */
router.get('/manifest', async (req, res, next) => {
  try {
    const manifest = await buildOtaManifest(resolvePublicBaseUrl(req));
    const etag = `"${manifest.manifestHash}"`;
    res.set('ETag', etag);
    res.set('Cache-Control', 'public, max-age=300');

    if (matchesIfNoneMatch(req.headers['if-none-match'], manifest.manifestHash)) {
      return res.status(304).end();
    }
    return res.status(200).json(manifest);
  } catch (err) {
    return next(err);
  }
});

/**
 * GET /api/v1/ota/config
 * Public read-only remote config / feature flag snapshot.
 */
router.get('/config', async (req, res, next) => {
  try {
    const config = await getRemoteAppConfig();
    res.set('Cache-Control', 'public, max-age=300');
    return res.status(200).json({ config });
  } catch (err) {
    return next(err);
  }
});

/**
 * GET /api/v1/ota/assets/:key
 * Streams an allowlisted OTA data/model asset with SHA-256 verification headers.
 */
router.get('/assets/:key', (req, res) => {
  const asset = getAssetForDownload(req.params.key);
  if (!asset) {
    return res.status(404).json({ error: 'OTA asset not found' });
  }

  const etag = `"${asset.sha256}"`;
  res.set('ETag', etag);
  res.set('X-Content-SHA256', asset.sha256);
  res.set('Content-Type', asset.contentType);
  res.set('Content-Length', String(asset.sizeBytes));
  res.set('Cache-Control', 'public, max-age=3600');

  if (matchesIfNoneMatch(req.headers['if-none-match'], asset.sha256)) {
    return res.status(304).end();
  }

  const stream = fs.createReadStream(asset.filePath);
  stream.on('error', () => {
    if (!res.headersSent) {
      res.status(500).json({ error: 'Failed to read OTA asset' });
    } else {
      res.end();
    }
  });
  return stream.pipe(res);
});

export default router;
