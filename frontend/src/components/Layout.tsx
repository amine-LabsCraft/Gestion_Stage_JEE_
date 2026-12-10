import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { ROLES } from '../lib/labels';
import { useSession } from '../session/session';

const NAV: Record<string, [string, string][]> = {
  ETUDIANT: [['/etudiant', 'Mon dossier'], ['/offres', 'Offres'], ['/etudiant/candidatures', 'Candidatures'], ['/profil', 'Profil']],
  ENTREPRISE: [['/entreprise/offres', 'Offres'], ['/entreprise/candidatures', 'Candidatures'], ['/entreprise/conventions', 'Conventions'],
    ['/entreprise/equipe', 'Tuteurs']],
  ENSEIGNANT: [['/enseignant/encadrements', 'Mes encadrements'], ['/enseignant/jurys', 'Mes jurys'], ['/enseignant/indisponibilites', 'Indisponibilités']],
  COORDINATEUR: [['/coordination', 'Pilotage'], ['/coordination/validations', 'Validations'], ['/coordination/conventions', 'Conventions'],
    ['/coordination/soutenances', 'Soutenances'], ['/coordination/comptes', 'Comptes'], ['/coordination/annees', 'Années et paramètres'],
    ['/coordination/historique', 'Historique']],
};

export function Layout() {
  const { me, logout } = useSession();
  const navigate = useNavigate();
  const location = useLocation();
  const [open, setOpen] = useState(false);
  const [unread, setUnread] = useState(0);
  const main = useRef<HTMLElement>(null);
  const firstPath = useRef(location.pathname);

  useEffect(() => {
    setOpen(false);
    // Au premier affichage, le focus reste au début du document (lien d'évitement en tête) ; ensuite, chaque
    // changement d'écran place le focus sur le contenu pour les lecteurs d'écran.
    if (firstPath.current === location.pathname) return;
    firstPath.current = '';
    main.current?.focus({ preventScroll: true });
    window.scrollTo(0, 0);
  }, [location.pathname]);

  useEffect(() => {
    let alive = true;
    const load = () => api.get<{ unread: number }>('/notifications?unreadOnly=true&limit=1')
      .then((r) => alive && setUnread(r.unread)).catch(() => undefined);
    void load();
    const t = window.setInterval(load, 60000);
    window.addEventListener('stageensa:notifications', load);
    return () => {
      alive = false;
      window.clearInterval(t);
      window.removeEventListener('stageensa:notifications', load);
    };
  }, [location.pathname]);

  if (!me) return null;
  const links = NAV[me.role ?? ''] ?? [];
  const scope = me.company ? me.company.name : me.student ? `${me.student.programCode} · ${me.student.level}e année`
    : me.role === 'COORDINATEUR' && me.programs.length > 0 ? me.programs.map((p) => p.code).join(', ') : '';

  return (
    <>
      <a className="skip" href="#contenu">Aller au contenu</a>
      <header className="app-header">
        <div className="top">
          <Link to="/" className="brand-link" aria-label="StageENSA, accueil">
            <img className="brand" src="/stageensa-horizontal.svg" alt="StageENSA" width="182" height="44" />
          </Link>
          <div className="account">
            <p className="who"><strong>{me.fullName}</strong><small>{[ROLES[me.role ?? ''], scope, me.currentYear?.label].filter(Boolean).join(' · ')}</small></p>
            <NavLink className="header-link" to="/notifications">
              Notifications{unread > 0 && <span className="count" aria-label={`${unread} non lues`}>{unread}</span>}
            </NavLink>
            <button type="button" className="header-link" onClick={async () => { await logout(); navigate('/connexion'); }}>Déconnexion</button>
            <button type="button" className="action secondary small menu-toggle" aria-expanded={open} aria-controls="navigation"
              onClick={() => setOpen((o) => !o)}>Menu</button>
          </div>
        </div>
        <nav id="navigation" className={`tabs ${open ? 'open' : ''}`} aria-label="Navigation principale">
          {links.map(([to, label]) => <NavLink key={to} to={to} end={to === '/etudiant' || to === '/coordination'}>{label}</NavLink>)}
        </nav>
      </header>
      <main className="wrap" id="contenu" tabIndex={-1} ref={main}>
        <Outlet />
      </main>
    </>
  );
}
