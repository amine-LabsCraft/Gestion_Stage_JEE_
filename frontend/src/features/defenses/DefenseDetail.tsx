import { type FormEvent, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { ApiError, api, query } from '../../api/client';
import type { AgreementDetail, Booking, DefenseDetail, Room } from '../../api/types';
import {
  Badge,
  ConfirmDialog,
  DataState,
  Def,
  DocLink,
  Empty,
  ErrorSummary,
  Field,
  OptionsError,
  PageIntro,
  SectionLinks,
} from '../../components/ui';
import { casablancaToIso, dateTime, grade, hour, interval, isoToCasablanca } from '../../lib/format';
import { JURY_ROLES, MENTIONS } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { useMe } from '../../session/session';
import { JuryEditor } from './JuryForm';

export function DefenseDetailPage() {
  const { id } = useParams();
  const state = useLoad(async () => {
    const d = await api.get<DefenseDetail>(`/defenses/${id}`);
    const g = await api.get<AgreementDetail>(`/agreements/${d.agreementId}`);
    return [d, g] as const;
  }, [id]);
  return <DataState state={state}>{([d, g]) => <DefenseView d={d} g={g} reload={state.reload} />}</DataState>;
}

function DefenseView({ d, g, reload }: { d: DefenseDetail; g: AgreementDetail; reload: () => void }) {
  const me = useMe();
  const coordinator = me.role === 'COORDINATEUR';
  const s = g.summary;
  const m = d.minutes;
  const archived = s.yearArchived;
  const graded = (m?.enteredGrades ?? 0) > 0;
  const { search } = useLocation();
  const back = coordinator ? '/coordination/soutenances' : me.role === 'ENSEIGNANT' ? '/enseignant/jurys' : '/etudiant';
  return (
    <>
      <PageIntro
        title={`Soutenance\u00a0· ${s.studentName}`}
        back={{
          to: back + search,
          label: coordinator ? 'Soutenances' : me.role === 'ENSEIGNANT' ? 'Mes jurys' : 'Mon dossier',
        }}
        scope={`${s.reference} · ${s.companyName}`}
        text={s.subject ?? undefined}
        actions={<Badge kind="DEF" value={d.status} />}
      />
      {archived && <p className="warning">Année archivée : consultation seule.</p>}
      <SectionLinks
        label="Rubriques de la soutenance"
        items={(
          [
            ['ma-note', 'Ma note', d.juror && !archived],
            ['creneau', 'Créneau et jury', true],
            [
              'planification',
              d.startsAt ? 'Replanifier' : 'Planifier',
              coordinator && !archived && d.status !== 'PV_VALIDE',
            ],
            ['proces-verbal', 'Procès-verbal', m && (coordinator || m.validated)],
            ['rectifications', 'Rectifications', (coordinator || d.juror) && d.amendments.length > 0],
          ] as [string, string, unknown][]
        )
          .filter(([, , shown]) => shown)
          .map(([id, label]) => [id, label])}
      />
      <div className="split">
        <div className="stack">
          <article className="panel">
            <h2 id="creneau" tabIndex={-1}>
              Créneau et jury
            </h2>
            <Def
              items={[
                ['Date', d.startsAt ? interval(d.startsAt, d.endsAt) : 'À planifier'],
                ['Salle', d.roomLabel ?? '—'],
                ...d.jury.map((j) => [JURY_ROLES[j.role] ?? j.role, j.name] as [string, string]),
              ]}
            />
            <p className="actions">
              <Link className="action secondary small" to={`/dossiers/${s.id}`}>
                Dossier du stage
              </Link>
              {g.reports.find((r) => r.kind === 'FINAL') && (
                <DocLink id={g.reports.find((r) => r.kind === 'FINAL')?.documentId}>Rapport final</DocLink>
              )}
            </p>
          </article>
          {coordinator && !archived && d.status !== 'PV_VALIDE' && <ScheduleForm d={d} reload={reload} />}
          {coordinator && !archived && !graded && d.status !== 'PV_VALIDE' && (
            <article className="panel">
              <details>
                <summary>
                  <strong>Modifier le jury</strong>
                </summary>
                <JuryUpdate d={d} supervisorId={s.supervisorId} reload={reload} />
              </details>
            </article>
          )}
          {m && (coordinator || m.validated) && (
            <MinutesPanel d={d} reload={reload} canValidate={coordinator && !archived} />
          )}
        </div>
        <div className="dossier-aside stack">
          {d.juror && !archived && <GradePanel d={d} reload={reload} />}
          {(coordinator || d.juror) && d.amendments.length > 0 && (
            <AmendmentsPanel d={d} reload={reload} coordinator={coordinator && !archived} />
          )}
          {!coordinator && !d.juror && !m?.validated && (
            <article className="panel">
              <h2 className="small">Résultat</h2>
              <p className="muted">Le résultat est publié après validation du procès-verbal.</p>
            </article>
          )}
        </div>
      </div>
    </>
  );
}

function JuryUpdate({
  d,
  supervisorId,
  reload,
}: {
  d: DefenseDetail;
  supervisorId: number | null;
  reload: () => void;
}) {
  const submit = useSubmit();
  const announce = useAnnounce();
  return (
    <div style={{ marginTop: '1rem' }}>
      <JuryEditor
        supervisorId={supervisorId}
        initial={d.jury.map((j) => j.teacherId)}
        initialPresident={d.jury.find((j) => j.role === 'PRESIDENT')?.teacherId ?? null}
        pending={submit.pending}
        error={submit.error}
        onSave={(teacherIds, presidentId) =>
          void submit.run(
            () => api.put(`/defenses/${d.id}/jury`, { teacherIds, presidentId }),
            () => {
              announce('Jury modifié.');
              reload();
            },
          )
        }
      />
    </div>
  );
}

/** Planification : un conflit nomme la salle ou le membre concerné et l’intervalle occupé (DESIGN.md « Créneau »). */
function ScheduleForm({ d, reload }: { d: DefenseDetail; reload: () => void }) {
  const rooms = useLoad(() => api.get<Room[]>('/rooms'), []);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [roomId, setRoomId] = useState(d.roomId ? String(d.roomId) : '');
  const [at, setAt] = useState(d.startsAt ? isoToCasablanca(d.startsAt) : '');
  const [conflicts, setConflicts] = useState<Booking[] | null>(null);

  const explain = async (error: ApiError, startsAt: string) => {
    const codes = (error.body.conflicts as string[] | undefined) ?? [];
    const day = startsAt.slice(0, 10);
    const from = casablancaToIso(`${day}T00:00`);
    const to = new Date(new Date(from).getTime() + 86400000).toISOString();
    const bookings = await api.get<Booking[]>(`/coordination/occupancy${query({ from, to })}`).catch(() => []);
    setConflicts(bookings.filter((b) => codes.includes(`${b.resource}#${b.resourceId}`) && b.defenseId !== d.id));
  };

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    setConflicts(null);
    const startsAt = casablancaToIso(at);
    void submit.run(
      async () => {
        try {
          return await api.put(`/defenses/${d.id}/schedule`, { roomId: Number(roomId), startsAt });
        } catch (err) {
          if (err instanceof ApiError && err.code === 'DEFENSE_BOOKING_CONFLICT') await explain(err, at);
          throw err;
        }
      },
      () => {
        announce('Soutenance planifiée ; l’étudiant et le jury sont notifiés.');
        reload();
      },
    );
  };

  return (
    <form className="panel" onSubmit={onSubmit} noValidate>
      <h2 id="planification" tabIndex={-1}>
        {d.startsAt ? 'Replanifier' : 'Créneau et salle'}
      </h2>
      {submit.error?.code === 'DEFENSE_BOOKING_CONFLICT' ? (
        <div className="error" role="alert" tabIndex={-1}>
          <strong>Créneau indisponible.</strong>
          {conflicts && conflicts.length > 0 ? (
            <ul className="conflict-list">
              {conflicts.map((b) => (
                <li key={b.resource + b.resourceId + b.startsAt}>
                  {b.resource === 'SALLE'
                    ? `Salle ${b.label}`
                    : b.resource === 'JURE'
                      ? `${b.label} siège dans un autre jury`
                      : `${b.label} est indisponible${b.reason ? ` (${b.reason})` : ''}`}{' '}
                  de {hour(b.startsAt)} à {hour(b.endsAt)}.
                </li>
              ))}
            </ul>
          ) : (
            <p>{submit.error.message}</p>
          )}
          <p>Choisissez une autre salle ou un autre horaire puis réessayez. Le créneau précédent est conservé.</p>
        </div>
      ) : (
        <ErrorSummary error={submit.error} form="slot" labels={{ startsAt: 'Date et heure', roomId: 'Salle' }} />
      )}
      <OptionsError state={rooms} what="liste des salles" />
      <div className="fields">
        <Field form="slot" name="startsAt" label="Date et heure de début (Casablanca)" error={submit.error}>
          {(p) => (
            <input
              {...p}
              type="datetime-local"
              value={at}
              onChange={(e) => setAt(e.target.value)}
              aria-invalid={conflicts?.some((c) => c.resource !== 'SALLE') || p['aria-invalid']}
            />
          )}
        </Field>
        <Field form="slot" name="roomId" label="Salle" error={submit.error}>
          {(p) => (
            <select
              {...p}
              value={roomId}
              onChange={(e) => setRoomId(e.target.value)}
              aria-invalid={conflicts?.some((c) => c.resource === 'SALLE') || p['aria-invalid']}
            >
              <option value="">Choisir…</option>
              {rooms.data?.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.code} · {r.label} ({r.capacity} places)
                </option>
              ))}
            </select>
          )}
        </Field>
      </div>
      <p className="muted">La durée du créneau suit le paramètre de l’année. Les créneaux adjacents sont autorisés.</p>
      <div className="actions">
        <button className="action" type="submit" disabled={!roomId || !at || submit.pending}>
          {submit.pending ? 'Vérification…' : 'Vérifier et planifier'}
        </button>
      </div>
    </form>
  );
}

