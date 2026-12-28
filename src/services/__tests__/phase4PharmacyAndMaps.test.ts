import { describe, it, expect, beforeEach } from "vitest";
import {
  extractUgandaDistricts,
  resolveOsrmProfile,
  formatOsrmStepInstruction,
} from "../pharmacyService";
import {
  buildOfflineUgandaStyle,
  COMPOSITE_PHARMACY_MAP_STYLE,
  OPENFREEMAP_STREETS_STYLE_URL,
} from "../mapTileService";
import { submitPharmacyFeedback, getQueuedFeedback } from "../pharmacyFeedbackService";

describe("Phase 4 — Offline Uganda Maps & NDA Reporting", () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it("extracts unique Uganda districts with priority hubs first and remaining sorted", () => {
    const districts = extractUgandaDistricts([
      { district: "Soroti" },
      { district: "Kampala" },
      { district: "Arua" },
      { district: "kampala" },
      { district: "Wakiso" },
      { district: "" },
      { district: "Gulu" },
      { district: "Bushenyi" },
    ]);
    expect(districts).toEqual(["ALL", "Kampala", "Wakiso", "Gulu", "Arua", "Bushenyi", "Soroti"]);
  });

  it("uses OSRM foot profile for walking and driving for boda_boda/driving", () => {
    expect(resolveOsrmProfile("walking")).toBe("foot");
    expect(resolveOsrmProfile("boda_boda")).toBe("driving");
    expect(resolveOsrmProfile("driving")).toBe("driving");
  });

  it("formats OSRM maneuver steps clearly", () => {
    expect(
      formatOsrmStepInstruction({
        maneuver: { type: "turn", modifier: "left" },
        name: "Jinja Road",
      })
    ).toBe("Turn left onto Jinja Road");
    expect(formatOsrmStepInstruction({ maneuver: { type: "arrive" }, name: "" })).toBe("Arrive");
  });

  it("builds PMTiles vector offline style when local pack is available", () => {
    const vectorStyle = buildOfflineUgandaStyle(true);
    expect((vectorStyle.sources as any)["uganda-pmtiles"]).toEqual({
      type: "vector",
      url: "pmtiles://uganda-local",
    });

    const fallbackStyle = buildOfflineUgandaStyle(false);
    expect((fallbackStyle.sources as any)["uganda-pmtiles"]).toBeUndefined();
    expect((fallbackStyle.sources as any)["uganda-boundary"]).toBeDefined();
  });

  it("uses keyless OpenFreeMap and OSM basemaps without CARTO URLs", () => {
    expect(OPENFREEMAP_STREETS_STYLE_URL).toContain("tiles.openfreemap.org");
    expect(JSON.stringify(COMPOSITE_PHARMACY_MAP_STYLE)).not.toContain("basemaps.cartocdn.com");
  });

  it("queues suspected_counterfeit and unlicensed_outlet NDA reports when offline", async () => {
    Object.defineProperty(navigator, "onLine", { value: false, configurable: true });
    const res1 = await submitPharmacyFeedback({
      pharmacyId: "p-1",
      pharmacyName: "Test Pharmacy",
      currentLat: 0.3476,
      currentLng: 32.5825,
      feedbackType: "suspected_counterfeit",
      notes: "Suspicious packaging seal",
    });
    const res2 = await submitPharmacyFeedback({
      pharmacyId: "p-2",
      pharmacyName: "Unlicensed Shop",
      currentLat: 0.35,
      currentLng: 32.59,
      feedbackType: "unlicensed_outlet",
    });
    expect(res1.success && res1.queued).toBe(true);
    expect(res2.success && res2.queued).toBe(true);
    const queued = getQueuedFeedback();
    expect(queued.map((q) => q.feedbackType)).toEqual([
      "suspected_counterfeit",
      "unlicensed_outlet",
    ]);
  });
});
