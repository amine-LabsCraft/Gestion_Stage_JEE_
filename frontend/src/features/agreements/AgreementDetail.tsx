import { Check, CircleAlert } from 'lucide-react';
import { type FormEvent, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { api } from '../../api/client';
import type { AgreementDetail, MemberRow, Relation, TeacherLoad } from '../../api/types';
import {
  Badge,
  ConfirmDialog,
  DataState,
  Def,
  DocLink,
  Empty,
  ErrorSummary,
  Field,
  FileField,
  JumpLink,
  OptionsError,
  PageIntro,
  SectionLinks,
} from '../../components/ui';
import { civil, dateOf, dateTime, grade, money } from '../../lib/format';
import { AUTHOR_ROLES, OFFER_TYPES, MENTIONS } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useMe } from '../../session/session';
import { useAnnounce } from '../../session/announce';

/** Dossier de stage partagé : convention, suivi, rapports, évaluation ; actions selon la relation au dossier. */
export function AgreementDetailPage() {
  const { id } = useParams();
  const state = useLoad(() => api.get<AgreementDetail>(`/agreements/${id}`), [id]);
  return <DataState state={state}>{(d) => <AgreementView d={d} reload={state.reload} />}</DataState>;
}

function has(d: AgreementDetail, ...r: Relation[]) {
  return r.some((x) => d.relations.includes(x));
}

function AgreementView({ d, reload }: { d: AgreementDetail; reload: () => void }) {
  const me = useMe();
  const location = useLocation();
  const back =
    location.state?.back ??
    {
      ETUDIANT: { to: '/etudiant', label: 'Mon dossier' },
      COORDINATEUR: { to: '/coordination/conventions', label: 'Conventions' },
      ENSEIGNANT: { to: '/enseignant/encadrements', label: 'Mes encadrements' },
      ENTREPRISE: { to: '/entreprise/conventions', label: 'Conventions' },
    }[me.role!];
  const s = d.summary;
  const readOnly = s.yearArchived;
  const signed = s.status === 'SIGNEE';
  const action = readOnly ? undefined : nextActionTitle(d);
  const evaluation = signed && (d.evaluation || (!readOnly && has(d, 'TUTOR')));
  const amendments = d.amendments.length > 0 || (signed && has(d, 'MANAGER', 'COORDINATOR'));
  const sections: [string, string, unknown][] = [
    ['action', action ?? '', action],
    ['convention', 'Convention', true],
    ['rapports', 'Rapports', signed],
    ['evaluation', 'Évaluation', evaluation],
    ['avenants', 'Avenants', amendments],
    ['documents', 'Documents', true],
    ['encadrement', 'Encadrement', !readOnly && has(d, 'COORDINATOR') && s.status !== 'ANNULEE'],
  ];
  return (
    <>
      <PageIntro
        back={back}
        title={`${s.studentName} · ${s.companyName}`}
        scope={`${OFFER_TYPES[s.offerType]} · ${s.reference ?? 'Convention sans numéro'} · Année ${s.yearLabel}`}
        text={s.subject ?? 'Sujet à renseigner par l’entreprise.'}
        actions={<Badge kind="AGR" value={s.status} />}
      />
      {readOnly && (
        <p className="warning" role="status">
          Année archivée : dossier en lecture seule.
        </p>
      )}
      <SectionLinks
        label="Rubriques du dossier"
        items={sections.filter(([, , shown]) => shown).map(([id, label]) => [id, label])}
      />
      <div className="split">
        <div className="stack">
          <ConventionPanel d={d} />
          {!readOnly && has(d, 'MANAGER') && ['BROUILLON', 'REFUSEE'].includes(s.status) && (
            <CompleteForm d={d} reload={reload} />
          )}
          {signed && <ReportsPanel d={d} reload={reload} readOnly={readOnly} />}
          {signed && <EvaluationPanel d={d} reload={reload} readOnly={readOnly} />}
          {amendments && <AmendmentsPanel d={d} reload={reload} readOnly={readOnly} />}
        </div>
        <div className="dossier-aside stack">
          {!readOnly && <NextAction d={d} reload={reload} />}
          <article className="panel">
            <h2 className="small">Personnes</h2>
            <Def
              items={[
                ['Étudiant', `${s.studentName} · ${s.programCode}`],
                ['Entreprise', `${s.companyName} · ${s.companyCity}`],
                ['Tuteur', s.tutorName ?? 'À désigner'],
                ['Encadrant', s.supervisorName ?? 'À affecter'],
              ]}
            />
          </article>
          {!readOnly && has(d, 'COORDINATOR') && s.status !== 'ANNULEE' && (
            <article className="panel">
              <h2 className="small" id="encadrement" tabIndex={-1}>
                Encadrement
              </h2>
              <p className="muted">
                Décision distincte de la validation. Un encadrant est nécessaire avant le dépôt de la convention signée.
              </p>
              <SupervisionForm d={d} reload={reload} />
            </article>
          )}
          <article className="panel">
            <h2 className="small" id="documents" tabIndex={-1}>
              Documents
            </h2>
            <ul className="doc-list">
              {d.generatedDocumentId && (
                <li>
                  <DocLink id={d.generatedDocumentId}>Convention générée</DocLink>
                </li>
              )}
              {d.signedDocumentId && (
                <li>
                  <DocLink id={d.signedDocumentId}>Convention signée</DocLink>
                </li>
              )}
              {d.reports.map((r) => (
                <li key={r.id}>
                  <DocLink id={r.documentId}>{r.kind === 'FINAL' ? 'Rapport final' : r.title}</DocLink>
                </li>
              ))}
              {!d.generatedDocumentId && d.reports.length === 0 && (
                <li className="muted">Aucun document pour le moment.</li>
              )}
            </ul>
            {s.defenseId && (
              <p className="actions">
                <Link className="action secondary small" to={`/soutenances/${s.defenseId}`}>
                  Voir la soutenance
                </Link>
              </p>
            )}
          </article>
        </div>
      </div>
    </>
  );
}

