/** Texte comparable sans tenir compte des accents ni de la casse : « Données » et « donnees » se valent. */
export function fold(text: string): string {
  return text.normalize('NFD').replace(/\p{M}/gu, '').toLocaleLowerCase('fr');
}

/** Vrai si l’une des valeurs contient la recherche. À réserver aux listes reçues en entier. */
export function matches(values: (string | null | undefined)[], search: string): boolean {
  const term = fold(search.trim());
  return !term || values.some((value) => value && fold(value).includes(term));
}
