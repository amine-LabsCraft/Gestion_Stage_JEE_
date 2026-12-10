import { useMe } from '../session/session';

/**
 * Sélecteur d’année universitaire. La valeur vide désigne l’année courante ; {@link effectiveYear} donne
 * l’identifiant à transmettre à l’API pour ne jamais mélanger les années (année archivée en lecture seule).
 */
export function YearSelect({ value, onChange }: { value: string; onChange: (v: string) => void }) {
  const me = useMe();
  if (me.years.length < 2) return null;
  return (
    <label className="field">Année universitaire
      <select value={value} onChange={(e) => onChange(e.target.value)}>
        <option value="">{me.currentYear?.label} (courante)</option>
        {me.years.filter((y) => !y.current).map((y) => (
          <option key={y.id} value={y.id}>{y.label}{y.status === 'ARCHIVED' ? ' · archivée' : ''}</option>
        ))}
      </select>
    </label>
  );
}

export function useEffectiveYear(value: string): string {
  const me = useMe();
  return value || (me.currentYear ? String(me.currentYear.id) : '');
}
