import { type ChangeEvent, type FormEvent, useRef, useState } from 'react';
import { Camera, ExternalLink, Trash2 } from 'lucide-react';
import { api } from '../../api/client';
import type { Profile } from '../../api/types';
import { Avatar } from '../../components/Avatar';
import { DataState, Def, DocLink, ErrorSummary, Field, FileField, PageIntro, SectionLinks } from '../../components/ui';
import { useLoad, useSubmit } from '../../lib/hooks';
import { ROLES } from '../../lib/labels';
import { squarePhoto } from '../../lib/photo';
import { SCHOOL } from '../../lib/school';
import { useAnnounce } from '../../session/announce';
import { useMe, useSession } from '../../session/session';

const LABELS = {
  fullName: 'Nom complet',
  phone: 'Téléphone',
  universityEmail: 'Adresse universitaire',
  cin: 'CIN',
  apogeeCode: 'Code Apogée',
  skills: 'Compétences',
  links: 'Liens',
  file: 'Photo',
};

export function ProfilePage() {
  const me = useMe();
  const student = me.role === 'ETUDIANT';
  const state = useLoad(() => api.get<Profile>('/me/profile'), []);
  const role = me.company && !me.company.manager ? 'Tuteur en entreprise' : ROLES[me.role ?? ''];
  return (
    <>
      <PageIntro
        title="Mon profil"
        scope={student ? 'Espace étudiant' : role}
        text={
          student
            ? 'Vos coordonnées, vos compétences et votre CV.'
            : 'Vos coordonnées personnelles et la sécurité de votre compte.'
        }
      />
      <SectionLinks
        label="Rubriques du profil"
        items={[
          ['coordonnees', 'Coordonnées'],
          ...(student ? ([['cv', 'CV']] as [string, string][]) : []),
          ['security-heading', 'Sécurité'],
        ]}
      />
      <DataState state={state}>
        {(profile) => (
          <div className="split">
            <Details profile={profile} student={student} />
            <div className="stack">
              <article className="panel">
                <h2>{student ? 'Scolarité' : 'Compte'}</h2>
                <Def
                  items={
                    me.student
                      ? [
                          ['Numéro d’étudiant', me.student.studentNumber],
                          ['Filière', me.student.programLabel],
                          ['Niveau', `${me.student.level}e année${me.student.finalYear ? ' · dernière année' : ''}`],
                          ['E-mail de connexion', me.email],
                        ]
                      : [
                          ['Rôle', role],
                          ...(me.company ? ([['Entreprise', me.company.name]] as [string, string][]) : []),
                          ...(me.programs.length > 0
                            ? ([['Filières', me.programs.map((p) => p.label).join(', ')]] as [string, string][])
                            : []),
                          ['E-mail de connexion', me.email],
                        ]
                  }
                />
                {student && (
                  <div className="actions">
                    <a className="action secondary" href={SCHOOL.ent} target="_blank" rel="noopener noreferrer">
                      Accéder à l’ENT
                      <ExternalLink size={17} aria-hidden />
                      <span className="visually-hidden"> (nouvel onglet)</span>
                    </a>
                  </div>
                )}
              </article>
              {student && <Resume />}
            </div>
          </div>
        )}
      </DataState>
    </>
  );
}

function Photo() {
  const me = useMe();
  const { refresh } = useSession();
  const announce = useAnnounce();
  const submit = useSubmit();
  const input = useRef<HTMLInputElement>(null);
  const present = me.photoVersion != null;
  const send = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    void submit.run(
      async () => {
        const form = new FormData();
        form.set('file', await squarePhoto(file));
        return api.upload('/me/photo', form);
      },
      async () => {
        await refresh();
        announce('Photo enregistrée.');
      },
    );
  };
  const remove = () =>
    void submit.run(
      () => api.del('/me/photo'),
      async () => {
        await refresh();
        announce('Photo supprimée.');
        input.current?.focus();
      },
    );
  return (
    <div className="portrait" role="group" aria-label="Photo de profil">
      <Avatar name={me.fullName} version={me.photoVersion} large />
      <div>
        <div className="actions">
          <label className="action secondary file-button" aria-disabled={submit.pending || undefined}>
            <Camera size={18} aria-hidden />
            {submit.pending ? 'Envoi…' : present ? 'Changer la photo' : 'Ajouter une photo'}
            <input
              ref={input}
              id="photo-file"
              className="visually-hidden"
              type="file"
              accept="image/jpeg,image/png"
              aria-describedby="photo-hint"
              disabled={submit.pending}
              onChange={send}
            />
          </label>
          {present && (
            <button type="button" className="action danger-ghost" disabled={submit.pending} onClick={remove}>
              <Trash2 size={17} aria-hidden />
              Supprimer
            </button>
          )}
        </div>
        <p className="hint" id="photo-hint">
          JPEG ou PNG, recadrée au carré. Visible par vous uniquement.
        </p>
      </div>
      {submit.error && <ErrorSummary error={submit.error} form="photo" labels={LABELS} />}
    </div>
  );
}

