/**
 * Strips any leading non-numeric characters from a version string.
 * Handles tags like "v1.0.0", "v.1.0.0", "V.1.0.0", etc.
 */
const cleanVersion = (v: string): string => v.replace(/^[^\d]+/, "");

/**
 * Compares two semver strings (e.g. "1.0.11" vs "1.0.9").
 * Returns true if `remote` is strictly greater than `local`.
 */
export const isNewerVersion = (remote: string, local: string): boolean => {
  const cleanRemote = cleanVersion(remote);
  const cleanLocal = cleanVersion(local);

  const parse = (v: string) => v.split(".").map((n) => parseInt(n, 10));
  const r = parse(cleanRemote);
  const l = parse(cleanLocal);
  const len = Math.max(r.length, l.length);
  for (let i = 0; i < len; i++) {
    const rv = r[i] ?? 0;
    const lv = l[i] ?? 0;
    if (isNaN(rv) || isNaN(lv)) return false;
    if (rv > lv) return true;
    if (rv < lv) return false;
  }
  return false;
};

export interface UpdateInfo {
  latestVersion: string;
  downloadUrl: string;
  sha256?: string;
}

/**
 * Web deployments update automatically on push/deploy, so APK update checks return null.
 */
export const fetchLatestRelease = async (): Promise<UpdateInfo | null> => {
  return null;
};