function GradePanel({ d, reload }: { d: DefenseDetail; reload: () => void }) {
  const submit = useSubmit();
  const announce = useAnnounce();
  const [value, setValue] = useState(d.myGrade != null ? String(d.myGrade).replace('.', ',') : '');
  const [reason, setReason] = useState('');
  const validated = d.status === 'PV_VALIDE';
  const started = d.startsAt ? new Date(d.startsAt).getTime() <= Date.now() : false;
  const num = () => Number(value.replace(',', '.'));
  if (validated) {
    const pending = d.amendments.some((a) => a.status === 'DEMANDE');
    return (
      <form
        className="panel"
        noValidate
        onSubmit={(e) => {
          e.preventDefault();
          void submit.run(
            () => api.post(`/defenses/${d.id}/grade-amendments`, { newGrade: num(), reason }),
            () => {
              announce('Demande de rectification envoyée.');
              setReason('');
              reload();
            },
          );
        }}
      >
        <h2 className="small" id="ma-note" tabIndex={-1}>
          Ma note
        </h2>
        <p>
          <strong>{grade(d.myGrade)} / 20</strong> · verrouillée par le PV (RG43).
        </p>
        {!pending && (
          <>
            <ErrorSummary error={submit.error} form="amend" labels={{ newGrade: 'Note', reason: 'Motif' }} />
            <Field form="amend" name="newGrade" label="Note rectifiée" error={submit.error}>
              {(p) => (
                <input
                  {...p}
                  className="grade-input"
                  inputMode="decimal"
                  value={value}
                  onChange={(e) => setValue(e.target.value)}
                />
              )}
            </Field>
            <Field form="amend" name="reason" label="Motif de la rectification" error={submit.error}>
              {(p) => <textarea {...p} maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} />}
            </Field>
            <div className="actions">
              <button className="action secondary" type="submit" disabled={submit.pending || !reason.trim()}>
                Demander une rectification
              </button>
            </div>
          </>
        )}
        {pending && <p className="muted">Une demande de rectification attend la décision de la coordination.</p>}
      </form>
    );
  }
  return (
    <form
      className="panel focus"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        void submit.run(
          () => api.put(`/defenses/${d.id}/my-grade`, { grade: num() }),
          () => {
            announce('Note enregistrée.');
            reload();
          },
        );
      }}
    >
      <h2 id="ma-note" tabIndex={-1}>
        Ma note
      </h2>
      <p className="deadline">{d.startsAt ? `Soutenance le ${dateTime(d.startsAt)}` : 'Soutenance non planifiée'}</p>
      <p>
        {started
          ? 'Note sur 20, modifiable jusqu’à la validation du procès-verbal.'
          : 'La saisie s’ouvre au début de la soutenance.'}
      </p>
      {submit.error && (
        <p className="error" role="alert">
          {submit.error.message}
        </p>
      )}
      <div className="field">
        <label htmlFor="my-grade">Note sur 20</label>
        <input
          id="my-grade"
          className="grade-input"
          inputMode="decimal"
          value={value}
          onChange={(e) => setValue(e.target.value)}
          aria-describedby="my-grade-hint"
        />
      </div>
      <p id="my-grade-hint" className="muted">
        Entre 0 et 20, deux décimales au plus.
      </p>
      <button className="action" type="submit" disabled={submit.pending || !value || !started}>
        {d.myGrade != null ? 'Modifier ma note' : 'Enregistrer ma note'}
      </button>
    </form>
  );
}