function Details({ profile, student }: { profile: Profile; student: boolean }) {
  const me = useMe();
  const { refresh } = useSession();
  const announce = useAnnounce();
  const save = useSubmit();
  const [v, setV] = useState({
    phone: profile.phone ?? '',
    universityEmail: profile.universityEmail ?? '',
    cin: profile.cin ?? '',
    ...(student && {
      fullName: me.fullName ?? '',
      apogeeCode: profile.apogeeCode ?? '',
      skills: me.student?.skills ?? '',
      links: me.student?.links ?? '',
    }),
  });
  const bind = (name: keyof typeof v) => ({
    value: v[name] ?? '',
    onChange: (e: { target: { value: string } }) => setV({ ...v, [name]: e.target.value }),
  });
  const field = { form: 'profile', error: save.error };
  const onSave = (e: FormEvent) => {
    e.preventDefault();
    void save.run(
      () => api.put<Profile>('/me/profile', v),
      async () => {
        await refresh();
        announce('Profil enregistré.');
      },
    );
  };
  return (
    <section className="panel" aria-labelledby="coordonnees">
      <h2 id="coordonnees" tabIndex={-1}>
        Coordonnées
      </h2>
      <Photo />
      <form onSubmit={onSave} noValidate>
        <ErrorSummary error={save.error} form="profile" labels={LABELS} />
        <div className="fields">
          {student ? (
            <Field {...field} name="fullName" label="Nom complet" className="wide">
              {(p) => <input {...p} {...bind('fullName')} autoComplete="name" maxLength={160} />}
            </Field>
          ) : (
            <div className="field wide readonly">
              <span className="field-label">Nom complet</span>
              <strong>{me.fullName}</strong>
              {me.role !== 'COORDINATEUR' && <span className="hint">Pour le corriger, contactez la coordination.</span>}
            </div>
          )}
          <Field {...field} name="phone" label="Téléphone" hint="Exemple : +212 6 00 00 00 00">
            {(p) => <input {...p} {...bind('phone')} type="tel" autoComplete="tel" maxLength={30} />}
          </Field>
          <Field {...field} name="universityEmail" label="Adresse universitaire" hint="Contact, pas connexion">
            {(p) => <input {...p} {...bind('universityEmail')} type="email" autoComplete="email" maxLength={190} />}
          </Field>
          <Field {...field} name="cin" label="CIN" hint="Visible par vous uniquement">
            {(p) => <input {...p} {...bind('cin')} autoComplete="off" autoCapitalize="characters" maxLength={10} />}
          </Field>
          {student && (
            <>
              <Field {...field} name="apogeeCode" label="Code Apogée" hint="6 à 10 chiffres">
                {(p) => <input {...p} {...bind('apogeeCode')} inputMode="numeric" autoComplete="off" maxLength={10} />}
              </Field>
              <Field {...field} name="skills" label="Compétences" hint="Séparées par des virgules" className="wide">
                {(p) => <textarea {...p} {...bind('skills')} maxLength={1000} />}
              </Field>
              <Field {...field} name="links" label="Liens (portfolio, dépôt)" className="wide">
                {(p) => <input {...p} {...bind('links')} maxLength={1000} />}
              </Field>
            </>
          )}
        </div>
        <div className="actions">
          <button className="action" type="submit" disabled={save.pending}>
            {save.pending ? 'Enregistrement…' : 'Enregistrer'}
          </button>
        </div>
      </form>
    </section>
  );
}

function Resume() {
  const me = useMe();
  const { refresh } = useSession();
  const announce = useAnnounce();
  const upload = useSubmit();
  const [cv, setCv] = useState<File | null>(null);
  const current = me.student?.cvDocumentId;
  const onUpload = (e: FormEvent) => {
    e.preventDefault();
    if (!cv) return;
    const f = new FormData();
    f.set('file', cv);
    void upload.run(
      () => api.upload('/me/cv', f),
      async () => {
        setCv(null);
        await refresh();
        announce('CV déposé.');
      },
    );
  };
  return (
    <form className="panel" onSubmit={onUpload} noValidate>
      <h2 id="cv" tabIndex={-1}>
        CV
      </h2>
      {current ? (
        <p>
          <DocLink id={current}>CV actuel</DocLink>
        </p>
      ) : (
        <p className="muted">Aucun CV déposé.</p>
      )}
      <ErrorSummary error={upload.error} form="cv" />
      <FileField
        form="cv"
        name="file"
        label={current ? 'Remplacer le CV' : 'Déposer un CV'}
        error={upload.error}
        file={cv}
        template="cv"
        onChange={setCv}
      />
      <div className="actions">
        <button className="action" type="submit" disabled={!cv || upload.pending}>
          {upload.pending ? 'Envoi…' : 'Déposer'}
        </button>
      </div>
    </form>
  );
}
