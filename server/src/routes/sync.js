import express from 'express';
import { db } from '../db.js';
import { protect } from '../middleware/authMiddleware.js';

const router = express.Router();

const getSortTime = (doc, ...fields) => {
  for (const field of fields) {
    const value = doc?.[field];
    if (!value) continue;
    const ms = new Date(value).getTime();
    if (!Number.isNaN(ms)) return ms;
  }
  return 0;
};

const mapSnapshot = (snap) =>
  snap.docs.map((d) => ({
    ...d.data(),
    id: d.id,
  }));

// GET /api/v1/sync/snapshot — unified server-side snapshot of all 7 sync collections
router.get('/snapshot', protect, async (req, res, next) => {
  try {
    const uid = req.user.uid;

    const [
      userSnap,
      patientsSnap,
      medicinesSnap,
      remindersSnap,
      doseLogsSnap,
      wellnessLogsSnap,
      auditLogsSnap,
    ] = await Promise.all([
      db.collection('users').doc(uid).get(),
      db.collection('patients').where('managedBy', '==', uid).get(),
      db.collection('medicines').where('userId', '==', uid).get(),
      db.collection('reminders').where('userId', '==', uid).get(),
      db.collection('doseLogs').where('userId', '==', uid).get(),
      db.collection('wellnessLogs').where('userId', '==', uid).get(),
      db.collection('scheduleAuditLogs').where('userId', '==', uid).get(),
    ]);

    const userProfile = userSnap.exists
      ? { ...userSnap.data(), id: userSnap.id }
      : null;

    const patients = mapSnapshot(patientsSnap).sort(
      (a, b) => getSortTime(a, 'createdAt') - getSortTime(b, 'createdAt')
    );

    const medicines = mapSnapshot(medicinesSnap).sort(
      (a, b) => getSortTime(b, 'addedAt', 'createdAt') - getSortTime(a, 'addedAt', 'createdAt')
    );

    const reminders = mapSnapshot(remindersSnap).sort(
      (a, b) => getSortTime(b, 'createdAt') - getSortTime(a, 'createdAt')
    );

    const doseLogs = mapSnapshot(doseLogsSnap).sort(
      (a, b) => getSortTime(b, 'actionTime', 'createdAt') - getSortTime(a, 'actionTime', 'createdAt')
    );

    const wellnessLogs = mapSnapshot(wellnessLogsSnap).sort(
      (a, b) => getSortTime(b, 'timestamp', 'createdAt') - getSortTime(a, 'timestamp', 'createdAt')
    );

    const scheduleAuditLogs = mapSnapshot(auditLogsSnap).sort(
      (a, b) => getSortTime(b, 'actionTime', 'createdAt') - getSortTime(a, 'actionTime', 'createdAt')
    );

    res.json({
      userProfile,
      patients,
      medicines,
      reminders,
      doseLogs,
      wellnessLogs,
      scheduleAuditLogs,
      serverTime: new Date().toISOString(),
    });
  } catch (err) {
    next(err);
  }
});

export default router;
