import { db } from '../db.js';
import * as autonomousService from './autonomousService.js';

const usersCol = db.collection('users');

export const getUserProfile = async (uid) => {
  const docRef = await usersCol.doc(uid).get();
  if (!docRef.exists) return null;
  return { id: docRef.id, ...docRef.data() };
};

export const upsertUserProfile = async (uid, data) => {
  const existingDoc = await usersCol.doc(uid).get();
  const existingData = existingDoc.exists ? existingDoc.data() : {};

  const payload = {
    id: uid,
    // Preserve existing status; cannot be self-promoted via public profile endpoint
    isProfessional: existingData.isProfessional ?? false,
    updatedAt: new Date().toISOString()
  };

  const allowedFields = [
    'name',
    'email',
    'dateOfBirth',
    'gender',
    'language',
    'timezone',
    'currentCity',
    'allergies',
    'conditions',
    'photoURL',
    'fcmToken',
    'fcmTokens',
    'fcmUpdatedAt',
    'age',
    'displayName',
    'preferences',
    'lastLogin',
  ];
  for (const field of allowedFields) {
    if (data[field] !== undefined) {
      payload[field] = data[field];
    }
  }

  await usersCol.doc(uid).set(payload, { merge: true });
  
  // --- AUTONOMOUS TIMEZONE ADAPTATION ---
  if (data.timezone) {
    autonomousService.interceptTimezoneChange(uid, data.timezone, data.currentCity);
  }

  const updatedRef = await usersCol.doc(uid).get();
  return { id: updatedRef.id, ...updatedRef.data() };
};
