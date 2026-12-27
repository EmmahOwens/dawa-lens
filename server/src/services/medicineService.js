import { db } from '../db.js';
import * as autonomousService from './autonomousService.js';
import AppError from '../utils/AppError.js';
import { assertPatientOwnership } from '../utils/assertPatientOwnership.js';

const medicinesCol = db.collection('medicines');

const getSortMs = (doc, ...fields) => {
  for (const field of fields) {
    const val = doc?.[field];
    if (!val) continue;
    const ms = new Date(val).getTime();
    if (!Number.isNaN(ms)) return ms;
  }
  return 0;
};

export const getAllMedicines = async (userId, patientId) => {
  let query = medicinesCol.where('userId', '==', userId);
  if (patientId) {
    query = query.where('patientId', '==', patientId);
  }

  const snapshot = await query.get();

  const medicines = [];
  snapshot.forEach(doc => {
    medicines.push({ id: doc.id, _id: doc.id, ...doc.data() });
  });

  medicines.sort(
    (a, b) => getSortMs(b, 'addedAt', 'createdAt') - getSortMs(a, 'addedAt', 'createdAt')
  );

  return medicines;
};

export const createMedicine = async (data) => {
  const { id, _id, ...rest } = data;
  await assertPatientOwnership(rest.userId, rest.patientId);
  const now = new Date().toISOString();
  rest.addedAt = rest.addedAt || rest.createdAt || now;
  rest.updatedAt = rest.updatedAt || rest.addedAt;
  const docId = [id, _id].find((v) => typeof v === 'string' && v.trim() && !v.includes('/'));

  let result;
  if (docId) {
    // If ID is provided, verify it does not belong to another user before upsert
    const existingSnap = await medicinesCol.doc(docId).get();
    if (existingSnap.exists && existingSnap.data()?.userId && existingSnap.data().userId !== rest.userId) {
      throw new AppError('Permission denied: Target medicine document is owned by another user', 403);
    }
    const payload = { ...rest, id: docId };
    await medicinesCol.doc(docId).set(payload, { merge: true });
    result = { id: docId, _id: docId, ...payload };
  } else {
    const docRef = await medicinesCol.add(rest);
    result = { id: docRef.id, _id: docRef.id, ...rest };
  }

  // --- AUTONOMOUS SAFETY INTERCEPTOR ---
  // We run this in the background (no await) so it doesn't block the response
  autonomousService.interceptMedicineSafety(result.userId, result.patientId, result);

  return result;
};

export const updateMedicine = async (id, data, requestingUserId) => {
  if (requestingUserId) {
    const docSnap = await medicinesCol.doc(id).get();
    if (!docSnap.exists) {
      throw new AppError('Medicine not found', 404);
    }
    if (docSnap.data().userId !== requestingUserId) {
      throw new AppError('You do not have permission to modify this medicine', 403);
    }
  }

  if (requestingUserId && data.patientId !== undefined) {
    await assertPatientOwnership(requestingUserId, data.patientId);
  }
  data.updatedAt = new Date().toISOString();
  
  await medicinesCol.doc(id).update(data);
  
  const docRef = await medicinesCol.doc(id).get();
  return { id: docRef.id, _id: docRef.id, ...docRef.data() };
};

export const deleteMedicine = async (id, requestingUserId) => {
  if (requestingUserId) {
    const docSnap = await medicinesCol.doc(id).get();
    if (!docSnap.exists) {
      throw new AppError('Medicine not found', 404);
    }
    if (docSnap.data().userId !== requestingUserId) {
      throw new AppError('You do not have permission to delete this medicine', 403);
    }
  }

  await medicinesCol.doc(id).delete();
  return true;
};