function ConventionPanel({ d }: { d: AgreementDetail }) {
  const s = d.summary;
  return (
    <article className="panel">
      <h2 id="convention" tabIndex={-1}>
        Convention
      </h2>
      {s.status === 'REFUSEE' && d.refusalReason && (
        <p className="error">
          <strong>Refus de la coordination (tour {d.submissionRound}) :</strong> {d.refusalReason}
        </p>
      )}
      {s.status === 'ANNULEE' && (
        <p className="error">Convention annulée{d.cancelReason ? ` : ${d.cancelReason}` : ''}.</p>
      )}
      <Def
        items={[
          ['Période', `Du ${civil(s.startDate)} au ${civil(s.endDate)}`],
          ['Sujet', s.subject ?? '—'],
          [
            'Gratification',
            d.hasStipend
              ? `${money(d.monthlyStipend)} par mois`
              : d.summary.status === 'BROUILLON' && !d.summary.submittedAt
                ? 'Non renseignée'
                : 'Aucune',
          ],
          ['Soumise le', dateOf(s.submittedAt)],
          ['Validée le', dateOf(s.validatedAt)],
          ['Signée le', dateOf(s.signedAt)],
        ]}
      />
      {d.missions && (
        <>
          <h3 style={{ marginTop: '1rem' }}>Missions</h3>
          <p className="prose">{d.missions}</p>
        </>
      )}
    </article>
  );
}

/** Intitulé de l’action attendue, repris dans les accès directs en tête du dossier. */
function nextActionTitle(d: AgreementDetail): string | undefined {
  const status = d.summary.status;
  if (has(d, 'MANAGER') && ['BROUILLON', 'REFUSEE'].includes(status)) return 'Compléter la convention';
  if (has(d, 'COORDINATOR') && status === 'A_VALIDER') return 'Valider la convention';
  if (has(d, 'MANAGER', 'STUDENT', 'COORDINATOR') && status === 'VALIDEE') return 'Déposer la convention signée';
  return undefined;
}

