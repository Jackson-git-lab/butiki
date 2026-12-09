import type { RouteObject } from "react-router"
import { Layout } from "./layout"
import { DashboardPage } from "./pages/dashboard"
import { NotFoundPage } from "./pages/not-found"
import { SignInPage } from "./pages/sign-in"
import { SignUpPage } from "./pages/sign-up"

export const routes: RouteObject[] = [
  { path: "/connexion", element: <SignInPage /> },
  { path: "/bienvenue", element: <SignUpPage /> },
  {
    element: <Layout />,
    children: [
      { index: true, element: <DashboardPage /> },
      { path: "*", element: <NotFoundPage /> },
    ],
  },
]
