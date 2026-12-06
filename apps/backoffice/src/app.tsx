import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { Toaster } from "@butiki/ui/components/ui/sonner"
import { createBrowserRouter, RouterProvider } from "react-router"
import { routes } from "./routes"

const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 30_000, retry: 1 } },
})

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={createBrowserRouter(routes)} />
      <Toaster />
    </QueryClientProvider>
  )
}
