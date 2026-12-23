import { ResendInvitation } from '../auth/ResendInvitation';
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
  const [v, setV] = useState({ fullName: '', email: '', jobTitle: '' });
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });
  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(
      () => api.post('/company/members', v),
      () => {
        announce('Tuteur ajouté. Invitation envoyée.');
        setV({ fullName: '', email: '', jobTitle: '' });
        state.reload();
      },
    );
  };
  return (
    <>
      <PageIntro
        title="Tuteurs et équipe"
        scope={`Espace entreprise · ${me.company?.name ?? ''}`}
        text={
          me.company?.manager
            ? 'Le tuteur désigné dans la convention commente les rapports et évalue le stagiaire.'
            : 'Le responsable de votre entreprise ajoute les membres de l’équipe.'
        }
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
                        {!m.active ? (
                          <Tag tone="danger">Désactivé</Tag>
                        ) : m.invitationPending ? (
                          <Tag tone="wait">Invitation en attente</Tag>
                        ) : (
                          <Tag>Compte actif</Tag>
                        )}
                      </span>
                    </div>
                    <p>
                      {m.jobTitle ?? '—'} · {m.email}
                    </p>
                    {m.invitationPending && me.company?.manager && (
                      <ResendInvitation path={`/company/members/${m.id}`} name={m.fullName} />
                    )}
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
            <p className="muted">Le tuteur recevra un lien valable 72 heures pour choisir son mot de passe.</p>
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
