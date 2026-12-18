// Éphémère. Le routeur ne doit jamais recevoir le fragment dans son historique.
let pending: string | undefined;

export function capturePasswordLink() {
  if (location.pathname !== '/mot-de-passe' || !location.hash) return;
  const fragment = location.hash;
  history.replaceState(history.state, '', location.pathname);
  pending = new URLSearchParams(fragment.slice(1)).get('jeton') || undefined;
}

export function takePasswordLink() {
  const token = pending;
  pending = undefined;
  return token;
}
