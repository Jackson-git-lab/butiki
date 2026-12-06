import type { RouteObject } from "react-router"
import { Layout } from "./layout"
import { DashboardPage } from "./pages/dashboard"
import { NotFoundPage } from "./pages/not-found"
import { SignInPage } from "./pages/sign-in"

export const routes: RouteObject[] = [
  { path: "/connexion", element: <SignInPage /> },
  {
    element: <Layout />,
    children: [
      { index: true, element: <DashboardPage /> },
      { path: "*", element: <NotFoundPage /> },
    ],
  },
]
