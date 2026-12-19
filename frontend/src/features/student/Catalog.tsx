import { type FormEvent, useRef, useState } from 'react';
import { CalendarDays, Clock3, MapPin, Search, SlidersHorizontal } from 'lucide-react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { CatalogPage } from '../../api/types';
import { Badge, DataState, Empty, PageIntro, Tag } from '../../components/ui';
import { civil, plural } from '../../lib/format';
import { OFFER_TYPES } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';

const SIZE = 10;
const KEYS = ['q', 'type', 'city', 'companyId', 'skill'] as const;
const FILTERS = ['type', 'city', 'companyId', 'skill'] as const;
type Key = (typeof KEYS)[number];
type Values = Record<Key, string>;
const LABELS: Record<Key, string> = {
  q: 'Recherche',
  type: 'Type',
  city: 'Ville',
  companyId: 'Entreprise',
  skill: 'Compétence',
};

const fromParams = (p: URLSearchParams): Values => Object.fromEntries(KEYS.map((k) => [k, p.get(k) ?? ''])) as Values;

/**
 * Catalogue : recherche, filtres et pagination conservés dans l’URL (F2.4). Le formulaire reste monté pendant les
 * recherches pour garder le focus ; le nombre de résultats est annoncé une fois par une zone de statut permanente.
 */
