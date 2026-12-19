import type { ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import type { Role } from './api/types';
import { Layout } from './components/Layout';
import { Loading } from './components/ui';
import { AgreementDetailPage } from './features/agreements/AgreementDetail';
import { AgreementListPage } from './features/agreements/AgreementList';
import { LoginPage } from './features/auth/Login';
import { RegisterCompanyPage, RegisterStudentPage } from './features/auth/Register';
import { NotificationsPage } from './features/common/Notifications';
import { NotFoundPage, StudentShortcut } from './features/common/Redirects';
import { CompanyApplicationPage, CompanyApplicationsPage } from './features/company/CompanyApplications';
import { CompanyOfferPage } from './features/company/CompanyOffer';
import { CompanyOffersPage } from './features/company/CompanyOffers';
import { MembersPage } from './features/company/Members';
import { OfferFormPage } from './features/company/OfferForm';
import { AccountsPage } from './features/coordination/Accounts';
import { AuditPage } from './features/coordination/Audit';
import { CoordinatorDashboardPage } from './features/coordination/Dashboard';
import { CoordinatorOfferPage, ValidationsPage } from './features/coordination/Validations';
import { YearsPage } from './features/coordination/Years';
import { DefenseDetailPage } from './features/defenses/DefenseDetail';
import { DefenseListPage } from './features/defenses/DefenseList';
import { JuryCreatePage } from './features/defenses/JuryForm';
import { UnavailabilitiesPage } from './features/defenses/Unavailabilities';
import { StudentApplicationsPage } from './features/student/Applications';
import { CatalogPageView } from './features/student/Catalog';
import { DossierPage } from './features/student/Dossier';
import { OfferViewPage } from './features/student/OfferView';
import { AccountProfile, ForgotPage, PasswordPage } from './features/auth/Passwords';
import { homeOf, useSession } from './session/session';

function RequireAuth({ children }: { children: ReactNode }) {
  const { me, loading } = useSession();
  const location = useLocation();
  if (loading)
    return (
      <div className="wrap">
        <Loading />
      </div>
    );
  if (!me) return <Navigate to="/connexion" replace state={{ from: location.pathname + location.search }} />;
  return <>{children}</>;
}

/** Garde de rôle côté interface ; l’autorisation réelle reste vérifiée par l’API. */
function Only({ roles, children, manager = false }: { roles: Role[]; children: ReactNode; manager?: boolean }) {
  const { me } = useSession();
  if (!me?.role || !roles.includes(me.role) || (manager && !me.company?.manager)) return <NotFoundPage />;
  return <>{children}</>;
}

function GuestOnly({ children }: { children: ReactNode }) {
  const { me, loading } = useSession();
  if (loading)
    return (
      <div className="wrap">
        <Loading />
      </div>
    );
  if (me) return <Navigate to={homeOf(me)} replace />;
  return <main id="contenu">{children}</main>;
}

function Home() {
  const { me } = useSession();
  return <Navigate to={homeOf(me)} replace />;
}

export function App() {
  const S: Role[] = ['ETUDIANT'];
  const E: Role[] = ['ENTREPRISE'];
  const T: Role[] = ['ENSEIGNANT'];
  const C: Role[] = ['COORDINATEUR'];
  return (
    <Routes>
      <Route
        path="/connexion"
        element={
          <GuestOnly>
            <LoginPage />
          </GuestOnly>
        }
      />
      <Route
        path="/mot-de-passe-oublie"
        element={
          <GuestOnly>
            <ForgotPage />
          </GuestOnly>
        }
      />
      <Route path="/mot-de-passe" element={<PasswordPage />} />
      <Route
        path="/inscription/etudiant"
        element={
          <GuestOnly>
            <RegisterStudentPage />
          </GuestOnly>
        }
      />
      <Route
        path="/inscription/entreprise"
        element={
          <GuestOnly>
            <RegisterCompanyPage />
          </GuestOnly>
        }
      />
      <Route
        element={
          <RequireAuth>
            <Layout />
          </RequireAuth>
        }
      >
        <Route index element={<Home />} />
        <Route path="notifications" element={<NotificationsPage />} />
        <Route path="dossiers/:id" element={<AgreementDetailPage />} />
        <Route path="soutenances/:id" element={<DefenseDetailPage />} />

        <Route
          path="etudiant"
          element={
            <Only roles={S}>
              <DossierPage />
            </Only>
          }
        />
        <Route
          path="offres"
          element={
            <Only roles={S}>
              <CatalogPageView />
            </Only>
          }
        />
        <Route
          path="offres/:id"
          element={
            <Only roles={S}>
              <OfferViewPage />
            </Only>
          }
        />
        <Route
          path="etudiant/candidatures"
          element={
            <Only roles={S}>
              <StudentApplicationsPage />
            </Only>
          }
        />
        <Route
          path="etudiant/convention"
          element={
            <Only roles={S}>
              <StudentShortcut target="agreement" />
            </Only>
          }
        />
        <Route
          path="etudiant/suivi"
          element={
            <Only roles={S}>
              <StudentShortcut target="agreement" />
            </Only>
          }
        />
        <Route
          path="etudiant/soutenance"
          element={
            <Only roles={S}>
              <StudentShortcut target="defense" />
            </Only>
          }
        />
        <Route path="profil" element={<AccountProfile />} />

        <Route
          path="entreprise"
          element={
            <Only roles={E}>
              <Home />
            </Only>
          }
        />
        <Route
          path="entreprise/offres"
          element={
            <Only roles={E}>
              <CompanyOffersPage />
            </Only>
          }
        />
        <Route
          path="entreprise/offres/nouvelle"
          element={
            <Only roles={E} manager>
              <OfferFormPage />
            </Only>
          }
        />
        <Route
          path="entreprise/offres/:id"
          element={
            <Only roles={E}>
              <CompanyOfferPage />
            </Only>
          }
        />
        <Route
          path="entreprise/offres/:id/modifier"
          element={
            <Only roles={E} manager>
              <OfferFormPage />
            </Only>
          }
        />
        <Route
          path="entreprise/candidatures"
          element={
            <Only roles={E} manager>
              <CompanyApplicationsPage />
            </Only>
          }
        />
        <Route
          path="entreprise/candidatures/:id"
          element={
            <Only roles={E} manager>
              <CompanyApplicationPage />
            </Only>
          }
        />
        <Route
          path="entreprise/conventions"
          element={
            <Only roles={E}>
              <AgreementListPage
                title="Conventions"
                text="Conventions de vos stagiaires : à compléter, à signer, suivi et évaluation."
              />
            </Only>
          }
        />
        <Route
          path="entreprise/conventions/:id"
          element={
            <Only roles={E}>
              <AgreementDetailPage />
            </Only>
          }
        />
        <Route
          path="entreprise/equipe"
          element={
            <Only roles={E}>
              <MembersPage />
            </Only>
          }
        />

        <Route path="enseignant" element={<Navigate to="/enseignant/encadrements" replace />} />
        <Route
          path="enseignant/encadrements"
          element={
            <Only roles={T}>
              <AgreementListPage
                title="Mes encadrements"
                text="Stages que vous encadrez ou dont vous êtes juré : rapports à commenter et suivi."
              />
            </Only>
          }
        />
        <Route
          path="enseignant/jurys"
          element={
            <Only roles={T}>
              <DefenseListPage />
            </Only>
          }
        />
        <Route
          path="enseignant/indisponibilites"
          element={
            <Only roles={T}>
              <UnavailabilitiesPage />
            </Only>
          }
        />

        <Route
          path="coordination"
          element={
            <Only roles={C}>
              <CoordinatorDashboardPage />
            </Only>
          }
        />
        <Route
          path="coordination/validations"
          element={
            <Only roles={C}>
              <ValidationsPage />
            </Only>
          }
        />
        <Route
          path="coordination/offres/:id"
          element={
            <Only roles={C}>
              <CoordinatorOfferPage />
            </Only>
          }
        />
        <Route
          path="coordination/conventions"
          element={
            <Only roles={C}>
              <AgreementListPage title="Conventions" text="Conventions de vos filières, encadrement et signature." />
            </Only>
          }
        />
        <Route
          path="coordination/conventions/:id"
          element={
            <Only roles={C}>
              <AgreementDetailPage />
            </Only>
          }
        />
        <Route
          path="coordination/soutenances"
          element={
            <Only roles={C}>
              <DefenseListPage />
            </Only>
          }
        />
        <Route
          path="coordination/soutenances/jury/:agreementId"
          element={
            <Only roles={C}>
              <JuryCreatePage />
            </Only>
          }
        />
        <Route
          path="coordination/comptes"
          element={
            <Only roles={C}>
              <AccountsPage />
            </Only>
          }
        />
        <Route
          path="coordination/annees"
          element={
            <Only roles={C}>
              <YearsPage />
            </Only>
          }
        />
        <Route
          path="coordination/historique"
          element={
            <Only roles={C}>
              <AuditPage />
            </Only>
          }
        />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
