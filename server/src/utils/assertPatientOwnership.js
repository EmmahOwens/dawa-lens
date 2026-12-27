import { db } from '../db.js';
import AppError from './AppError.js';

/**
 * Verifies that a referenced patientId belongs to the authenticated user.
 * No-ops for null/empty/'host' patientIds (the primary account owner).
 */
export async function assertPatientOwnership(userId, patientId) {
  if (
    !patientId ||
    patientId === 'null' ||
    patientId === 'undefined' ||
    patientId === 'host' ||
    patientId === userId
  ) {
    return;
  }
  const snap = await db.collection('patients').doc(String(patientId)).get();
  if (!snap.exists) {
    return; // Allow offline-created patient references to sync after creation
  }
  const managedBy = snap.data()?.managedBy;
  if (managedBy && managedBy !== userId) {
    throw new AppError('Permission denied: Referenced patient profile is owned by another user', 403);
  }
}
