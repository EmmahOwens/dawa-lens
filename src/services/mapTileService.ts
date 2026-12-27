import * as pmtiles from "pmtiles";
import type * as maplibregl from "maplibre-gl";

import mapWorkerUrl from "maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url";
import ugandaBoundaryData from "@/data/maps/ugandaBoundary.json";

// Standalone vector offline style using bundled Uganda administrative boundary GeoJSON
export const OFFLINE_UGANDA_STYLE: maplibregl.StyleSpecification = {
  version: 8,
  sources: {
    "uganda-boundary": {
      type: "geojson",
      data: ugandaBoundaryData as any,
    },
  },
  layers: [
    {
      id: "uganda-bg",
      type: "background",
      paint: {
        "background-color": "#0d1527",
      },
    },
    {
      id: "uganda-fill",
      type: "fill",
      source: "uganda-boundary",
      paint: {
        "fill-color": "#132338",
        "fill-opacity": 0.95,
      },
    },
    {
      id: "uganda-border",
      type: "line",
      source: "uganda-boundary",
      paint: {
        "line-color": "#10b981",
        "line-width": 1.5,
        "line-opacity": 0.8,
      },
    },
  ],
};

// Optional CARTO API key (CARTO requires an API key for unwatermarked basemaps)
const CARTO_API_KEY =
  (typeof import.meta !== "undefined" && (import.meta as any).env?.VITE_CARTO_API_KEY) ||
  (typeof process !== "undefined" && process.env?.VITE_CARTO_API_KEY) ||
  "";

const cartoKeyParam = CARTO_API_KEY ? `?api_key=${encodeURIComponent(CARTO_API_KEY)}` : "";

/**
 * Unified multi-layer composite map style:
 * Contains:
 * 1. Embedded offline Uganda boundary base layers (instant zero-network fallback under raster tiles)
 * 2. Streets (CARTO Voyager / OpenStreetMap multi-mirror high-detail tiles)
 * 3. Satellite (Esri maxzoom 17 + Hybrid labels)
 *
 * Switching between Offline, Streets, and Satellite is done via layer visibility toggling
 * or non-diff style application, avoiding destructive route polyline teardowns!
 */
export const COMPOSITE_PHARMACY_MAP_STYLE: maplibregl.StyleSpecification = {
  version: 8,
  sources: {
    "uganda-boundary": {
      type: "geojson",
      data: ugandaBoundaryData as any,
    },
    "streets-source": {
      type: "raster",
      tiles: [
        `https://a.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}@2x.png${cartoKeyParam}`,
        `https://b.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}@2x.png${cartoKeyParam}`,
        `https://c.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}@2x.png${cartoKeyParam}`,
      ],
      tileSize: 256,
      attribution: "© OpenStreetMap contributors, © CARTO",
      maxzoom: 19,
    },
    "satellite-source": {
      type: "raster",
      tiles: [
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
      ],
      tileSize: 256,
      attribution: "Esri, Maxar, Earthstar Geographics",
      maxzoom: 17, // Capped at 17 to prevent Esri "Map data not yet available" tiles
    },
    "satellite-labels-source": {
      type: "raster",
      tiles: CARTO_API_KEY
        ? [`https://basemaps.cartocdn.com/rastertiles/voyager_only_labels/{z}/{x}/{y}@2x.png${cartoKeyParam}`]
        : [
            "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}",
          ],
      tileSize: 256,
      attribution: CARTO_API_KEY
        ? "© OpenStreetMap contributors, © CARTO"
        : "Esri, HERE, Garmin, (c) OpenStreetMap contributors",
      maxzoom: 19,
    },
  },
  layers: [
    {
      id: "uganda-bg",
      type: "background",
      paint: {
        "background-color": "#0d1527",
      },
    },
    {
      id: "uganda-fill",
      type: "fill",
      source: "uganda-boundary",
      paint: {
        "fill-color": "#132338",
        "fill-opacity": 0.95,
      },
    },
    {
      id: "uganda-border",
      type: "line",
      source: "uganda-boundary",
      paint: {
        "line-color": "#10b981",
        "line-width": 1.5,
        "line-opacity": 0.8,
      },
    },
    {
      id: "streets-layer",
      type: "raster",
      source: "streets-source",
      minzoom: 0,
      maxzoom: 22,
      layout: {
        visibility: "visible",
      },
    },
    {
      id: "satellite-layer",
      type: "raster",
      source: "satellite-source",
      minzoom: 0,
      maxzoom: 22,
      layout: {
        visibility: "none",
      },
    },
    {
      id: "satellite-labels-layer",
      type: "raster",
      source: "satellite-labels-source",
      minzoom: 0,
      maxzoom: 22,
      layout: {
        visibility: "none",
      },
    },
  ],
};

