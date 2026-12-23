import { describe, expect, it } from 'vitest';
import { AUDIT_ACTIONS, parameterUnit } from './labels';
import { fold, matches } from './search';

describe('recherche locale', () => {
  it('ignore les accents, la casse et les espaces autour', () => {
    expect(fold('Énergie À Agadir')).toBe('energie a agadir');
    expect(matches(['Inès Rahmouni', null], '  INES ')).toBe(true);
    expect(matches(['Donnees'], 'données')).toBe(true);
    expect(matches(['Inès', undefined], 'zoé')).toBe(false);
    expect(matches([null], '   ')).toBe(true);
  });
});

describe('libellés de la coordination', () => {
  it('donne l’unité écrite par le serveur, sinon celle de la clé', () => {
    expect(parameterUnit('report.maxSize', 'Taille maximale du rapport final (Mo)')).toBe('Mo');
    expect(parameterUnit('application.maxActive', 'Candidatures actives')).toBe('candidatures');
    expect(parameterUnit('grade.pass', 'Seuil d’admission')).toBe('sur 20');
    expect(parameterUnit('autre', 'Libellé')).toBeUndefined();
  });
  it('ne traduit pas un code inconnu', () => {
    expect(AUDIT_ACTIONS.CONVENTION_VALIDEE).toBe('Convention validée');
    expect(AUDIT_ACTIONS.CODE_FUTUR).toBeUndefined();
  });
});