/** Action attendue de l’utilisateur courant, avec sa conséquence (DESIGN.md « Résumé de décision »). */
function NextAction({ d, reload }: { d: AgreementDetail; reload: () => void }) {
  const s = d.summary;
  const submit = useSubmit();
  const announce = useAnnounce();
  const [reason, setReason] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [cancelOpen, setCancelOpen] = useState(false);
  const done = (m: string) => () => {
    announce(m);
    setReason('');
    setFile(null);
    setCancelOpen(false);
    reload();
  };

  if (has(d, 'MANAGER') && ['BROUILLON', 'REFUSEE'].includes(s.status)) {
    const needed: [string, string, boolean][] = [
      ['tutorId', 'Tuteur en entreprise', Boolean(s.tutorId)],
      ['subject', 'Sujet', Boolean(s.subject)],
      ['missions', 'Missions', Boolean(d.missions)],
    ];
    const ready = needed.every(([, , filled]) => filled);
    return (
      <article className="panel focus">
        <h2 id="action" tabIndex={-1}>
          Compléter la convention
        </h2>
        <p className="deadline">Avant le début du stage, le {civil(s.startDate)}</p>
        <p id="agr-prerequis">
          {ready
            ? 'Les informations enregistrées sont complètes : soumettez la convention à la coordination.'
            : 'Renseignez puis enregistrez les informations manquantes avant de soumettre.'}
        </p>
        <ul className="checklist" aria-label="Informations nécessaires">
          {needed.map(([field, label, filled]) => (
            <li key={field}>
              {filled ? (
                <>
                  <Check size={18} aria-hidden /> {label} · renseigné
                </>
              ) : (
                <>
                  <CircleAlert size={18} aria-hidden />{' '}
                  <JumpLink className="pill" to={`complete-${field}`}>
                    {label} · à renseigner
                  </JumpLink>
                </>
              )}
            </li>
          ))}
        </ul>
        <ErrorSummary error={submit.error} form="agr-submit" />
        <button
          type="button"
          className="action"
          disabled={!ready || submit.pending}
          aria-describedby="agr-prerequis"
          onClick={() =>
            void submit.run(() => api.post(`/agreements/${s.id}/submit`), done('Convention soumise à la coordination.'))
          }
        >
          Soumettre à la coordination
        </button>
      </article>
    );
  }
  if (has(d, 'COORDINATOR') && s.status === 'A_VALIDER') {
    return (
      <article className="panel focus">
        <h2 id="action" tabIndex={-1}>
          Valider la convention
        </h2>
        <p className="deadline">Avant le début du stage, le {civil(s.startDate)}</p>
        <p>
          La validation attribue le numéro et génère le PDF. Un refus renvoie la convention à l’entreprise avec votre
          motif.
        </p>
        <ErrorSummary error={submit.error} form="agr-decision" labels={{ reason: 'Motif' }} />
        <Field form="agr-decision" name="reason" label="Motif en cas de refus" error={submit.error}>
          {(p) => <textarea {...p} value={reason} onChange={(e) => setReason(e.target.value)} maxLength={1000} />}
        </Field>
        <div className="actions">
          <button
            type="button"
            className="action"
            disabled={submit.pending}
            onClick={() =>
              void submit.run(
                () => api.post(`/agreements/${s.id}/decision`, { approve: true }),
                done('Convention validée et PDF généré.'),
              )
            }
          >
            Valider
          </button>
          <button
            type="button"
            className="action secondary"
            disabled={submit.pending}
            onClick={() =>
              void submit.run(
                () => api.post(`/agreements/${s.id}/decision`, { approve: false, reason }),
                done('Convention refusée.'),
              )
            }
          >
            Refuser
          </button>
        </div>
      </article>
    );
  }
  if (has(d, 'MANAGER', 'STUDENT', 'COORDINATOR') && s.status === 'VALIDEE') {
    return (
      <article className="panel focus">
        <h2 id="action" tabIndex={-1}>
          Déposer la convention signée
        </h2>
        <p className="deadline">Avant le {civil(s.startDate)}</p>
        <p>Téléchargez la convention générée, faites-la signer par les trois parties puis déposez le PDF signé.</p>
        <p className="actions">
          <DocLink id={d.generatedDocumentId}>Convention générée</DocLink>
        </p>
        {!s.supervisorId && (
          <p className="warning">
            {has(d, 'COORDINATOR') ? (
              <>
                Affectez d’abord un encadrant.{' '}
                <JumpLink className="pill" to="encadrement">
                  Ouvrir l’encadrement
                </JumpLink>
              </>
            ) : (
              'La coordination doit d’abord affecter un encadrant. Le dépôt sera refusé avant cette affectation.'
            )}
          </p>
        )}
        <ErrorSummary error={submit.error} form="sign" />
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!file) return;
            const f = new FormData();
            f.set('file', file);
            void submit.run(() => api.upload(`/agreements/${s.id}/sign`, f), done('Convention signée enregistrée.'));
          }}
        >
          <FileField
            form="sign"
            name="file"
            label="Convention signée"
            error={submit.error}
            file={file}
            onChange={setFile}
            required
          />
          <button className="action" type="submit" disabled={!file || submit.pending}>
            {submit.pending ? 'Envoi…' : 'Déposer le PDF signé'}
          </button>
        </form>
      </article>
    );
  }
  if (has(d, 'COORDINATOR') && !['ANNULEE', 'SIGNEE'].includes(s.status)) {
    return (
      <article className="panel">
        <h2 className="small">Annulation</h2>
        <p className="muted">À utiliser si le stage n’aura pas lieu.</p>
        <button type="button" className="action secondary" onClick={() => setCancelOpen(true)}>
          Annuler la convention
        </button>
        <ConfirmDialog
          open={cancelOpen}
          title="Annuler la convention"
          confirmLabel="Annuler la convention"
          danger
          pending={submit.pending}
          error={submit.error}
          onClose={() => {
            setCancelOpen(false);
            submit.clear();
          }}
          onConfirm={() =>
            void submit.run(
              () => api.post(`/agreements/${s.id}/cancel`, { approve: false, reason }),
              done('Convention annulée.'),
            )
          }
        >
          <p>
            La convention de {s.studentName} sera annulée et la place libérée. Cette action est définitive et notifiée
            aux parties.
          </p>
          <Field form="cancel" name="reason" label="Motif" error={submit.error}>
            {(p) => <textarea {...p} value={reason} onChange={(e) => setReason(e.target.value)} />}
          </Field>
        </ConfirmDialog>
      </article>
    );
  }
  return null;
}

