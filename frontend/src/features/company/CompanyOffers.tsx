import { Link } from 'react-router-dom';
import { api } from '../../api/client';
import type { CompanyOfferRow } from '../../api/types';
import { Badge, DataState, Empty, PageIntro } from '../../components/ui';
import { civilShort } from '../../lib/format';
import { OFFER_TYPES } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';

export function CompanyOffersPage() {
  const me = useMe();
  const state = useLoad(() => api.get<CompanyOfferRow[]>('/company/offers'), []);
  const company = me.company;
  return (
    <>
      <PageIntro title="Offres et candidatures" scope={`Espace entreprise · ${company?.name ?? ''}`}
        text="Créez vos offres, suivez leur validation et les places réservées."
        actions={company?.manager ? <Link className="action" to="/entreprise/offres/nouvelle">Créer une offre</Link> : undefined} />
      {company?.status === 'EN_ATTENTE' && <p className="warning" role="status">Entreprise en attente de validation par la coordination : vous pouvez préparer des brouillons, la soumission sera possible après validation (RG3).</p>}
      {company?.status === 'REFUSEE' && <p className="error" role="status">Inscription refusée{company.decisionReason ? ` : ${company.decisionReason}` : ''}.</p>}
      <article className="panel">
        <DataState state={state}>
          {(rows) => rows.length === 0 ? (
            <Empty action={company?.manager ? <Link className="action secondary" to="/entreprise/offres/nouvelle">Créer une première offre</Link> : undefined}>Aucune offre pour le moment.</Empty>
          ) : (
            <div className="table-wrap">
              <table className="table responsive">
                <thead><tr><th scope="col">Offre</th><th scope="col">État</th><th scope="col" className="num">Places</th><th scope="col" className="num">Candidatures</th><th scope="col">Date limite</th></tr></thead>
                <tbody>
                  {rows.map((o) => (
                    <tr key={o.id}>
                      <td><strong><Link to={`/entreprise/offres/${o.id}`}>{o.title}</Link></strong><small>{OFFER_TYPES[o.type]} · début {civilShort(o.startDate)} · {o.yearLabel}</small></td>
                      <td data-label="État"><Badge kind="OFFER" value={o.status} />{o.refusalReason && <small>Motif : {o.refusalReason}</small>}</td>
                      <td data-label="Places" className="num">{o.reserved} / {o.places} {o.reserved > 1 ? 'réservées' : 'réservée'}</td>
                      <td data-label="Candidatures" className="num">{o.applications}{o.pending > 0 && <small>{o.pending} à traiter</small>}</td>
                      <td data-label="Date limite">{civilShort(o.deadline)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </DataState>
      </article>
    </>
  );
}
