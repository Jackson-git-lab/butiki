import type { RouteObject } from "react-router"
import { Layout } from "./layout"
import { ShopWizardPage } from "./onboarding/shop-wizard"
import { DashboardPage } from "./pages/dashboard"
import { NotFoundPage } from "./pages/not-found"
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
      { path: "/parametres", element: <SettingsPage /> },
      { path: "*", element: <NotFoundPage /> },
    ],
  },
]
