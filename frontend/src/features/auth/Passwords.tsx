import { useLayoutEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { api, ApiError } from '../../api/client';
import { ErrorSummary, Field, Loading, PageIntro } from '../../components/ui';
import { useLoad, useSubmit } from '../../lib/hooks';
import { ProfilePage } from '../student/Profile';
import { Access, PasswordInput } from './Access';
import { takePasswordLink } from './passwordLink';

const FORGOT = '/mot-de-passe-oublie';
const RETURN = (
  <Link className="action secondary" to="/connexion">
    <ArrowLeft size={18} aria-hidden />
    Retour à la connexion
  </Link>
);
type LinkInfo = { purpose: 'RESET' | 'INVITATION'; maskedEmail: string };

export function ForgotPage() {
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(false);
  const submit = useSubmit();
  function send(event: FormEvent) {
    event.preventDefault();
    void submit.run(
      () => api.post('/session/password/forgot', { email }),
      () => {
        setEmail('');
        setSent(true);
      },
    );
  }
  return (
    <Access>
      <PageIntro
        title={sent ? 'Consultez votre messagerie' : 'Mot de passe oublié ?'}
        text={sent ? undefined : 'Indiquez l’adresse e-mail utilisée pour votre compte StageENSA.'}
      />
      {sent ? (
        <p role="status">
          Si un compte actif correspond à cette adresse, vous recevrez un lien valable une heure. Pensez à vérifier vos
          courriers indésirables.
        </p>
      ) : (
        <form className="login-form" onSubmit={send}>
          <ErrorSummary form="forgot" error={submit.error} />
          <Field name="email" label="Adresse e-mail" form="forgot" error={submit.error}>
            {(props) => (
              <input
                {...props}
                type="email"
                autoComplete="username"
                maxLength={190}
                required
                value={email}
                onChange={(event) => setEmail(event.target.value)}
              />
            )}
          </Field>
          <button className="action" type="submit" disabled={submit.pending}>
            {submit.pending ? 'Envoi en cours…' : 'Recevoir le lien'}
          </button>
        </form>
      )}
      <p className="actions">{RETURN}</p>
    </Access>
  );
}

export function Strength({ value }: { value: string }) {
  const length = [...value].length;
  const bytes = new TextEncoder().encode(value).length;
  const message =
    bytes > 72
      ? 'Trop long. Maximum 72 octets en UTF-8.'
      : length < 12
        ? 'Trop court. Utilisez au moins 12 caractères.'
        : new Set(value.toLowerCase()).size < 7
          ? 'Peu varié. Essayez plusieurs mots différents.'
          : length < 16
            ? 'Longueur suffisante. Une phrase plus longue est préférable.'
            : 'Bonne longueur. Évitez les expressions courantes et les informations personnelles.';
  return (
    <small className="muted" role="status">
      {value ? message : '12 caractères minimum, 72 octets maximum. Choisissez plusieurs mots sans lien entre eux.'}
    </small>
  );
}

function PasswordForm({ token, onSaved }: { token?: string; onSaved?: () => void }) {
  const submit = useSubmit();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [saved, setSaved] = useState(false);
  function save(event: FormEvent) {
    event.preventDefault();
    setSaved(false);
    void submit.run(
      () =>
        token
          ? api.post('/session/password/set', { token, newPassword: next })
          : api.put('/me/password', { currentPassword: current, newPassword: next }),
      () => {
        setCurrent('');
        setNext('');
        setSaved(true);
        onSaved?.();
      },
    );
  }
  return (
    <form className={token ? 'login-form' : 'stack'} onSubmit={save}>
      <ErrorSummary form="security" error={submit.error} />
      {submit.error?.code === 'TOKEN_INVALID' && (
        <Link className="action secondary" to={FORGOT}>
          Demander un nouveau lien
        </Link>
      )}
      {!token && (
        <Field name="currentPassword" label="Mot de passe actuel" form="security" error={submit.error}>
          {(props) => (
            <PasswordInput
              {...props}
              autoComplete="current-password"
              required
              value={current}
              onChange={(event) => setCurrent(event.target.value)}
            />
          )}
        </Field>
      )}
      <Field name="newPassword" label="Nouveau mot de passe" form="security" error={submit.error}>
        {(props) => (
          <>
            <PasswordInput
              {...props}
              autoComplete="new-password"
              required
              value={next}
              aria-describedby="password-help"
              onChange={(event) => setNext(event.target.value)}
            />
            <span id="password-help">
              <Strength value={next} />
            </span>
          </>
        )}
      </Field>
      <div>
        <button className="action" disabled={submit.pending} type="submit">
          {submit.pending ? 'Enregistrement…' : token ? 'Enregistrer mon mot de passe' : 'Changer mon mot de passe'}
        </button>
      </div>
      {saved && <p role="status">Mot de passe modifié. Vos autres sessions ont été fermées.</p>}
    </form>
  );
}

function VerifyLink({ token, onSaved }: { token: string; onSaved: () => void }) {
  const state = useLoad(() => api.post<LinkInfo>('/session/password/check', { token }), [token]);
  if (state.loading) return <Loading />;
  if (!state.data) return <InvalidLink error={state.error} retry={state.reload} />;
  return (
    <>
      <PageIntro
        title={state.data.purpose === 'INVITATION' ? 'Définir mon mot de passe' : 'Réinitialiser mon mot de passe'}
        text={`Compte associé à ${state.data.maskedEmail}`}
      />
      <PasswordForm token={token} onSaved={onSaved} />
    </>
  );
}

function InvalidLink({ error, retry }: { error?: ApiError | null; retry?: () => void }) {
  const temporary = error && error.status !== 410;
  return (
    <>
      <PageIntro title={temporary ? 'Vérification impossible' : 'Lien indisponible'} />
      <p role="alert">
        {error?.message || 'Ce lien est incomplet. Ouvrez le dernier courriel reçu ou demandez un nouveau lien.'}
      </p>
      <div className="actions">
        {temporary ? (
          <button type="button" className="action" onClick={retry}>
            Réessayer
          </button>
        ) : (
          <Link className="action" to={FORGOT}>
            Demander un nouveau lien
          </Link>
        )}
      </div>
    </>
  );
}

export function PasswordPage() {
  const [token, setToken] = useState<string>();
  const [done, setDone] = useState(false);
  useLayoutEffect(() => {
    const raw = takePasswordLink();
    if (raw) setToken(raw);
  }, []);
  return (
    <main id="contenu">
      <Access>
        {done ? (
          <>
            <PageIntro title="Mot de passe enregistré" />
            <p role="status">Vous pouvez maintenant vous connecter avec votre nouveau mot de passe.</p>
          </>
        ) : token ? (
          <VerifyLink
            token={token}
            onSaved={() => {
              setToken(undefined);
              setDone(true);
            }}
          />
        ) : (
          <InvalidLink />
        )}
        <p className="actions">{RETURN}</p>
      </Access>
    </main>
  );
}

export function AccountProfile() {
  return (
    <>
      <ProfilePage />
      <section className="panel" aria-labelledby="security-heading">
        <h2 id="security-heading" tabIndex={-1}>
          Sécurité
        </h2>
        <p className="muted">Après le changement, vous resterez connecté ici. Vos autres sessions seront fermées.</p>
        <PasswordForm />
      </section>
    </>
  );
}
