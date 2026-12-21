#!/usr/bin/env node
/**
 * Synchronizes the Web App's canonical travel databases into a single JSON asset
 * consumed directly by the Kotlin Travel Companion (`TravelDraRegistry.kt`):
 *   - `src/services/draDatabase.ts`        -> `DRA_DATABASE`, `DESTINATION_ALIASES`
 *   - `src/components/travel/TravelMap.tsx`-> `LOCATION_MAP`, `ALIAS_MAP`
 *   - `src/services/offlineTravelService.ts` -> `COUNTRY_TRAVEL_META`, `COUNTRY_KEY_ALIASES`,
 *                                             `USAN_NOMENCLATURE_COUNTRIES`, `INTERNATIONAL_BRAND_HINTS`
 */
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';
import ts from 'typescript';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const ROOT = path.resolve(__dirname, '..');

function extractNamedConstants(filePath, targetNames) {
  const sourceText = fs.readFileSync(filePath, 'utf8');
  const sf = ts.createSourceFile(
    filePath,
    sourceText,
    ts.ScriptTarget.Latest,
    true,
    filePath.endsWith('.tsx') ? ts.ScriptKind.TSX : ts.ScriptKind.TS
  );
  const printer = ts.createPrinter({ newLine: ts.NewLineKind.LineFeed });
  const wanted = new Set(targetNames);
  const chunks = [];

  for (const stmt of sf.statements) {
    if (!ts.isVariableStatement(stmt)) continue;
    const declNames = stmt.declarationList.declarations
      .map((d) => (ts.isIdentifier(d.name) ? d.name.text : null))
      .filter(Boolean);
    if (!declNames.some((n) => wanted.has(n))) continue;
    let code = printer.printNode(ts.EmitHint.Unspecified, stmt, sf);
    // Strip leading `export ` keyword so we can append uniform CommonJS assignment
    code = code.replace(/^export\s+/, '');
    chunks.push(code);
  }

  for (const name of wanted) {
    chunks.push(`exports.${name} = typeof ${name} !== 'undefined' ? ${name} : undefined;`);
  }

  const jsCode = ts.transpileModule(chunks.join('\n\n'), {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      removeComments: true,
    },
  }).outputText;

  const sandbox = {
    exports: {},
    Set,
    Object,
    Array,
    Math,
    Number,
    String,
  };
  vm.runInNewContext(jsCode, sandbox, { filename: filePath });
  return sandbox.exports;
}

const DISPLAY_NAMES = {
  usa: 'United States',
  uk: 'United Kingdom',
  uae: 'United Arab Emirates',
  drcongo: 'DR Congo',
  southafrica: 'South Africa',
  southsudan: 'South Sudan',
  saudiarabia: 'Saudi Arabia',
  southkorea: 'South Korea',
  northkorea: 'North Korea',
  newzealand: 'New Zealand',
  papuanewguinea: 'Papua New Guinea',
  cotedivoire: "Côte d'Ivoire",
  czechia: 'Czechia',
  hongkong: 'Hong Kong',
  srilanka: 'Sri Lanka',
  costarica: 'Costa Rica',
  dominicanrepublic: 'Dominican Republic',
  trinidadandtobago: 'Trinidad & Tobago',
  antiguaandbarbuda: 'Antigua & Barbuda',
  bosniaandherzegovina: 'Bosnia & Herzegovina',
  northmacedonia: 'North Macedonia',
  equatorialguinea: 'Equatorial Guinea',
  burkinafaso: 'Burkina Faso',
  capeverde: 'Cabo Verde',
  centralafricanrepublic: 'Central African Republic',
  guineabissau: 'Guinea-Bissau',
  saotomeandprincipe: 'São Tomé & Príncipe',
  sierraleone: 'Sierra Leone',
  elsalvador: 'El Salvador',
  saintkittsandnevis: 'Saint Kitts & Nevis',
  saintlucia: 'Saint Lucia',
  saintvincentandthegrenadines: 'Saint Vincent & the Grenadines',
  timorleste: 'Timor-Leste',
  marshallislands: 'Marshall Islands',
  solomonislands: 'Solomon Islands',
};

function formatDisplayName(key) {
  if (DISPLAY_NAMES[key]) return DISPLAY_NAMES[key];
  return key.charAt(0).toUpperCase() + key.slice(1);
}

const draMod = extractNamedConstants(
  path.join(ROOT, 'src/services/draDatabase.ts'),
  ['DRA_DATABASE', 'DESTINATION_ALIASES']
);
const mapMod = extractNamedConstants(
  path.join(ROOT, 'src/components/travel/TravelMap.tsx'),
  ['LOCATION_MAP', 'ALIAS_MAP']
);
const travelMod = extractNamedConstants(
  path.join(ROOT, 'src/services/offlineTravelService.ts'),
  [
    'COUNTRY_TRAVEL_META',
    'COUNTRY_KEY_ALIASES',
    'USAN_NOMENCLATURE_COUNTRIES',
    'INTERNATIONAL_BRAND_HINTS',
  ]
);

