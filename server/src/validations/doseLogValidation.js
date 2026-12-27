import { z } from 'zod';

export const createDoseLogSchema = z.object({
  body: z.object({
    id: z.string().max(128).optional(),
    userId: z.string({ required_error: 'userId is required' }),
    medicineName: z.string({ required_error: 'Medicine name is required' }).max(200),
    action: z.enum(['taken', 'skipped', 'missed', 'snoozed'], { required_error: 'Action is required' }),
    actionTime: z.string().max(100).optional(),
    dose: z.string().max(100).optional(),
    medicineId: z.string().max(128).nullable().optional(),
    reminderId: z.string().max(128).nullable().optional(),
    scheduledTime: z.string().max(100).optional(),
    patientId: z.string().nullable().optional(),
    idempotencyKey: z.string().max(128).optional(),
    isSnoozed: z.boolean().optional(),
    snoozeUntil: z.string().max(100).nullable().optional(),
    timezoneOffsetMinutes: z.number().int().min(-840).max(840).optional(),
    utcOffsetMinutes: z.number().int().min(-840).max(840).optional(),
    localTime: z.string().regex(/^\d{1,2}:\d{2}$/).optional(),
  })
});

export const getDoseLogsSchema = z.object({
  query: z.object({
    userId: z.string({ required_error: 'userId query parameter is required' }),
    // Optional: scope logs to a specific family member / client
    patientId: z.string().optional(),
  })
});
