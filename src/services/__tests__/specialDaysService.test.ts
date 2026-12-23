import { describe, it, expect } from "vitest";
import {
  computeEasterSunday,
  computeHolidayRefillAdvisory,
  isBirthdayOnDate,
  parseIcsCalendar,
  resolveSpecialDayForDate,
} from "../specialDaysService";

describe("specialDaysService", () => {
  it("computes Gregorian Easter accurately across years", () => {
    expect(computeEasterSunday(2025)).toEqual([4, 20]);
    expect(computeEasterSunday(2026)).toEqual([4, 5]);
    expect(computeEasterSunday(2027)).toEqual([3, 28]);
  });

  it("resolves fixed, movable, and regional holidays", () => {
    const christmas = resolveSpecialDayForDate({ date: new Date(2026, 11, 25), region: "UG" });
    expect(christmas?.title).toBe("Christmas Day");
    expect(christmas?.isPublicHolidayClosure).toBe(true);

    const thanksgiving = resolveSpecialDayForDate({ date: new Date(2026, 10, 26), region: "US" });
    expect(thanksgiving?.title).toBe("Thanksgiving");

    const ugIndep = resolveSpecialDayForDate({ date: new Date(2026, 9, 9), region: "UG" });
    expect(ugIndep?.title).toBe("Independence Day");
    expect(ugIndep?.isPublicHolidayClosure).toBe(true);
  });

  it("prioritizes user birthday over major holidays and retains secondary tag", () => {
    const ev = resolveSpecialDayForDate({
      date: new Date(2026, 11, 25),
      userName: "Maria",
      userDateOfBirth: "1996-12-25",
      region: "GLOBAL",
    });
    expect(ev?.category).toBe("USER_BIRTHDAY");
    expect(ev?.shortGreeting).toContain("Happy Birthday, Maria");
    expect(ev?.secondaryTag).toContain("Christmas Day");
    expect(ev?.isPublicHolidayClosure).toBe(true);
  });

  it("handles leap-year birthdays on Feb 28 in non-leap years", () => {
    expect(isBirthdayOnDate("2000-02-29", new Date(2026, 1, 28))).toBe(true);
    expect(isBirthdayOnDate("2000-02-29", new Date(2028, 1, 29))).toBe(true);
  });

  it("matches health awareness days only for relevant conditions or medicines", () => {
    expect(resolveSpecialDayForDate({ date: new Date(2026, 10, 14), region: "GLOBAL" })).toBeNull();
    const match = resolveSpecialDayForDate({
      date: new Date(2026, 10, 14),
      medicineNames: ["Metformin 500mg"],
      region: "GLOBAL",
    });
    expect(match?.title).toBe("World Diabetes Day");
  });

  it("computes pre-holiday refill advisory before Christmas", () => {
    const advisory = computeHolidayRefillAdvisory(
      [
        {
          id: "m1",
          name: "Metformin",
          dosage: "500mg",
          currentQuantity: 6,
          dosagePerDose: 1,
          frequencyPerDay: 2,
          addedAt: "2026-12-01",
        },
      ],
      [
        {
          id: "r1",
          medicineId: "m1",
          medicineName: "Metformin",
          dose: "500mg",
          time: "08:00, 20:00",
          repeatSchedule: "daily",
          enabled: true,
          createdAt: "2026-12-01",
        },
      ],
      { date: new Date(2026, 11, 22), region: "UG" }
    );
    expect(advisory?.holidayTitle).toBe("Christmas Day");
    expect(advisory?.daysUntilHoliday).toBe(3);
    expect(advisory?.affectedMedicines).toEqual(["Metformin"]);
  });

  it("parses .ics VEVENT entries locally", () => {
    const ics = [
      "BEGIN:VCALENDAR",
      "BEGIN:VEVENT",
      "SUMMARY:Local Founders Holiday",
      "DTSTART;VALUE=DATE:20260715",
      "END:VEVENT",
      "BEGIN:VEVENT",
      "SUMMARY:Aunt Rose Birthday",
      "DTSTART:20260820T000000Z",
      "END:VEVENT",
      "END:VCALENDAR",
    ].join("\r\n");

    const parsed = parseIcsCalendar(ics);
    expect(parsed).toHaveLength(2);
    expect(parsed[0]).toMatchObject({
      title: "Local Founders Holiday",
      month: 7,
      day: 15,
      isPublicHolidayClosure: true,
    });
    expect(parsed[1]).toMatchObject({
      title: "Aunt Rose Birthday",
      month: 8,
      day: 20,
      emoji: "🎂",
    });
  });
});
