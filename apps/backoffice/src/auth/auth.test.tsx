import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { getI18n } from "react-i18next"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { lockedMessage } from "./messages"

type Handler = (request: Request) => Response | Promise<Response>

const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  Response.json(
    { type: "about:blank", status, code, ...extra },
    { status, headers: { "Content-Type": "application/problem+json" } },
  )

/** Fausse API derrière fetch : « MÉTHODE /chemin » → réponse. Sans réponse prévue : 401 (pas connecté). */
function fakeApi(handlers: Record<string, Handler> = {}) {
  const requests: Request[] = []
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const key = `${request.method} ${new URL(request.url).pathname.replace(/^\/api/, "")}`
      requests.push(request)
      if (key === "GET /auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      const handler = handlers[key]
      return handler ? handler(request) : problem(401, "auth.required")
    }),
  )
  return {
    requests,
    find: (key: string) => requests.find((r) => `${r.method} ${new URL(r.url).pathname.replace(/^\/api/, "")}` === key),
  }
}

// Sans pause entre les touches : la saisie reste réaliste (événements clavier) mais rapide.
const user = userEvent.setup({ delay: null })

const sent = () => Response.json({ expiresInSeconds: 300, resendInSeconds: 60 }, { status: 202 })

function renderAt(path: string) {
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)
}

async function askCodeForPhone(number = "07 12 34 56 78") {
  await user.click(await screen.findByRole("button", { name: "Continuer avec un numéro de téléphone" }))
  await user.type(screen.getByLabelText("Numéro de téléphone"), number)
  await user.click(screen.getByRole("button", { name: "Recevoir le code" }))
}