function MinutesPanel({ d, reload, canValidate }: { d: DefenseDetail; reload: () => void; canValidate: boolean }) {
  const m = d.minutes!;
  const submit = useSubmit();
  const announce = useAnnounce();
  const [open, setOpen] = useState(false);
  const ready = m.enteredGrades === m.expectedGrades && m.tutorEvaluated;
  return (
    <article className="panel">
      <div className="row-head">
        <h2 id="proces-verbal" tabIndex={-1}>
          Procès-verbal{m.version ? ` · version ${m.version}` : ''}
        </h2>
        {m.validated ? <span className="badge">Validé</span> : <span className="badge wait">Aperçu</span>}
      </div>
      <div className="table-wrap">
        <table className="table">
          <caption className="visually-hidden">Notes du jury</caption>
          <thead>
            <tr>
              <th scope="col">Membre</th>
              <th scope="col">Rôle</th>
              <th scope="col" className="num">
                Note
              </th>
            </tr>
          </thead>
          <tbody>
            {m.grades.map((l) => (
              <tr key={l.teacherId}>
                <td>{l.teacher}</td>
                <td>{JURY_ROLES[l.role] ?? l.role}</td>
                <td className="num">
                  {l.grade != null ? grade(l.grade) : <span className="badge wait">Attendue</span>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <Def
        items={[
          [`Moyenne du jury (${m.juryWeight} %)`, grade(m.juryAverage)],
          [`Note du tuteur (${m.tutorWeight} %)`, m.tutorEvaluated ? grade(m.tutorGrade) : 'Évaluation attendue'],
          ['Note finale', m.finalGrade != null ? `${grade(m.finalGrade)} / 20` : '—'],
          [
            'Mention',
            m.mention ? `${MENTIONS[m.mention] ?? m.mention}${m.admitted === false ? ' · non admis' : ''}` : '—',
          ],
        ]}
      />
      {m.documentId && (
        <p className="actions">
          <DocLink id={m.documentId}>Procès-verbal de soutenance</DocLink>
        </p>
      )}
      {canValidate && !m.validated && (
        <>
          {!ready && (
            <p className="muted" style={{ marginTop: '.8rem' }}>
              Validation possible lorsque {m.expectedGrades} notes sont saisies ({m.enteredGrades} actuellement) et que
              le tuteur a évalué le stage.
            </p>
          )}
          <div className="actions">
            <button type="button" className="action" disabled={!ready} onClick={() => setOpen(true)}>
              Valider le procès-verbal
            </button>
          </div>
          <ConfirmDialog
            open={open}
            title="Valider le procès-verbal"
            confirmLabel="Valider et verrouiller"
            pending={submit.pending}
            error={submit.error}
            onClose={() => {
              setOpen(false);
              submit.clear();
            }}
            onConfirm={() =>
              void submit.run(
                () => api.post(`/defenses/${d.id}/minutes/validate`),
                () => {
                  setOpen(false);
                  announce('PV validé ; le résultat est publié.');
                  reload();
                },
              )
            }
          >
            <p>
              Note finale {grade(m.finalGrade)} / 20 ({MENTIONS[m.mention ?? ''] ?? '—'}). Les notes seront verrouillées
              ; toute correction passera par une demande motivée et une nouvelle version du PV.
            </p>
          </ConfirmDialog>
        </>
      )}
    </article>
  );
}

function AmendmentsPanel({ d, reload, coordinator }: { d: DefenseDetail; reload: () => void; coordinator: boolean }) {
  const submit = useSubmit();
  const announce = useAnnounce();
  const [reason, setReason] = useState('');
  return (
    <article className="panel">
      <h2 className="small" id="rectifications" tabIndex={-1}>
        Rectifications de note
      </h2>
      {submit.error && (
        <p className="error" role="alert">
          {submit.error.message}
        </p>
      )}
      {d.amendments.length === 0 ? (
        <Empty>Aucune demande.</Empty>
      ) : (
        d.amendments.map((a) => (
          <div className="item" key={a.id}>
            <div className="item-head">
              <strong>
                {a.teacherName} · {grade(a.newGrade)}
              </strong>
              <Badge kind="AMD" value={a.status} />
            </div>
            <p>{a.reason}</p>
            <p className="muted">
              Demandée le {dateTime(a.requestedAt)}
              {a.decisionReason ? ` · ${a.decisionReason}` : ''}
            </p>
            {coordinator && a.status === 'DEMANDE' && (
              <>
                <div className="field">
                  <label htmlFor={`gam-${a.id}`}>Motif de décision</label>
                  <input id={`gam-${a.id}`} value={reason} onChange={(e) => setReason(e.target.value)} />
                </div>
                <div className="actions">
                  <button
                    type="button"
                    className="action small"
                    disabled={submit.pending}
                    onClick={() =>
                      void submit.run(
                        () =>
                          api.post(`/defenses/${d.id}/grade-amendments/${a.id}/decision`, { approve: true, reason }),
                        () => {
                          announce('Rectification approuvée : nouvelle version du PV.');
                          reload();
                        },
                      )
                    }
                  >
                    Approuver
                  </button>
                  <button
                    type="button"
                    className="action secondary small"
                    disabled={submit.pending}
                    onClick={() =>
                      void submit.run(
                        () =>
                          api.post(`/defenses/${d.id}/grade-amendments/${a.id}/decision`, { approve: false, reason }),
                        () => {
                          announce('Rectification refusée.');
                          reload();
                        },
                      )
                    }
                  >
                    Refuser
                  </button>
                </div>
              </>
            )}
          </div>
        ))
      )}
    </article>
  );
}