const EXTRA_COORDS = {
  hongkong: [114.17, 22.32],
  drcongo: mapMod.LOCATION_MAP.drc || [15.31, -4.32],
  northmacedonia: mapMod.LOCATION_MAP.macedonia || [21.43, 42.0],
  bosniaandherzegovina: mapMod.LOCATION_MAP.bosnia || [18.41, 43.86],
};

// Normalize country alias keys -> canonical COUNTRY_TRAVEL_META / DRA_DATABASE keys
const mergedCountryAliases = {};
const aliasSources = [
  mapMod.ALIAS_MAP || {},
  draMod.DESTINATION_ALIASES || {},
  travelMod.COUNTRY_KEY_ALIASES || {},
];
for (const src of aliasSources) {
  for (const [alias, target] of Object.entries(src)) {
    const cleanAlias = alias
      .toLowerCase()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/[^a-z]/g, '');
    let cleanTarget = String(target || '').toLowerCase().replace(/[^a-z]/g, '');
    if (cleanTarget === 'drc') cleanTarget = 'drcongo';
    if (cleanTarget === 'bosnia') cleanTarget = 'bosniaandherzegovina';
    if (cleanTarget === 'macedonia') cleanTarget = 'northmacedonia';
    if (cleanAlias && cleanTarget) {
      mergedCountryAliases[cleanAlias] = cleanTarget;
    }
  }
}

const allCanonicalKeys = new Set([
  ...Object.keys(travelMod.COUNTRY_TRAVEL_META || {}),
  ...Object.keys(draMod.DRA_DATABASE || {}),
  ...Object.keys(mapMod.LOCATION_MAP || {}).filter(
    (k) =>
      ![
        'drc',
        'car',
        'swaziland',
        'ivorycoast',
        'bosnia',
        'czechrepublic',
        'macedonia',
        'unitedkingdom',
        'england',
        'scotland',
        'wales',
        'burma',
        'easttimorleste',
        'unitedarabemirates',
        'unitedstates',
      ].includes(k)
  ),
]);

const countries = {};
for (const key of Array.from(allCanonicalKeys).sort()) {
  const meta = travelMod.COUNTRY_TRAVEL_META?.[key] || null;
  const dra = draMod.DRA_DATABASE?.[key] || null;
  const coordKey = key === 'drcongo' ? 'drc' : key;
  const coords = mapMod.LOCATION_MAP?.[coordKey] || mapMod.LOCATION_MAP?.[key] || EXTRA_COORDS[key] || null;

  countries[key] = {
    displayName: formatDisplayName(key),
    lng: coords ? coords[0] : null,
    lat: coords ? coords[1] : null,
    utcOffset: meta ? meta.utcOffset : null,
    timezoneLabel: meta ? meta.timezoneLabel : null,
    region: meta ? meta.region : null,
    strictCustoms: Boolean(meta?.strictCustoms),
    customsSpecifics: meta?.customsSpecifics || null,
    dra: dra
      ? {
          authority: dra.authority,
          number: dra.number,
          website: dra.website || null,
          ambulance: dra.ambulance,
          ambulanceService: dra.ambulanceService || null,
        }
      : null,
  };
}

// Preserve raw LOCATION_MAP entries for TravelMap-parity coordinate lookup (incl. scotland, england, etc.)
const locationCoords = {};
for (const [k, coords] of Object.entries({ ...(mapMod.LOCATION_MAP || {}), ...EXTRA_COORDS })) {
  if (Array.isArray(coords) && coords.length === 2) {
    locationCoords[k] = coords;
  }
}

const output = {
  generatedFrom: [
    'src/services/draDatabase.ts',
    'src/components/travel/TravelMap.tsx',
    'src/services/offlineTravelService.ts',
  ],
  dra: draMod.DRA_DATABASE || {},
  draAliases: draMod.DESTINATION_ALIASES || {},
  countryAliases: mergedCountryAliases,
  locationCoords,
  usanCountries: Array.from(travelMod.USAN_NOMENCLATURE_COUNTRIES || []),
  countries,
  brandHints: travelMod.INTERNATIONAL_BRAND_HINTS || {},
};

const outPath = path.join(ROOT, 'android/app/src/main/assets/data/travel_dra_database.json');
fs.mkdirSync(path.dirname(outPath), { recursive: true });
fs.writeFileSync(outPath, JSON.stringify(output, null, 2) + '\n', 'utf8');

console.log(
  `Synced Travel DB -> ${path.relative(ROOT, outPath)}: ` +
    `${Object.keys(output.dra).length} DRA entries, ` +
    `${Object.keys(output.countries).length} countries, ` +
    `${Object.keys(output.locationCoords).length} coordinates, ` +
    `${Object.keys(output.brandHints).length} international drugs ` +
    `(angola=${Boolean(output.countries.angola?.dra)}, malawi=${Boolean(output.countries.malawi?.dra)}).`
);
