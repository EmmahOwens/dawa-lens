import { describe, it, expect } from "vitest";
import { parseEastAfricanDosage } from "./eastAfricanDosageParser";

describe("parseEastAfricanDosage", () => {
  it("parses East African AxB shorthand with duration fractions (2x3 5/7)", () => {
    const res = parseEastAfricanDosage("Paracetamol 500mg 2x3 5/7");
    expect(res.strength).toBe("500mg");
    expect(res.shorthandCode).toBe("2x3");
    expect(res.doseQty).toBe(2);
    expect(res.timesPerDay).toBe(3);
    expect(res.intervalHours).toBe(8);
    expect(res.durationDays).toBe(5);
    expect(res.slots).toEqual(["morning", "afternoon", "night"]);
    expect(res.confirmationPrompt).toContain("2 tablets, 3 times daily");
    expect(res.confirmationPrompt).toContain("for 5 days");
    expect(res.requiresConfirmation).toBe(true);
  });

  it("parses 3x1 once-daily dosing", () => {
    const res = parseEastAfricanDosage("Amoxicillin 3x1");
    expect(res.doseQty).toBe(3);
    expect(res.timesPerDay).toBe(1);
    expect(res.intervalHours).toBe(24);
    expect(res.slots).toEqual(["morning"]);
  });

  it("parses half-tablet and week fraction (1/2x2 2/52)", () => {
    const res = parseEastAfricanDosage("1/2x2 2/52");
    expect(res.doseQty).toBe(0.5);
    expect(res.timesPerDay).toBe(2);
    expect(res.intervalHours).toBe(12);
    expect(res.durationDays).toBe(14);
  });

  it("parses Latin abbreviations and x7/7 duration (Ciprofloxacin 500mg BD x7/7)", () => {
    const res = parseEastAfricanDosage("Ciprofloxacin 500mg BD x7/7");
    expect(res.strength).toBe("500mg");
    expect(res.shorthandCode).toBe("BD");
    expect(res.timesPerDay).toBe(2);
    expect(res.intervalHours).toBe(12);
    expect(res.durationDays).toBe(7);
  });

  it("parses morning+afternoon+evening notation (1+0+1)", () => {
    const res = parseEastAfricanDosage("Metformin 500mg 1+0+1");
    expect(res.shorthandCode).toBe("1+0+1");
    expect(res.doseQty).toBe(1);
    expect(res.timesPerDay).toBe(2);
    expect(res.slots).toEqual(["morning", "evening"]);
  });
});
