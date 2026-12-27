import express from 'express';
import { z } from 'zod';
import * as caregiverService from '../services/caregiverService.js';
import { protect } from '../middleware/authMiddleware.js';
import { validate } from '../middleware/validateMiddleware.js';
import { globalLimiter } from '../middleware/rateLimiter.js';

const router = express.Router();

const createInviteSchema = z.object({
  body: z.object({
    patientName: z.string().max(150).optional(),
  }).optional(),
});

const claimInviteSchema = z.object({
  body: z.object({
    code: z.string().min(4).max(16),
    caregiverName: z.string().max(150).optional(),
    caregiverEmail: z.string().email().max(254).nullable().optional(),
    relationship: z.string().max(64).optional(),
  }),
});

router.post('/invites', protect, globalLimiter, validate(createInviteSchema), async (req, res, next) => {
  try {
    const invite = await caregiverService.createCaregiverInvite(req.user.uid, {
      patientName: req.body?.patientName || req.user.name,
    });
    res.status(201).json(invite);
  } catch (err) {
    next(err);
  }
});

router.post('/claim', protect, globalLimiter, validate(claimInviteSchema), async (req, res, next) => {
  try {
    const link = await caregiverService.claimCaregiverInvite(req.user.uid, {
      code: req.body.code,
      caregiverName: req.body.caregiverName || req.user.name,
      caregiverEmail: req.body.caregiverEmail ?? req.user.email ?? null,
      relationship: req.body.relationship || 'Caregiver',
    });
    res.status(201).json(link);
  } catch (err) {
    next(err);
  }
});

router.get('/links', protect, globalLimiter, async (req, res, next) => {
  try {
    const links = await caregiverService.listCaregiverLinks(req.user.uid);
    res.json(links);
  } catch (err) {
    next(err);
  }
});

router.delete('/links/:linkId', protect, globalLimiter, async (req, res, next) => {
  try {
    const result = await caregiverService.revokeCaregiverLink(req.params.linkId, req.user.uid);
    res.json(result);
  } catch (err) {
    next(err);
  }
});

export default router;
