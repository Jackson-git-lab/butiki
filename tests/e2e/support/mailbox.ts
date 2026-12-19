import { env } from "./env"
import { eventually } from "./wait"

interface MailpitMessage {
  ID: string
  Subject: string
  To: { Address: string }[]
}

/** Messages reçus par une adresse, du plus récent au plus ancien. */
export async function messagesTo(address: string): Promise<MailpitMessage[]> {
  const response = await fetch(`${env.mailpit}/api/v1/search?query=${encodeURIComponent(`to:${address}`)}`)
  if (!response.ok) throw new Error(`Mailpit : HTTP ${response.status}`)
  const body = (await response.json()) as { messages?: MailpitMessage[] }
  return body.messages ?? []
}

/** Attend un message dont l'objet vérifie le filtre ; renvoie son objet. */
export function subjectOfMailTo(address: string, matches: (subject: string) => boolean, what: string) {
  return eventually(async () => (await messagesTo(address)).find((m) => matches(m.Subject))?.Subject, what)
}

/** Le code de connexion est dans l'objet du message (« 123456 est votre code Butiki »). */
export async function signInCodeFor(address: string): Promise<string> {
  const subject = await subjectOfMailTo(address, (s) => /^\d{6}\b/.test(s), `le code de connexion de ${address}`)
  return subject.slice(0, 6)
}