async function enterCode(code: string) {
  await user.type(await screen.findByLabelText("Code à 6 chiffres"), code)
  await user.click(screen.getByRole("button", { name: "Valider" }))
}

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=; max-age=0; path=/"
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe("se connecter", () => {
  it("propose Google, l'e-mail et le téléphone", async () => {
    fakeApi()
    renderAt("/connexion")

    expect(screen.getByRole("heading", { name: "Se connecter" })).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Continuer avec Google" })).toHaveAttribute(
      "href",
      "http://localhost/api/auth/google?redirect=%2Fconnexion",
    )
    expect(screen.getByRole("button", { name: "Continuer avec un e-mail" })).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Créer ma boutique" })).toHaveAttribute("href", "/bienvenue")
  })

  it("ne propose pas le téléphone quand aucun SMS ne peut partir", async () => {
    const api = fakeApi({ "GET /auth/methods": () => Response.json({ phone: false }) })
    renderAt("/connexion")

    await vi.waitFor(() => expect(api.find("GET /auth/methods")).toBeDefined())
    expect(await screen.findByRole("button", { name: "Continuer avec un e-mail" })).toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Continuer avec un numéro de téléphone" })).not.toBeInTheDocument()
  })

  it("refuse un numéro incomplet sans appeler l'API", async () => {
    const api = fakeApi()
    renderAt("/connexion")

    await askCodeForPhone("07 12")

    expect(await screen.findByText(/Le numéro doit avoir 10 chiffres/)).toBeInTheDocument()
    expect(api.find("POST /auth/otp")).toBeUndefined()
  })

  it("envoie le code par SMS, avec le jeton CSRF, puis attend le code", async () => {
    const api = fakeApi({ "POST /auth/otp": sent })
    renderAt("/connexion")

    await askCodeForPhone()

    expect(await screen.findByText(/Code envoyé par SMS au/)).toHaveTextContent("+225 07 12 34 56 78")
    expect(screen.getByText(/Nouveau code dans 60/)).toBeInTheDocument()
    const request = api.find("POST /auth/otp")!
    expect(await request.json()).toEqual({ phone: "+2250712345678" })
    expect(request.headers.get("X-XSRF-TOKEN")).toBe("jeton-csrf")
  })

  it("compte les essais quand le code est faux", async () => {
    fakeApi({
      "POST /auth/otp": sent,
      "POST /auth/otp/verify": () => problem(400, "otp.invalid", { remainingAttempts: 4 }),
    })
    renderAt("/connexion")
    await askCodeForPhone()

    await enterCode("123456")

    expect(await screen.findByText("Code incorrect. Il vous reste 4 essais.")).toBeInTheDocument()
    expect(screen.getByLabelText("Code à 6 chiffres")).toHaveValue("")
  })

  it("bloque après trop d'essais", async () => {
    fakeApi({
      "POST /auth/otp": sent,
      "POST /auth/otp/verify": () => problem(429, "otp.locked", { retryAfterSeconds: 900 }),
    })
    renderAt("/connexion")
    await askCodeForPhone()

    await enterCode("123456")

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Trop d’essais. Par sécurité, réessayez dans 15 minutes.",
    )
    expect(screen.queryByLabelText("Code à 6 chiffres")).not.toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Valider" })).toBeDisabled()
  })

  it("ouvre le tableau de bord avec le bon code", async () => {
    fakeApi({
      "POST /auth/otp": sent,
      "POST /auth/otp/verify": () => Response.json({ accountId: "a", newAccount: false, expiresInSeconds: 900 }),
    })
    renderAt("/connexion")
    await askCodeForPhone()

    await enterCode("123456")

    expect(await screen.findByRole("heading", { name: /^(Bonjour|Bonsoir)$/ })).toBeInTheDocument()
  })

  it("se connecte par e-mail et explique le refus d'une adresse temporaire", async () => {
    const api = fakeApi({ "POST /auth/email": () => problem(400, "email.disposable") })
    renderAt("/connexion")

    await user.click(screen.getByRole("button", { name: "Continuer avec un e-mail" }))
    await user.type(screen.getByLabelText("Adresse e-mail"), "Awa@Yopmail.com")
    await user.click(screen.getByRole("button", { name: "Recevoir le code" }))

    expect(await screen.findByText(/adresses e-mail temporaires ne sont pas acceptées/)).toBeInTheDocument()
    expect(await api.find("POST /auth/email")!.json()).toEqual({ email: "awa@yopmail.com" })
  })

  it("prévient quand il n'y a pas de connexion internet", async () => {
    fakeApi({
      "POST /auth/otp": () => {
        throw new TypeError("Failed to fetch")
      },
    })
    renderAt("/connexion")

    await askCodeForPhone()

    expect(await screen.findByText(/Pas de connexion internet/)).toBeInTheDocument()
  })

  it("affiche l'erreur rapportée par le retour de Google", async () => {
    const api = fakeApi()
    renderAt("/connexion?auth_error=google.cancelled")

    expect(await screen.findByRole("alert")).toHaveTextContent("Connexion avec Google annulée.")
    expect(api.find("GET /me")).toBeUndefined()
  })

  it("va au tableau de bord si une session est déjà ouverte", async () => {
    fakeApi({ "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER"] }) })
    renderAt("/connexion")

    expect(await screen.findByRole("heading", { name: /^(Bonjour|Bonsoir)$/ })).toBeInTheDocument()
  })
})

describe("créer sa boutique", () => {
  it("commence par le compte, avec retour de Google sur /bienvenue", () => {
    fakeApi()
    renderAt("/bienvenue")

    expect(screen.getByRole("heading", { name: "Créez votre boutique" })).toBeInTheDocument()
    expect(screen.getByText("Essai gratuit de 14 jours, sans carte bancaire.")).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Continuer avec Google" })).toHaveAttribute(
      "href",
      "http://localhost/api/auth/google?redirect=%2Fbienvenue",
    )
    expect(screen.getByRole("link", { name: "Se connecter" })).toHaveAttribute("href", "/connexion")
  })
})

describe("textes", () => {
  it("donne la durée de blocage en heures au-delà d'une heure, dans la langue choisie", async () => {
    const t = getI18n().t
    expect(lockedMessage(2 * 3600, t)).toBe("Trop d’essais. Par sécurité, réessayez dans 2 heures.")
    await getI18n().changeLanguage("en")
    expect(lockedMessage(60, getI18n().t)).toBe("Too many attempts. For your security, try again in 1 minute.")
  })
})
