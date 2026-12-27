import { db, authAdmin } from '../db.js';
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

async function deleteByQuery(query) {
  const snap = await query.get();
  if (snap.empty) return 0;
  let deleted = 0;
  let batch = db.batch();
  let ops = 0;
  for (const doc of snap.docs) {
    batch.delete(doc.ref);
    ops++;
    deleted++;
    if (ops >= 400) {
      await batch.commit();
      batch = db.batch();
      ops = 0;
    }
  }
  if (ops > 0) {
    await batch.commit();
  }
  return deleted;
}

export const deleteUserAccount = async (uid) => {
  const targets = [
    db.collection('medicines').where('userId', '==', uid),
    db.collection('reminders').where('userId', '==', uid),
    db.collection('doseLogs').where('userId', '==', uid),
    db.collection('wellnessLogs').where('userId', '==', uid),
    db.collection('scheduleAuditLogs').where('userId', '==', uid),
    db.collection('suggestions').where('userId', '==', uid),
    db.collection('careReports').where('userId', '==', uid),
    db.collection('patients').where('managedBy', '==', uid),
    db.collection('caregiverInvites').where('patientUserId', '==', uid),
    db.collection('caregiverLinks').where('patientUserId', '==', uid),
    db.collection('caregiverLinks').where('caregiverUserId', '==', uid),
  ];

  await Promise.all(targets.map((q) => deleteByQuery(q)));
  await usersCol.doc(uid).delete().catch(() => {});

  try {
    await authAdmin.deleteUser(uid);
  } catch (err) {
    if (err?.code !== 'auth/user-not-found') {
      throw err;
    }
  }

  return { deleted: true, uid };
};
