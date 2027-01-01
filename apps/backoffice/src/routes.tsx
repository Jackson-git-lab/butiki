import type { RouteObject } from "react-router"
import { SecondFactorGate } from "./auth/second-factor-gate"
import { Layout } from "./layout"
import { ShopWizardPage } from "./onboarding/shop-wizard"
import { AccountPage } from "./pages/account"
import { BlockedPhonesPage } from "./pages/blocked-phones"
import { CustomerDetailPage } from "./pages/customer-detail"
import { CustomersPage } from "./pages/customers"
import { DeletionCancelPage } from "./pages/deletion-cancel"
import { DashboardPage } from "./pages/dashboard"
import { InvitationPage } from "./pages/invitation"
import { OrderDetailPage } from "./pages/order-detail"
import { OrderSlipPage } from "./pages/order-slip"
import { OrdersPage } from "./pages/orders"
import { NotFoundPage } from "./pages/not-found"
import { PosterPage } from "./pages/poster"
import { PaymentsPage } from "./pages/payments"
import { PlansPage } from "./pages/plans"
import { RenewalLinkPage, RenewalReturnPage } from "./pages/renewal"
import { AppearancePage } from "./pages/appearance"
import { DeliveryPage } from "./pages/delivery"
import { MessagesPage } from "./pages/messages"
import { PromoCodesPage } from "./pages/promo-codes"
import { ProductEditPage } from "./pages/product-edit"
import { ProductImportPage } from "./pages/product-import"
import { ProductsPage } from "./pages/products"
import { SharePage } from "./pages/share"
import { StatsPage } from "./pages/stats"
import { SecurityPage } from "./pages/security"
import { SettingsPage } from "./pages/settings"
import { SignInPage } from "./pages/sign-in"
import { SignUpPage } from "./pages/sign-up"

export const routes: RouteObject[] = [
  { path: "/connexion", element: <SignInPage /> },
  { path: "/bienvenue", element: <SignUpPage /> },
  // Lien reçu avec une demande de suppression : sans connexion, le jeton suffit.
  { path: "/annuler-suppression", element: <DeletionCancelPage /> },
  // Pages publiques du lien de renouvellement : sans connexion, sans en-tête du back-office.
  { path: "/r/retour", element: <RenewalReturnPage /> },
  { path: "/r/:token", element: <RenewalLinkPage /> },
  {
    // Une session qui attend encore son second facteur ne voit aucune de ces pages.
    element: <SecondFactorGate />,
    children: [
      { path: "/bienvenue/boutique", element: <ShopWizardPage /> },
      // Lien d'invitation : un compte protégé saisit d'abord son second facteur.
      { path: "/invitation", element: <InvitationPage /> },
      // Imprimé pleine page : sans l'en-tête du back-office.
      { path: "/commandes/:orderId/bon", element: <OrderSlipPage /> },
      // Affiche imprimée pleine page.
      { path: "/partager/affiche", element: <PosterPage /> },
      {
        element: <Layout />,
        children: [
          { index: true, element: <DashboardPage /> },
          { path: "/commandes", element: <OrdersPage /> },
          { path: "/commandes/:orderId", element: <OrderDetailPage /> },
          { path: "/clients", element: <CustomersPage /> },
          { path: "/clients/numeros-bloques", element: <BlockedPhonesPage /> },
          { path: "/clients/:customerId", element: <CustomerDetailPage /> },
          { path: "/messages", element: <MessagesPage /> },
          { path: "/produits", element: <ProductsPage /> },
          { path: "/produits/nouveau", element: <ProductEditPage /> },
          { path: "/produits/import", element: <ProductImportPage /> },
          { path: "/produits/:productId", element: <ProductEditPage /> },
          { path: "/apparence", element: <AppearancePage /> },
          { path: "/partager", element: <SharePage /> },
          { path: "/livraison", element: <DeliveryPage /> },
          { path: "/codes-promo", element: <PromoCodesPage /> },
          { path: "/statistiques", element: <StatsPage /> },
          { path: "/paiements", element: <PaymentsPage /> },
          { path: "/offres", element: <PlansPage /> },
          { path: "/parametres", element: <SettingsPage /> },
          { path: "/securite", element: <SecurityPage /> },
          { path: "/compte", element: <AccountPage /> },
          { path: "*", element: <NotFoundPage /> },
        ],
      },
    ],
  },
]
