import type { IdentityComponents } from "@butiki/api-client"
import { cookies } from "next/headers"
import { apiSession } from "./api-session"

/**
 * Page « Mes données » d'un acheteur : une session propre à cette page et à cette boutique, le temps d'une visite.
 */
export type Deletion = IdentityComponents["schemas"]["AccountDeletion"]
export type { Failure, Result } from "./api-session"

const ACCESS = "butiki_donnees"
/** Durée du jeton d'accès : au-delà, la personne se reconnecte. */
const SESSION_SECONDS = 15 * 60

export const { call: callApi, forget: forgetSession } = apiSession({
  access: ACCESS,
  refresh: "butiki_donnees_suite",
  options: () => ({
    httpOnly: true,
    secure: process.env.NODE_ENV === "production",
    sameSite: "strict",
    path: "/mes-donnees",
  }),
  maxAge: SESSION_SECONDS,
})

export async function hasSession() {
  return !!(await cookies()).get(ACCESS)?.value
}
