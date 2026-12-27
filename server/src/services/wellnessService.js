import { db } from '../db.js';
import * as autonomousService from './autonomousService.js';
import AppError from '../utils/AppError.js';
import { assertPatientOwnership } from '../utils/assertPatientOwnership.js';

const wellnessCol = db.collection('wellnessLogs');

export const getWellnessLogs = async (userId, patientId) => {
  let query = wellnessCol.where('userId', '==', userId);
  if (patientId) {
    query = query.where('patientId', '==', patientId);
  }
  
  const snapshot = await query.get();
  
  const logs = [];
  snapshot.forEach(doc => {
    logs.push({ id: doc.id, _id: doc.id, ...doc.data() });
  });

  logs.sort((a, b) => {
    const msA = (a.timestamp || a.createdAt) ? new Date(a.timestamp || a.createdAt).getTime() || 0 : 0;
    const msB = (b.timestamp || b.createdAt) ? new Date(b.timestamp || b.createdAt).getTime() || 0 : 0;
    return msB - msA;
  });
  
  return logs.slice(0, 100);
};

export const createWellnessLog = async (data) => {
  const { id, _id, ...rest } = data;
  await assertPatientOwnership(rest.userId, rest.patientId);
  if (!rest.timestamp) {
    rest.timestamp = new Date().toISOString();
  }
  if (!rest.createdAt) {
    rest.createdAt = rest.timestamp;
  }

  const docId = [id, _id].find((v) => typeof v === 'string' && v.trim() && !v.includes('/'));
  let log;
  if (docId) {
    const existingSnap = await wellnessCol.doc(docId).get();
    if (existingSnap.exists && existingSnap.data()?.userId && existingSnap.data().userId !== rest.userId) {
      throw new AppError('Permission denied: Target wellness log is owned by another user', 403);
    }
    const payload = { ...rest, id: docId };
    await wellnessCol.doc(docId).set(payload, { merge: true });
    log = { id: docId, _id: docId, ...payload };
  } else {
    const docRef = await wellnessCol.add(rest);
    log = { id: docRef.id, _id: docRef.id, ...rest };
  }

  // --- AUTONOMOUS MEAL INTERACTION MONITOR ---
  if (rest.type === 'food' && rest.data && rest.data.meal) {
    autonomousService.interceptMealSafety(rest.userId, rest.patientId, rest.data.meal);
  }

  return log;
};

export const deleteWellnessLog = async (id, requestingUserId) => {
  if (requestingUserId) {
    const docSnap = await wellnessCol.doc(id).get();
    if (!docSnap.exists) {
      throw new AppError('Wellness log not found', 404);
    }
    if (docSnap.data().userId !== requestingUserId) {
      throw new AppError('You do not have permission to delete this wellness log', 403);
    }
  }

  await wellnessCol.doc(id).delete();
  return true;
};

