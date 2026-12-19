import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { resolveLocale } from "@butiki/i18n"
import { createI18n, storedLocale } from "@butiki/i18n/react"
import { Toaster } from "@butiki/ui/components/ui/sonner"
import { I18nextProvider } from "react-i18next"
import { createBrowserRouter, RouterProvider } from "react-router"
import { PwaShell } from "./pwa"
import { routes } from "./routes"

const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 30_000, retry: 1 } },
})

// Le pays de la boutique viendra du compte commerçant ; en attendant, la langue choisie ou le français.
const i18n = createI18n(resolveLocale({ chosen: storedLocale() }))

export function App() {
  return (
    <I18nextProvider i18n={i18n}>
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={createBrowserRouter(routes)} />
        <Toaster />
        <PwaShell />
      </QueryClientProvider>
    </I18nextProvider>
  )
}
