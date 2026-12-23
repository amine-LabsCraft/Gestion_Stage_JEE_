import { type FormEvent, useState } from 'react';
import { Link } from 'react-router-dom';
import { Access, PasswordInput } from './Access';
import { api } from '../../api/client';
import type { ProgramView } from '../../api/types';
import { ErrorSummary, Field, PageIntro } from '../../components/ui';
import { useLoad, useSubmit } from '../../lib/hooks';

import { Strength } from './Passwords';

function Done({ text }: { text: string }) {
  return (
    <Access>
      <PageIntro title="Compte créé" />
      <div className="notice" role="status">
        <p>{text}</p>
      </div>
      <Link className="action" to="/connexion">
        Se connecter
      </Link>
    </Access>
  );
}

export function RegisterStudentPage() {
  const programs = useLoad(() => api.get<ProgramView[]>('/registration/programs'), []);
  const submit = useSubmit();
  const [done, setDone] = useState(false);
  const [v, setV] = useState({ fullName: '', email: '', password: '', studentNumber: '', programCode: '', level: '1' });
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });
  const selected = programs.data?.find((p) => p.code === v.programCode);

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(
      () => api.post('/registration/students', { ...v, level: Number(v.level) }),
      () => setDone(true),
    );
  };
  if (done)
    return <Done text="Votre compte étudiant est actif. Connectez-vous pour consulter les offres de votre filière." />;

  return (
    <Access wide>
      <PageIntro
        title="Inscription étudiant"
        back={{ to: '/connexion', label: 'Connexion' }}
        text="Votre compte est actif dès l’inscription."
      />
      <form className="registration-form" onSubmit={onSubmit} noValidate>
        <ErrorSummary error={submit.error} form="reg" />
        <div className="fields">
          <Field form="reg" name="fullName" label="Nom complet" error={submit.error} className="wide">
            {(p) => <input {...p} autoComplete="name" value={v.fullName} onChange={set('fullName')} />}
          </Field>
          <Field form="reg" name="email" label="Adresse e-mail" error={submit.error} className="wide">
            {(p) => <input {...p} type="email" autoComplete="email" value={v.email} onChange={set('email')} />}
          </Field>
          <Field form="reg" name="password" label="Mot de passe" error={submit.error} className="wide">
            {(p) => (
              <>
                <PasswordInput {...p} autoComplete="new-password" value={v.password} onChange={set('password')} />
                <Strength value={v.password} />
              </>
            )}
          </Field>
          <Field form="reg" name="studentNumber" label="Numéro d’étudiant" error={submit.error}>
            {(p) => <input {...p} value={v.studentNumber} onChange={set('studentNumber')} />}
          </Field>
          <Field form="reg" name="level" label="Niveau" error={submit.error}>
            {(p) => (
              <select {...p} value={v.level} onChange={set('level')}>
                {Array.from({ length: selected?.yearsCount ?? 5 }, (_, i) => (
                  <option key={i} value={i + 1}>
                    {i === 0 ? '1re' : `${i + 1}e`} année
                  </option>
                ))}
              </select>
            )}
          </Field>
          <Field
            form="reg"
            name="programCode"
            label="Filière"
            hint="La filière et le niveau déterminent les offres que vous verrez."
            error={submit.error}
            className="wide"
          >
            {(p) => (
              <select
                {...p}
                value={v.programCode}
                disabled={programs.loading || !!programs.error}
                onChange={(event) => {
                  const programCode = event.target.value;
                  const years = programs.data?.find((p) => p.code === programCode)?.yearsCount ?? 5;
                  setV({ ...v, programCode, level: Number(v.level) > years ? '1' : v.level });
                }}
              >
                <option value="">Choisir…</option>
                {programs.data?.map((pr) => (
                  <option key={pr.code} value={pr.code}>
                    {pr.label}
                  </option>
                ))}
              </select>
            )}
          </Field>
          {programs.error && (
            <div className="error wide" role="alert">
              Chargement des filières impossible.{' '}
              <button type="button" className="action secondary small" onClick={programs.reload}>
                Réessayer
              </button>
            </div>
          )}
        </div>
        <button className="action" type="submit" disabled={submit.pending || programs.loading || !!programs.error}>
          {submit.pending ? 'Création…' : 'Créer mon compte'}
        </button>
      </form>
    </Access>
  );
}

export function RegisterCompanyPage() {
  const submit = useSubmit();
  const [done, setDone] = useState(false);
  const [v, setV] = useState({
    companyName: '',
    sector: '',
    city: '',
    managerName: '',
    jobTitle: '',
    email: '',
    password: '',
  });
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(
      () => api.post('/registration/companies', v),
      () => setDone(true),
    );
  };
  if (done)
    return (
      <Done text="Votre compte est créé. La coordination valide l’entreprise avant toute publication d’offre ; vous pouvez déjà préparer vos brouillons." />
    );

  return (
    <Access wide>
      <PageIntro
        title="Inscription entreprise"
        back={{ to: '/connexion', label: 'Connexion' }}
        text="Vous pourrez préparer vos offres dès l’inscription. La coordination validera votre entreprise avant la publication."
      />
      <form className="registration-form" onSubmit={onSubmit} noValidate>
        <ErrorSummary error={submit.error} form="regc" />
        <fieldset>
          <legend>Entreprise</legend>
          <div className="fields">
            <Field form="regc" name="companyName" label="Raison sociale" error={submit.error} className="wide">
              {(p) => <input {...p} autoComplete="organization" value={v.companyName} onChange={set('companyName')} />}
            </Field>
            <Field form="regc" name="sector" label="Secteur" error={submit.error}>
              {(p) => <input {...p} value={v.sector} onChange={set('sector')} />}
            </Field>
            <Field form="regc" name="city" label="Ville" error={submit.error}>
              {(p) => <input {...p} autoComplete="address-level2" value={v.city} onChange={set('city')} />}
            </Field>
          </div>
        </fieldset>
        <fieldset>
          <legend>Responsable du compte</legend>
          <div className="fields">
            <Field form="regc" name="managerName" label="Nom du responsable" error={submit.error}>
              {(p) => <input {...p} autoComplete="name" value={v.managerName} onChange={set('managerName')} />}
            </Field>
            <Field form="regc" name="jobTitle" label="Fonction" error={submit.error}>
              {(p) => <input {...p} autoComplete="organization-title" value={v.jobTitle} onChange={set('jobTitle')} />}
            </Field>
            <Field form="regc" name="email" label="Adresse e-mail" error={submit.error} className="wide">
              {(p) => <input {...p} type="email" autoComplete="email" value={v.email} onChange={set('email')} />}
            </Field>
            <Field form="regc" name="password" label="Mot de passe" error={submit.error} className="wide">
              {(p) => (
                <>
                  <PasswordInput {...p} autoComplete="new-password" value={v.password} onChange={set('password')} />
                  <Strength value={v.password} />
                </>
              )}
            </Field>
          </div>
        </fieldset>
        <button className="action" type="submit" disabled={submit.pending}>
          {submit.pending ? 'Création…' : 'Créer le compte entreprise'}
        </button>
      </form>
    </Access>
  );
}
