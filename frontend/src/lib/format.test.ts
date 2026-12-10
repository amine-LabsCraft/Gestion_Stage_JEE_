import { casablancaToIso, civil, grade, hour, isoToCasablanca, percent } from './format';

describe('format', () => {
  it('affiche une date civile en français sans décalage de fuseau', () => {
    expect(civil('2027-02-01')).toBe('1er février 2027');
    expect(civil(null)).toBe('—');
  });

  it('convertit une heure saisie à Casablanca (UTC+1) en instant UTC et inversement', () => {
    const iso = casablancaToIso('2027-06-20T10:00');
    expect(iso).toBe('2027-06-20T09:00:00.000Z');
    expect(isoToCasablanca(iso)).toBe('2027-06-20T10:00');
    expect(hour(iso)).toBe('10\u00a0h');
    expect(hour('2027-06-20T09:30:00Z')).toBe('10\u00a0h\u00a030');
  });

  it('formate notes et taux selon l’usage français', () => {
    expect(grade(15.6)).toBe('15,60');
    expect(grade(null)).toBe('—');
    expect(percent(33.3)).toBe('33,3 %');
    expect(percent(null)).toBe('Non calculable');
  });

  it('écrit « 1er » pour le premier jour du mois', () => {
    expect(civil('2027-08-01')).toBe('1er août 2027');
    expect(civil('2027-08-11')).toBe('11 août 2027');
  });
});