export function CatalogPageView() {
  const me = useMe();
  const [params, setParams] = useSearchParams();
  const key = params.toString();
  const pageParam = Number(params.get('page'));
  const page = Number.isSafeInteger(pageParam) && pageParam > 0 ? pageParam : 0;
  const resultsRef = useRef<HTMLElement>(null);
  const searchRef = useRef<HTMLInputElement>(null);
  const [values, setValues] = useState<Values>(() => fromParams(params));
  const [syncedKey, setSyncedKey] = useState(key);
  const [open, setOpen] = useState(false);
  if (syncedKey !== key) {
    // Retour arrière, lien direct ou pagination : le formulaire reflète l’URL sans être remonté.
    setSyncedKey(key);
    setValues(fromParams(params));
  }
  const state = useLoad(
    () =>
      api.get<CatalogPage>(
        `/catalog/offers${query({
          q: params.get('q'),
          type: params.get('type'),
          city: params.get('city'),
          companyId: params.get('companyId'),
          skill: params.get('skill'),
          page,
          size: SIZE,
        })}`,
      ),
    [key],
  );
  const facets = state.data?.facets;

  const apply = (v: Values) => {
    const next = new URLSearchParams();
    KEYS.forEach((k) => {
      const x = v[k].trim();
      if (x) next.set(k, x);
    });
    setParams(next);
  };
  const onSubmit = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    apply(values);
  };
  const set = (k: Key, v: string) => setValues((prev) => ({ ...prev, [k]: v }));
  const remove = (k: Key) => {
    // Le formulaire suit l’URL : le vider ici le désaccorderait si un retour arrière annule aussitôt la navigation.
    apply({ ...fromParams(params), [k]: '' });
    searchRef.current?.focus();
  };
  const reset = () => {
    setParams(new URLSearchParams());
    searchRef.current?.focus();
  };
  const goto = (p: number) => {
    const next = new URLSearchParams(params);
    next.set('page', String(p));
    setParams(next);
    resultsRef.current?.focus({ preventScroll: true });
    resultsRef.current?.scrollIntoView({ block: 'start' });
  };
  const applied = KEYS.filter((k) => params.get(k));
  const activeFilters = FILTERS.filter((k) => params.get(k)).length;
  const valueLabel = (k: Key, v: string) =>
    k === 'type'
      ? (OFFER_TYPES[v] ?? v)
      : k === 'companyId'
        ? (facets?.companies.find((c) => String(c.id) === v)?.name ?? 'Entreprise choisie')
        : v;
  const extra = (k: 'city' | 'skill', list: string[] | undefined) =>
    values[k] && !list?.includes(values[k]) ? <option>{values[k]}</option> : null;
  const announcement =
    state.loading || !state.data
      ? ''
      : `${plural(state.data.total, 'offre', 'offres')}${applied.length ? ' pour cette recherche' : ''}`;

  return (
    <>
      <PageIntro
        title="Offres de stage"
        text={`Offres ouvertes aux candidatures pour la filière ${me.student?.programCode ?? ''}.`}
      />
      <form role="search" aria-label="Rechercher des offres" onSubmit={onSubmit} className="panel catalog-form">
        <div className="filter catalog-filter">
          <label className="field catalog-q">
            <span className="visually-hidden">Recherche</span>
            <Search size={20} aria-hidden />
            <input
              ref={searchRef}
              type="search"
              name="q"
              placeholder="Intitulé, entreprise ou mot-clé"
              value={values.q}
              onChange={(e) => set('q', e.target.value)}
            />
          </label>
          <button className="action catalog-search" type="submit">
            Rechercher
          </button>
          <button
            type="button"
            className="action secondary filters-toggle"
            aria-expanded={open}
            aria-controls="catalog-filters"
            onClick={() => setOpen((o) => !o)}
          >
            <SlidersHorizontal size={17} aria-hidden />
            Filtres
            {activeFilters > 0 && (
              <span className="count-pill">
                {activeFilters}
                <span className="visually-hidden"> {activeFilters > 1 ? 'actifs' : 'actif'}</span>
              </span>
            )}
          </button>
          <div id="catalog-filters" className={`filters-panel${open ? ' open' : ''}`}>
            <label className="field">
              Type
              <select name="type" value={values.type} onChange={(e) => set('type', e.target.value)}>
                <option value="">Tous les types</option>
                {Object.entries(OFFER_TYPES).map(([v, l]) => (
                  <option key={v} value={v}>
                    {l}
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              Ville
              <select name="city" value={values.city} onChange={(e) => set('city', e.target.value)}>
                <option value="">Toutes les villes</option>
                {facets?.cities.map((c) => (
                  <option key={c}>{c}</option>
                ))}
                {extra('city', facets?.cities)}
              </select>
            </label>
            <label className="field">
              Entreprise
              <select name="companyId" value={values.companyId} onChange={(e) => set('companyId', e.target.value)}>
                <option value="">Toutes</option>
                {facets?.companies.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
                {values.companyId && facets && !facets.companies.some((c) => String(c.id) === values.companyId) && (
                  <option value={values.companyId}>Entreprise choisie</option>
                )}
              </select>
            </label>
            <label className="field">
              Compétence
              <select name="skill" value={values.skill} onChange={(e) => set('skill', e.target.value)}>
                <option value="">Toutes</option>
                {facets?.skills.map((s) => (
                  <option key={s}>{s}</option>
                ))}
                {extra('skill', facets?.skills)}
              </select>
            </label>
          </div>
        </div>
        {applied.length > 0 && (
          <div className="catalog-criteria">
            <ul className="chips" aria-label="Critères appliqués">
              {applied.map((k) => (
                <li key={k}>
                  <button
                    type="button"
                    className="chip"
                    onClick={() => remove(k)}
                    aria-label={`Retirer ${LABELS[k].toLowerCase()} : ${valueLabel(k, params.get(k) ?? '')}`}
                  >
                    {LABELS[k]} : {valueLabel(k, params.get(k) ?? '')}
                    <span aria-hidden="true">×</span>
                  </button>
                </li>
              ))}
            </ul>
            <button className="reset-search" type="button" onClick={reset}>
              Réinitialiser la recherche
            </button>
          </div>
        )}
      </form>
      <p className="visually-hidden" role="status" aria-live="polite">
        {announcement}
      </p>
      <article className="panel catalog-results" ref={resultsRef} tabIndex={-1} aria-busy={state.loading}>
        <DataState state={state}>
          {(d) => {
            const pages = Math.max(1, Math.ceil(d.total / SIZE));
            return (
              <>
                <h2>
                  {plural(d.total, 'offre', 'offres')}
                  {applied.length ? ' pour cette recherche' : ''}
                </h2>
                {!d.finalYear && <p className="muted">Les PFE sont réservés aux étudiants de dernière année.</p>}
                {d.items.length === 0 ? (
                  <Empty
                    action={
                      applied.length ? (
                        <button className="action secondary" type="button" onClick={reset}>
                          Effacer les filtres
                        </button>
                      ) : undefined
                    }
                  >
                    {applied.length
                      ? 'Aucune offre ne correspond. Modifiez la recherche ou effacez les filtres.'
                      : 'Aucune offre publiée pour votre filière actuellement.'}
                  </Empty>
                ) : (
                  d.items.map((o) => (
                    <div className="offer" key={o.id}>
                      <div>
                        <h3>
                          <Link to={`/offres/${o.id}${key ? `?${key}` : ''}`}>{o.title}</Link>
                        </h3>
                        <p className="company-name">{o.companyName}</p>
                        <p className="offer-meta">
                          <span>
                            <MapPin size={16} aria-hidden />
                            {o.city}
                          </span>
                          <span>
                            <Clock3 size={16} aria-hidden />
                            {o.durationMonths} mois
                          </span>
                          <span>
                            <CalendarDays size={16} aria-hidden />
                            Dès le {civil(o.startDate)}
                          </span>
                        </p>
                        <p className="muted">{o.skills.join(', ') || o.sector}</p>
                      </div>
                      <div className="tags">
                        <Tag tone={o.type === 'PFE' ? 'ok' : 'inactive'}>{OFFER_TYPES[o.type]}</Tag>
                        {o.myApplicationStatus && <Badge kind="APP" value={o.myApplicationStatus} />}
                        <span>{plural(o.available, 'place disponible', 'places disponibles')}</span>
                        <span>Avant le {civil(o.deadline)}</span>
                      </div>
                    </div>
                  ))
                )}
                {d.total > SIZE && (
                  <nav className="pagination" aria-label="Pages du catalogue">
                    <span>
                      Page {page + 1} sur {pages}
                    </span>
                    <div className="pagination-actions">
                      <button
                        className="action secondary"
                        type="button"
                        disabled={page === 0}
                        onClick={() => goto(page - 1)}
                      >
                        Précédente
                      </button>
                      <button
                        className="action secondary"
                        type="button"
                        disabled={page + 1 >= pages}
                        onClick={() => goto(page + 1)}
                      >
                        Suivante
                      </button>
                    </div>
                  </nav>
                )}
              </>
            );
          }}
        </DataState>
      </article>
    </>
  );
}
