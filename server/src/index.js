import express from 'express';
import cors from 'cors';
import dotenv from 'dotenv';
import helmet from 'helmet';
import morgan from 'morgan';
// db.js initializes firebase admin
import { db } from './db.js';

import medicinesRouter from './routes/medicines.js';
import remindersRouter from './routes/reminders.js';
import doseLogsRouter from './routes/doseLogs.js';
import usersRouter from './routes/users.js';
import visionRouter from './routes/vision.js';
import aiRouter from './routes/ai.js';
import patientsRouter from './routes/patients.js';
import wellnessRouter from './routes/wellness.js';
import fdaRouter from './routes/fda.js';
import syncRouter from './routes/sync.js';
import otaRouter from './routes/ota.js';
import caregiversRouter from './routes/caregivers.js';

import errorMiddleware from './middleware/errorMiddleware.js';
import { globalLimiter } from './middleware/rateLimiter.js';
import AppError from './utils/AppError.js';
import { initScheduler } from './scheduler.js';

dotenv.config();

// Startup environment status overview — logged for visibility in Render / Cloud deployment logs
const groqKeyCount = [process.env.GROQ_API_KEY, process.env.GROQ_API_KEY_2, process.env.GROQ_API_KEY_3].filter(Boolean).length;
console.log('─── Render Environment Status Check ───');
console.log('Firebase Admin:', process.env.FIREBASE_PROJECT_ID ? `✅ Active (Project: ${process.env.FIREBASE_PROJECT_ID})` : '⚠️ Missing FIREBASE_PROJECT_ID');
console.log('openFDA API:', (process.env.OPENFDA_API || process.env.OPENFDA_API_KEY) ? '✅ Active (240 req/min tier)' : 'ℹ️ Free tier (40 req/min)');
console.log('Cerebras API:', process.env.CEREBRAS_API_KEY ? '✅ Active (gpt-oss-120b)' : 'ℹ️ Not configured (optional fallback)');
console.log('Groq API:', groqKeyCount > 0 ? `✅ Active (${groqKeyCount} key${groqKeyCount === 1 ? '' : 's'})` : '⚠️ Missing GROQ_API_KEY');
console.log('SambaNova API:', (process.env.SAMBACLOUD_API_KEY || process.env.SAMBANOVA_API_KEY) ? '✅ Active (MiniMax-M3.1-Flash)' : 'ℹ️ Not configured (optional fallback)');
console.log('NVIDIA NIM API:', (process.env.NVIDIA_API || process.env.NVIDIA_NIM_API_KEY) ? '✅ Active (nemotron-3.5-super-vl-120b-a12b)' : 'ℹ️ Not configured (optional fallback)');
console.log('OpenRouter Free API:', process.env.OPENROUTER_API_KEY ? '✅ Active (openrouter/free)' : 'ℹ️ Not configured (optional fallback)');
console.log('Mistral AI API:', process.env.MISTRAL_API_KEY ? '✅ Active (mistral-small-latest)' : 'ℹ️ Not configured (optional fallback)');
console.log('SiliconFlow API:', (process.env.SILICONFLOW_API || process.env.SILICONFLOW_API_KEY) ? '✅ Active (Qwen/Qwen3-8B)' : 'ℹ️ Not configured (optional fallback)');
console.log('Z.ai API:', process.env.Z_AI_API_KEY ? '✅ Active (GLM-5.3-Flash fallback)' : 'ℹ️ Not configured (optional fallback)');
console.log('Gemini API:', (process.env.GEMINI_API_KEY || process.env.GEMINI_API_KEY_2) ? '✅ Active (gemini-3.5-flash)' : '⚠️ Missing GEMINI_API_KEY');
console.log('Voyage AI API:', (process.env.VOYAGEAI_API || process.env.VOYAGE_API_KEY) ? '✅ Active (voyage-4-lite)' : 'ℹ️ Not configured (optional embeddings)');
console.log('────────────────────────────────────────');

const app = express();
const PORT = process.env.PORT || 5000;

// Enable reverse proxy support (Render / Vercel / Cloudflare)
app.set('trust proxy', 1);

// Security Headers
app.use(helmet());


// Logging
if (process.env.NODE_ENV === 'development') {
  app.use(morgan('dev'));
}

// Rate Limiting
app.use('/api', globalLimiter);

// Middleware
const allowedOrigins = [
  'http://localhost:5173',
  'http://localhost:3000',
  'http://localhost:8080',
  'https://localhost',
  'http://localhost',
  'capacitor://localhost',
  'ionic://localhost',
  'https://dawalens256.vercel.app',
  'https://dawalens.web.app',
  'https://medicine-d3ba2.web.app',
];

if (process.env.ALLOWED_ORIGINS) {
  allowedOrigins.push(...process.env.ALLOWED_ORIGINS.split(','));
}

app.use(cors({
  origin: allowedOrigins,
  credentials: true
}));
app.use(express.json({ limit: '10mb' })); // 10mb to allow base64 image uploads

// API Routes (v1)
const v1Router = express.Router();

v1Router.use('/users', usersRouter);
v1Router.use('/medicines', medicinesRouter);
v1Router.use('/reminders', remindersRouter);
v1Router.use('/doselogs', doseLogsRouter);
v1Router.use('/vision', visionRouter);
v1Router.use('/ai', aiRouter);
v1Router.use('/patients', patientsRouter);
v1Router.use('/wellness', wellnessRouter);
v1Router.use('/fda', fdaRouter);
v1Router.use('/sync', syncRouter);
v1Router.use('/ota', otaRouter);
v1Router.use('/caregivers', caregiversRouter);

app.use('/api/v1', v1Router);

// Health Check
app.get('/api/health', (req, res) => {
  res.status(200).json({ status: 'ok', message: 'Dawa Lens API is running (v1 ready)' });
});

// 404 fallback
app.all('*', (req, res, next) => {
  next(new AppError(`Can't find ${req.originalUrl} on this server!`, 404));
});

// Global Error Handler
app.use(errorMiddleware);

app.listen(PORT, () => {
  console.log(`🚀 Server running on http://localhost:${PORT}`);
  initScheduler();
});
