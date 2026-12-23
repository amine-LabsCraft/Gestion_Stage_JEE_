import { type FormEvent, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ErrorSummary, Field, PageIntro } from '../../components/ui';
import { useSubmit } from '../../lib/hooks';
import { homeOf, useSession } from '../../session/session';
import { ArrowRight, Building2, GraduationCap, LockKeyhole, Mail } from 'lucide-react';
import { Access, PasswordInput } from './Access';
import { SchoolContact } from './SchoolContact';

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
    void submit.run(
      () => login(email, password),
      (me) => navigate(from && from !== '/connexion' ? from : homeOf(me), { replace: true }),
    );
  };

  return (
    <Access after={<SchoolContact />}>
      <PageIntro title="Connexion" text="Portail des stages et des projets de fin d’études" />
      {expired && (
        <p className="warning" role="status">
          Votre session a expiré ou votre compte a été désactivé. Reconnectez-vous.
        </p>
      )}
      <form className="login-form" onSubmit={onSubmit} noValidate>
        <ErrorSummary
          error={submit.error}
          form="login"
          labels={{ email: 'Adresse e-mail', password: 'Mot de passe' }}
        />
        <Field form="login" name="email" label="Adresse e-mail" error={submit.error}>
          {(p) => (
            <div className="login-control">
              <Mail size={19} aria-hidden />
              <input
                {...p}
                type="email"
                autoComplete="username"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
              />
            </div>
          )}
        </Field>
        <Field form="login" name="password" label="Mot de passe" error={submit.error}>
          {(p) => (
            <div className="login-control">
              <LockKeyhole size={19} aria-hidden />
              <PasswordInput
                {...p}
                autoComplete="current-password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
            </div>
          )}
        </Field>
        <Link to="/mot-de-passe-oublie">Mot de passe oublié ?</Link>
        <button className="action" type="submit" disabled={submit.pending}>
          {submit.pending ? 'Connexion…' : 'Se connecter'}
          {!submit.pending && <ArrowRight size={19} aria-hidden />}
        </button>
      </form>
      <nav className="login-register" aria-label="Inscription">
        <p>Pas encore de compte ?</p>
        <Link to="/inscription/etudiant">
          <GraduationCap size={19} aria-hidden />
          Inscription étudiant
        </Link>
        <Link to="/inscription/entreprise">
          <Building2 size={18} aria-hidden />
          Inscription entreprise
        </Link>
      </nav>
    </Access>
  );
}
