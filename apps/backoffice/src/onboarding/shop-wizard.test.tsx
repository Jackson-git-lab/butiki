import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

type Handler = (request: Request) => Response | Promise<Response>

const ACCOUNT_ID = "0193a8f2-7c1e-7d4a-9b1c-2f3e4d5c6b7a"
const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"

const problem = (status: number, code: string) =>
  Response.json({ status, code }, { status, headers: { "Content-Type": "application/problem+json" } })

const me =
  (extra: Record<string, unknown> = {}) =>
  () =>
    Response.json({ accountId: ACCOUNT_ID, email: "awa@example.com", roles: ["CUSTOMER"], ...extra })

/** Fausse API derrière fetch : « MÉTHODE /chemin » → réponse. Sans réponse prévue : 401. */
function fakeApi(handlers: Record<string, Handler>) {
  const requests: Request[] = []
  const keyOf = (r: Request) => `${r.method} ${new URL(r.url).pathname.replace(/^\/api/, "")}`
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      requests.push(request.clone())
      if (keyOf(request) === "GET /auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      const handler = handlers[keyOf(request)]
      return handler ? handler(request) : problem(401, "auth.required")
    }),
  )
  return { find: (key: string) => requests.find((r) => keyOf(r) === key) }
}

const user = userEvent.setup({ delay: null })
const continueButton = () => screen.getByRole("button", { name: "Continuer" })

function renderAt(path: string) {
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)
}

const available = () => Response.json({ slug: "chez-awa", available: true })

