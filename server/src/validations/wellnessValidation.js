import { z } from 'zod';

export const logWellnessSchema = z.object({
  body: z.object({
    id: z.string().max(128).optional(),
    _id: z.string().max(128).optional(),
    userId: z.string({ required_error: 'User ID is required' }),
    type: z.enum(['symptom', 'food', 'mood', 'vitals'], { 
      required_error: 'Log type must be symptom, food, mood, or vitals' 
    }),
    patientId: z.string().nullable().optional(),
    timestamp: z.string().max(100).optional(),
    date: z.string().max(100).nullable().optional(),
    mood: z.number().nullable().optional(),
    energy: z.number().nullable().optional(),
    symptoms: z.array(z.string()).max(30).nullable().optional(),
    data: z.record(z.string(), z.unknown()).optional(),
    notes: z.string().max(2000).nullable().optional(),
    createdAt: z.string().max(100).optional(),
  })
});

export const getWellnessSchema = z.object({
  query: z.object({
    userId: z.string({ required_error: 'User ID query parameter is required' }),
    patientId: z.string().optional(),
  })
});
