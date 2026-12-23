import { useRef } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api } from '../../api/client';
import type { NotificationView } from '../../api/types';
import { DataState, Empty, PageIntro } from '../../components/ui';
import { dateTime, plural } from '../../lib/format';
import { useLoad, useSubmit } from '../../lib/hooks';

function refreshCount() {
  window.dispatchEvent(new Event('stageensa:notifications'));
}

export function NotificationsPage() {
  const [params, setParams] = useSearchParams();
  const unreadOnly = params.get('unreadOnly') === 'true';
  const state = useLoad(
    () => api.get<{ unread: number; items: NotificationView[] }>(`/notifications?limit=100&unreadOnly=${unreadOnly}`),
    [unreadOnly],
  );
  const submit = useSubmit();
  const results = useRef<HTMLHeadingElement>(null);
  // Le bouton disparaît après lecture : le focus passe au titre de la notification, ou aux résultats si elle quitte la liste.
  const markRead = (id: number) => {
    (unreadOnly ? results.current : document.getElementById(`notification-${id}`))?.focus({ preventScroll: true });
    read(id);
  };
  const read = (id: number) =>
    void submit.run(
      () => api.post(`/notifications/${id}/read`),
      () => {
        state.reload();
        refreshCount();
      },
    );
  return (
    <>
      <PageIntro
        title="Notifications"
        actions={
          state.data && state.data.unread > 0 ? (
            <button
              type="button"
              className="action secondary"
              disabled={submit.pending}
              onClick={() =>
                void submit.run(
                  () => api.post('/notifications/read-all'),
                  () => {
                    state.reload();
                    refreshCount();
                  },
                )
              }
            >
              Tout marquer comme lu
            </button>
          ) : undefined
        }
      />
      <div className="segmented" role="group" aria-label="Filtrer les notifications">
        <button type="button" aria-pressed={!unreadOnly} onClick={() => setParams({})}>
          Toutes
        </button>
        <button type="button" aria-pressed={unreadOnly} onClick={() => setParams({ unreadOnly: 'true' })}>
          Non lues
        </button>
      </div>
      {submit.error && (
        <p className="error" role="alert">
          {submit.error.message}
        </p>
      )}
      <article className="panel">
        <DataState state={state}>
          {(d) => (
            <>
              <h2 role="status" ref={results} tabIndex={-1}>
                {plural(d.unread, 'notification non lue', 'notifications non lues')}
              </h2>
              {d.items.length === 0 ? (
                <Empty>{unreadOnly ? 'Vous avez lu toutes vos notifications.' : 'Aucune notification.'}</Empty>
              ) : (
                d.items.map((n) => (
                  <div className="item" key={n.id}>
                    <div className="item-head">
                      <h3 id={`notification-${n.id}`} tabIndex={-1}>
                        {!n.readAt && (
                          <span className="badge wait" style={{ marginRight: '.4rem' }}>
                            Nouveau
                          </span>
                        )}
                        {n.title}
                      </h3>
                      <span className="muted">{dateTime(n.createdAt)}</span>
                    </div>
                    <p className="prose">{n.body}</p>
                    <div className="actions" style={{ marginTop: '.3rem' }}>
                      {n.link && (
                        <Link
                          className="action small"
                          aria-describedby={`notification-${n.id}`}
                          to={n.link}
                          onClick={() => !n.readAt && read(n.id)}
                        >
                          Ouvrir
                        </Link>
                      )}
                      {!n.readAt && (
                        <button
                          type="button"
                          className="action secondary small"
                          aria-describedby={`notification-${n.id}`}
                          disabled={submit.pending}
                          onClick={() => markRead(n.id)}
                        >
                          Marquer comme lue
                        </button>
                      )}
                    </div>
                  </div>
                ))
              )}
            </>
          )}
        </DataState>
      </article>
    </>
  );
}