beforeEach(() => {
  localStorage.clear()
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe("assistant de création de boutique", () => {
  it("saute le téléphone quand aucun SMS ne peut partir", async () => {
    fakeApi({ "GET /me": me(), "GET /auth/methods": () => Response.json({ phone: false }) })
    renderAt("/bienvenue/boutique")

    expect(await screen.findByRole("heading", { name: "Le nom de votre boutique" })).toBeInTheDocument()
    expect(screen.getByText("Étape 3 sur 8")).toBeInTheDocument()
  })

  it("crée la boutique de bout en bout quand le compte a déjà un numéro", async () => {
    const api = fakeApi({
      "GET /me": me({ phone: "+2250712345678" }),
      "GET /shops/slug-available": available,
      "POST /shops": () =>
        Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT" }, { status: 201 }),
      "POST /auth/refresh": () => Response.json({ accountId: ACCOUNT_ID }),
    })
    renderAt("/bienvenue/boutique")

    expect(await screen.findByRole("heading", { name: "Le nom de votre boutique" })).toBeInTheDocument()
    expect(screen.getByText("Étape 3 sur 8")).toBeInTheDocument()

    await user.type(screen.getByLabelText("Nom de la boutique"), "Chez Awa")
    expect(screen.getByLabelText("Nom de la boutique")).toHaveValue("Chez Awa")
    expect(screen.getByLabelText("Adresse de la boutique")).toHaveValue("chez-awa")
    expect(await screen.findByText("Adresse disponible")).toBeInTheDocument()
    await user.click(continueButton())

    await user.click(await screen.findByLabelText("Alimentation"))
    await user.click(continueButton())
    await user.click(await screen.findByLabelText(/Marché/))
    await user.click(continueButton())
    await user.click(await screen.findByLabelText("Vert canard"))
    await user.click(screen.getByRole("button", { name: "Passer cette étape" }))

    await user.type(await screen.findByLabelText("Nom du produit"), "Attiéké 1 kg")
    await user.type(screen.getByLabelText("Prix"), "1500")
    expect(screen.getByLabelText("Prix")).toHaveValue("1\u202f500")
    await user.click(continueButton())

    await user.click(await screen.findByLabelText("Paiement à la livraison"))
    await user.click(screen.getByRole("button", { name: "Terminer" }))

    expect(await screen.findByRole("heading", { name: "Chez Awa est prête" })).toBeInTheDocument()
    expect(await api.find("POST /shops")!.json()).toEqual({
      name: "Chez Awa",
      slug: "chez-awa",
      category: "FOOD",
      template: "GROCERY",
      country: "CI",
      primaryColor: "#0f766e",
    })
    expect(api.find("POST /auth/refresh")).toBeDefined()
    expect(localStorage.getItem(`butiki.assistant.${ACCOUNT_ID}`)).toBeNull()
    expect(JSON.parse(localStorage.getItem(`butiki.boutique.${SHOP_ID}.a-configurer`)!)).toEqual({
      productName: "Attiéké 1 kg",
      productPrice: 1500,
      cashOnDelivery: true,
    })
  })

  it("laisse choisir le pays quand le compte a déjà un numéro", async () => {
    const api = fakeApi({
      "GET /me": me({ phone: "+2250712345678" }),
      "GET /shops/slug-available": available,
    })
    renderAt("/bienvenue/boutique")

    await screen.findByRole("heading", { name: "Le nom de votre boutique" })
    // Le sélecteur est présent à l'étape du nom ; seul pays ouvert pour l'instant : Côte d'Ivoire.
    expect(screen.getByLabelText("Pays de la boutique")).toHaveTextContent("Côte d’Ivoire")
    expect(api.find("POST /shops")).toBeUndefined()
  })

  it("vérifie le numéro d'un compte ouvert par e-mail", async () => {
    const api = fakeApi({
      "GET /me": me(),
      "POST /me/phone": () => Response.json({ expiresInSeconds: 300, resendInSeconds: 60 }, { status: 202 }),
      "POST /me/phone/verify": () => problem(409, "phone.taken"),
    })
    renderAt("/bienvenue/boutique")

    expect(await screen.findByRole("heading", { name: "Vérifiez votre numéro" })).toBeInTheDocument()
    await user.type(screen.getByLabelText("Numéro de téléphone"), "07 12 34 56 78")
    await user.click(screen.getByRole("button", { name: "Recevoir le code" }))

    expect(await screen.findByRole("heading", { name: "Code de vérification" })).toBeInTheDocument()
    expect(await api.find("POST /me/phone")!.json()).toEqual({ phone: "+2250712345678" })
    await user.type(screen.getByLabelText("Code à 6 chiffres"), "123456")
    await user.click(continueButton())

    expect(await screen.findByText(/Ce numéro est déjà lié à un autre compte Butiki/)).toBeInTheDocument()
    expect(screen.getByText("Étape 2 sur 8")).toBeInTheDocument()
  })

  it("refuse une adresse déjà prise", async () => {
    fakeApi({
      "GET /me": me({ phone: "+2250712345678" }),
      "GET /shops/slug-available": () => Response.json({ slug: "chez-awa", available: false, reason: "TAKEN" }),
    })
    renderAt("/bienvenue/boutique")

    await user.type(await screen.findByLabelText("Nom de la boutique"), "Chez Awa")
    await user.click(continueButton())

    expect(await screen.findByText(/Cette adresse est déjà prise/)).toBeInTheDocument()
    expect(screen.getByText("Étape 3 sur 8")).toBeInTheDocument()
  })

  it("demande le code de validation avant d'envoyer le SMS, puis reprend", async () => {
    let confirmed = false
    fakeApi({
      "GET /me": me({ mfaEnabled: true }),
      "GET /auth/methods": () => Response.json({ phone: true }),
      "POST /me/phone": () =>
        confirmed
          ? Response.json({ expiresInSeconds: 300, resendInSeconds: 60 }, { status: 202 })
          : problem(403, "auth.reauthentication-required"),
      "POST /auth/2fa/verify": () => {
        confirmed = true
        return Response.json({ accountId: ACCOUNT_ID, expiresInSeconds: 900 })
      },
    })
    renderAt("/bienvenue/boutique")

    await user.type(await screen.findByLabelText("Numéro de téléphone"), "0712345678")
    await user.click(screen.getByRole("button", { name: "Recevoir le code" }))
    await user.type(await screen.findByLabelText("Code à 6 chiffres", { selector: "#reauth-code" }), "123456")
    await user.click(screen.getByRole("button", { name: "Vérifier" }))

    expect(await screen.findByText("Étape 2 sur 8")).toBeInTheDocument()
  })

  it("sans validation en deux étapes, propose de se reconnecter", async () => {
    const api = fakeApi({
      "GET /me": me(),
      "GET /auth/methods": () => Response.json({ phone: true }),
      "POST /me/phone": () => problem(403, "auth.reauthentication-required"),
      "POST /auth/logout": () => new Response(null, { status: 204 }),
    })
    renderAt("/bienvenue/boutique")

    await user.type(await screen.findByLabelText("Numéro de téléphone"), "0712345678")
    await user.click(screen.getByRole("button", { name: "Recevoir le code" }))
    await user.click(await screen.findByRole("button", { name: "Se reconnecter" }))

    await vi.waitFor(() => expect(api.find("POST /auth/logout")).toBeDefined())
  })

  it("reprend là où on s'était arrêté", async () => {
    localStorage.setItem(
      `butiki.assistant.${ACCOUNT_ID}`,
      JSON.stringify({ step: 5, name: "Chez Awa", category: "FOOD", template: "FASHION" }),
    )
    fakeApi({ "GET /me": me({ phone: "+2250712345678" }) })
    renderAt("/bienvenue/boutique")

    expect(await screen.findByRole("heading", { name: "Choisissez un modèle" })).toBeInTheDocument()
    expect(screen.getByLabelText(/Élégance/)).toBeChecked()
  })

  it("remplace un pays fermé à l'inscription gardé dans le brouillon", async () => {
    localStorage.setItem(`butiki.assistant.${ACCOUNT_ID}`, JSON.stringify({ step: 1, countryCode: "SN" }))
    fakeApi({ "GET /me": me() })
    renderAt("/bienvenue/boutique")

    expect(await screen.findByRole("heading", { name: "Vérifiez votre numéro" })).toBeInTheDocument()
    expect(screen.getByText("+225")).toBeInTheDocument()
  })

  it("renvoie vers la création du compte sans session", async () => {
    fakeApi({})
    renderAt("/bienvenue/boutique")

    expect(await screen.findByRole("heading", { name: "Créez votre boutique" })).toBeInTheDocument()
  })
})
