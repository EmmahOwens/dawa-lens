import { describe, it, expect } from "vitest";
import { isNewerVersion, fetchLatestRelease } from "../update";

describe("update utility", () => {
  describe("isNewerVersion", () => {
    it("returns true when remote version is higher than local", () => {
      expect(isNewerVersion("1.7.19", "1.7.18")).toBe(true);
      expect(isNewerVersion("v1.8.0", "1.7.18")).toBe(true);
      expect(isNewerVersion("v.2.0.0", "1.7.18")).toBe(true);
      expect(isNewerVersion("1.7.18.1", "1.7.18")).toBe(true);
    });

    it("returns false when remote version is equal or lower", () => {
      expect(isNewerVersion("1.7.18", "1.7.18")).toBe(false);
      expect(isNewerVersion("v1.7.18", "1.7.18")).toBe(false);
      expect(isNewerVersion("1.7.17", "1.7.18")).toBe(false);
      expect(isNewerVersion("1.0.0", "1.7.18")).toBe(false);
    });

    it("handles invalid or non-numeric version strings gracefully", () => {
      expect(isNewerVersion("abc", "1.7.18")).toBe(false);
      expect(isNewerVersion("", "1.7.18")).toBe(false);
    });
  });

  describe("fetchLatestRelease", () => {
    it("returns null on web platform without fetching releases", async () => {
      const result = await fetchLatestRelease();
      expect(result).toBeNull();
    });
  });
});
