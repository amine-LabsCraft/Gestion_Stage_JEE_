import { type FormEvent, useState } from 'react';
import { api } from '../../api/client';
import type { Me } from '../../api/types';
import { Def, DocLink, ErrorSummary, Field, FileField, PageIntro } from '../../components/ui';
import { useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { useMe, useSession } from '../../session/session';

export function ProfilePage() {
  const me = useMe();
  const { refresh } = useSession();
  const announce = useAnnounce();
  const s = me.student;
  const save = useSubmit();
  const upload = useSubmit();
  const [v, setV] = useState({ fullName: me.fullName ?? '', phone: s?.phone ?? '', skills: s?.skills ?? '', links: s?.links ?? '' });
  const [cv, setCv] = useState<File | null>(null);
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });

  const onSave = (e: FormEvent) => {
    e.preventDefault();
    void save.run(() => api.put<Me>('/me/profile', v), async () => {
      await refresh();
      announce('Profil enregistré.');
    });
  };
  const onUpload = (e: FormEvent) => {
    e.preventDefault();
    if (!cv) return;
    const f = new FormData();
    f.set('file', cv);
    void upload.run(() => api.upload('/me/cv', f), async () => {
      setCv(null);
      await refresh();
      announce('CV déposé.');
    });
  };

  return (
    <>
      <PageIntro title="Mon profil" scope="Espace étudiant" text="Ces informations accompagnent vos candidatures." />
      <div className="split">
        <form className="panel" onSubmit={onSave} noValidate>
          <h2>Coordonnées et compétences</h2>
          <ErrorSummary error={save.error} form="profile" />
          <div className="fields">
            <Field form="profile" name="fullName" label="Nom complet" error={save.error} className="wide">{(p) => <input {...p} value={v.fullName} onChange={set('fullName')} autoComplete="name" />}</Field>
            <Field form="profile" name="phone" label="Téléphone" error={save.error}>{(p) => <input {...p} type="tel" value={v.phone} onChange={set('phone')} autoComplete="tel" />}</Field>
            <Field form="profile" name="links" label="Liens (portfolio, dépôt)" error={save.error}>{(p) => <input {...p} value={v.links} onChange={set('links')} />}</Field>
            <Field form="profile" name="skills" label="Compétences" hint="Séparées par des virgules." error={save.error} className="wide">{(p) => <textarea {...p} value={v.skills} onChange={set('skills')} />}</Field>
          </div>
          <button className="action" type="submit" disabled={save.pending}>{save.pending ? 'Enregistrement…' : 'Enregistrer'}</button>
        </form>
        <div className="stack">
          <article className="panel">
            <h2>Scolarité</h2>
            <Def items={[['Numéro', s?.studentNumber], ['Filière', s?.programLabel], ['Niveau', `${s?.level}e année${s?.finalYear ? ' · dernière année' : ''}`], ['E-mail', me.email]]} />
          </article>
          <form className="panel" onSubmit={onUpload} noValidate>
            <h2>CV</h2>
            {s?.cvDocumentId ? <p><DocLink id={s.cvDocumentId}>CV actuel</DocLink></p> : <p className="muted">Aucun CV déposé.</p>}
            <ErrorSummary error={upload.error} form="cv" />
            <FileField form="cv" name="file" label={s?.cvDocumentId ? 'Remplacer le CV' : 'Déposer un CV'} error={upload.error} file={cv} onChange={setCv} />
            <div className="actions"><button className="action" type="submit" disabled={!cv || upload.pending}>{upload.pending ? 'Envoi…' : 'Déposer'}</button></div>
          </form>
        </div>
      </div>
    </>
  );
}
