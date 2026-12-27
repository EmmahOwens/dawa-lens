export interface EncryptedBackupEnvelope {
  format: "dawa-lens-backup-v1";
  kdf: "PBKDF2-SHA256";
  iterations: number;
  saltB64: string;
  ivB64: string;
  ciphertextB64: string;
  createdAt: string;
}

const BACKUP_ITERATIONS = 210_000;

function bytesToBase64(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function base64ToBytes(b64: string): Uint8Array {
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

async function deriveAesKey(passphrase: string, salt: Uint8Array, iterations: number): Promise<CryptoKey> {
  const enc = new TextEncoder();
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    enc.encode(passphrase),
    "PBKDF2",
    false,
    ["deriveKey"]
  );
  return crypto.subtle.deriveKey(
    {
      name: "PBKDF2",
      salt: salt as BufferSource,
      iterations,
      hash: "SHA-256",
    },
    keyMaterial,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"]
  );
}

export async function encryptBackupPayload(payload: unknown, passphrase: string): Promise<string> {
  if (!passphrase || passphrase.length < 6) {
    throw new Error("Passphrase must be at least 6 characters.");
  }
  const salt = new Uint8Array(16);
  const iv = new Uint8Array(12);
  crypto.getRandomValues(salt);
  crypto.getRandomValues(iv);

  const key = await deriveAesKey(passphrase, salt, BACKUP_ITERATIONS);
  const encoded = new TextEncoder().encode(JSON.stringify(payload));
  const cipherBuf = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv: iv as BufferSource },
    key,
    encoded
  );

  const envelope: EncryptedBackupEnvelope = {
    format: "dawa-lens-backup-v1",
    kdf: "PBKDF2-SHA256",
    iterations: BACKUP_ITERATIONS,
    saltB64: bytesToBase64(salt),
    ivB64: bytesToBase64(iv),
    ciphertextB64: bytesToBase64(new Uint8Array(cipherBuf)),
    createdAt: new Date().toISOString(),
  };

  return JSON.stringify(envelope, null, 2);
}

export async function decryptBackupPayload<T = Record<string, unknown>>(
  encryptedJson: string,
  passphrase: string
): Promise<T> {
  if (!passphrase) {
    throw new Error("Passphrase is required to decrypt this backup.");
  }
  let envelope: EncryptedBackupEnvelope;
  try {
    envelope = JSON.parse(encryptedJson) as EncryptedBackupEnvelope;
  } catch {
    throw new Error("Invalid backup file format (not valid JSON).");
  }
  if (
    envelope?.format !== "dawa-lens-backup-v1" ||
    !envelope.saltB64 ||
    !envelope.ivB64 ||
    !envelope.ciphertextB64
  ) {
    throw new Error("Unsupported or corrupted Dawa Lens backup file.");
  }
  const salt = base64ToBytes(envelope.saltB64);
  const iv = base64ToBytes(envelope.ivB64);
  const ciphertext = base64ToBytes(envelope.ciphertextB64);
  const iterations = Number(envelope.iterations) || BACKUP_ITERATIONS;

  const key = await deriveAesKey(passphrase, salt, iterations);
  try {
    const plainBuf = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv: iv as BufferSource },
      key,
      ciphertext as BufferSource
    );
    const decoded = new TextDecoder().decode(plainBuf);
    return JSON.parse(decoded) as T;
  } catch {
    throw new Error("Wrong passphrase or corrupted encrypted backup.");
  }
}

export function downloadEncryptedBackupFile(jsonStr: string, filename?: string): void {
  const name = filename || `dawa-lens-backup-${new Date().toISOString().slice(0, 10)}.dawabackup.json`;
  const blob = new Blob([jsonStr], { type: "application/json" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
