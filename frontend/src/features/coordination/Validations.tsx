import { useEffect, useState } from 'react';
import { Link, useLocation, useParams, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { AgreementRow, CompanyRow, OfferDetail, PendingPage } from '../../api/types';
import {
  Badge,
  DataState,
  Empty,
  ErrorSummary,
  Field,
  JumpLink,
  PageIntro,
  Pager,
  SectionLinks,
  Tag,
} from '../../components/ui';
import { civil, civilShort, dateOf, plural } from '../../lib/format';
import { OFFER_TYPES } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { ProgramSelect, useSelectedProgram } from '../../components/ProgramSelect';
import { useEffectiveYear } from '../../components/YearSelect';
import { useMe } from '../../session/session';
import { OfferSummary } from '../student/OfferView';

const PAGE_SIZE = 20;

/** File des validations : offres par filière (RG7), entreprises (F1.6) et conventions (F4.3). */
export function ValidationsPage() {
  const { hash, search } = useLocation();
  const [params, setParams] = useSearchParams();
  const page = Math.max(0, Number(params.get('page') ?? '0') || 0);
  const me = useMe();
  const program = useSelectedProgram();
  const yearId = useEffectiveYear(params.get('yearId') ?? '');
  const year = me.years.find((item) => String(item.id) === yearId);
  const archived = year?.status === 'ARCHIVED';

  // Une seule lecture serveur : année, filière et tour filtrés avant pagination, total sur toute la sélection (D02).
  const offers = useLoad(
    () =>
      api.get<PendingPage>(
        `/coordination/offers/pending-decisions${query({
          yearId,
          programId: program ? String(program.id) : '',
          page: String(page),
          size: String(PAGE_SIZE),
        })}`,
      ),
    [yearId, program?.id, page],
  );
  const goTo = (next: number) => {
    const copy = new URLSearchParams(params);
    if (next > 0) copy.set('page', String(next));
    else copy.delete('page');
    setParams(copy);
    document.getElementById('offres')?.focus();
  };
  const companies = useLoad(() => api.get<CompanyRow[]>('/coordination/companies?status=EN_ATTENTE'), []);
  const agreements = useLoad(
    () => api.get<AgreementRow[]>(`/agreements${query({ yearId, status: 'A_VALIDER' })}`),
    [yearId],
  );
  const submitted = agreements.data?.filter((row) => !program || row.programCode === program.code);
  // Totaux des réponses reçues : aucun nombre tant qu’une file n’est pas chargée.
  const count = (label: string, total: number | undefined) => (total === undefined ? label : `${label} (${total})`);
  const ready = !offers.loading && !agreements.loading && !companies.loading;
  useEffect(() => {
    // Lien direct depuis le pilotage (#offres, #entreprises, #conventions) : la section visée reçoit le focus.
    if (!ready) return;
    const target = hash ? document.getElementById(hash.slice(1)) : null;
    target?.scrollIntoView({ block: 'start' });
    target?.focus({ preventScroll: true });
  }, [hash, ready]);
  return (
    <>
      <PageIntro
        title="Validations"
        scope={year?.label}
        actions={<ProgramSelect />}
        back={{ to: '/coordination' + search, label: 'Pilotage' }}
      />
      {archived && <p className="warning">Année archivée, en lecture seule.</p>}
      <SectionLinks
        label="Files à valider"
        items={[
          ['offres', count('Offres', offers.data?.total)],
          ...(archived ? [] : [['entreprises', count('Entreprises', companies.data?.length)] as [string, string]]),
          ['conventions', count('Conventions', submitted?.length)],
        ]}
      />
      <div className="stack">
        <article className="panel" id="offres" aria-label="Offres à valider" tabIndex={-1}>
          <h2>Offres à valider</h2>
          <DataState state={offers}>
            {(data) => {
              const rows = data.items;
              return (
                <>
                  <p className="muted">
                    {plural(data.total, 'offre attend votre décision', 'offres attendent votre décision')}.
                  </p>
                  {rows.length === 0 ? (
                    <Empty>Aucune offre en attente pour la sélection.</Empty>
                  ) : (
                    <div className="table-wrap">
                      <table className="table responsive">
                        <thead>
                          <tr>
                            <th scope="col">Offre</th>
                            <th scope="col">Filières à décider</th>
                            <th scope="col">Période</th>
                            <th scope="col">Tour</th>
                          </tr>
                        </thead>
                        <tbody>
                          {rows.map((o) => (
                            <tr key={o.id}>
                              <td>
                                <strong>
                                  <Link to={`/coordination/offres/${o.id}${search}`}>{o.title}</Link>
                                </strong>
                                <small>
                                  {o.companyName} · {OFFER_TYPES[o.type]} · {plural(o.places, 'place', 'places')}
                                </small>
                                {o.companyStatus !== 'VALIDEE' && (
                                  <small>
                                    <Tag tone="wait">Entreprise non validée</Tag>
                                  </small>
                                )}
                              </td>
                              <td data-label="Filières">
                                {o.myPendingPrograms.join(', ')}
                                <small>Ciblées : {o.programs.join(', ')}</small>
                              </td>
                              <td data-label="Période">
                                {civilShort(o.startDate)} · {o.durationMonths} mois
                                <small>Limite {civilShort(o.deadline)}</small>
                              </td>
                              <td data-label="Tour">{o.round}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                  <Pager
                    label="Pages des offres à valider"
                    page={page}
                    size={data.size}
                    total={data.total}
                    onChange={goTo}
                  />
                </>
              );
            }}
          </DataState>
        </article>
        {!archived && (
          <article className="panel" id="entreprises" aria-label="Entreprises à valider" tabIndex={-1}>
            <h2>Entreprises à valider</h2>
            <p className="muted">Les inscriptions d’entreprises sont communes à toutes les filières.</p>
            <DataState state={companies}>
              {(rows) =>
                rows.length === 0 ? (
                  <Empty>Aucune inscription d’entreprise en attente.</Empty>
                ) : (
                  rows.map((c) => <CompanyDecision key={c.id} c={c} reload={companies.reload} />)
                )
              }
            </DataState>
          </article>
        )}
        <article className="panel" id="conventions" aria-label="Conventions à valider" tabIndex={-1}>
          <h2>Conventions à valider</h2>
          <DataState state={agreements}>
            {() => {
              const rows = submitted ?? [];
              return rows.length === 0 ? (
                <Empty>Aucune convention soumise.</Empty>
              ) : (
                <div className="table-wrap">
                  <table className="table responsive">
                    <thead>
                      <tr>
                        <th scope="col">Étudiant</th>
                        <th scope="col">Entreprise</th>
                        <th scope="col">Début</th>
                        <th scope="col">Soumise le</th>
                      </tr>
                    </thead>
                    <tbody>
                      {rows.map((g) => (
                        <tr key={g.id}>
                          <td>
                            <strong>
                              <Link
                                to={`/dossiers/${g.id}`}
                                state={{
                                  back: { to: `/coordination/validations${search}#conventions`, label: 'Validations' },
                                }}
                              >
                                {g.studentName}
                              </Link>
                            </strong>
                            <small>
                              {g.programCode} · {OFFER_TYPES[g.offerType]}
                            </small>
                          </td>
                          <td data-label="Entreprise">{g.companyName}</td>
                          <td data-label="Début">{civil(g.startDate)}</td>
                          <td data-label="Soumise le">{dateOf(g.submittedAt)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              );
            }}
          </DataState>
        </article>
      </div>
    </>
  );
}

function CompanyDecision({ c, reload }: { c: CompanyRow; reload: () => void }) {
  const submit = useSubmit();
  const announce = useAnnounce();
  const [reason, setReason] = useState('');
  const id = `entreprise-${c.id}`;
  const decide = (approve: boolean) =>
    void submit.run(
      () => api.post(`/coordination/companies/${c.id}/decision`, { approve, reason }),
      () => {
        announce(approve ? `${c.name} validée.` : `${c.name} refusée.`);
        reload();
      },
    );
  return (
    <div className="item">
      <div className="item-head">
        <h3 id={id}>{c.name}</h3>
        <span className="muted">Inscrite le {dateOf(c.createdAt)}</span>
      </div>
      <p>
        {c.sector} · {c.city} · responsable : {c.manager} ({c.managerEmail})
      </p>
      <ErrorSummary error={submit.error} form={id} labels={{ reason: 'Motif' }} />
      <Field form={id} name="reason" label="Motif en cas de refus" error={submit.error}>
        {(p) => <input {...p} value={reason} onChange={(e) => setReason(e.target.value)} />}
      </Field>
      <div className="actions">
        <button
          type="button"
          className="action small"
          aria-describedby={id}
          disabled={submit.pending}
          onClick={() => decide(true)}
        >
          Valider l’entreprise
        </button>
        <button
          type="button"
          className="action secondary small"
          aria-describedby={id}
          disabled={submit.pending}
          onClick={() => decide(false)}
        >
          Refuser
        </button>
      </div>
    </div>
  );
}

export function CoordinatorOfferPage() {
  const { id } = useParams();
  const { search } = useLocation();
  const me = useMe();
  const state = useLoad(() => api.get<OfferDetail>(`/coordination/offers/${id}`), [id]);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [reason, setReason] = useState('');
  return (
    <DataState state={state}>
      {(o) => {
        // Le serveur refuse une seconde décision au même tour (ALREADY_REVIEWED) : seules les filières restantes sont proposées.
        const mine = me.programs.map((p) => p.code).filter((code) => o.programs.includes(code));
        const decided = o.reviews.filter((r) => r.round === o.reviewRound).map((r) => r.program);
        const remaining = mine.filter((code) => !decided.includes(code));
        const pending = o.status === 'EN_ATTENTE' && !o.yearArchived;
        return (
          <>
            <PageIntro
              title={o.title}
              back={{ to: `/coordination/validations${search}#offres`, label: 'Validations' }}
              scope={`${o.companyName} · ${OFFER_TYPES[o.type]}`}
              actions={<Badge kind="OFFER" value={o.status} />}
            />
            {pending && (
              <JumpLink to="decision" className="action secondary mobile-shortcut">
                Aller à la décision
              </JumpLink>
            )}
            <div className="split">
              <OfferSummary o={o} />
              <div className="dossier-aside stack">
                {pending && remaining.length === 0 && (
                  <article className="panel">
                    <h2 id="decision" tabIndex={-1}>
                      Décision enregistrée
                    </h2>
                    <p>
                      Vous avez statué pour {mine.join(', ')}. L’offre attend la décision des autres filières ciblées.
                    </p>
                  </article>
                )}
                {pending && remaining.length > 0 && (
                  <form className="panel focus" noValidate onSubmit={(e) => e.preventDefault()}>
                    <h2 id="decision" tabIndex={-1}>
                      Décision
                    </h2>
                    <p className="deadline">
                      {remaining.length > 1 ? 'Filières concernées' : 'Filière concernée'} : {remaining.join(', ')}
                    </p>
                    <p>
                      Votre décision vaut pour vos filières. L’offre est publiée quand toutes les filières ciblées l’ont
                      approuvée ; un refus la renvoie à l’entreprise.
                    </p>
                    <ErrorSummary error={submit.error} form="review" labels={{ reason: 'Motif' }} />
                    <Field form="review" name="reason" label="Motif (obligatoire en cas de refus)" error={submit.error}>
                      {(p) => <textarea {...p} value={reason} onChange={(e) => setReason(e.target.value)} />}
                    </Field>
                    <div className="actions">
                      <button
                        type="button"
                        className="action"
                        disabled={submit.pending}
                        onClick={() =>
                          void submit.run(
                            () =>
                              api.post(`/coordination/offers/${o.id}/decision`, {
                                approve: true,
                                reason: reason || null,
                              }),
                            () => {
                              announce('Offre approuvée.');
                              state.reload();
                            },
                          )
                        }
                      >
                        Approuver
                      </button>
                      <button
                        type="button"
                        className="action secondary"
                        disabled={submit.pending}
                        onClick={() =>
                          void submit.run(
                            () => api.post(`/coordination/offers/${o.id}/decision`, { approve: false, reason }),
                            () => {
                              announce('Offre refusée ; l’entreprise est notifiée.');
                              state.reload();
                            },
                          )
                        }
                      >
                        Refuser
                      </button>
                    </div>
                  </form>
                )}
                <article className="panel">
                  <h2 className="small">Historique des décisions</h2>
                  {o.reviews.length === 0 ? (
                    <Empty>Aucune décision.</Empty>
                  ) : (
                    o.reviews.map((r) => (
                      <div className="item" key={r.program + r.round + r.decidedAt}>
                        <p>
                          <strong>{r.program}</strong> · tour {r.round} ·{' '}
                          {r.decision === 'APPROUVEE' ? 'approuvée' : 'refusée'} par {r.coordinator} le{' '}
                          {dateOf(r.decidedAt)}
                        </p>
                        {r.reason && <p>{r.reason}</p>}
                      </div>
                    ))
                  )}
                </article>
              </div>
            </div>
          </>
        );
      }}
    </DataState>
  );
}
