import type { RouteObject } from "react-router"
import { Layout } from "./layout"
import { ShopWizardPage } from "./onboarding/shop-wizard"
import { DashboardPage } from "./pages/dashboard"
import { NotFoundPage } from "./pages/not-found"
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
  {
    element: <Layout />,
    children: [
      { index: true, element: <DashboardPage /> },
      { path: "/produits", element: <ProductsPage /> },
      { path: "/produits/nouveau", element: <ProductEditPage /> },
      { path: "/produits/:productId", element: <ProductEditPage /> },
      { path: "/apparence", element: <AppearancePage /> },
      { path: "/livraison", element: <DeliveryPage /> },
      { path: "/parametres", element: <SettingsPage /> },
      { path: "*", element: <NotFoundPage /> },
    ],
  },
]
