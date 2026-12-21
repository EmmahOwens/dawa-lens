import { z } from 'zod';

export const getUserSchema = z.object({
  params: z.object({
    uid: z.string({ required_error: 'User UID is required' }),
  })
});

export const upsertUserSchema = z.object({
  body: z.object({
    uid: z.string({ required_error: 'User ID is required' }),
    name: z.string().max(200).optional(),
    email: z.string().max(254).nullable().optional(),
    dateOfBirth: z.string().max(100).nullable().optional(),
    gender: z.string().max(50).nullable().optional(),
    language: z.string().max(50).optional(),
    timezone: z.string().max(100).nullable().optional(),
    currentCity: z.string().max(200).nullable().optional(),
    allergies: z.array(z.string()).max(50).nullable().optional(),
    conditions: z.array(z.string()).max(50).nullable().optional(),
    photoURL: z.string().max(1024).nullable().optional(),
    fcmToken: z.string().max(512).nullable().optional(),
    fcmUpdatedAt: z.string().max(64).nullable().optional(),
  })
});
