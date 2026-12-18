import { type FormEvent, useState } from 'react';
import { api } from '../../api/client';
import type { MemberRow } from '../../api/types';
import { DataState, Empty, ErrorSummary, Field, PageIntro, Tag } from '../../components/ui';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { useMe } from '../../session/session';

export function MembersPage() {
  const me = useMe();
  const state = useLoad(() => api.get<MemberRow[]>('/company/members'), []);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [v, setV] = useState({ fullName: '', email: '', jobTitle: '', password: '' });
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });
  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(
      () => api.post('/company/members', v),
      () => {
        announce('Tuteur ajouté.');
        setV({ fullName: '', email: '', jobTitle: '', password: '' });
        state.reload();
      },
    );
  };
  return (
    <>
      <PageIntro
        title="Tuteurs et équipe"
        scope={`Espace entreprise · ${me.company?.name ?? ''}`}
        text="Le tuteur désigné dans la convention commente les rapports et évalue le stagiaire."
      />
      <div className="split">
        <article className="panel">
          <h2>Membres</h2>
          <DataState state={state}>
            {(rows) =>
              rows.length === 0 ? (
                <Empty>Aucun membre.</Empty>
              ) : (
                rows.map((m) => (
                  <div className="item" key={m.id}>
                    <div className="item-head">
                      <h3>{m.fullName}</h3>
                      <span>
                        {m.manager ? <Tag>Responsable</Tag> : <Tag tone="inactive">Tuteur</Tag>}{' '}
                        {!m.active && <Tag tone="danger">Désactivé</Tag>}
                      </span>
                    </div>
                    <p>
                      {m.jobTitle ?? '—'} · {m.email}
                    </p>
                  </div>
                ))
              )
            }
          </DataState>
        </article>
        {me.company?.manager && (
          <form className="panel" onSubmit={onSubmit} noValidate>
            <h2>Ajouter un tuteur</h2>
            <ErrorSummary error={submit.error} form="tutor" />
            <Field form="tutor" name="fullName" label="Nom complet" error={submit.error}>
              {(p) => <input {...p} value={v.fullName} onChange={set('fullName')} />}
            </Field>
            <Field form="tutor" name="email" label="Adresse e-mail" error={submit.error}>
              {(p) => <input {...p} type="email" value={v.email} onChange={set('email')} />}
            </Field>
            <Field form="tutor" name="jobTitle" label="Fonction" error={submit.error}>
              {(p) => <input {...p} value={v.jobTitle} onChange={set('jobTitle')} />}
            </Field>
            <Field
              form="tutor"
              name="password"
              label="Mot de passe initial"
              hint="Entre 8 et 72 caractères, à transmettre au tuteur."
              error={submit.error}
            >
              {(p) => (
                <input
                  {...p}
                  type="password"
                  autoComplete="new-password"
                  value={v.password}
                  onChange={set('password')}
                />
              )}
            </Field>
            <div className="actions">
              <button className="action" type="submit" disabled={submit.pending}>
                Ajouter
              </button>
            </div>
          </form>
        )}
      </div>
    </>
  );
}