function CompleteForm({ d, reload }: { d: AgreementDetail; reload: () => void }) {
  const s = d.summary;
  const members = useLoad(() => api.get<MemberRow[]>('/company/members'), []);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [v, setV] = useState({
    tutorId: s.tutorId ? String(s.tutorId) : '',
    subject: s.subject ?? '',
    missions: d.missions ?? '',
    hasStipend: d.hasStipend,
    monthlyStipend: d.monthlyStipend ? String(d.monthlyStipend) : '',
  });
  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(
      () =>
        api.put(`/agreements/${s.id}`, {
          tutorId: v.tutorId ? Number(v.tutorId) : null,
          subject: v.subject,
          missions: v.missions,
          hasStipend: v.hasStipend,
          monthlyStipend: v.hasStipend && v.monthlyStipend ? Number(v.monthlyStipend.replace(',', '.')) : null,
        }),
      () => {
        announce('Convention enregistrée.');
        reload();
      },
    );
  };
  return (
    <form className="panel" onSubmit={onSubmit} noValidate>
      <h2>Informations de la convention</h2>
      <ErrorSummary
        error={submit.error}
        form="complete"
        labels={{ tutorId: 'Tuteur', subject: 'Sujet', missions: 'Missions', monthlyStipend: 'Montant' }}
      />
      <OptionsError state={members} what="liste des tuteurs" />
      <div className="fields">
        <Field
          form="complete"
          name="tutorId"
          label="Tuteur en entreprise"
          error={submit.error}
          hint="Ajoutez un tuteur depuis l’onglet Tuteurs s’il n’apparaît pas."
        >
          {(p) => (
            <select {...p} value={v.tutorId} onChange={(e) => setV({ ...v, tutorId: e.target.value })}>
              <option value="">Choisir…</option>
              {members.data
                ?.filter((m) => m.active)
                .map((m) => (
                  <option key={m.id} value={m.id}>
                    {m.fullName}
                    {m.jobTitle ? ` · ${m.jobTitle}` : ''}
                  </option>
                ))}
            </select>
          )}
        </Field>
        <Field form="complete" name="subject" label="Sujet" error={submit.error}>
          {(p) => (
            <input {...p} maxLength={300} value={v.subject} onChange={(e) => setV({ ...v, subject: e.target.value })} />
          )}
        </Field>
        <Field form="complete" name="missions" label="Missions" error={submit.error} className="wide">
          {(p) => (
            <textarea
              {...p}
              maxLength={8000}
              value={v.missions}
              onChange={(e) => setV({ ...v, missions: e.target.value })}
            />
          )}
        </Field>
        <label className="check wide">
          <input
            type="checkbox"
            checked={v.hasStipend}
            onChange={(e) => setV({ ...v, hasStipend: e.target.checked })}
          />
          Stage gratifié
        </label>
        {v.hasStipend && (
          <Field form="complete" name="monthlyStipend" label="Montant mensuel (MAD)" error={submit.error}>
            {(p) => (
              <input
                {...p}
                inputMode="decimal"
                value={v.monthlyStipend}
                onChange={(e) => setV({ ...v, monthlyStipend: e.target.value })}
              />
            )}
          </Field>
        )}
      </div>
      <button className="action" type="submit" disabled={submit.pending}>
        {submit.pending ? 'Enregistrement…' : 'Enregistrer'}
      </button>
    </form>
  );
}

