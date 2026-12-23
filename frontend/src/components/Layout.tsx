import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  Bell,
  BriefcaseBusiness,
  CalendarCheck,
  CalendarOff,
  CircleUserRound,
  ClipboardCheck,
  ExternalLink,
  FileSignature,
  FolderOpen,
  GraduationCap,
  History,
  LayoutDashboard,
  LogOut,
  Menu,
  MonitorSmartphone,
  Send,
  Settings2,
  Users,
  X,
  type LucideIcon,
} from 'lucide-react';
import { Assistant } from '../features/assistant/Assistant';
import { api } from '../api/client';
import { ROLES } from '../lib/labels';
import { SCHOOL } from '../lib/school';
import { useSession } from '../session/session';
import { Avatar } from './Avatar';

const NAV: Record<string, [string, string, LucideIcon][]> = {
  ETUDIANT: [
    ['/etudiant', 'Mon dossier', FolderOpen],
    ['/offres', 'Offres de stage', BriefcaseBusiness],
    ['/etudiant/candidatures', 'Mes candidatures', Send],
    ['/profil', 'Mon profil', CircleUserRound],
  ],
  ENTREPRISE: [
    ['/entreprise/offres', 'Mes offres', BriefcaseBusiness],
    ['/entreprise/candidatures', 'Candidatures', Users],
    ['/entreprise/conventions', 'Conventions', FileSignature],
    ['/entreprise/equipe', 'Tuteurs', GraduationCap],
  ],
  ENSEIGNANT: [
    ['/enseignant/encadrements', 'Mes encadrements', Users],
    ['/enseignant/jurys', 'Mes jurys', CalendarCheck],
    ['/enseignant/indisponibilites', 'Indisponibilités', CalendarOff],
  ],
  COORDINATEUR: [
    ['/coordination', 'Pilotage', LayoutDashboard],
    ['/coordination/validations', 'Validations', ClipboardCheck],
    ['/coordination/conventions', 'Conventions', FileSignature],
    ['/coordination/soutenances', 'Soutenances', GraduationCap],
    ['/coordination/comptes', 'Comptes', Users],
    ['/coordination/annees', 'Années et paramètres', Settings2],
    ['/coordination/historique', 'Historique', History],
  ],
};

export function Layout() {
  const { me, logout } = useSession();
  const navigate = useNavigate();
  const location = useLocation();
  const [open, setOpen] = useState(false);
  const [unread, setUnread] = useState(0);
  const menu = useRef<HTMLButtonElement>(null);
  const main = useRef<HTMLElement>(null);
  const firstPath = useRef(location.pathname);

  useEffect(() => {
    setOpen(false);
    // Au premier affichage, le focus reste au début du document (lien d'évitement en tête) ; ensuite, chaque
    // changement d'écran place le focus sur le contenu pour les lecteurs d'écran.
    if (firstPath.current === location.pathname || location.hash) return;
    firstPath.current = '';
    main.current?.focus({ preventScroll: true });
    window.scrollTo(0, 0);
  }, [location.pathname, location.hash]);

  useEffect(() => {
    let alive = true;
    const load = () =>
      api
        .get<{ unread: number }>('/notifications?unreadOnly=true&limit=1')
        .then((r) => alive && setUnread(r.unread))
        .catch(() => undefined);
    void load();
    const t = window.setInterval(load, 60000);
    window.addEventListener('stageensa:notifications', load);
    return () => {
      alive = false;
      window.clearInterval(t);
      window.removeEventListener('stageensa:notifications', load);
    };
  }, [location.pathname]);

  useEffect(() => {
    if (!open) return;
    const escape = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return;
      setOpen(false);
      menu.current?.focus();
    };
    document.addEventListener('keydown', escape);
    return () => document.removeEventListener('keydown', escape);
  }, [open]);

  if (!me) return null;
  const links = (NAV[me.role ?? ''] ?? []).filter(
    ([path]) => path !== '/entreprise/candidatures' || me.company?.manager,
  );
  if (me.role !== 'ETUDIANT') links.push(['/profil', 'Mon profil', CircleUserRound]);
  const scope = me.company
    ? me.company.name
    : me.student
      ? `${me.student.programCode} · ${me.student.level}e année`
      : me.role === 'COORDINATEUR' && me.programs.length > 0
        ? me.programs.map((p) => p.code).join(', ')
        : '';

  const selected = (to: string) => {
    const path = location.pathname;
    if (path.startsWith('/dossiers/'))
      return ['/etudiant', '/coordination/conventions', '/entreprise/conventions', '/enseignant/encadrements'].includes(
        to,
      );
    if (path.startsWith('/soutenances/'))
      return ['/etudiant', '/coordination/soutenances', '/enseignant/jurys'].includes(to);
    if (path.startsWith('/coordination/offres/')) return to === '/coordination/validations';
    return path === to || (to !== '/etudiant' && to !== '/coordination' && path.startsWith(to + '/'));
  };

  return (
    <div className="workspace">
      <a className="skip" href="#contenu">
        Aller au contenu
      </a>
      <header className="app-header">
        <Link to="/" className="brand-link" aria-label="StageENSA, accueil" onClick={() => setOpen(false)}>
          <img className="brand" src="/stageensa-horizontal.svg" alt="StageENSA" width="182" height="44" />
        </Link>
        <Assistant />
        <NavLink className="header-link notifications-link" to="/notifications" onClick={() => setOpen(false)}>
          <Bell size={20} aria-hidden />
          <span>Notifications</span>
          {unread > 0 && (
            <span className="count">
              {unread}
              <span className="visually-hidden"> non lues</span>
            </span>
          )}
        </NavLink>
        <button
          type="button"
          className="header-link menu-toggle"
          ref={menu}
          aria-expanded={open}
          aria-controls="navigation"
          onClick={() => setOpen(!open)}
        >
          {open ? <X size={20} aria-hidden /> : <Menu size={20} aria-hidden />} Menu
        </button>
        <div id="navigation" className={open ? 'nav-body open' : 'nav-body'}>
          <div className="nav-scope">
            <strong>{me.company && !me.company.manager ? 'Tuteur en entreprise' : ROLES[me.role ?? '']}</strong>
            <span>{[scope, me.currentYear?.label].filter(Boolean).join(' · ')}</span>
          </div>
          <nav className="tabs" aria-label="Navigation principale">
            {links.map(([to, label, Icon]) => (
              <Link key={to} to={to} aria-current={selected(to) ? 'page' : undefined} onClick={() => setOpen(false)}>
                <Icon size={19} aria-hidden />
                {label}
              </Link>
            ))}
            {me.role === 'ETUDIANT' && (
              <a href={SCHOOL.ent} target="_blank" rel="noopener noreferrer">
                <MonitorSmartphone size={19} aria-hidden />
                Espace numérique (ENT)
                <ExternalLink className="external" size={15} aria-hidden />
                <span className="visually-hidden"> (nouvel onglet)</span>
              </a>
            )}
          </nav>
          <div className="account">
            <div className="identity">
              <Avatar name={me.fullName} version={me.photoVersion} />
              <strong>{me.fullName}</strong>
            </div>
            <button
              type="button"
              className="header-link"
              onClick={async () => {
                await logout();
                navigate('/connexion');
              }}
            >
              <LogOut size={18} aria-hidden />
              Déconnexion
            </button>
          </div>
        </div>
      </header>
      <main className="wrap" id="contenu" tabIndex={-1} ref={main}>
        <Outlet />
      </main>
    </div>
  );
}
