import { ResendInvitation } from '../auth/ResendInvitation';
import { type FormEvent, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { AccountRow, Paged } from '../../api/types';
import {
  ConfirmDialog,
  DataState,
  Empty,
  ErrorSummary,
  Field,
  JumpLink,
  PageIntro,
  Pager,
  Tag,
} from '../../components/ui';
import { dateOf, plural } from '../../lib/format';
import { ROLES } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';

const SIZES = [10, 20, 50];

/** Comptes de la coordination : filtrage, désactivation, suppression sans historique (RG5), création d’enseignant (F1.3). */
export function AccountsPage() {
  const [params, setParams] = useSearchParams();
  const results = useRef<HTMLElement>(null);
  const requestedPage = Number(params.get('page'));
  const page = Number.isSafeInteger(requestedPage) && requestedPage > 0 ? requestedPage : 0;
  // Les anciens liens de pagination utilisaient implicitement 20 lignes.
  const size = SIZES.find((s) => s === Number(params.get('size'))) ?? (params.has('page') ? 20 : 10);
  const key = params.toString();
  const state = useLoad(
    () =>
      api.get<Paged<AccountRow>>(
        `/coordination/accounts${query({
          role: params.get('role'),
          q: params.get('q'),
          active: params.get('active'),
          page,
          size,
        })}`,
      ),
    [key],
  );
  const submit = useSubmit();
  const announce = useAnnounce();
  const [target, setTarget] = useState<{ row: AccountRow; action: 'deactivate' | 'delete' } | null>(null);
  const [reason, setReason] = useState('');
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v);
    else next.delete(k);
    next.delete('page');
    if (k !== 'size') next.set('size', String(size));
    setParams(next);
  };
  const changePage = (index: number) => {
    const next = new URLSearchParams(params);
    next.set('page', String(index));
    next.set('size', String(size));
    setParams(next);
    results.current?.focus();
    results.current?.scrollIntoView({ block: 'start' });
  };
  const criteria = ['q', 'role', 'active'].some((k) => params.get(k));
  const close = () => {
    setTarget(null);
    setReason('');
    submit.clear();
  };

  return (
    <>
      <PageIntro title="Comptes" text="Étudiants de vos filières, entreprises et enseignants." />
      <JumpLink className="action mobile-shortcut" to="inviter-enseignant">
        Inviter un enseignant
      </JumpLink>
      <div className="split">
        <div className="stack">
          <form
            role="search"
            aria-label="Filtrer les comptes"
            onSubmit={(e) => {
              e.preventDefault();
              set('q', String(new FormData(e.currentTarget).get('q') ?? '').trim());
            }}
          >
            <div className="list-filters">
              <label className="field">
                Recherche
                <input
                  key={params.get('q')}
                  type="search"
                  name="q"
                  defaultValue={params.get('q') ?? ''}
                  placeholder="Nom, e-mail, numéro"
                />
              </label>
              <label className="field">
                Rôle
                <select value={params.get('role') ?? ''} onChange={(e) => set('role', e.target.value)}>
                  <option value="">Tous</option>
                  {['ETUDIANT', 'ENTREPRISE', 'ENSEIGNANT'].map((r) => (
                    <option key={r} value={r}>
                      {ROLES[r]}
                    </option>
                  ))}
                </select>
              </label>
              <label className="field">
                État
                <select value={params.get('active') ?? ''} onChange={(e) => set('active', e.target.value)}>
                  <option value="">Tous</option>
                  <option value="true">Actifs</option>
                  <option value="false">Désactivés</option>
                </select>
              </label>
              <label className="field">
                Comptes par page
                <select value={size} onChange={(e) => set('size', e.target.value)}>
                  {SIZES.map((count) => (
                    <option key={count} value={count}>
                      {count}
                    </option>
                  ))}
                </select>
              </label>
            </div>
            <button className="action secondary" type="submit">
              Rechercher
            </button>
          </form>
          <article className="panel" ref={results} aria-label="Résultats des comptes" tabIndex={-1}>
            {submit.error && !target && (
              <p className="error" role="alert">
                {submit.error.message}
              </p>
            )}
            <DataState state={state}>
              {(d) => (
                <>
                  <h2 role="status">{plural(d.total, 'compte', 'comptes')}</h2>
                  {d.items.length === 0 ? (
                    <Empty
                      action={
                        criteria ? (
                          <button
                            type="button"
                            className="action secondary"
                            onClick={() => setParams({ size: String(size) })}
                          >
                            Effacer les critères
                          </button>
                        ) : undefined
                      }
                    >
                      {criteria ? 'Aucun compte ne correspond à ces critères.' : 'Aucun compte.'}
                    </Empty>
                  ) : (
                    <div className="table-wrap">
                      <table className="table responsive paired">
                        <thead>
                          <tr>
                            <th scope="col">Compte</th>
                            <th scope="col">Rôle</th>
                            <th scope="col">État</th>
                            <th scope="col">
                              <span className="visually-hidden">Actions</span>
                            </th>
                          </tr>
                        </thead>
                        <tbody>
                          {d.items.map((a) => (
                            <tr key={a.id}>
                              <td>
                                <strong id={`compte-${a.id}`}>{a.fullName}</strong>
                                <small>{a.email}</small>
                                <small>{a.detail ?? ''}</small>
                              </td>
                              <td data-label="Rôle">
                                {ROLES[a.role]}
                                <small>Créé le {dateOf(a.createdAt)}</small>
                              </td>
                              <td data-label="État">
                                {a.invitationPending ? (
                                  <Tag tone="wait">Invitation en attente</Tag>
                                ) : a.active ? (
                                  <Tag>Actif</Tag>
                                ) : (
                                  <Tag tone="danger">Désactivé</Tag>
                                )}
                              </td>
                              <td>
                                <div className="actions" style={{ marginTop: 0 }}>
                                  {a.invitationPending && (
                                    <ResendInvitation path={`/coordination/teachers/${a.id}`} name={a.fullName} />
                                  )}
                                  {a.active ? (
                                    <button
                                      type="button"
                                      className="action secondary small"
                                      aria-describedby={`compte-${a.id}`}
                                      onClick={() => setTarget({ row: a, action: 'deactivate' })}
                                    >
                                      Désactiver
                                    </button>
                                  ) : (
                                    <button
                                      type="button"
                                      className="action secondary small"
                                      aria-describedby={`compte-${a.id}`}
                                      disabled={submit.pending}
                                      onClick={() =>
                                        void submit.run(
                                          () => api.post(`/coordination/accounts/${a.id}/activation`, { active: true }),
                                          () => {
                                            announce('Compte réactivé.');
                                            state.reload();
                                          },
                                        )
                                      }
                                    >
                                      Réactiver
                                    </button>
                                  )}
                                  <button
                                    type="button"
                                    className="action danger-ghost small"
                                    aria-describedby={`compte-${a.id}`}
                                    onClick={() => setTarget({ row: a, action: 'delete' })}
                                  >
                                    Supprimer
                                  </button>
                                </div>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                  <Pager label="Pages des comptes" page={page} size={size} total={d.total} onChange={changePage} />
                </>
              )}
            </DataState>
          </article>
        </div>
        <TeacherForm onDone={state.reload} />
      </div>
      <ConfirmDialog
        open={target?.action === 'deactivate'}
        title="Désactiver le compte"
        confirmLabel="Désactiver"
        danger
        pending={submit.pending}
        error={submit.error}
        onClose={close}
        onConfirm={() =>
          target &&
          void submit.run(
            () => api.post(`/coordination/accounts/${target.row.id}/activation`, { active: false, reason }),
            () => {
              close();
              announce('Compte désactivé.');
              state.reload();
            },
          )
        }
      >
        <p>
          {target?.row.fullName} ne pourra plus se connecter ; une session ouverte est refusée à la requête suivante.
          L’historique est conservé.
        </p>
        <div className="field" style={{ marginTop: '.6rem' }}>
          <label htmlFor="deact-reason">Motif</label>
          <input id="deact-reason" value={reason} onChange={(e) => setReason(e.target.value)} />
        </div>
      </ConfirmDialog>
      <ConfirmDialog
        open={target?.action === 'delete'}
        title="Supprimer le compte"
        confirmLabel="Supprimer définitivement"
        danger
        pending={submit.pending}
        error={submit.error}
        onClose={close}
        onConfirm={() =>
          target &&
          void submit.run(
            () => api.del(`/coordination/accounts/${target.row.id}`),
            () => {
              close();
              announce('Compte supprimé.');
              state.reload();
            },
          )
        }
      >
        <p>
          Suppression possible uniquement si le compte n’a ni candidature, ni convention, ni décision (RG5), ni
          inscription dans une année archivée (RG48). Sinon, désactivez-le. Cette action est irréversible.
        </p>
        {target && (submit.error?.code === 'ACCOUNT_IN_USE' || submit.error?.code === 'ACCOUNT_ARCHIVED') && (
          <button
            type="button"
            className="action secondary small"
            style={{ marginTop: '.6rem' }}
            onClick={() => {
              const row = target.row;
              submit.clear();
              setTarget({ row, action: 'deactivate' });
            }}
          >
            Désactiver ce compte à la place
          </button>
        )}
      </ConfirmDialog>
    </>
  );
}

function TeacherForm({ onDone }: { onDone: () => void }) {
  const submit = useSubmit();
  const announce = useAnnounce();
  const [v, setV] = useState({ fullName: '', email: '', department: '' });
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });
  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(
      () => api.post('/coordination/teachers', v),
      () => {
        announce('Compte enseignant créé. Invitation envoyée.');
        setV({ fullName: '', email: '', department: '' });
        onDone();
      },
    );
  };
  return (
    <form className="panel" onSubmit={onSubmit} noValidate>
      <h2 id="inviter-enseignant" tabIndex={-1}>
        Créer un compte enseignant
      </h2>
      <ErrorSummary error={submit.error} form="teacher" />
      <Field form="teacher" name="fullName" label="Nom complet" error={submit.error}>
        {(p) => <input {...p} value={v.fullName} onChange={set('fullName')} />}
      </Field>
      <Field form="teacher" name="email" label="Adresse e-mail" error={submit.error}>
        {(p) => <input {...p} type="email" value={v.email} onChange={set('email')} />}
      </Field>
      <Field form="teacher" name="department" label="Département" error={submit.error}>
        {(p) => <input {...p} value={v.department} onChange={set('department')} />}
      </Field>
      <p className="muted">L’enseignant recevra un lien valable 72 heures pour choisir son mot de passe.</p>
      <div className="actions">
        <button className="action" type="submit" disabled={submit.pending}>
          Créer
        </button>
      </div>
    </form>
  );
}
