"use server"

import { callApi, forgetSession, type Deletion, type Result } from "../../../../../lib/my-data"
import { confirmCode, confirmFactor, requestCode, type Channel, type Proof } from "../../../../../lib/sign-in"

export type { Channel, Proof }
export type Account = { mfaEnabled: boolean; deletion: Deletion | null }

const session = { call: callApi, forget: forgetSession }

export async function sendCode(channel: Channel, address: string, locale: string): Promise<Result<unknown>> {
  return requestCode(session, channel, address, locale)
}

/** Ouvre la session ; `factor` : la validation en deux étapes reste à saisir. */
export async function verifyCode(
  channel: Channel,
  address: string,
  code: string,
): Promise<Result<{ factor: boolean }>> {
  return confirmCode(session, channel, address, code)
}

export async function verifyFactor(proof: Proof): Promise<Result<unknown>> {
  return confirmFactor(session, proof)
}

export async function loadAccount(): Promise<Result<Account>> {
  const me = await callApi<{ mfaEnabled?: boolean }>("/me")
  if (!me.ok) return me
  const deletion = await callApi<Deletion>("/me/deletion")
  return { ok: true, data: { mfaEnabled: !!me.data.mfaEnabled, deletion: deletion.ok ? deletion.data : null } }
}

/**
 * Chaque service rend sa part ; le fichier est assemblé ici, rien n'est gardé. S'il manque une part, pas de fichier.
 * La part du compte vient en premier, c'est elle qui prévient le titulaire.
 */
export async function exportData(): Promise<Result<{ exportedAt: string; json: string }>> {
  const account = await callApi<{ exportedAt: string }>("/me/export")
  if (!account.ok) return account
  const commerce = await callApi("/orders/mine/export")
  if (!commerce.ok) return commerce
  const payments = await callApi("/payments/mine/export")
  if (!payments.ok) return payments
  const { exportedAt } = account.data
  const file = { exportedAt, account: account.data, commerce: commerce.data, payments: payments.data }
  return { ok: true, data: { exportedAt, json: JSON.stringify(file, null, 2) } }
}

export async function requestDeletion(): Promise<Result<{ executeAt: string }>> {
  return callApi("/me/deletion", { method: "POST" })
}

export async function cancelDeletion(): Promise<Result<unknown>> {
  return callApi("/me/deletion", { method: "DELETE" })
}

export async function signOut(): Promise<void> {
  await callApi("/auth/logout", { method: "POST" })
  await forgetSession()
}
