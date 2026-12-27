import test from 'node:test';
import assert from 'node:assert/strict';
import { Readable } from 'stream';
import { createPiiPseudonymizer, createSsePostProcessTransform } from '../piiPseudonymizer.js';

test('pseudonymizes patient names, emails, and private phone numbers while preserving Uganda NDA hotlines', () => {
  const pii = createPiiPseudonymizer({
    userProfile: { name: 'Grace Nakato', gender: 'female' },
    patients: [{ name: 'Samuel Okello' }],
  });

  const raw = 'Hi, I am Grace Nakato (grace.nakato@example.com, +256 772 123 456). My son Samuel Okello needs advice. NDA hotline is 0800 101 999.';
  const scrubbed = pii.pseudonymizeText(raw);

  assert.equal(scrubbed.includes('Grace'), false);
  assert.equal(scrubbed.includes('Nakato'), false);
  assert.equal(scrubbed.includes('Samuel'), false);
  assert.equal(scrubbed.includes('grace.nakato@example.com'), false);
  assert.equal(scrubbed.includes('772 123 456'), false);
  assert.equal(scrubbed.includes('[PATIENT_SELF]'), true);
  assert.equal(scrubbed.includes('[FAMILY_1]'), true);
  assert.equal(scrubbed.includes('[EMAIL_REDACTED]'), true);
  assert.equal(scrubbed.includes('[PHONE_REDACTED]'), true);
  assert.equal(scrubbed.includes('0800 101 999'), true);

  const restored = pii.restoreText('Hello [PATIENT_SELF], please monitor [FAMILY_1] closely.');
  assert.equal(restored, 'Hello Grace, please monitor Samuel closely.');
});

test('SSE post-process transform restores split [PATIENT_SELF] tokens and normalizes Dawa-Lens', async () => {
  const pii = createPiiPseudonymizer({
    userProfile: { name: 'David Mukasa', gender: 'male' },
    patients: [],
  });

  const chunks = [
    'data: {"choices":[{"delta":{"content":"Hello [PATI"}}]}\n\n',
    'data: {"choices":[{"delta":{"content":"ENT_SELF], welcome to Dawa-Lens!"}}]}\n\n',
    'data: [DONE]\n\n',
  ];
  const src = Readable.from(chunks);
  const transform = createSsePostProcessTransform({
    pseudonymizer: pii,
    activeGender: 'male',
    activeName: 'David Mukasa',
  });

  let collected = '';
  for await (const buf of src.pipe(transform)) {
    collected += buf.toString('utf8');
  }

  assert.equal(collected.includes('[PATIENT_SELF]'), false);
  assert.equal(collected.includes('David'), true);
  assert.equal(collected.includes('Dawa-Lens'), false);
  assert.equal(collected.includes('Dawa Lens'), true);
  assert.equal(collected.includes('[DONE]'), true);
});
