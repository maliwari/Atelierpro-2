import { AtelierLicenseState, LicenseStatusLabel, UsedActivationCode } from '../types';

export const WHATSAPP_ADMIN_PHONE = '22365972000';
export const FREE_MAX_CLIENTS = 15;
export const FREE_MAX_ACTIVE_ORDERS = 10;
export const FREE_EXPIRATION_DATE = '2099-12-31';
export const PRO_MAX_TRANSFERS = 2;
const LICENSE_SECRET = 'AtelierPro_M@li_2026!HMAC#Key_v1';
const CODE_ALPHABET = '23456789ABCDEFGHJKLMNPQRSTUVWXYZ';
const CLOCK_TOLERANCE_MS = 60_000;

export function generateWorkshopCode(): string {
  const bytes = new Uint8Array(4);
  if (typeof crypto !== 'undefined' && crypto.getRandomValues) {
    crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < 4; i++) bytes[i] = Math.floor(Math.random() * 256);
  }
  let suffix = '';
  for (let i = 0; i < 4; i++) {
    suffix += CODE_ALPHABET[bytes[i] % CODE_ALPHABET.length];
  }
  return `ATEL-${suffix}`;
}

export function createInitialLicenseState(now: Date = new Date()): AtelierLicenseState {
  return {
    workshopCode: generateWorkshopCode(),
    planType: 'free',
    expirationDate: FREE_EXPIRATION_DATE,
    lastKnownEpochMs: now.getTime(),
    lastKnownIso: now.toISOString(),
    isSynced: 0,
    usedCodes: [],
  };
}

export function buildWhatsAppActivationUrl(workshopCode: string): string {
  const message = `Bonjour, je souhaite activer AtelierPro. ID : ${workshopCode}`;
  return `https://wa.me/${WHATSAPP_ADMIN_PHONE}?text=${encodeURIComponent(message)}`;
}

export function getCurrentYearMonth(now: Date = new Date()): string {
  const y = now.getUTCFullYear();
  const m = String(now.getUTCMonth() + 1).padStart(2, '0');
  return `${y}-${m}`;
}

export async function computeLicenseSignature(
  workshopCode: string,
  durationCode: string,
  yearMonth: string = getCurrentYearMonth()
): Promise<string> {
  const payload = `${workshopCode.trim().toUpperCase()}-${durationCode.trim().toUpperCase()}-${yearMonth}`;
  const encoder = new TextEncoder();
  const key = await crypto.subtle.importKey(
    'raw',
    encoder.encode(LICENSE_SECRET),
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign']
  );
  const sigBuffer = await crypto.subtle.sign('HMAC', key, encoder.encode(payload));
  const hex = Array.from(new Uint8Array(sigBuffer))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('')
    .toUpperCase();
  return hex.slice(0, 6);
}

export interface EvaluatedLicense {
  workshopCode: string;
  planType: 'free' | 'pro' | 'atelier_plus';
  status: LicenseStatusLabel;
  expirationDate: string;
  remainingDays: number;
  isClockTampered: boolean;
  lastKnownIso: string;
  isSynced: 0 | 1;
  isAdvancedAllowed: boolean;
  isCloudAllowed: boolean;
}

export function checkAndAdvanceClock(
  license: AtelierLicenseState,
  now: Date = new Date()
): { updated: AtelierLicenseState; isClockTampered: boolean } {
  const nowMs = now.getTime();
  if (nowMs + CLOCK_TOLERANCE_MS < license.lastKnownEpochMs) {
    return { updated: license, isClockTampered: true };
  }
  if (nowMs > license.lastKnownEpochMs) {
    return {
      updated: {
        ...license,
        lastKnownEpochMs: nowMs,
        lastKnownIso: now.toISOString(),
      },
      isClockTampered: false,
    };
  }
  return { updated: license, isClockTampered: false };
}

