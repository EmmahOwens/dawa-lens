import { z } from 'zod';

export const createPatientSchema = z.object({
  body: z.object({
    id: z.string().max(128).optional(),
    _id: z.string().max(128).optional(),
    managedBy: z.string({ required_error: 'managedBy is required' }),
    name: z.string({ required_error: 'Patient name is required' }).min(1).max(200),
    age: z.number().nullable().optional(),
    weight: z.number().nullable().optional(),
    relation: z.string().max(64).nullable().optional(),
    relationship: z.string().max(100).nullable().optional(),
    type: z.string().max(32).nullable().optional(),
    bloodType: z.string().max(16).nullable().optional(),
    color: z.string().max(32).nullable().optional(),
    notes: z.string().max(2000).nullable().optional(),
    allergies: z.array(z.string()).max(50).nullable().optional(),
    conditions: z.array(z.string()).max(50).nullable().optional(),
    avatar: z.string().max(512).nullable().optional(),
    dateOfBirth: z.string().max(100).nullable().optional(),
    gender: z.string().max(50).nullable().optional(),
    createdAt: z.string().max(100).optional(),
    updatedAt: z.string().max(100).optional(),
  })
});

export const updatePatientSchema = z.object({
  params: z.object({
    id: z.string({ required_error: 'Patient ID is required' }),
  }),
  body: z.object({
    name: z.string().min(1).max(200).optional(),
    age: z.number().nullable().optional(),
    weight: z.number().nullable().optional(),
    relation: z.string().max(64).nullable().optional(),
    relationship: z.string().max(100).nullable().optional(),
    type: z.string().max(32).nullable().optional(),
    bloodType: z.string().max(16).nullable().optional(),
    color: z.string().max(32).nullable().optional(),
    notes: z.string().max(2000).nullable().optional(),
    allergies: z.array(z.string()).max(50).nullable().optional(),
    conditions: z.array(z.string()).max(50).nullable().optional(),
    avatar: z.string().max(512).nullable().optional(),
    dateOfBirth: z.string().max(100).nullable().optional(),
    gender: z.string().max(50).nullable().optional(),
    updatedAt: z.string().max(100).optional(),
  })
});

export const getPatientsSchema = z.object({
  query: z.object({
    managedBy: z.string({ required_error: 'managedBy query parameter is required' }),
  })
});
