import { type FormEvent, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../../api/client';
import type { ProgramView } from '../../api/types';
import { ErrorSummary, Field, PageIntro } from '../../components/ui';
import { useLoad, useSubmit } from '../../lib/hooks';

const PASSWORD_HINT = 'Entre 8 et 72 caractères.';

function Done({ text }: { text: string }) {
  return (
    <div className="auth">
      <PageIntro title="Compte créé" />
      <div className="notice" role="status"><p>{text}</p></div>
      <Link className="action" to="/connexion">Se connecter</Link>
    </div>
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
    void submit.run(() => api.post('/registration/students', { ...v, level: Number(v.level) }), () => setDone(true));
  };
  if (done) return <Done text="Votre compte étudiant est actif. Connectez-vous pour consulter les offres de votre filière." />;

  return (
    <div className="auth">
      <PageIntro title="Inscription étudiant" back={{ to: '/connexion', label: 'Connexion' }} text="Les offres affichées dépendent de votre filière et de votre niveau." />
      <form className="panel" onSubmit={onSubmit} noValidate>
        <ErrorSummary error={submit.error} form="reg" />
        <div className="fields">
          <Field form="reg" name="fullName" label="Nom complet" error={submit.error} className="wide">{(p) => <input {...p} autoComplete="name" value={v.fullName} onChange={set('fullName')} />}</Field>
          <Field form="reg" name="email" label="Adresse e-mail" error={submit.error} className="wide">{(p) => <input {...p} type="email" autoComplete="email" value={v.email} onChange={set('email')} />}</Field>
          <Field form="reg" name="password" label="Mot de passe" hint={PASSWORD_HINT} error={submit.error} className="wide">{(p) => <input {...p} type="password" autoComplete="new-password" value={v.password} onChange={set('password')} />}</Field>
          <Field form="reg" name="studentNumber" label="Numéro d’étudiant" error={submit.error}>{(p) => <input {...p} value={v.studentNumber} onChange={set('studentNumber')} />}</Field>
          <Field form="reg" name="programCode" label="Filière" error={submit.error}>
            {(p) => (
              <select {...p} value={v.programCode} onChange={set('programCode')}>
                <option value="">Choisir…</option>
                {programs.data?.map((pr) => <option key={pr.code} value={pr.code}>{pr.label}</option>)}
              </select>
            )}
          </Field>
          <Field form="reg" name="level" label="Niveau" error={submit.error}>
            {(p) => (
              <select {...p} value={v.level} onChange={set('level')}>
                {Array.from({ length: selected?.yearsCount ?? 5 }, (_, i) => <option key={i} value={i + 1}>{i + 1}e année</option>)}
              </select>
            )}
          </Field>
        </div>
        <button className="action" type="submit" disabled={submit.pending}>{submit.pending ? 'Création…' : 'Créer mon compte'}</button>
      </form>
    </div>
  );
}

export function RegisterCompanyPage() {
  const submit = useSubmit();
  const [done, setDone] = useState(false);
  const [v, setV] = useState({ companyName: '', sector: '', city: '', managerName: '', jobTitle: '', email: '', password: '' });
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(() => api.post('/registration/companies', v), () => setDone(true));
  };
  if (done) return <Done text="Votre compte est créé. La coordination valide l’entreprise avant toute publication d’offre ; vous pouvez déjà préparer vos brouillons." />;

  return (
    <div className="auth">
      <PageIntro title="Inscription entreprise" back={{ to: '/connexion', label: 'Connexion' }} text="La coordination valide l’entreprise avant la publication des offres (RG3)." />
      <form className="panel" onSubmit={onSubmit} noValidate>
        <ErrorSummary error={submit.error} form="regc" />
        <div className="fields">
          <Field form="regc" name="companyName" label="Raison sociale" error={submit.error} className="wide">{(p) => <input {...p} autoComplete="organization" value={v.companyName} onChange={set('companyName')} />}</Field>
          <Field form="regc" name="sector" label="Secteur" error={submit.error}>{(p) => <input {...p} value={v.sector} onChange={set('sector')} />}</Field>
          <Field form="regc" name="city" label="Ville" error={submit.error}>{(p) => <input {...p} autoComplete="address-level2" value={v.city} onChange={set('city')} />}</Field>
          <Field form="regc" name="managerName" label="Nom du responsable" error={submit.error}>{(p) => <input {...p} autoComplete="name" value={v.managerName} onChange={set('managerName')} />}</Field>
          <Field form="regc" name="jobTitle" label="Fonction" error={submit.error}>{(p) => <input {...p} autoComplete="organization-title" value={v.jobTitle} onChange={set('jobTitle')} />}</Field>
          <Field form="regc" name="email" label="Adresse e-mail" error={submit.error} className="wide">{(p) => <input {...p} type="email" autoComplete="email" value={v.email} onChange={set('email')} />}</Field>
          <Field form="regc" name="password" label="Mot de passe" hint={PASSWORD_HINT} error={submit.error} className="wide">{(p) => <input {...p} type="password" autoComplete="new-password" value={v.password} onChange={set('password')} />}</Field>
        </div>
        <button className="action" type="submit" disabled={submit.pending}>{submit.pending ? 'Création…' : 'Créer le compte entreprise'}</button>
      </form>
    </div>
  );
}
