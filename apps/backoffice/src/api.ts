import { createApiClient } from "@butiki/api-client"

/** Client de l'API ; en dev, /api passe par le proxy de Vite jusqu'à la passerelle. */
export const api = createApiClient(import.meta.env.VITE_API_URL ?? "/api")