/**
 * Checks whether online map tile servers are actively reachable.
 * Used to detect when weak/offline networks recover internet access
 * even when browser `online` events did not fire.
 */
export async function checkMapConnectivity(timeoutMs = 3500): Promise<boolean> {
  if (typeof navigator !== "undefined" && navigator.onLine === false) {
    return false;
  }

  // In unit test environments (jsdom/vitest) without real network fetch, trust navigator.onLine
  if (typeof process !== "undefined" && (process.env?.VITEST || process.env?.NODE_ENV === "test")) {
    return typeof navigator !== "undefined" ? navigator.onLine : true;
  }

  const probeUrls = [
    `https://a.basemaps.cartocdn.com/rastertiles/voyager/0/0/0.png${cartoKeyParam}`,
    "https://tiles.openfreemap.org/styles/positron",
  ];

  for (const url of probeUrls) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const res = await fetch(url, {
        method: "HEAD",
        mode: "no-cors",
        cache: "no-store",
        signal: controller.signal,
      });
      clearTimeout(timer);
      if (res.ok || res.type === "opaque") {
        return true;
      }
    } catch {
      clearTimeout(timer);
    }
  }

  return false;
}

/**
 * Subscribes to both Capacitor native network changes and browser online/offline events.
 */
export function subscribeToMapNetworkChanges(
  onStatusChange: (connected: boolean) => void
): () => void {
  let cancelled = false;

  const handleOnline = () => {
    if (!cancelled) onStatusChange(true);
  };
  const handleOffline = () => {
    if (!cancelled) onStatusChange(false);
  };

  if (typeof window !== "undefined") {
    window.addEventListener("online", handleOnline);
    window.addEventListener("offline", handleOffline);
  }

  return () => {
    cancelled = true;
    if (typeof window !== "undefined") {
      window.removeEventListener("online", handleOnline);
      window.removeEventListener("offline", handleOffline);
    }
  };
}

let isProtocolRegistered = false;
let globalProtocolInstance: pmtiles.Protocol | null = null;
let isWorkerConfigured = false;

/**
 * Ensures MapLibre GL is configured with its bundled Web Worker URL in Vite.
 */
function setupMapLibreWorker(maplibreInstance?: any): void {
  if (isWorkerConfigured) return;
  try {
    const inst = maplibreInstance;
    const setWorkerUrlFn = inst?.setWorkerUrl || inst?.default?.setWorkerUrl;
    if (typeof setWorkerUrlFn === "function") {
      setWorkerUrlFn.call(inst, mapWorkerUrl);
      isWorkerConfigured = true;
    }
  } catch (err) {
    console.warn("[mapTileService] Failed to set MapLibre worker URL:", err);
  }
}

export interface OfflineMapPackStatus {
  supported: boolean;
  cached: boolean;
  sizeBytes: number;
}

const OPFS_PMTILES_FILENAME = "uganda-basemap.pmtiles";
const LOCAL_PMTILES_KEY = "uganda-local";
const MIN_VALID_PMTILES_BYTES = 1024;
let localPmtilesRegistered = false;

function isOpfsSupported(): boolean {
  return (
    typeof navigator !== "undefined" &&
    Boolean(navigator.storage && typeof navigator.storage.getDirectory === "function")
  );
}

export async function getOfflineUgandaMapStatus(): Promise<OfflineMapPackStatus> {
  if (!isOpfsSupported()) {
    return { supported: false, cached: false, sizeBytes: 0 };
  }
  try {
    const root = await navigator.storage.getDirectory();
    const handle = await root.getFileHandle(OPFS_PMTILES_FILENAME, { create: false });
    const file = await handle.getFile();
    return {
      supported: true,
      cached: file.size > MIN_VALID_PMTILES_BYTES,
      sizeBytes: file.size,
    };
  } catch {
    return { supported: true, cached: false, sizeBytes: 0 };
  }
}

