/** Navigation complète : recharge l'application pour repartir d'un état propre au compte connecté. */
export function hardNavigate(path: string): void {
  window.location.replace(path);
}
