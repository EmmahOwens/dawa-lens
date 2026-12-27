import { z } from 'zod';

export const createMedicineSchema = z.object({
  body: z.object({
    id: z.string().max(128).optional(),
    _id: z.string().max(128).optional(),
    userId: z.string({ required_error: 'userId is required' }),
    name: z.string({ required_error: 'Medicine name is required' }).min(1).max(200),
    genericName: z.string().max(200).nullable().optional(),
    dosage: z.string().max(100).nullable().optional(),
    form: z.string().max(100).nullable().optional(),
    unit: z.string().max(50).nullable().optional(),
    currentQuantity: z.number().nullable().optional(),
    totalQuantity: z.number().nullable().optional(),
    dosagePerDose: z.number().nullable().optional(),
    frequencyPerDay: z.number().nullable().optional(),
    patientId: z.string().nullable().optional(),
    icon: z.string().max(64).nullable().optional(),
    color: z.string().max(50).nullable().optional(),
    notes: z.string().max(2000).nullable().optional(),
    imageUrl: z.string().max(2048).nullable().optional(),
    isConflict: z.boolean().nullable().optional(),
    rxcui: z.string().max(64).nullable().optional(),
    rxNormConcept: z.record(z.string(), z.unknown()).nullable().optional(),
    expiryDate: z.string().max(32).nullable().optional(),
    batchNumber: z.string().max(64).nullable().optional(),
    totalDoses: z.number().nullable().optional(),
    dosesTaken: z.number().nullable().optional(),
    addedAt: z.string().max(100).optional(),
    createdAt: z.string().max(100).optional(),
    updatedAt: z.string().max(100).optional(),
  })
});

export const updateMedicineSchema = z.object({
  params: z.object({
    id: z.string({ required_error: 'Medicine ID is required' }),
  }),
  body: z.object({
    name: z.string().min(1).max(200).optional(),
    genericName: z.string().max(200).nullable().optional(),
    dosage: z.string().max(100).nullable().optional(),
    form: z.string().max(100).nullable().optional(),
    unit: z.string().max(50).nullable().optional(),
    currentQuantity: z.number().nullable().optional(),
    totalQuantity: z.number().nullable().optional(),
    dosagePerDose: z.number().nullable().optional(),
    frequencyPerDay: z.number().nullable().optional(),
    patientId: z.string().nullable().optional(),
    icon: z.string().max(64).nullable().optional(),
    color: z.string().max(50).nullable().optional(),
    notes: z.string().max(2000).nullable().optional(),
    imageUrl: z.string().max(2048).nullable().optional(),
    isConflict: z.boolean().nullable().optional(),
    rxcui: z.string().max(64).nullable().optional(),
    rxNormConcept: z.record(z.string(), z.unknown()).nullable().optional(),
    expiryDate: z.string().max(32).nullable().optional(),
    batchNumber: z.string().max(64).nullable().optional(),
    totalDoses: z.number().nullable().optional(),
    dosesTaken: z.number().nullable().optional(),
    updatedAt: z.string().max(100).optional(),
  })
});

export const getMedicinesSchema = z.object({
  query: z.object({
    userId: z.string({ required_error: 'userId query parameter is required' }),
    patientId: z.string().optional(),
  })
});
