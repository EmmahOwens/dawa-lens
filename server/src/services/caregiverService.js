import crypto from 'crypto';
import { db } from '../db.js';
import AppError from '../utils/AppError.js';
import { sendPushNotification } from './notificationService.js';

const invitesCol = db.collection('caregiverInvites');
const linksCol = db.collection('caregiverLinks');

const CODE_ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
const INVITE_TTL_MS = 48 * 60 * 60 * 1000; // 48 hours

export function generateInviteCode(length = 6) {
  const bytes = crypto.randomBytes(length);
  let code = '';
  for (let i = 0; i < length; i++) {
    code += CODE_ALPHABET[bytes[i] % CODE_ALPHABET.length];
  }
  return code;
}

export function normalizeInviteCode(raw) {
  return String(raw || '')
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, '')
    .slice(0, 8);
}

export const createCaregiverInvite = async (userId, { patientName } = {}) => {
  const userSnap = await db.collection('users').doc(userId).get();
  const userData = userSnap.exists ? userSnap.data() : {};
  const resolvedName = String(patientName || userData?.name || userData?.displayName || 'Dawa Lens User').trim().slice(0, 150);

  let code = generateInviteCode(6);
  for (let attempt = 0; attempt < 5; attempt++) {
    const existing = await invitesCol.doc(code).get();
    if (!existing.exists) break;
    code = generateInviteCode(6);
  }

  const now = new Date();
  const expiresAt = new Date(now.getTime() + INVITE_TTL_MS);
  const inviteDoc = {
    code,
    patientUserId: userId,
    patientName: resolvedName,
    status: 'active',
    createdAt: now.toISOString(),
    expiresAt: expiresAt.toISOString(),
  };

  await invitesCol.doc(code).set(inviteDoc);
  return inviteDoc;
};

export const claimCaregiverInvite = async (
  caregiverUserId,
  { code, caregiverName, caregiverEmail, relationship = 'Caregiver' } = {}
) => {
  const cleanCode = normalizeInviteCode(code);
  if (cleanCode.length < 6) {
    throw new AppError('Please enter a valid 6-character invite code.', 400);
  }

  const inviteRef = invitesCol.doc(cleanCode);
  let createdLink = null;

  await db.runTransaction(async (t) => {
    const inviteSnap = await t.get(inviteRef);
    if (!inviteSnap.exists) {
      throw new AppError('Invite code not found. Please check the code and try again.', 404);
    }
    const invite = inviteSnap.data() || {};
    if (invite.status !== 'active') {
      throw new AppError('This invite code has already been used or revoked.', 409);
    }
    if (invite.expiresAt && new Date(invite.expiresAt).getTime() < Date.now()) {
      throw new AppError('This invite code has expired. Ask the patient to generate a new one.', 410);
    }
    if (invite.patientUserId === caregiverUserId) {
      throw new AppError('You cannot link your own account as your caregiver.', 400);
    }

    const linkId = `${invite.patientUserId}_${caregiverUserId}`;
    const linkRef = linksCol.doc(linkId);
    const nowIso = new Date().toISOString();

    createdLink = {
      id: linkId,
      patientUserId: invite.patientUserId,
      patientName: invite.patientName || 'Patient',
      caregiverUserId,
      caregiverName: String(caregiverName || 'Caregiver').trim().slice(0, 150),
      caregiverEmail: caregiverEmail ? String(caregiverEmail).trim().slice(0, 254) : null,
      relationship: String(relationship || 'Caregiver').trim().slice(0, 64),
      inviteCode: cleanCode,
      status: 'active',
      notifyMissedDoses: true,
      createdAt: nowIso,
      updatedAt: nowIso,
    };

    t.set(linkRef, createdLink);
    t.update(inviteRef, {
      status: 'claimed',
      claimedBy: caregiverUserId,
      claimedAt: nowIso,
    });
  });

  return createdLink;
};