function SupervisionForm({ d, reload }: { d: AgreementDetail; reload: () => void }) {
  const teachers = useLoad(() => api.get<TeacherLoad[]>('/coordination/teachers'), []);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [teacherId, setTeacherId] = useState(d.summary.supervisorId ? String(d.summary.supervisorId) : '');
  return (
    <form
      style={{ marginTop: '1rem' }}
      onSubmit={(e) => {
        e.preventDefault();
        void submit.run(
          () => api.put(`/internships/${d.summary.id}/supervision`, { teacherId: Number(teacherId) }),
          () => {
            announce('Encadrant affecté.');
            reload();
          },
        );
      }}
    >
      <ErrorSummary error={submit.error} form="sup" />
      <OptionsError state={teachers} what="liste des enseignants" />
      <Field
        form="sup"
        name="teacherId"
        label={d.summary.supervisorId ? 'Changer d’encadrant' : 'Affecter un encadrant'}
        error={submit.error}
        hint="Charge actuelle / plafond (RG32)."
      >
        {(p) => (
          <select {...p} value={teacherId} onChange={(e) => setTeacherId(e.target.value)}>
            <option value="">Choisir…</option>
            {teachers.data
              ?.filter((t) => t.active)
              .map((t) => (
                <option
                  key={t.id}
                  value={t.id}
                  disabled={t.supervised >= t.maxSupervised && t.id !== d.summary.supervisorId}
                >
                  {t.fullName} · {t.supervised}/{t.maxSupervised}
                </option>
              ))}
          </select>
        )}
      </Field>
      <div className="actions">
        <button className="action secondary" type="submit" disabled={!teacherId || submit.pending}>
          Affecter
        </button>
      </div>
      {d.supervisions.length > 1 && (
        <details>
          <summary>Historique ({d.supervisions.length})</summary>
          <ul>
            {d.supervisions.map((h) => (
              <li key={h.teacherId + h.assignedAt}>
                {h.teacherName} · depuis le {dateOf(h.assignedAt)}
                {h.endedAt ? ` jusqu’au ${dateOf(h.endedAt)}` : ''}
              </li>
            ))}
          </ul>
        </details>
      )}
    </form>
  );
}

