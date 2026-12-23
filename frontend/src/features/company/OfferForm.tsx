import { type FormEvent, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { api } from '../../api/client';
import type { IdResponse, OfferDetail, OfferInput, ProgramView } from '../../api/types';
import { DataState, ErrorSummary, Field, fieldError, PageIntro } from '../../components/ui';
import { OFFER_TYPES } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';

const LABELS: Record<string, string> = {
  title: 'Intitulé',
  description: 'Description',
  type: 'Type',
  durationMonths: 'Durée',
  startDate: 'Début',
  deadline: 'Date limite',
  city: 'Ville',
  location: 'Adresse',
  places: 'Places',
  programIds: 'Filières',
  skills: 'Compétences',
};

/** Création ou correction d’une offre (brouillon ou refusée). Les règles de durée et de dates sont contrôlées par le service (RG8, RG10). */
export function OfferFormPage() {
  const { id } = useParams();
  const editing = Boolean(id);
  const state = useLoad(
    () =>
      Promise.all([
        api.get<ProgramView[]>('/registration/programs'),
        editing ? api.get<OfferDetail>(`/company/offers/${id}`) : Promise.resolve(null),
      ]),
    [id],
  );
  return (
    <>
      <PageIntro
        title={editing ? 'Corriger l’offre' : 'Nouvelle offre'}
        back={{ to: editing ? `/entreprise/offres/${id}` : '/entreprise/offres', label: editing ? 'Offre' : 'Offres' }}
        scope="Espace entreprise"
        text="L’offre est enregistrée en brouillon puis soumise à la coordination de chaque filière ciblée."
      />
      <DataState state={state}>{([programs, offer]) => <OfferFormBody programs={programs} offer={offer} />}</DataState>
    </>
  );
}

function OfferFormBody({ programs, offer }: { programs: ProgramView[]; offer: OfferDetail | null }) {
  const navigate = useNavigate();
  const announce = useAnnounce();
  const submit = useSubmit();
  const [v, setV] = useState({
    title: offer?.title ?? '',
    description: offer?.description ?? '',
    additionalInfo: offer?.additionalInfo ?? '',
    type: offer?.type ?? 'PFE',
    durationMonths: String(offer?.durationMonths ?? 4),
    startDate: offer?.startDate ?? '',
    deadline: offer?.deadline ?? '',
    city: offer?.city ?? '',
    location: offer?.location ?? '',
    places: String(offer?.places ?? 1),
    skills: offer?.skills.join(', ') ?? '',
  });
  const [programIds, setProgramIds] = useState<number[]>(offer?.programIds ?? []);
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    const body: OfferInput = {
      ...v,
      additionalInfo: v.additionalInfo || null,
      durationMonths: Number(v.durationMonths),
      places: Number(v.places),
      programIds,
      skills: v.skills
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean),
    };
    void submit.run(
      () =>
        offer
          ? api.put<OfferDetail>(`/company/offers/${offer.id}`, body).then((o) => o.id)
          : api.post<IdResponse>('/company/offers', body).then((r) => r.id),
      (newId) => {
        announce('Offre enregistrée en brouillon.');
        navigate(`/entreprise/offres/${newId}`);
      },
    );
  };

  const programsError = fieldError(submit.error, 'programIds');
  return (
    <form className="panel" onSubmit={onSubmit} noValidate>
      {offer?.refusalReason && (
        <p className="error">
          <strong>Correction demandée par la coordination :</strong> {offer.refusalReason}
        </p>
      )}
      <ErrorSummary error={submit.error} form="offer" labels={LABELS} />
      <fieldset>
        <legend>Le stage</legend>
        <div className="fields">
          <Field form="offer" name="title" label="Intitulé" error={submit.error} className="wide">
            {(p) => <input {...p} maxLength={200} value={v.title} onChange={set('title')} />}
          </Field>
          <Field form="offer" name="type" label="Type" error={submit.error}>
            {(p) => (
              <select {...p} value={v.type} onChange={set('type')}>
                {Object.entries(OFFER_TYPES).map(([k, l]) => (
                  <option key={k} value={k}>
                    {l}
                  </option>
                ))}
              </select>
            )}
          </Field>
          <Field form="offer" name="skills" label="Compétences" hint="Séparées par des virgules." error={submit.error}>
            {(p) => <input {...p} value={v.skills} onChange={set('skills')} />}
          </Field>
          <Field form="offer" name="description" label="Description" error={submit.error} className="wide">
            {(p) => <textarea {...p} rows={6} value={v.description} onChange={set('description')} />}
          </Field>
          <Field
            form="offer"
            name="additionalInfo"
            label="Informations complémentaires (facultatif)"
            error={submit.error}
            className="wide"
          >
            {(p) => <textarea {...p} value={v.additionalInfo} onChange={set('additionalInfo')} />}
          </Field>
        </div>
      </fieldset>
      <fieldset>
        <legend>Dates et durée</legend>
        <div className="fields">
          <Field form="offer" name="startDate" label="Date de début" error={submit.error}>
            {(p) => <input {...p} type="date" value={v.startDate} onChange={set('startDate')} />}
          </Field>
          <Field
            form="offer"
            name="durationMonths"
            label="Durée (mois)"
            error={submit.error}
            hint="Initiation 1 à 2 mois, été 1 à 3, PFE 4 à 6."
          >
            {(p) => (
              <input {...p} type="number" min={1} max={6} value={v.durationMonths} onChange={set('durationMonths')} />
            )}
          </Field>
          <Field
            form="offer"
            name="deadline"
            label="Date limite de candidature"
            error={submit.error}
            hint="Antérieure à la date de début."
          >
            {(p) => <input {...p} type="date" value={v.deadline} onChange={set('deadline')} />}
          </Field>
        </div>
      </fieldset>
      <fieldset>
        <legend>Lieu et places</legend>
        <div className="fields">
          <Field form="offer" name="city" label="Ville" error={submit.error}>
            {(p) => <input {...p} value={v.city} onChange={set('city')} />}
          </Field>
          <Field form="offer" name="location" label="Adresse ou site" error={submit.error}>
            {(p) => <input {...p} value={v.location} onChange={set('location')} />}
          </Field>
          <Field form="offer" name="places" label="Nombre de places" error={submit.error}>
            {(p) => <input {...p} type="number" min={1} value={v.places} onChange={set('places')} />}
          </Field>
        </div>
      </fieldset>
      <fieldset
        id="offer-programIds"
        tabIndex={-1}
        aria-describedby={`offer-programIds-hint${programsError ? ' offer-programIds-error' : ''}`}
      >
        <legend>Filières ciblées</legend>
        <p className="hint muted" id="offer-programIds-hint">
          Chaque filière cochée valide l’offre séparément (RG7).
        </p>
        {programsError && (
          <p className="field-error" id="offer-programIds-error">
            {programsError}
          </p>
        )}
        <div className="checks">
          {programs.map((pr) => (
            <label key={pr.id} className="check">
              <input
                type="checkbox"
                checked={programIds.includes(pr.id)}
                onChange={(e) =>
                  setProgramIds(e.target.checked ? [...programIds, pr.id] : programIds.filter((x) => x !== pr.id))
                }
              />
              {pr.label}
            </label>
          ))}
        </div>
      </fieldset>
      <button className="action" type="submit" disabled={submit.pending}>
        {submit.pending ? 'Enregistrement…' : 'Enregistrer le brouillon'}
      </button>
      <p className="muted" style={{ marginTop: '.75rem' }}>
        L’enregistrement ne publie rien. Vous relirez l’offre avant de la soumettre à la coordination.
      </p>
    </form>
  );
}