async function computePatientSummary(patientUserId) {
  const cutoffMs = Date.now() - 7 * 24 * 60 * 60 * 1000;
  const [remSnap, logSnap] = await Promise.all([
    db.collection('reminders').where('userId', '==', patientUserId).get(),
    db.collection('doseLogs').where('userId', '==', patientUserId).get(),
  ]);

  const activeRemindersCount = remSnap.docs.filter((d) => d.data()?.enabled !== false).length;
  const recentLogs = logSnap.docs
    .map((d) => d.data())
    .filter((l) => {
      const ts = l?.actionTime || l?.scheduledTime;
      const ms = ts ? new Date(ts).getTime() : 0;
      return ms >= cutoffMs;
    });

  const takenCount = recentLogs.filter((l) => l.action === 'taken').length;
  const scoredCount = recentLogs.filter((l) => l.action === 'taken' || l.action === 'missed' || l.action === 'skipped').length;
  const adherence7d = scoredCount > 0 ? Math.round((takenCount / scoredCount) * 100) : null;

  let lastDoseAt = null;
  let lastDoseAction = null;
  let lastMedicineName = null;
  for (const d of logSnap.docs) {
    const l = d.data();
    const ts = l?.actionTime || l?.scheduledTime;
    if (!ts) continue;
    if (!lastDoseAt || new Date(ts).getTime() > new Date(lastDoseAt).getTime()) {
      lastDoseAt = ts;
      lastDoseAction = l.action || null;
      lastMedicineName = l.medicineName || null;
    }
  }

  return {
    activeRemindersCount,
    adherence7d,
    recentLogsCount: recentLogs.length,
    lastDoseAt,
    lastDoseAction,
    lastMedicineName,
  };
}

export const listCaregiverLinks = async (uid) => {
  const [asPatientSnap, asCaregiverSnap] = await Promise.all([
    linksCol.where('patientUserId', '==', uid).get(),
    linksCol.where('caregiverUserId', '==', uid).get(),
  ]);

  const myCaregivers = asPatientSnap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .filter((l) => l.status === 'active');

  const rawMonitoring = asCaregiverSnap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .filter((l) => l.status === 'active');

  const monitoring = await Promise.all(
    rawMonitoring.map(async (link) => {
      try {
        const summary = await computePatientSummary(link.patientUserId);
        return { ...link, summary };
      } catch {
        return { ...link, summary: null };
      }
    })
  );

  return { myCaregivers, monitoring };
};

export const revokeCaregiverLink = async (linkId, requestingUid) => {
  const ref = linksCol.doc(linkId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw new AppError('Caregiver link not found.', 404);
  }
  const data = snap.data() || {};
  if (data.patientUserId !== requestingUid && data.caregiverUserId !== requestingUid) {
    throw new AppError('You do not have permission to revoke this caregiver link.', 403);
  }
  await ref.delete();
  return { deleted: true, id: linkId };
};

export const notifyLinkedCaregiversOnMissedDose = async (
  userId,
  patientId,
  medicineName,
  dose,
  action
) => {
  if (action !== 'missed' && action !== 'skipped') return;
  try {
    const snap = await linksCol
      .where('patientUserId', '==', userId)
      .where('status', '==', 'active')
      .get();

    if (snap.empty) return;

    const actionWord = action === 'missed' ? 'missed' : 'skipped';
    const medLabel = [medicineName, dose].filter(Boolean).join(' ') || 'a scheduled medication';

    const tasks = snap.docs
      .map((d) => d.data())
      .filter((link) => link && link.notifyMissedDoses !== false && link.caregiverUserId)
      .map((link) =>
        sendPushNotification(link.caregiverUserId, {
          title: `Caregiver Alert: Dose ${actionWord}`,
          body: `${link.patientName || 'Your family member'} ${actionWord} ${medLabel}. Check in if needed.`,
          data: {
            type: 'caregiver_missed_dose',
            patientUserId: userId,
            patientId: patientId || '',
            medicineName: medicineName || '',
            action,
            channelId: 'dawa_reminders_v2',
          },
        }).catch((err) => {
          console.warn(`[Caregiver] Alert failed for ${link.caregiverUserId}:`, err.message);
        })
      );

    await Promise.allSettled(tasks);
  } catch (err) {
    console.warn('[Caregiver] Missed-dose notification query failed:', err.message);
  }
};
