import { Transform } from 'stream';

const EMAIL_REGEX = /\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b/g;
const PHONE_REGEX = /(?:\+?\d[\d\s().-]{7,}\d)/g;

// Known official Uganda NDA / mental health / emergency hotlines must NOT be scrubbed.
const ALLOWED_PHONE_FRAGMENTS = [
  '0800101999',
  '256791415555',
  '0791415555',
  '256417788100',
  '0800200600',
  '0800211306',
  '256414504375',
  '0800212121',
  '999',
  '112',
];

function escapeRegex(str) {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function isProtectedHotline(match) {
  const digits = match.replace(/\D/g, '');
  if (digits.length < 9) return true;
  return ALLOWED_PHONE_FRAGMENTS.some((allowed) => digits.includes(allowed));
}

/**
 * Creates a deterministic pseudonymizer for a request so personal names,
 * emails, and phone numbers are never sent raw to external LLM providers.
 */
export function createPiiPseudonymizer({ userProfile = null, patients = [] } = {}) {
  /** @type {Array<{ token: string, original: string, regex: RegExp }>} */
  const entries = [];
  /** @type {Map<string, string>} */
  const restoreMap = new Map();

  const registerName = (rawName, token) => {
    const clean = typeof rawName === 'string' ? rawName.trim() : '';
    if (!clean || clean.length < 2) return;
    if (/^(anonymous|user|patient|self|unknown)$/i.test(clean)) return;
    if (!restoreMap.has(token)) {
      restoreMap.set(token, clean);
    }
    // Replace full name first
    entries.push({
      token,
      original: clean,
      regex: new RegExp(`\\b${escapeRegex(clean)}\\b`, 'gi'),
    });
    // Also scrub individual multi-char tokens (first/last name) if distinctive
    const parts = clean.split(/\s+/).filter((p) => p.length >= 3);
    for (const part of parts) {
      if (/^(mr|mrs|miss|ms|dr|prof|nyabo|ssebo|mama|papa|baby|uncle|aunt)$/i.test(part)) continue;
      entries.push({
        token,
        original: part,
        regex: new RegExp(`\\b${escapeRegex(part)}\\b`, 'gi'),
      });
    }
  };

  if (userProfile?.name) {
    registerName(userProfile.name, '[PATIENT_SELF]');
  } else if (userProfile?.displayName) {
    registerName(userProfile.displayName, '[PATIENT_SELF]');
  }

  if (Array.isArray(patients)) {
    patients.forEach((p, idx) => {
      if (p?.name) registerName(p.name, `[FAMILY_${idx + 1}]`);
    });
  }

  // Longest matches first to avoid partial replacement artifacts
  entries.sort((a, b) => b.original.length - a.original.length);

  const pseudonymizeText = (input) => {
    if (typeof input !== 'string' || !input) return input;
    let out = input;
    out = out.replace(EMAIL_REGEX, '[EMAIL_REDACTED]');
    out = out.replace(PHONE_REGEX, (m) => (isProtectedHotline(m) ? m : '[PHONE_REDACTED]'));
    for (const entry of entries) {
      out = out.replace(entry.regex, entry.token);
    }
    return out;
  };

  const pseudonymizeMessages = (messages = []) => {
    if (!Array.isArray(messages)) return [];
    return messages.map((msg) => {
      if (!msg || typeof msg !== 'object') return msg;
      const next = { ...msg };
      if (typeof next.content === 'string') {
        next.content = pseudonymizeText(next.content);
      }
      if (typeof next.text === 'string') {
        next.text = pseudonymizeText(next.text);
      }
      return next;
    });
  };

  const restoreText = (input) => {
    if (typeof input !== 'string' || !input) return input;
    let out = input;
    for (const [token, originalName] of restoreMap.entries()) {
      const firstName = originalName.split(/\s+/)[0] || originalName;
      out = out.split(token).join(firstName);
    }
    // Remove any leaked redaction placeholders gracefully
    out = out.replace(/\[EMAIL_REDACTED\]/g, '[email]');
    out = out.replace(/\[PHONE_REDACTED\]/g, '[phone]');
    return out;
  };

  return {
    pseudonymizeText,
    pseudonymizeMessages,
    restoreText,
    hasMappings: restoreMap.size > 0,
  };
}

/**
 * Node Transform stream for OpenAI-style SSE chunks (`data: {"choices":[{"delta":{"content":"..."}}]}`).
 * Buffers partial `[...` tokens across chunk boundaries so pseudonymized tokens
 * are restored seamlessly and Dawa Lens naming / gender honorifics are enforced.
 */
export function createSsePostProcessTransform({
  pseudonymizer = null,
  activeGender = null,
  activeName = '',
  sanitizeLinksFn = null,
  enforceHonorificsFn = null,
} = {}) {
  let sseLineBuffer = '';
  let textBuffer = '';
  let passedMetadata = false;

  const transformDelta = (rawText, flushAll = false) => {
    if (!rawText) return '';
    let text = rawText;
    if (pseudonymizer) {
      text = pseudonymizer.restoreText(text);
    }
    if (!passedMetadata) {
      if (text.includes('###METADATA###') || text.includes('---METADATA---')) {
        passedMetadata = true;
      } else {
        if (typeof sanitizeLinksFn === 'function') {
          text = sanitizeLinksFn(text);
        } else {
          text = text.replace(/(^|[^/\w@.-])Dawa-Lens\b/g, '$1Dawa Lens');
        }
        if (typeof enforceHonorificsFn === 'function' && activeGender) {
          text = enforceHonorificsFn(text, activeGender, activeName);
        }
      }
    }
    if (flushAll) return text;
    return text;
  };

  const emitDelta = (stream, content) => {
    if (!content) return;
    const payload = JSON.stringify({ choices: [{ delta: { content } }] });
    stream.push(`data: ${payload}\n\n`);
  };

  const shouldHoldTail = (buf) => {
    const openIdx = buf.lastIndexOf('[');
    if (openIdx === -1) return -1;
    const tail = buf.slice(openIdx);
    // Hold up to 24 chars if an unclosed token like `[PATIENT_SE` or `[FAMILY_` is forming
    if (!tail.includes(']') && tail.length <= 24 && /^\[[A-Z0-9_]*$/.test(tail)) {
      return openIdx;
    }
    return -1;
  };

  const processChunkText = (stream, chunkContent, flushAll = false) => {
    textBuffer += chunkContent;
    if (flushAll) {
      const processed = transformDelta(textBuffer, true);
      textBuffer = '';
      emitDelta(stream, processed);
      return;
    }
    const holdIdx = shouldHoldTail(textBuffer);
    if (holdIdx >= 0) {
      const safePart = textBuffer.slice(0, holdIdx);
      textBuffer = textBuffer.slice(holdIdx);
      if (safePart) emitDelta(stream, transformDelta(safePart, false));
      return;
    }
    // Wait briefly if buffer ends with partial Dawa-Lens or metadata marker
    if (/(?:Dawa-|###META|---META)$/i.test(textBuffer) && textBuffer.length < 200) {
      return;
    }
    const toEmit = textBuffer;
    textBuffer = '';
    emitDelta(stream, transformDelta(toEmit, false));
  };

  const handleSseLine = (stream, rawLine) => {
    const line = rawLine.trim();
    if (!line) return;
    if (!line.startsWith('data:')) {
      stream.push(`${rawLine}\n`);
      return;
    }
    const dataStr = line.slice(5).trim();
    if (dataStr === '[DONE]') {
      if (textBuffer) {
        processChunkText(stream, '', true);
      }
      stream.push('data: [DONE]\n\n');
      return;
    }
    try {
      const parsed = JSON.parse(dataStr);
      const content = parsed?.choices?.[0]?.delta?.content;
      if (typeof content === 'string') {
        processChunkText(stream, content, false);
        return;
      }
    } catch {
      // Non-JSON data payload — forward verbatim after flushing buffered text
    }
    if (textBuffer) {
      processChunkText(stream, '', true);
    }
    stream.push(`${line}\n\n`);
  };

  return new Transform({
    transform(chunk, _encoding, callback) {
      sseLineBuffer += chunk.toString('utf8');
      const lines = sseLineBuffer.split(/\r?\n/);
      sseLineBuffer = lines.pop() || '';
      for (const line of lines) {
        handleSseLine(this, line);
      }
      callback();
    },
    flush(callback) {
      if (sseLineBuffer.trim()) {
        handleSseLine(this, sseLineBuffer);
        sseLineBuffer = '';
      }
      if (textBuffer) {
        processChunkText(this, '', true);
      }
      callback();
    },
  });
}
