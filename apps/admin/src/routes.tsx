import type { RouteObject } from "react-router"
import { Layout } from "./layout"
import { ShopsPage } from "./shops/shops-page"
import { RiskPage } from "./risk/risk-page"

export const routes: RouteObject[] = [
  {
    element: <Layout />,
    children: [
      { index: true, element: <ShopsPage /> },
      { path: "signaux", element: <RiskPage /> },
    ],
  },
]