export function evaluateLicense(
  license: AtelierLicenseState,
  isClockTampered: boolean,
  now: Date = new Date()
): EvaluatedLicense {
  const normalizedPlan: 'free' | 'pro' | 'atelier_plus' =
    license.planType === 'pro' || license.planType === 'atelier_plus'
      ? license.planType
      : 'free';
  const isFree = normalizedPlan === 'free';
  const todayIso = now.toISOString().split('T')[0];
  const todayMs = Date.parse(`${todayIso}T00:00:00Z`);
  const expMs = Date.parse(`${license.expirationDate}T00:00:00Z`);
  const diffDays =
    !isFree && Number.isFinite(expMs) ? Math.floor((expMs - todayMs) / 86_400_000) : 0;
  const isExpired = !isFree && todayIso > license.expirationDate;

  let status: LicenseStatusLabel;
  if (isFree) {
    status = 'Gratuit';
  } else if (isExpired) {
    status = 'Expiré';
  } else {
    status = 'Actif';
  }

  return {
    workshopCode: license.workshopCode,
    planType: normalizedPlan,
    status,
    expirationDate: isFree ? FREE_EXPIRATION_DATE : license.expirationDate,
    remainingDays: Math.max(0, diffDays),
    isClockTampered,
    lastKnownIso: license.lastKnownIso,
    isSynced: license.isSynced,
    isAdvancedAllowed: !isExpired && (normalizedPlan === 'pro' || normalizedPlan === 'atelier_plus'),
    isCloudAllowed: !isExpired && normalizedPlan === 'atelier_plus',
  };
}

export async function activateLicenseCode(
  license: AtelierLicenseState,
  rawCode: string,
  now: Date = new Date()
): Promise<{ ok: true; nextLicense: AtelierLicenseState } | { ok: false; error: string }> {
  if (now.getTime() + CLOCK_TOLERANCE_MS < license.lastKnownEpochMs) {
    return {
      ok: false,
      error: "Horloge incorrecte. Réglez la date et l'heure du téléphone avant d'activer.",
    };
  }

  const normalized = rawCode.trim().toUpperCase();
  const match = /^(P1|X1)-([A-Z0-9]{6})$/.exec(normalized);
  if (!match) {
    return {
      ok: false,
      error: 'Format invalide. Attendu : P1-XXXXXX (Pro Offline) ou X1-XXXXXX (Full Cloud).',
    };
  }

  const durationCode = match[1] as 'P1' | 'X1';
  const providedSig = match[2];
  const daysAdded = 365;
  const planType: 'pro' | 'atelier_plus' = durationCode === 'X1' ? 'atelier_plus' : 'pro';

  if (license.usedCodes.some((c) => c.code === normalized)) {
    return { ok: false, error: "Ce code d'activation a déjà été utilisé." };
  }

  const expectedSig = await computeLicenseSignature(
    license.workshopCode,
    durationCode,
    getCurrentYearMonth(now)
  );
  if (providedSig !== expectedSig) {
    return { ok: false, error: "Code d'activation invalide ou expiré pour ce mois." };
  }

  const todayIso = now.toISOString().split('T')[0];
  const isCurrentlyPaid = license.planType === 'pro' || license.planType === 'atelier_plus';
  // Garde critique : lors du passage depuis Gratuit (2099-12-31), toujours repartir d'aujourd'hui
  const baseIso =
    isCurrentlyPaid &&
    license.expirationDate !== FREE_EXPIRATION_DATE &&
    license.expirationDate > todayIso
      ? license.expirationDate
      : todayIso;
  const baseDate = new Date(`${baseIso}T00:00:00Z`);
  baseDate.setUTCDate(baseDate.getUTCDate() + daysAdded);
  const newExpIso = baseDate.toISOString().split('T')[0];

  const usedEntry: UsedActivationCode = {
    code: normalized,
    durationCode,
    daysAdded,
    usedAt: now.toISOString(),
    isSynced: 0,
  };

  return {
    ok: true,
    nextLicense: {
      ...license,
      planType,
      expirationDate: newExpIso,
      lastKnownEpochMs: Math.max(license.lastKnownEpochMs, now.getTime()),
      lastKnownIso: now.toISOString(),
      isSynced: 0,
      usedCodes: [usedEntry, ...license.usedCodes],
    },
  };
}
