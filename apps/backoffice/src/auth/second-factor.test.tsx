import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { getI18n } from "react-i18next"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

type Handler = () => Response

const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  Response.json({ status, code, ...extra }, { status, headers: { "Content-Type": "application/problem+json" } })

/**
 * Fausse API d'un compte avec la validation en deux étapes : le premier facteur ouvre une session restreinte, que
 * le code élève. Sans réponse prévue : 401.
 */
function fakeApi(initial: "none" | "restricted", handlers: Record<string, Handler> = {}) {
  const requests: Request[] = []
  const state: { session: "none" | "restricted" | "full" } = { session: initial }
  const key = (request: Request) => `${request.method} ${new URL(request.url).pathname.replace(/^\/api/, "")}`
  const signIn = () => {
    state.session = "restricted"
    return Response.json({ accountId: "a", newAccount: false, expiresInSeconds: 900 })
  }
  const defaults: Record<string, Handler> = {
    "GET /me": () =>
      state.session === "none"
        ? problem(401, "auth.required")
        : Response.json({ accountId: "a", mfaEnabled: true, mfaRequired: state.session === "restricted" }),
    "POST /auth/otp": () => Response.json({ resendInSeconds: 60 }),
    "POST /auth/email": () => Response.json({ resendInSeconds: 60 }),
    "POST /auth/otp/verify": signIn,
    "POST /auth/email/verify": signIn,
    "POST /auth/2fa/verify": () => {
      state.session = "full"
      return Response.json({ accountId: "a", expiresInSeconds: 900, recoveryCodesRemaining: 9 })
    },
    "POST /auth/logout": () => {
      state.session = "none"
      return new Response(null, { status: 204 })
    },
  }
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      requests.push(request)
      return (handlers[key(request)] ?? defaults[key(request)])?.() ?? problem(401, "auth.required")
    }),
  )
  return { calls: (wanted: string) => requests.filter((request) => key(request) === wanted) }
}

const user = userEvent.setup({ delay: null })

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<RouterProvider router={router} />)
  return router
}

const APP_CODE = "Code de l’application d’authentification"
const click = async (name: string) => user.click(await screen.findByRole("button", { name }))
const title = (name: string | RegExp) => screen.findByRole("heading", { name })
const codeScreen = () => title("Validation en deux étapes")
const home = () => title(/^(Bonjour|Bonsoir)$/)

