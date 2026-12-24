import { describe, it, expect } from "vitest";
import { getContextualSuggestions, isGenericBoilerplate } from "@/lib/contextualSuggestions";
import type { ChatMessage } from "@/services/aiAssistantService";

describe("contextualSuggestions (multi-turn conversation awareness)", () => {
  it("carries over medications from earlier messages when latest turn asks about a symptom", () => {
    const messages: ChatMessage[] = [
      { id: "1", role: "user", content: "I started Coartem for malaria this morning" },
      {
        id: "2",
        role: "assistant",
        content: "Remember to take Coartem with a meal containing healthy fats.",
        suggestions: [
          "What foods go well with Coartem?",
          "What if I miss a dose of Coartem?",
          "Does Coartem interact with anything?",
        ],
      },
      { id: "3", role: "user", content: "What if I feel nauseous?" },
      { id: "4", role: "assistant", content: "Try sipping clean water and taking light food." },
    ];

    const result = getContextualSuggestions({ messages, currentPage: "/dashboard" });
    expect(result).toHaveLength(3);
    expect(
      result.some((s) => /coartem|nausea|vomit/i.test(s))
    ).toBe(true);
  });

  it("never repeats already-asked user prompts even if supplied in existingSuggestions", () => {
    const messages: ChatMessage[] = [
      { id: "1", role: "user", content: "Common side effects of Amoxicillin" },
      { id: "2", role: "assistant", content: "Amoxicillin can cause mild stomach upset." },
    ];

    const result = getContextualSuggestions({
      messages,
      userQuery: "Common side effects of Amoxicillin",
      existingSuggestions: [
        "Common side effects of Amoxicillin",
        "What foods go well with Amoxicillin?",
        "What if I miss a dose of Amoxicillin?",
      ],
    });

    expect(result).not.toContain("Common side effects of Amoxicillin");
    expect(result).toHaveLength(3);
  });

  it("evolves suggestions across turns instead of repeating previously offered chips", () => {
    const turn1 = getContextualSuggestions({
      messages: [
        { id: "1", role: "user", content: "Tell me about Metformin" },
        { id: "2", role: "assistant", content: "Metformin helps manage blood sugar." },
      ],
    });

    const turn2 = getContextualSuggestions({
      messages: [
        { id: "1", role: "user", content: "Tell me about Metformin" },
        { id: "2", role: "assistant", content: "Metformin helps manage blood sugar.", suggestions: turn1 },
        { id: "3", role: "user", content: turn1[0] },
        { id: "4", role: "assistant", content: "Here is more guidance about Metformin." },
      ],
    });

    expect(turn2).toHaveLength(3);
    expect(turn2).not.toContain(turn1[0]);
    const overlap = turn2.filter((s) => turn1.includes(s));
    expect(overlap.length).toBeLessThan(3);
  });

  it("filters generic boilerplate suggestions", () => {
    expect(isGenericBoilerplate(["Check medications", "View reminders"])).toBe(true);
    const result = getContextualSuggestions({
      existingSuggestions: ["Check medications", "View reminders", "Drug safety"],
      medicines: [{ id: "m1", name: "Coartem", dosage: "20/120mg", addedAt: "2026-01-01" }],
    });
    expect(result).not.toContain("Check medications");
    expect(result).not.toContain("View reminders");
    expect(result.length).toBe(3);
  });
});
