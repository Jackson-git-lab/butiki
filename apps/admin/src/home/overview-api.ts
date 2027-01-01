import type { CommerceComponents } from "@butiki/api-client"
import { api } from "../api"

export type Overview = CommerceComponents["schemas"]["AdminOverview"]

function unwrap<T>({ data, response }: { data?: T; response: Response }): T {
  if (!response.ok || !data) throw new Error(`HTTP ${response.status}`)
  return data
}

export const getOverview = async () => unwrap(await api.commerce.GET("/admin/overview"))
