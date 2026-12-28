import React from "react";
import { render, screen, fireEvent, waitFor, cleanup } from "@testing-library/react";
import { describe, it, expect, vi, afterEach } from "vitest";
import { ProfileAndBackupSection } from "../ProfileAndBackupSection";

vi.mock("sonner", () => ({
  toast: {
    success: vi.fn(),
    error: vi.fn(),
  },
}));

vi.mock("@/lib/firebase", () => ({
  auth: { currentUser: null },
}));

vi.mock("@/services/api", () => ({
  usersApi: { deleteAccount: vi.fn() },
}));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe("ProfileAndBackupSection — Clinical Profile saving", () => {
  it("renders saved conditions and allergies directly on the Clinical Profile card", () => {
    render(
      <ProfileAndBackupSection
        userProfile={{
          id: "local",
          name: "Grace K",
          conditions: ["Hypertension"],
          allergies: ["Penicillin"],
        }}
        medicines={[]}
        reminders={[]}
        doseLogs={[]}
        wellnessLogs={[]}
        patients={[]}
        onUpdateProfile={vi.fn()}
        onClearLocalData={vi.fn()}
      />
    );

    expect(screen.getByText("Hypertension")).toBeInTheDocument();
    expect(screen.getByText("Allergy: Penicillin")).toBeInTheDocument();
  });

  it("commits pending typed condition and allergy input on Save without clicking +", async () => {
    const onUpdateProfile = vi.fn().mockResolvedValue(undefined);

    render(
      <ProfileAndBackupSection
        userProfile={{
          id: "local",
          name: "Grace K",
          conditions: ["Asthma"],
          allergies: [],
        }}
        medicines={[]}
        reminders={[]}
        doseLogs={[]}
        wellnessLogs={[]}
        patients={[]}
        onUpdateProfile={onUpdateProfile}
        onClearLocalData={vi.fn()}
      />
    );

    fireEvent.click(screen.getByRole("button", { name: /edit health profile/i }));

    fireEvent.change(screen.getByPlaceholderText(/Hypertension, Type 2 Diabetes/i), {
      target: { value: "Hypertension, asthma" },
    });
    fireEvent.change(screen.getByPlaceholderText(/Penicillin, Sulfa drugs/i), {
      target: { value: "Penicillin" },
    });

    fireEvent.click(screen.getByRole("button", { name: /save profile/i }));

    await waitFor(() => {
      expect(onUpdateProfile).toHaveBeenCalledWith(
        expect.objectContaining({
          name: "Grace K",
          conditions: ["Asthma", "Hypertension"],
          allergies: ["Penicillin"],
        })
      );
    });
  });
});
