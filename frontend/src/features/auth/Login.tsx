import { type FormEvent, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ErrorSummary, Field, PageIntro } from '../../components/ui';
import { useSubmit } from '../../lib/hooks';
import { homeOf, useSession } from '../../session/session';

export function LoginPage() {
  const { login, expired } = useSession();
  const navigate = useNavigate();
  const location = useLocation();
  const submit = useSubmit();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const from = (location.state as { from?: string } | null)?.from;

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(() => login(email, password), (me) => navigate(from && from !== '/connexion' ? from : homeOf(me.role), { replace: true }));
  };

  return (
    <div className="auth">
      <img className="brand" src="/stageensa-horizontal.svg" alt="StageENSA" width="182" height="44" />
      <div style={{ marginTop: '1.5rem' }}>
        <PageIntro title="Connexion" text="Gestion des stages et PFE de l’ENSA Khouribga." />
      </div>
      {expired && <p className="warning" role="status">Votre session a expiré ou votre compte a été désactivé. Reconnectez-vous.</p>}
      <form className="panel" onSubmit={onSubmit} noValidate>
        <ErrorSummary error={submit.error} form="login" labels={{ email: 'Adresse e-mail', password: 'Mot de passe' }} />
        <Field form="login" name="email" label="Adresse e-mail" error={submit.error}>
          {(p) => <input {...p} type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} />}
        </Field>
        <div style={{ height: '.8rem' }} />
        <Field form="login" name="password" label="Mot de passe" error={submit.error}>
          {(p) => <input {...p} type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />}
        </Field>
        <div className="actions">
          <button className="action" type="submit" disabled={submit.pending}>{submit.pending ? 'Connexion…' : 'Se connecter'}</button>
        </div>
      </form>
      <p className="legend">Pas encore de compte ? <Link to="/inscription/etudiant">Inscription étudiant</Link> · <Link to="/inscription/entreprise">Inscription entreprise</Link></p>
    </div>
  );
}
