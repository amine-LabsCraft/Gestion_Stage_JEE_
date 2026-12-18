import { useState } from 'react';
import { api } from '../../api/client';
import { useSubmit } from '../../lib/hooks';

export function ResendInvitation({ path, name }: { path: string; name: string }) {
  const submit = useSubmit();
  const [sent, setSent] = useState(false);
  return (
    <div>
      <button
        type="button"
        className="action secondary small"
        disabled={submit.pending}
        aria-label={`Renvoyer l'invitation à ${name}`}
        onClick={() => {
          setSent(false);
          void submit.run(
            () => api.post(path + '/invitation'),
            () => setSent(true),
          );
        }}
      >
        {submit.pending ? 'Envoi…' : "Renvoyer l'invitation"}
      </button>
      {sent && <p role="status">Invitation renvoyée. Le lien précédent a été désactivé.</p>}
      {submit.error && <p role="alert">{submit.error.message}</p>}
    </div>
  );
}