async function enterAppCode(code: string) {
  await user.type(await screen.findByLabelText(APP_CODE), code)
  await click("Vérifier")
}

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe("validation en deux étapes", () => {
  it("demande le code de l'application après le code reçu par SMS", async () => {
    const api = fakeApi("none")
    renderAt("/connexion")

    await click("Continuer avec un numéro de téléphone")
    await user.type(screen.getByLabelText("Numéro de téléphone"), "07 12 34 56 78")
    await click("Recevoir le code")
    await user.type(await screen.findByLabelText("Code à 6 chiffres"), "123456")
    await click("Valider")

    await codeScreen()
    await enterAppCode("654321")

    expect(await home()).toBeInTheDocument()
    expect(await api.calls("POST /auth/2fa/verify")[0]!.json()).toEqual({ code: "654321" })
  })

  it("demande le code de l'application après le code reçu par e-mail", async () => {
    fakeApi("none")
    renderAt("/connexion")

    await click("Continuer avec un e-mail")
    await user.type(screen.getByLabelText("Adresse e-mail"), "awa@butiki.ci")
    await click("Recevoir le code")
    await user.type(await screen.findByLabelText("Code à 6 chiffres"), "123456")
    await click("Valider")

    await codeScreen()
    await enterAppCode("654321")

    expect(await home()).toBeInTheDocument()
  })

  it.each(["/connexion", "/bienvenue"])("demande le code au retour de Google sur %s", async (path) => {
    fakeApi("restricted")
    renderAt(path)

    expect(await codeScreen()).toBeInTheDocument()
  })

  it.each(["/commandes", "/commandes/o1/bon", "/partager/affiche", "/bienvenue/boutique"])(
    "ne monte rien sur %s avant le code, puis garde l'adresse",
    async (path) => {
      const api = fakeApi("restricted")
      const router = renderAt(path)

      await codeScreen()
      expect(api.calls("GET /me")).toHaveLength(1)
      await enterAppCode("654321")

      await vi.waitFor(() => expect(screen.queryByLabelText(APP_CODE)).not.toBeInTheDocument())
      expect(api.calls("POST /auth/2fa/verify")).toHaveLength(1)
      // L'assistant de création repart vers l'accueil si le compte a déjà une boutique ; ici il n'en a pas.
      expect(router.state.location.pathname).toBe(path)
    },
  )

  it("accepte un code de secours", async () => {
    const api = fakeApi("restricted")
    renderAt("/")

    await click("Utiliser un code de secours")
    await user.type(screen.getByLabelText("Code de secours"), "ABCD-EFGH-JKLM")
    await click("Vérifier")

    expect(await home()).toBeInTheDocument()
    expect(await api.calls("POST /auth/2fa/verify")[0]!.json()).toEqual({ recoveryCode: "ABCD-EFGH-JKLM" })
  })

  it("annonce un code faux, puis bloque la saisie", async () => {
    let attempts = 0
    fakeApi("restricted", {
      "POST /auth/2fa/verify": () =>
        attempts++
          ? problem(429, "mfa.locked", { retryAfterSeconds: 900 })
          : problem(400, "mfa.invalid-code", { remainingAttempts: 1 }),
    })
    renderAt("/")

    await enterAppCode("000000")
    expect(await screen.findByRole("alert")).toHaveTextContent("Il vous reste 1 essai.")

    await enterAppCode("000001")
    await vi.waitFor(() => expect(screen.getByRole("alert")).toHaveTextContent("réessayez dans 15 minutes"))
    expect(screen.getByLabelText(APP_CODE)).toBeDisabled()
  })

  it("revient à la connexion si la session a expiré avant le code", async () => {
    let alive = true
    fakeApi("restricted", {
      "GET /me": () => (alive ? Response.json({ mfaEnabled: true, mfaRequired: true }) : problem(401, "auth.required")),
      "POST /auth/2fa/verify": () => {
        alive = false
        return problem(401, "session.invalid")
      },
    })
    renderAt("/")

    await enterAppCode("123456")

    expect(await title("Se connecter")).toBeInTheDocument()
  })

  it("ouvre les pages si la validation a été désactivée entre-temps", async () => {
    const api = fakeApi("restricted", {
      "POST /auth/2fa/verify": () => problem(409, "mfa.not-enabled"),
      "POST /auth/refresh": () => Response.json({ accountId: "a", expiresInSeconds: 900 }),
    })
    renderAt("/")

    await enterAppCode("123456")

    expect(await home()).toBeInTheDocument()
    expect(api.calls("POST /auth/refresh")).not.toHaveLength(0)
  })

  it("permet de se déconnecter sans saisir le code", async () => {
    const api = fakeApi("restricted")
    renderAt("/")

    await click("Se déconnecter")

    expect(await title("Se connecter")).toBeInTheDocument()
    expect(api.calls("POST /auth/logout")).toHaveLength(1)
  })

  it("reste sur la saisie si la déconnexion échoue", async () => {
    fakeApi("restricted", { "POST /auth/logout": () => problem(503, "unavailable") })
    renderAt("/")

    await click("Se déconnecter")

    expect(await screen.findByRole("alert")).toHaveTextContent("votre session reste ouverte")
    expect(screen.getByLabelText(APP_CODE)).toBeInTheDocument()
  })

  it("se traduit en anglais", async () => {
    await getI18n().changeLanguage("en")
    fakeApi("restricted")
    renderAt("/")

    expect(await title("Two-step verification")).toBeInTheDocument()
    expect(screen.getByLabelText("Code from your authenticator app")).toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Use a recovery code" })).toBeInTheDocument()
  })
})
