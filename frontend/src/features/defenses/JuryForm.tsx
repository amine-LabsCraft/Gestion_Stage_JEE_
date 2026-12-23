import { type FormEvent, useState } from 'react';
import { useLocation, useNavigate, useParams } from 'react-router-dom';
import { api } from '../../api/client';
import type { DefenseDetail, DefenseRow, TeacherLoad } from '../../api/types';
import { DataState, ErrorSummary, PageIntro } from '../../components/ui';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { plural } from '../../lib/format';

function nextStep(count: number, president: boolean): string {
  if (count < 3) return `Choisissez encore ${plural(3 - count, 'enseignant', 'enseignants')}.`;
  if (count > 3) return `Retirez ${plural(count - 3, 'membre', 'membres')}.`;
  return president ? 'Le jury peut être enregistré.' : 'Désignez le président.';
}

/** Constitution ou modification du jury : l’encadrant en fait partie, le président est un autre membre (RG39). */
export function JuryEditor({
  supervisorId,
  initial,
  initialPresident,
  onSave,
  pending,
  error,
}: {
  supervisorId: number | null;
  initial: number[];
  initialPresident: number | null;
  pending: boolean;
  error: import('../../api/client').ApiError | null;
  onSave: (teacherIds: number[], presidentId: number) => void;
}) {
  const teachers = useLoad(() => api.get<TeacherLoad[]>('/coordination/teachers'), []);
  const [ids, setIds] = useState<number[]>(initial.length ? initial : supervisorId ? [supervisorId] : []);
  const [president, setPresident] = useState<number | null>(initialPresident);
  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (president) onSave(ids, president);
  };
  return (
    <DataState state={teachers}>
      {(list) => (
        <form onSubmit={onSubmit} noValidate aria-label="Composition du jury">
          <ErrorSummary error={error} form="jury" />
          <fieldset>
            <legend>Membres du jury (trois enseignants distincts)</legend>
            <div className="checks">
              {list
                .filter((t) => t.active)
                .map((t) => (
                  <label className="check" key={t.id}>
                    <input
                      type="checkbox"
                      checked={ids.includes(t.id)}
                      disabled={t.id === supervisorId}
                      onChange={(e) => {
                        setIds(e.target.checked ? [...ids, t.id] : ids.filter((x) => x !== t.id));
                        if (!e.target.checked && president === t.id) setPresident(null);
                      }}
                    />
                    {t.fullName}
                    {t.id === supervisorId ? ' · encadrant' : ''}{' '}
                    <span className="muted nowrap">({plural(t.juries, 'jury', 'jurys')})</span>
                  </label>
                ))}
            </div>
          </fieldset>
          <fieldset>
            <legend>Président</legend>
            <div className="checks">
              {ids
                .filter((x) => x !== supervisorId)
                .map((x) => (
                  <label className="check" key={x}>
                    <input type="radio" name="president" checked={president === x} onChange={() => setPresident(x)} />
                    {list.find((t) => t.id === x)?.fullName}
                  </label>
                ))}
              {ids.filter((x) => x !== supervisorId).length === 0 && (
                <p className="muted">Sélectionnez d’abord les autres membres.</p>
              )}
            </div>
          </fieldset>
          <div className="jury-summary" role="status">
            <p>
              <strong>{plural(ids.length, 'membre sélectionné', 'membres sélectionnés')} sur 3.</strong>{' '}
              {nextStep(ids.length, president != null)}
            </p>
            {ids.length > 0 && (
              <ul>
                {ids.map((x) => (
                  <li key={x}>
                    {list.find((t) => t.id === x)?.fullName} ·{' '}
                    {x === supervisorId ? 'encadrant' : x === president ? 'président' : 'membre'}
                  </li>
                ))}
              </ul>
            )}
          </div>
          <button className="action" type="submit" disabled={pending || !president || ids.length !== 3}>
            {pending ? 'Enregistrement…' : 'Enregistrer le jury'}
          </button>
        </form>
      )}
    </DataState>
  );
}

export function JuryCreatePage() {
  const { agreementId } = useParams();
  const navigate = useNavigate();
  const { search } = useLocation();
  const announce = useAnnounce();
  const submit = useSubmit();
  const state = useLoad(
    () =>
      api.get<DefenseRow[]>('/defenses').then((rows) => {
        const row = rows.find((r) => String(r.agreementId) === agreementId);
        if (!row) throw new Error('PFE introuvable');
        return row;
      }),
    [agreementId],
  );
  return (
    <DataState state={state}>
      {(r) => (
        <>
          <PageIntro
            title="Constituer le jury"
            back={{ to: '/coordination/soutenances' + search, label: 'Soutenances' }}
            scope={`${r.studentName} · ${r.reference}`}
            text={r.subject ?? undefined}
          />
          <article className="panel">
            {!r.supervisorId && <p className="warning">Affectez un encadrant avant de constituer le jury.</p>}
            <JuryEditor
              supervisorId={r.supervisorId}
              initial={[]}
              initialPresident={null}
              pending={submit.pending}
              error={submit.error}
              onSave={(teacherIds, presidentId) =>
                void submit.run(
                  () => api.post<DefenseDetail>('/defenses', { agreementId: r.agreementId, teacherIds, presidentId }),
                  (d) => {
                    announce('Jury constitué.');
                    navigate(`/soutenances/${d.id}${search}`);
                  },
                )
              }
            />
          </article>
        </>
      )}
    </DataState>
  );
}
