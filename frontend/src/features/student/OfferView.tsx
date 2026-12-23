import { type FormEvent, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { api } from '../../api/client';
import type { OfferDetail } from '../../api/types';
import { Badge, DataState, Def, ErrorSummary, Field, FileField, JumpLink, PageIntro, Tag } from '../../components/ui';
import { civil, plural } from '../../lib/format';
import { OFFER_TYPES } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { useMe } from '../../session/session';

export function OfferSummary({ o }: { o: OfferDetail }) {
  return (
    <article className="panel">
      <h2 id="description" tabIndex={-1}>
        Description
      </h2>
      <p className="prose">{o.description}</p>
      {o.additionalInfo && (
        <>
          <h3 style={{ marginTop: '1rem' }}>Informations complémentaires</h3>
          <p className="prose">{o.additionalInfo}</p>
        </>
      )}
      <Def
        items={[
          ['Type', OFFER_TYPES[o.type]],
          ['Entreprise', `${o.companyName} · ${o.sector}`],
          ['Lieu', `${o.city}${o.location ? ` · ${o.location}` : ''}`],
          ['Période', `Du ${civil(o.startDate)} au ${civil(o.endDate)} (${plural(o.durationMonths, 'mois', 'mois')})`],
          ['Date limite de candidature', civil(o.deadline)],
          ['Places', `${o.places} · ${plural(o.reserved, 'réservée', 'réservées')}`],
          ['Filières', o.programs.join(', ')],
          ['Compétences', o.skills.join(', ') || '—'],
        ]}
      />
    </article>
  );
}

export function OfferViewPage() {
  const { id } = useParams();
  const location = useLocation();
  const catalog = '/offres' + location.search;
  const me = useMe();
  const announce = useAnnounce();
  const state = useLoad(() => api.get<OfferDetail>(`/catalog/offers/${id}`), [id]);
  const submit = useSubmit();
  const [message, setMessage] = useState('');
  const [useProfileCv, setUseProfileCv] = useState(Boolean(me.student?.cvDocumentId));
  const [cv, setCv] = useState<File | null>(null);
  const [letter, setLetter] = useState<File | null>(null);

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    const form = new FormData();
    if (message.trim()) form.set('message', message.trim());
    form.set('useProfileCv', String(useProfileCv));
    if (!useProfileCv && cv) form.set('cv', cv);
    if (letter) form.set('letter', letter);
    void submit.run(
      () => api.upload(`/offers/${id}/applications`, form),
      () => {
        announce('Candidature envoyée. L’entreprise est notifiée.');
        state.reload();
      },
    );
  };

  return (
    <DataState state={state}>
      {(o) => (
        <>
          <PageIntro
            title={o.title}
            back={location.state?.back ?? { to: catalog, label: 'Offres de stage' }}
            scope={`${o.companyName} · ${o.city}`}
            actions={<Tag tone={o.type === 'PFE' ? 'ok' : 'inactive'}>{OFFER_TYPES[o.type]}</Tag>}
          />
          <div className="split offer-detail">
            <div>
              {!o.myApplicationId && o.eligibility?.eligible && !o.yearArchived && (
                <JumpLink className="action jump-to-apply" to="apply-title">
                  Candidater à cette offre
                </JumpLink>
              )}
              <OfferSummary o={o} />
            </div>
            <div className="stack">
              {o.myApplicationId ? (
                <article className="panel focus">
                  <h2>Candidature envoyée</h2>
                  <p>Suivez son état et la réponse de l’entreprise dans vos candidatures.</p>
                  <Link className="action" to="/etudiant/candidatures">
                    Suivre ma candidature
                  </Link>
                </article>
              ) : o.yearArchived ? (
                <p className="warning">Année archivée, consultation seule.</p>
              ) : o.eligibility && !o.eligibility.eligible ? (
                <article className="panel">
                  <h2>Candidature impossible</h2>
                  <p className="warning">{o.eligibility.reason}</p>
                  <Link className="action secondary" to={catalog}>
                    Revenir au catalogue
                  </Link>
                </article>
              ) : (
                <form className="panel" onSubmit={onSubmit} noValidate aria-labelledby="apply-title">
                  <h2 id="apply-title" tabIndex={-1}>
                    Candidater
                  </h2>
                  <p className="muted">
                    Avant le {civil(o.deadline)}. Pièces demandées : CV et lettre de motivation au format PDF.
                  </p>
                  <ErrorSummary
                    error={submit.error}
                    form="apply"
                    labels={{ cv: 'CV', letter: 'Lettre', message: 'Message' }}
                  />
                  {me.student?.cvDocumentId && (
                    <label className="check">
                      <input
                        type="checkbox"
                        checked={useProfileCv}
                        onChange={(e) => setUseProfileCv(e.target.checked)}
                      />
                      Utiliser le CV de mon profil
                    </label>
                  )}
                  {!useProfileCv && (
                    <FileField
                      form="apply"
                      name="cv"
                      label="CV"
                      template="cv"
                      error={submit.error}
                      file={cv}
                      onChange={setCv}
                      required
                    />
                  )}
                  <div style={{ height: '.7rem' }} />
                  <FileField
                    form="apply"
                    name="letter"
                    label="Lettre de motivation"
                    template="letter"
                    error={submit.error}
                    file={letter}
                    onChange={setLetter}
                    required
                  />
                  <div style={{ height: '.7rem' }} />
                  <Field form="apply" name="message" label="Message à l’entreprise (facultatif)" error={submit.error}>
                    {(p) => (
                      <textarea {...p} maxLength={2000} value={message} onChange={(e) => setMessage(e.target.value)} />
                    )}
                  </Field>
                  <div className="actions">
                    <button className="action" type="submit" disabled={submit.pending}>
                      {submit.pending ? 'Envoi…' : 'Envoyer ma candidature'}
                    </button>
                  </div>
                </form>
              )}
              <article className="panel">
                <h2 className="small">État de l’offre</h2>
                <Badge kind="OFFER" value={o.status} />
              </article>
            </div>
          </div>
        </>
      )}
    </DataState>
  );
}
