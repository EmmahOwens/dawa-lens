import { messaging, db } from '../db.js';

/**
 * Send a push notification to a specific user.
 * @param {string} userId - The user ID to notify.
 * @param {object} payload - The notification payload { title, body, data }.
 */
export const sendPushNotification = async (userId, { title, body, data = {} }) => {
  try {
    const userRef = db.collection('users').doc(userId);
    const userDoc = await userRef.get();
    if (!userDoc.exists) return;

    const userData = userDoc.data() || {};
    const tokenSet = new Set();
    if (typeof userData.fcmToken === 'string' && userData.fcmToken.trim()) {
      tokenSet.add(userData.fcmToken.trim());
    }
    if (Array.isArray(userData.fcmTokens)) {
      for (const tok of userData.fcmTokens) {
        if (typeof tok === 'string' && tok.trim()) tokenSet.add(tok.trim());
      }
    }
    const tokens = Array.from(tokenSet);
    if (tokens.length === 0) {
      console.log(`No FCM token found for user ${userId}`);
      return;
    }

    const channelId = String(data.channelId || 'dawa_reminders_v2');

    // Firebase Admin SDK requires all message.data values to be strings.
    const serializedData = {};
    for (const [k, v] of Object.entries(data)) {
      if (v === undefined || v === null) continue;
      serializedData[k] = typeof v === 'string' ? v : JSON.stringify(v);
    }
    serializedData.channelId = channelId;

    const baseMessage = {
      notification: {
        title: String(title || ''),
        body: String(body || ''),
      },
      data: serializedData,
      android: {
        priority: 'high',
        ttl: 2419200 * 1000, // 28 days in milliseconds
        notification: {
          sound: 'default',
          channelId,
          priority: 'max',
          visibility: 'private',
          defaultSound: true,
          defaultVibrateTimings: true,
        },
      },
      apns: {
        payload: {
          aps: {
            contentAvailable: true,
            sound: 'default',
          },
        },
      },
    };

    if (tokens.length === 1) {
      try {
        const response = await messaging.send({ ...baseMessage, token: tokens[0] });
        console.log(`Notification sent to ${userId}: ${response}`);
        return response;
      } catch (err) {
        if (err?.code === 'messaging/registration-token-not-registered' || err?.code === 'messaging/invalid-registration-token') {
          await userRef.update({ fcmToken: null }).catch(() => {});
        }
        throw err;
      }
    }

    const multicastResp = await messaging.sendEachForMulticast({ ...baseMessage, tokens });
    const staleTokens = [];
    multicastResp.responses.forEach((r, idx) => {
      if (!r.success && (r.error?.code === 'messaging/registration-token-not-registered' || r.error?.code === 'messaging/invalid-registration-token')) {
        staleTokens.push(tokens[idx]);
      }
    });
    if (staleTokens.length > 0) {
      const remaining = tokens.filter((t) => !staleTokens.includes(t));
      await userRef.update({
        fcmTokens: remaining,
        ...(staleTokens.includes(userData.fcmToken) ? { fcmToken: remaining[0] || null } : {}),
      }).catch(() => {});
    }
    console.log(`Notification multicast sent to ${userId}: ${multicastResp.successCount}/${tokens.length}`);
    return multicastResp;
  } catch (error) {
    console.error(`Error sending notification to ${userId}:`, error.message);
  }
};