function ReportsPanel({ d, reload, readOnly }: { d: AgreementDetail; reload: () => void; readOnly: boolean }) {
  const s = d.summary;
  const submit = useSubmit();
  const announce = useAnnounce();
  const [title, setTitle] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [finalFile, setFinalFile] = useState<File | null>(null);
  // Le serveur renvoie les rapports du plus récent au plus ancien.
  const progress = d.reports.filter((r) => r.kind !== 'FINAL');
  const final = d.reports.find((r) => r.kind === 'FINAL');
  const canComment = !readOnly && has(d, 'SUPERVISOR', 'TUTOR');
  const isStudent = !readOnly && has(d, 'STUDENT');

  return (
    <article className="panel">
      <h2 id="rapports" tabIndex={-1}>
        Rapports et commentaires
      </h2>
      {canComment && progress[0] && (
        <p>
          Dernier dépôt : <strong>{progress[0].title}</strong>, le {dateTime(progress[0].submittedAt)}.{' '}
          <JumpLink className="pill" to={`comment-${progress[0].id}`}>
            Commenter ce dépôt
          </JumpLink>
        </p>
      )}
      {progress.length === 0 && <Empty>Aucun rapport d’avancement déposé.</Empty>}
      {progress.map((r, i) => (
        <div className="item" key={r.id}>
          <div className="item-head">
            <h3 id={`rapport-${r.id}`}>
              <DocLink id={r.documentId} inline>
                {r.title}
              </DocLink>
            </h3>
            <span className="muted">{dateTime(r.submittedAt)}</span>
          </div>
          {r.comments.map((c) => (
            <p key={c.id}>
              <strong>{c.authorName}</strong> ({AUTHOR_ROLES[c.authorRole] ?? c.authorRole}, {dateTime(c.createdAt)}) :{' '}
              <span className="prose">{c.body}</span>
            </p>
          ))}
          {canComment &&
            (i === 0 ? (
              <CommentForm agreementId={s.id} reportId={r.id} reload={reload} />
            ) : (
              <details>
                <summary>
                  Commenter<span className="visually-hidden"> {r.title}</span>
                </summary>
                <CommentForm agreementId={s.id} reportId={r.id} reload={reload} />
              </details>
            ))}
        </div>
      ))}
      {isStudent && (
        <form
          className="item"
          onSubmit={(e) => {
            e.preventDefault();
            if (!file) return;
            const f = new FormData();
            f.set('title', title);
            f.set('file', file);
            void submit.run(
              () => api.upload(`/internships/${s.id}/reports`, f),
              () => {
                announce('Rapport déposé.');
                setTitle('');
                setFile(null);
                reload();
              },
            );
          }}
        >
          <h3>Déposer un rapport d’avancement</h3>
          <ErrorSummary error={submit.error} form="report" labels={{ title: 'Titre', file: 'Fichier' }} />
          <div className="fields">
            <Field form="report" name="title" label="Titre" error={submit.error}>
              {(p) => <input {...p} maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} />}
            </Field>
            <FileField
              form="report"
              name="file"
              label="Rapport"
              template="progress"
              error={submit.error}
              file={file}
              onChange={setFile}
              required
            />
          </div>
          <button className="action secondary" type="submit" disabled={!file || !title.trim() || submit.pending}>
            Déposer
          </button>
        </form>
      )}
      <div className="item">
        <h3>Rapport final</h3>
        {final ? (
          <p className="actions" style={{ marginTop: '.4rem' }}>
            <DocLink id={final.documentId}>{final.title || 'Rapport final'}</DocLink>
            <span className="muted">Déposé le {dateTime(final.submittedAt)}</span>
          </p>
        ) : (
          <p className="muted">Pas encore déposé.</p>
        )}
        {isStudent && !s.defenseStatus?.startsWith('PLAN') && s.defenseStatus !== 'PV_VALIDE' && (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!finalFile) return;
              const f = new FormData();
              f.set('file', finalFile);
              void submit.run(
                () => api.upload(`/internships/${s.id}/final-report`, f),
                () => {
                  announce('Rapport final déposé.');
                  setFinalFile(null);
                  reload();
                },
              );
            }}
          >
            <FileField
              form="final"
              name="file"
              label={final ? 'Remplacer le rapport final' : 'Déposer le rapport final'}
              template="report"
              error={submit.error}
              file={finalFile}
              onChange={setFinalFile}
              hint="PDF, taille limitée par le paramètre de l’année (20 Mo par défaut). Remplacement possible tant que la soutenance n’est pas planifiée."
            />
            <div className="actions">
              <button className="action secondary" type="submit" disabled={!finalFile || submit.pending}>
                Envoyer
              </button>
            </div>
          </form>
        )}
      </div>
    </article>
  );
}

