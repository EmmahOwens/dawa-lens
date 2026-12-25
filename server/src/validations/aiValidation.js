import { z } from 'zod';

const optStr = (maxLen = 200) =>
  z.string().transform((s) => (s.length > maxLen ? s.slice(0, maxLen) : s)).nullable().optional();

const optNum = (min, max) => {
  let s = z.number();
  if (min !== undefined) s = s.min(min);
  if (max !== undefined) s = s.max(max);
  return s.nullable().optional();
};

const optBool = () => z.boolean().nullable().optional();

const medicineInputSchema = z.object({
  id: optStr(100),
  name: z.string().min(1).max(200),
  genericName: optStr(200),
  dosage: optStr(100),
  form: optStr(100),
  currentQuantity: optNum(0, 1000000),
  dosagePerDose: optNum(0, 100),
  frequencyPerDay: optNum(0, 24),
  color: optStr(50),
  icon: optStr(50),
  notes: optStr(2000),
  patientId: optStr(100),
  isConflict: optBool(),
}).strip();

const doseLogInputSchema = z.object({
  id: optStr(100),
  medicineName: z.string().max(200),
  action: z.enum(['taken', 'skipped', 'missed', 'snoozed']),
  actionTime: optStr(100),
  scheduledTime: optStr(100),
  dose: optStr(100),
  patientId: optStr(100),
  reminderId: optStr(100),
}).strip();

const wellnessLogInputSchema = z.object({
  id: optStr(100),
  type: optStr(50),
  timestamp: optStr(100),
  date: optStr(100),
  mood: optNum(1, 5),
  energy: optNum(1, 5),
  symptoms: z.array(z.string().max(200)).max(20).nullable().optional(),
  notes: optStr(2000),
  patientId: optStr(100),
  data: z.record(z.string(), z.unknown()).nullable().optional(),
}).strip();

const reminderInputSchema = z.object({
  id: optStr(100),
  medicineName: z.string().max(200),
  dose: optStr(100),
  time: optStr(100),
  repeatSchedule: optStr(100),
  patientId: optStr(100),
  medicineId: optStr(100),
}).strip();

const patientInputSchema = z.object({
  id: optStr(100),
  name: optStr(100),
  age: optNum(0, 150),
  dateOfBirth: optStr(100),
  gender: optStr(50),
  relation: optStr(50),
  relationship: optStr(50),
  type: optStr(50),
  conditions: z.array(z.string().max(200)).max(50).nullable().optional(),
  allergies: z.array(z.string().max(200)).max(50).nullable().optional(),
  bloodType: optStr(50),
  notes: optStr(2000),
}).strip();

const userProfileInputSchema = z.object({
  id: optStr(100),
  name: optStr(100),
  email: optStr(200),
  age: optNum(0, 150),
  dateOfBirth: optStr(100),
  gender: optStr(50),
  allergies: z.array(z.string().max(200)).max(50).nullable().optional(),
  conditions: z.array(z.string().max(200)).max(50).nullable().optional(),
  isProfessional: optBool(),
  language: optStr(50),
}).strip();

const vitalitySummaryInputSchema = z.object({
  name: optStr(100),
  adherence: z.number().nullable().optional(),
  energy: z.number().nullable().optional(),
  mood: z.number().nullable().optional(),
  type: optStr(100),
  score: z.number().nullable().optional(),
  label: optStr(200),
  value: z.any().optional(),
}).passthrough();

export const wellnessQuoteSchema = z.object({
  body: z.object({
    userName: optStr(100),
  })
});

export const healthDiscoveriesSchema = z.object({
  body: z.object({}).optional()
});

export const coachAdviceSchema = z.object({
  body: z.object({
    logs: z.array(doseLogInputSchema).max(50).optional(),
    medicines: z.array(medicineInputSchema).max(50).optional(),
    userName: optStr(100),
  })
});

export const holisticSafetySchema = z.object({
  body: z.object({
    medicines: z.array(medicineInputSchema).max(50),
    lifestyleFactors: z.array(z.string().max(200)).max(20).optional(),
  })
});

export const travelAdviceSchema = z.object({
  body: z.object({
    medicines: z.array(medicineInputSchema).max(50),
    destination: z.string().max(200),
    currentCity: z.string().max(200).optional(),
    homeTimezone: z.string().max(100).optional(),
    targetTimezone: z.string().max(100).optional(),
  })
});

export const wellnessInsightSchema = z.object({
  body: z.object({
    doseLogs: z.array(doseLogInputSchema).max(100).optional(),
    wellnessLogs: z.array(wellnessLogInputSchema).max(100).optional(),
    medicines: z.array(medicineInputSchema).max(50).optional(),
    patientContext: z.object({
      name: optStr(100),
      age: optNum(0, 150),
      gender: optStr(50),
      type: optStr(50),
      conditions: z.array(z.string().max(200)).max(50).nullable().optional(),
      allergies: z.array(z.string().max(200)).max(50).nullable().optional(),
    }).nullable().optional(),
  })
});

export const mealCheckSchema = z.object({
  body: z.object({
    medicines: z.array(medicineInputSchema).max(50),
    mealDescription: z.string().min(1).max(1000, 'Meal description too long'),
  })
});

export const nutritionalGuidanceSchema = z.object({
  body: z.object({
    medicines: z.array(medicineInputSchema).max(50),
  })
});

export const emotionReflectionSchema = z.object({
  body: z.object({
    mood: z.number().min(1).max(5),
    energy: z.number().min(1).max(5),
    symptoms: z.array(z.string().max(200)).max(20).optional(),
    medicines: z.array(medicineInputSchema).max(50).optional(),
  })
});

export const chatSchema = z.object({
  body: z.object({
    messages: z.array(z.object({
      id: z.string().nullable().optional(),
      role: z.enum(['user', 'assistant', 'system']),
      content: z.string().max(20000).nullable().optional(),
      text: z.string().max(20000).nullable().optional(),
      source: z.string().nullable().optional(),
      suggestions: z.array(z.string()).nullable().optional(),
      action: z.any().optional(),
    }).passthrough()).max(50),
    medicines: z.array(medicineInputSchema).max(50).nullable().optional(),
    userProfile: userProfileInputSchema.nullable().optional(),
    doseLogs: z.array(doseLogInputSchema).max(50).nullable().optional(),
    reminders: z.array(reminderInputSchema).max(50).nullable().optional(),
    wellnessLogs: z.array(wellnessLogInputSchema).max(50).nullable().optional(),
    vitalitySummary: z.array(vitalitySummaryInputSchema).max(20).nullable().optional(),
    patients: z.array(patientInputSchema).max(20).nullable().optional(),
    selectedPatientId: optStr(100),
    currentPage: optStr(200),
  }).passthrough()
});
