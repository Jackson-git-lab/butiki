import { useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query"
import { useEffect } from "react"
import { onSessionLost } from "../api"
import { loadSession, signOut, type Session } from "./auth-api"

const KEY = ["session"]

/** Oublie tout ce que la session précédente a lu. */
function forget(client: QueryClient) {
  client.setQueryData<Session>(KEY, { status: "signed-out" })
  client.removeQueries({ predicate: (query) => query.queryKey[0] !== KEY[0] })
}

export function useSession() {
  const client = useQueryClient()
  useEffect(() => onSessionLost(() => forget(client)), [client])
  // Relue seulement à la demande : un écran qui montre des codes de secours ne doit pas disparaître tout seul.
  return useQuery({
    queryKey: KEY,
    queryFn: loadSession,
    retry: false,
    staleTime: Infinity,
    gcTime: Infinity,
    refetchOnReconnect: false,
  })
}

export function useReloadSession() {
  const client = useQueryClient()
  return () => client.invalidateQueries({ queryKey: KEY })
}

export function useSignOut() {
  const client = useQueryClient()
  return useMutation({ mutationFn: signOut, onSuccess: () => forget(client) })
}
