import type { RouteObject } from "react-router"
import { Layout } from "./layout"
import { ShopWizardPage } from "./onboarding/shop-wizard"
import { DashboardPage } from "./pages/dashboard"
import { OrderDetailPage } from "./pages/order-detail"
import { OrderSlipPage } from "./pages/order-slip"
import { OrdersPage } from "./pages/orders"
import { NotFoundPage } from "./pages/not-found"
import { PaymentsPage } from "./pages/payments"
import { AppearancePage } from "./pages/appearance"
import { DeliveryPage } from "./pages/delivery"
import { ProductEditPage } from "./pages/product-edit"
import { ProductsPage } from "./pages/products"
import { SettingsPage } from "./pages/settings"
import { SignInPage } from "./pages/sign-in"
import { SignUpPage } from "./pages/sign-up"

export const routes: RouteObject[] = [
  { path: "/connexion", element: <SignInPage /> },
  { path: "/bienvenue", element: <SignUpPage /> },
  { path: "/bienvenue/boutique", element: <ShopWizardPage /> },
  // Imprimé pleine page : sans l'en-tête du back-office.
  { path: "/commandes/:orderId/bon", element: <OrderSlipPage /> },
  {
    element: <Layout />,
    children: [
      { index: true, element: <DashboardPage /> },
      { path: "/commandes", element: <OrdersPage /> },
      { path: "/commandes/:orderId", element: <OrderDetailPage /> },
      { path: "/produits", element: <ProductsPage /> },
      { path: "/produits/nouveau", element: <ProductEditPage /> },
      { path: "/produits/:productId", element: <ProductEditPage /> },
      { path: "/apparence", element: <AppearancePage /> },
      { path: "/livraison", element: <DeliveryPage /> },
      { path: "/paiements", element: <PaymentsPage /> },
      { path: "/parametres", element: <SettingsPage /> },
      { path: "*", element: <NotFoundPage /> },
    ],
  },
]