function CommentForm({ agreementId, reportId, reload }: { agreementId: number; reportId: number; reload: () => void }) {
  const submit = useSubmit();
  const [body, setBody] = useState('');
  const id = `comment-${reportId}`;
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        void submit.run(
          () => api.post(`/internships/${agreementId}/reports/${reportId}/comments`, { body }),
          () => {
            setBody('');
            reload();
          },
        );
      }}
    >
      {submit.error && (
        <p className="error" role="alert">
          {submit.error.message}
        </p>
      )}
      <div className="field">
        <label htmlFor={id}>Commenter ce rapport</label>
        <textarea
          id={id}
          aria-describedby={`rapport-${reportId}`}
          maxLength={4000}
          value={body}
          onChange={(e) => setBody(e.target.value)}
        />
      </div>
      <div className="actions">
        <button className="action secondary small" type="submit" disabled={!body.trim() || submit.pending}>
          Publier le commentaire
        </button>
      </div>
    </form>
  );
}

function EvaluationPanel({ d, reload, readOnly }: { d: AgreementDetail; reload: () => void; readOnly: boolean }) {
  const submit = useSubmit();
  const announce = useAnnounce();
  const [scores, setScores] = useState<Record<number, string>>({});
  const [comment, setComment] = useState('');
  const e = d.evaluation;
  if (e) {
    return (
      <article className="panel">
        <h2 id="evaluation" tabIndex={-1}>
          Évaluation du tuteur
        </h2>
        <p>
          Moyenne <strong>{grade(e.average)} / 20</strong> · le {dateOf(e.submittedAt)}
        </p>
        {d.tutorResult && (
          <p className="notice" role="note">
            Résultat du stage (hors PFE, RG41) : note finale <strong>{grade(d.tutorResult.finalGrade)} / 20</strong>
            {' · '}
            {MENTIONS[d.tutorResult.mention] ?? d.tutorResult.mention}
            {' · '}
            {d.tutorResult.admitted ? 'Admis' : 'Non admis'}
          </p>
        )}
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">Critère</th>
                <th scope="col" className="num">
                  Note
                </th>
              </tr>
            </thead>
            <tbody>
              {e.criteria.map((c) => (
                <tr key={c.id}>
                  <td>{c.label}</td>
                  <td className="num">{grade(c.score)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {e.comment && <p className="prose">{e.comment}</p>}
      </article>
    );
  }
  if (readOnly || !has(d, 'TUTOR')) return null;
  return (
    <form
      className="panel"
      noValidate
      onSubmit={(ev) => {
        ev.preventDefault();
        const payload = Object.fromEntries(
          d.grid.map((c) => [c.id, scores[c.id] ? Number(scores[c.id].replace(',', '.')) : null]),
        );
        void submit.run(
          () => api.post(`/internships/${d.summary.id}/evaluation`, { scores: payload, comment }),
          () => {
            announce('Évaluation enregistrée.');
            reload();
          },
        );
      }}
    >
      <h2 id="evaluation" tabIndex={-1}>
        Évaluer le stagiaire
      </h2>
      <p className="muted">
        Possible après la fin du stage ({civil(d.summary.endDate)}). Une seule évaluation, notes de 0 à 20.
      </p>
      <ErrorSummary error={submit.error} form="eval" />
      <div className="fields">
        {d.grid.map((c) => (
          <Field key={c.id} form="eval" name={`scores[${c.id}]`} label={c.label} error={submit.error}>
            {(p) => (
              <input
                {...p}
                className="grade-input"
                inputMode="decimal"
                required
                value={scores[c.id] ?? ''}
                onChange={(e2) => setScores({ ...scores, [c.id]: e2.target.value })}
              />
            )}
          </Field>
        ))}
        <Field form="eval" name="comment" label="Appréciation" error={submit.error} className="wide">
          {(p) => <textarea {...p} maxLength={2000} value={comment} onChange={(e2) => setComment(e2.target.value)} />}
        </Field>
      </div>
      <button className="action" type="submit" disabled={submit.pending}>
        Enregistrer l’évaluation
      </button>
    </form>
  );
}

function AmendmentsPanel({ d, reload, readOnly }: { d: AgreementDetail; reload: () => void; readOnly: boolean }) {
  const s = d.summary;
  const submit = useSubmit();
  const announce = useAnnounce();
  const [v, setV] = useState({ reason: '', newEndDate: '', newSubject: '', newStipend: '' });
  const [decisionReason, setDecisionReason] = useState('');
  const pending = d.amendments.some((a) => a.status === 'DEMANDE');
  return (
    <article className="panel">
      <h2 id="avenants" tabIndex={-1}>
        Avenants
      </h2>
      {d.amendments.length === 0 && (
        <Empty>Aucun avenant. Une convention signée ne se modifie que par avenant motivé (RG29).</Empty>
      )}
      {d.amendments.map((a) => (
        <div className="item" key={a.id}>
          <div className="item-head">
            <h3>Avenant {a.version}</h3>
            <Badge kind="AMD" value={a.status} />
          </div>
          <p>{a.reason}</p>
          <p>
            {[
              a.newEndDate && `Nouvelle fin : ${civil(a.newEndDate)}`,
              a.newSubject && `Nouveau sujet : ${a.newSubject}`,
              a.newStipend && `Gratification : ${money(a.newStipend)}`,
            ]
              .filter(Boolean)
              .join(' · ')}
          </p>
          {a.decisionReason && <p>Décision : {a.decisionReason}</p>}
          {!readOnly && a.status === 'DEMANDE' && has(d, 'COORDINATOR') && (
            <div>
              {submit.error && (
                <p className="error" role="alert">
                  {submit.error.message}
                </p>
              )}
              <div className="field">
                <label htmlFor={`amd-${a.id}`}>Motif de décision</label>
                <input id={`amd-${a.id}`} value={decisionReason} onChange={(e) => setDecisionReason(e.target.value)} />
              </div>
              <div className="actions">
                <button
                  type="button"
                  className="action small"
                  disabled={submit.pending}
                  onClick={() =>
                    void submit.run(
                      () =>
                        api.post(`/agreements/${s.id}/amendments/${a.id}/decision`, {
                          approve: true,
                          reason: decisionReason,
                        }),
                      () => {
                        announce('Avenant approuvé.');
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
                        api.post(`/agreements/${s.id}/amendments/${a.id}/decision`, {
                          approve: false,
                          reason: decisionReason,
                        }),
                      () => {
                        announce('Avenant refusé.');
                        reload();
                      },
                    )
                  }
                >
                  Refuser
                </button>
              </div>
            </div>
          )}
        </div>
      ))}
      {!readOnly && s.status === 'SIGNEE' && has(d, 'MANAGER', 'COORDINATOR') && !pending && (
        <form
          className="item"
          noValidate
          onSubmit={(e) => {
            e.preventDefault();
            void submit.run(
              () =>
                api.post(`/agreements/${s.id}/amendments`, {
                  reason: v.reason,
                  newEndDate: v.newEndDate || null,
                  newSubject: v.newSubject || null,
                  newStipend: v.newStipend ? Number(v.newStipend.replace(',', '.')) : null,
                }),
              () => {
                announce('Avenant demandé.');
                setV({ reason: '', newEndDate: '', newSubject: '', newStipend: '' });
                reload();
              },
            );
          }}
        >
          <h3>Demander un avenant</h3>
          <ErrorSummary error={submit.error} form="amd" />
          <div className="fields">
            <Field form="amd" name="reason" label="Motif" error={submit.error} className="wide">
              {(p) => (
                <textarea
                  {...p}
                  maxLength={1000}
                  value={v.reason}
                  onChange={(e) => setV({ ...v, reason: e.target.value })}
                />
              )}
            </Field>
            <Field form="amd" name="newEndDate" label="Nouvelle date de fin" error={submit.error}>
              {(p) => (
                <input
                  {...p}
                  type="date"
                  value={v.newEndDate}
                  onChange={(e) => setV({ ...v, newEndDate: e.target.value })}
                />
              )}
            </Field>
            <Field form="amd" name="newStipend" label="Nouvelle gratification (MAD)" error={submit.error}>
              {(p) => (
                <input
                  {...p}
                  inputMode="decimal"
                  value={v.newStipend}
                  onChange={(e) => setV({ ...v, newStipend: e.target.value })}
                />
              )}
            </Field>
            <Field form="amd" name="newSubject" label="Nouveau sujet" error={submit.error} className="wide">
              {(p) => (
                <input
                  {...p}
                  maxLength={300}
                  value={v.newSubject}
                  onChange={(e) => setV({ ...v, newSubject: e.target.value })}
                />
              )}
            </Field>
          </div>
          <button className="action secondary" type="submit" disabled={!v.reason.trim() || submit.pending}>
            Envoyer la demande
          </button>
        </form>
      )}
    </article>
  );
}
