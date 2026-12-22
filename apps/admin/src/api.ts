import { createApiClient } from "@butiki/api-client"

/** Adresse de l'API ; en dev, /api passe par le proxy de Vite jusqu'à la passerelle. */
export const API_URL: string = import.meta.env.VITE_API_URL ?? "/api"

export const api = createApiClient(API_URL)
