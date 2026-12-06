import type { RouteObject } from "react-router"
import { Layout } from "./layout"
import { ShopsPage } from "./pages"

export const routes: RouteObject[] = [
  {
    element: <Layout />,
    children: [{ index: true, element: <ShopsPage /> }],
  },
]
