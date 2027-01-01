import type { apiSession, Result } from "./api-session"

/** Connexion par code reçu, commune aux pages qui la proposent. À appeler depuis une action serveur. */
export type Channel = "email" | "sms"
export type Proof = { code: string } | { recoveryCode: string }

type Session = ReturnType<typeof apiSession>

// Une action serveur se laisse appeler avec n'importe quoi : seuls des textes courts partent vers l'API.
export const text = (value: unknown) => (typeof value === "string" ? value.slice(0, 254) : "")

const signIn = (channel: Channel, address: string) =>
  channel === "sms"
    ? { path: "/auth/otp", body: { phone: text(address) } }
    : { path: "/auth/email", body: { email: text(address) } }

export function requestCode(session: Session, channel: Channel, address: string, locale: string) {
  const { path, body } = signIn(channel, address)
  return session.call<unknown>(path, { method: "POST", body, locale: text(locale) })
}

/**
 * Ouvre la session ; `factor` : la validation en deux étapes reste à saisir. `scope` : droits demandés, voir
 * l'API de connexion.
 */
export async function confirmCode(
  session: Session,
  channel: Channel,
  address: string,
  code: string,
  scope?: "STOREFRONT",
): Promise<Result<{ factor: boolean }>> {
  const { path, body } = signIn(channel, address)
  await session.forget()
  const verified = await session.call(`${path}/verify`, {
    method: "POST",
    body: { ...body, code: text(code), ...(scope ? { scope } : {}) },
  })
  if (!verified.ok) return verified
  const me = await session.call<{ mfaRequired?: boolean }>("/me")
  return me.ok ? { ok: true, data: { factor: !!me.data.mfaRequired } } : me
}

export function confirmFactor(session: Session, proof: Proof) {
  const body = "code" in proof ? { code: text(proof.code) } : { recoveryCode: text(proof.recoveryCode) }
  return session.call<unknown>("/auth/2fa/verify", { method: "POST", body })
}
