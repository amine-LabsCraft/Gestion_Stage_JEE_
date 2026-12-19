/** Mise en forme française, calendrier de Casablanca (PRODUCT.md). */

export const ZONE = 'Africa/Casablanca';

const dateFmt = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: ZONE });
const shortDateFmt = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'short', timeZone: ZONE });
const timeFmt = new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit', timeZone: ZONE });

/** « 1 août » → « 1er août » (usage français pour le premier jour du mois). */
const first = (text: string) => text.replace(/^1 /, '1er ');

/** Date civile AAAA-MM-JJ, interprétée sans décalage. */
export function civil(date: string | null | undefined): string {
  if (!date) return '—';
  const [y, m, d] = date.split('-').map(Number);
  return first(
    new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' }).format(
      new Date(Date.UTC(y, m - 1, d)),
    ),
  );
}

export function civilShort(date: string | null | undefined): string {
  if (!date) return '—';
  const [y, m, d] = date.split('-').map(Number);
  return first(
    new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'short', timeZone: 'UTC' }).format(
      new Date(Date.UTC(y, m - 1, d)),
    ),
  );
}

/** Heure « 10 h 30 » selon l’usage français, avec espaces insécables pour ne pas couper l’heure. */
export function hour(instant: string | null | undefined): string {
  if (!instant) return '—';
  return timeFmt
    .format(new Date(instant))
    .replace(':', '\u00a0h\u00a0')
    .replace(/\u00a0h\u00a000$/, '\u00a0h');
}

export function dateOf(instant: string | null | undefined): string {
  return instant ? first(dateFmt.format(new Date(instant))) : '—';
}

export function shortDateOf(instant: string | null | undefined): string {
  return instant ? shortDateFmt.format(new Date(instant)) : '—';
}

export function dateTime(instant: string | null | undefined): string {
  return instant ? `${dateOf(instant)}, ${hour(instant)}` : '—';
}

export function interval(start: string | null, end: string | null): string {
  if (!start || !end) return '—';
  return `${dateOf(start)}, ${hour(start)} – ${hour(end)}`;
}

/** Valeur d’un champ datetime-local saisi à Casablanca → instant ISO avec décalage. */
export function casablancaToIso(local: string): string {
  // Le décalage du Maroc change selon la période : on le calcule pour la date saisie.
  const [d, t] = local.split('T');
  const [y, mo, da] = d.split('-').map(Number);
  const [h, mi] = t.split(':').map(Number);
  const guess = Date.UTC(y, mo - 1, da, h, mi);
  const offset = zoneOffsetMinutes(new Date(guess));
  const instant = new Date(guess - offset * 60000);
  const corrected = zoneOffsetMinutes(instant);
  return new Date(guess - corrected * 60000).toISOString();
}

/** Instant ISO → valeur pour un champ datetime-local à Casablanca. */
export function isoToCasablanca(instant: string): string {
  const date = new Date(instant);
  const shifted = new Date(date.getTime() + zoneOffsetMinutes(date) * 60000);
  return shifted.toISOString().slice(0, 16);
}

function zoneOffsetMinutes(date: Date): number {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: ZONE,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).formatToParts(date);
  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value);
  const asUtc = Date.UTC(get('year'), get('month') - 1, get('day'), get('hour'), get('minute'));
  return Math.round((asUtc - Math.floor(date.getTime() / 60000) * 60000) / 60000);
}

export function grade(value: number | null | undefined): string {
  if (value == null || value === undefined) return '—';
  return new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(value);
}

export function money(value: number | null | undefined): string {
  if (value == null || value === undefined) return '—';
  return new Intl.NumberFormat('fr-FR', { style: 'currency', currency: 'MAD' }).format(value);
}

export function percent(value: number | null | undefined): string {
  if (value == null || value === undefined) return 'Non calculable';
  return `${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 }).format(value)} %`;
}

export function plural(n: number, one: string, many: string): string {
  return `${n} ${n > 1 ? many : one}`;
}

export function fileSize(bytes: number): string {
  return bytes >= 1048576
    ? `${(bytes / 1048576).toFixed(1).replace('.', ',')} Mo`
    : `${Math.max(1, Math.round(bytes / 1024))} Ko`;
}