export async function registerCachedUgandaPmtiles(): Promise<boolean> {
  if (!isOpfsSupported() || !globalProtocolInstance) return false;
  if (localPmtilesRegistered) return true;
  try {
    const root = await navigator.storage.getDirectory();
    const handle = await root.getFileHandle(OPFS_PMTILES_FILENAME, { create: false });
    const file = await handle.getFile();
    if (file.size <= MIN_VALID_PMTILES_BYTES) return false;
    const FileSourceClass = (pmtiles as any).FileSource;
    const PMTilesClass = (pmtiles as any).PMTiles;
    if (!FileSourceClass || !PMTilesClass) return false;
    const source = new FileSourceClass(file);
    const archive = new PMTilesClass(source);
    // Register under `pmtiles://uganda-local` for offline vector tile reads
    (globalProtocolInstance as any).add?.(archive, LOCAL_PMTILES_KEY);
    localPmtilesRegistered = true;
    return true;
  } catch {
    return false;
  }
}

export async function downloadUgandaOfflineMap(
  url: string,
  onProgress?: (pct: number) => void
): Promise<OfflineMapPackStatus> {
  if (!isOpfsSupported() || !url) {
    return { supported: isOpfsSupported(), cached: false, sizeBytes: 0 };
  }
  const res = await fetch(url);
  if (!res.ok || !res.body) {
    throw new Error(`Failed downloading offline map pack (${res.status})`);
  }
  const total = Number(res.headers.get("content-length") || 0);
  const root = await navigator.storage.getDirectory();
  const handle = await root.getFileHandle(OPFS_PMTILES_FILENAME, { create: true });
  const writable = await handle.createWritable();
  const reader = res.body.getReader();
  let received = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value) {
        await writable.write(value);
        received += value.byteLength;
        if (total > 0 && onProgress) {
          onProgress(Math.min(100, Math.round((received / total) * 100)));
        }
      }
    }
    await writable.close();
  } catch (err) {
    await writable.abort?.();
    throw err;
  }
  localPmtilesRegistered = false;
  await registerCachedUgandaPmtiles();
  return getOfflineUgandaMapStatus();
}

export async function deleteUgandaOfflineMap(): Promise<void> {
  localPmtilesRegistered = false;
  if (!isOpfsSupported()) return;
  try {
    const root = await navigator.storage.getDirectory();
    await root.removeEntry(OPFS_PMTILES_FILENAME);
  } catch {
    // ignore if absent
  }
}

export function buildOfflineUgandaStyle(
  hasLocalPmtiles: boolean
): maplibregl.StyleSpecification {
  if (!hasLocalPmtiles) {
    return OFFLINE_UGANDA_STYLE;
  }
  return {
    version: 8,
    sources: {
      "uganda-boundary": {
        type: "geojson",
        data: ugandaBoundaryData as any,
      },
      "uganda-pmtiles": {
        type: "vector",
        url: `pmtiles://${LOCAL_PMTILES_KEY}`,
      },
    },
    layers: [
      {
        id: "uganda-bg",
        type: "background",
        paint: { "background-color": "#0d1527" },
      },
      {
        id: "uganda-fill",
        type: "fill",
        source: "uganda-boundary",
        paint: { "fill-color": "#132338", "fill-opacity": 0.9 },
      },
      {
        id: "pmtiles-water",
        type: "fill",
        source: "uganda-pmtiles",
        "source-layer": "water",
        paint: { "fill-color": "#14304f" },
      },
      {
        id: "pmtiles-roads",
        type: "line",
        source: "uganda-pmtiles",
        "source-layer": "roads",
        paint: { "line-color": "#3f5f85", "line-width": 1.4, "line-opacity": 0.85 },
      },
      {
        id: "uganda-border",
        type: "line",
        source: "uganda-boundary",
        paint: { "line-color": "#10b981", "line-width": 1.5, "line-opacity": 0.7 },
      },
    ],
  };
}

/**
 * Initializes and registers the PMTiles protocol handler with MapLibre GL once.
 */
export function initPmtilesProtocol(maplibreInstance: any): void {
  setupMapLibreWorker(maplibreInstance);

  if (isProtocolRegistered) return;

  try {
    const ProtocolClass = (pmtiles as any).Protocol;
    if (ProtocolClass) {
      globalProtocolInstance = new ProtocolClass();
      const addProtocolFn =
        maplibreInstance?.addProtocol || maplibreInstance?.default?.addProtocol;
      if (typeof addProtocolFn === "function") {
        addProtocolFn.call(maplibreInstance, "pmtiles", globalProtocolInstance.tile);
        isProtocolRegistered = true;
      }
    }
  } catch (err) {
    console.warn("[mapTileService] Failed to register PMTiles protocol:", err);
  }
}
