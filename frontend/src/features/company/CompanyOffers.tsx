import { Plus } from 'lucide-react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { CompanyOfferRow } from '../../api/types';
import { Badge, DataState, Empty, PageIntro } from '../../components/ui';
import { civilShort } from '../../lib/format';
import { OFFER_TYPES, status } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';

export function CompanyOffersPage() {
  const me = useMe();
  const [params, setParams] = useSearchParams();
  const selected = params.get('status') ?? '';
  const state = useLoad(() => api.get<CompanyOfferRow[]>(`/company/offers${query({ status: selected })}`), [selected]);
  const company = me.company;
  return (
    <>
      <PageIntro
        title="Mes offres"
        text={
          company?.manager
            ? 'Créez vos offres, suivez leur validation et les places réservées.'
            : 'Consultez les offres de votre entreprise.'
        }
        actions={
          company?.manager ? (
            <Link className="action" to="/entreprise/offres/nouvelle">
              <Plus size={18} aria-hidden />
              Créer une offre
            </Link>
          ) : undefined
        }
      />
      {company?.status === 'EN_ATTENTE' && (
        <p className="warning" role="status">
          Entreprise en attente de validation. Vous pouvez déjà préparer vos offres en brouillon ; leur soumission
          devient possible après cette validation.
        </p>
      )}
      {company?.status === 'REFUSEE' && (
        <p className="error" role="status">
          Inscription refusée{company.decisionReason ? ` : ${company.decisionReason}` : ''}.
        </p>
      )}
      <div className="segmented" role="group" aria-label="Filtrer mes offres">
        {['', 'BROUILLON', 'EN_ATTENTE', 'PUBLIEE', 'REFUSEE', 'CLOTUREE'].map((value) => (
          <button
            key={value}
            type="button"
            aria-pressed={value === selected}
            onClick={() => setParams(value ? { status: value } : {})}
          >
            {value ? status('OFFER', value).label : 'Toutes'}
          </button>
        ))}
      </div>
      <article className="panel">
        <DataState state={state}>
          {(rows) =>
            rows.length === 0 ? (
              selected ? (
                <Empty
                  action={
                    <button type="button" className="action secondary" onClick={() => setParams({})}>
                      Afficher toutes les offres
                    </button>
                  }
                >
                  Aucune offre dans cet état.
                </Empty>
              ) : (
                <Empty
                  action={
                    company?.manager ? (
                      <Link className="action secondary" to="/entreprise/offres/nouvelle">
                        Créer une première offre
                      </Link>
                    ) : undefined
                  }
                >
                  Aucune offre pour le moment.
                </Empty>
              )
            ) : (
              <div className="table-wrap">
                <table className="table responsive">
                  <thead>
                    <tr>
                      <th scope="col">Offre</th>
                      <th scope="col">État</th>
                      <th scope="col" className="num">
                        Places
                      </th>
                      <th scope="col" className="num">
                        Candidatures
                      </th>
                      <th scope="col">Date limite</th>
                    </tr>
                  </thead>
                  <tbody>
                    {rows.map((o) => (
                      <tr key={o.id}>
                        <td>
                          <strong>
                            <Link id={`offre-${o.id}`} to={`/entreprise/offres/${o.id}${query({ status: selected })}`}>
                              {o.title}
                            </Link>
                          </strong>
                          <small>
                            {OFFER_TYPES[o.type]} · début {civilShort(o.startDate)} · {o.yearLabel}
                          </small>
                        </td>
                        <td data-label="État">
                          <Badge kind="OFFER" value={o.status} />
                          {o.refusalReason && <small>Motif : {o.refusalReason}</small>}
                          {company?.manager && ['BROUILLON', 'REFUSEE'].includes(o.status) && (
                            <div>
                              <Link
                                className="resume"
                                to={`/entreprise/offres/${o.id}/modifier`}
                                aria-describedby={`offre-${o.id}`}
                              >
                                {o.status === 'REFUSEE' ? 'Corriger l’offre' : 'Reprendre le brouillon'}
                              </Link>
                            </div>
                          )}
                        </td>
                        <td data-label="Places" className="num">
                          {o.reserved} / {o.places} {o.reserved > 1 ? 'réservées' : 'réservée'}
                        </td>
                        <td data-label="Candidatures" className="num">
                          {company?.manager && o.applications > 0 ? (
                            <Link
                              className="pill"
                              to={`/entreprise/candidatures?offerId=${o.id}`}
                              aria-label={`Voir les candidatures pour ${o.title} (${o.applications})`}
                            >
                              {o.applications}
                            </Link>
                          ) : (
                            o.applications
                          )}
                          {company?.manager && o.pending > 0 && <small>{o.pending} à traiter</small>}
                        </td>
                        <td data-label="Date limite">{civilShort(o.deadline)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )
          }
        </DataState>
      </article>
    </>
  );
}
