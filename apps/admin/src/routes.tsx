import type { RouteObject } from "react-router"
import { SessionGate } from "./auth/session-gate"
import { Layout } from "./layout"
import { ShopsPage } from "./shops/shops-page"
import { RiskPage } from "./risk/risk-page"
import { ModerationPage } from "./moderation/moderation-page"
import { PaymentsPage } from "./payments/payments-page"
import { SearchPage } from "./orders/search-page"

export const routes: RouteObject[] = [
  {
    element: <SessionGate />,
    children: [
      {
        element: <Layout />,
        children: [
          { index: true, element: <ShopsPage /> },
          { path: "recherche", element: <SearchPage /> },
          { path: "moderation", element: <ModerationPage /> },
          { path: "signaux", element: <RiskPage /> },
          { path: "paiements", element: <PaymentsPage /> },
        ],
      },
    ],
  },
]
