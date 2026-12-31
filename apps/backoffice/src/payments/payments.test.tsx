import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { alpha3, countryOptions } from "./nationalities"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const ACCOUNT = `/shops/${SHOP_ID}/payment-account`
const COMPLIANCE_URL = "https://business.jeko.africa/verification/c-1"

type Handler = (request: Request) => Response | Promise<Response>

const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  Response.json({ status, code, ...extra }, { status, headers: { "Content-Type": "application/problem+json" } })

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

const options = {
  cities: [{ id: "abidjan", name: "Abidjan", municipalities: [{ id: "cocody", name: "Cocody" }] }],
  categories: [{ id: "retail", name: "Commerce", activities: [{ id: "clothing", name: "Vêtements" }] }],
}

const account =
  (status: string, extra: Record<string, unknown> = {}) =>
  () =>
    Response.json({ status, ...extra })

const base = {
  "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID }),
  [`GET /shops/${SHOP_ID}`]: () =>
    Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT", country: "CI" }),
  [`GET ${ACCOUNT}`]: account("NOT_STARTED"),
  [`GET ${ACCOUNT}/options`]: () => Response.json(options),
}

const user = userEvent.setup({ delay: null })
const open = () => render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/paiements"] })} />)

async function choose(label: string, option: string) {
  await user.click(screen.getByRole("combobox", { name: label }))
  await user.click(await screen.findByRole("option", { name: option }))
}

async function fillForm() {
  await user.type(await screen.findByLabelText("Numéro Wave"), "0701020304")
  await user.type(screen.getByLabelText("Nom"), "Koné")
  await user.type(screen.getByLabelText("Prénoms"), "Awa")
  await choose("Sexe", "Femme")
  await user.type(screen.getByLabelText("Date de naissance"), "1990-01-15")
  await user.type(screen.getByLabelText("Lieu de naissance"), "Bouaké")
  await user.type(screen.getByLabelText("Téléphone"), "0700000000")
  await user.type(screen.getByLabelText("Ville"), "Abidjan")
  await user.type(screen.getByLabelText("Commune ou quartier"), "Cocody")
  await user.type(screen.getByLabelText("Adresse"), "Rue des Jardins")
  await user.type(screen.getByLabelText("Adresse de l’activité"), "Rue des Jardins")
  await choose("Secteur", "Commerce")
  await choose("Activité exercée", "Vêtements")
  await choose("Ville de l’activité", "Abidjan")
  await choose("Commune de l’activité", "Cocody")
  await user.type(screen.getByLabelText("Ventes par an, au moins"), "1000000")
  await user.type(screen.getByLabelText("Ventes par an, au plus"), "2000000")
}

const send = () => user.click(screen.getByRole("button", { name: "Enregistrer et vérifier mon identité" }))

afterEach(() => vi.unstubAllGlobals())

describe("paiements", () => {
  it("envoie le formulaire puis propose la page de vérification", async () => {
    const api = fakeApi({
      ...base,
      [`POST ${ACCOUNT}`]: account("KYC_PENDING", {
        payoutNumberMasked: "+225********04",
        complianceUrl: COMPLIANCE_URL,
      }),
    })
    open()

    expect(await screen.findByText("À compléter")).toBeInTheDocument()
    await fillForm()
    await send()

    expect(await screen.findByRole("link", { name: "Ouvrir la vérification" })).toHaveAttribute("href", COMPLIANCE_URL)
    expect(screen.getByText("Vérification en cours")).toBeInTheDocument()
    expect(screen.getByText("Numéro Wave : +225********04", { normalizer: (s) => s.replace(/\s/g, " ") }))
    expect(screen.queryByLabelText("Numéro Wave")).not.toBeInTheDocument()
    expect(await api.find(`POST ${ACCOUNT}`)!.json()).toEqual({
      payoutNumber: "+2250701020304",
      owner: {
        phone: "+2250700000000",
        firstName: "Awa",
        lastName: "Koné",
        sex: "F",
        birthDate: "1990-01-15",
        birthPlace: "Bouaké",
        nationality: "CIV",
        countryOfResidence: "CIV",
        city: "Abidjan",
        municipality: "Cocody",
        address: "Rue des Jardins",
      },
      business: {
        name: "Chez Awa",
        category: "retail",
        categoryActivity: "clothing",
        city: "abidjan",
        municipality: "cocody",
        address: "Rue des Jardins",
        estimatedRevenueLow: 1000000,
        estimatedRevenueHigh: 2000000,
      },
    })
  })

  it("signale les champs manquants sans rien envoyer", async () => {
    const api = fakeApi(base)
    open()

    await screen.findByLabelText("Numéro Wave")
    await send()

    expect(screen.getAllByText("Ce champ est obligatoire.").length).toBeGreaterThan(5)
    expect(screen.getAllByText("Le numéro doit avoir 10 chiffres.")).toHaveLength(2)
    expect(api.find(`POST ${ACCOUNT}`)).toBeUndefined()
  })

  it("demande le code envoyé au nouveau numéro avant de le remplacer", async () => {
    const sent: unknown[] = []
    const api = fakeApi({
      ...base,
      [`POST ${ACCOUNT}`]: async (request) => {
        const body = (await request.json()) as { payoutNumberCode?: string }
        sent.push(body.payoutNumberCode)
        return body.payoutNumberCode
          ? Response.json({ status: "KYC_PENDING" })
          : problem(409, "payment-account.number-code-required")
      },
      [`POST ${ACCOUNT}/number-code`]: () => new Response(null, { status: 204 }),
    })
    open()

    await fillForm()
    await send()
    await user.type(await screen.findByLabelText("Code reçu par SMS"), "123456")
    expect(await api.find(`POST ${ACCOUNT}/number-code`)!.json()).toEqual({ payoutNumber: "+2250701020304" })
    await send()

    expect(await screen.findByText("Vérification en cours")).toBeInTheDocument()
    expect(sent).toEqual([undefined, "123456"])
  })

  it("fait confirmer l’identité puis renvoie le formulaire une seule fois", async () => {
    let confirmed = false
    let posts = 0
    fakeApi({
      ...base,
      "GET /me": () =>
        Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID, mfaEnabled: true }),
      "POST /auth/2fa/verify": () => {
        confirmed = true
        return Response.json({ accountId: "a", expiresIn: 900 })
      },
      [`POST ${ACCOUNT}`]: () => {
        posts++
        return confirmed ? Response.json({ status: "KYC_PENDING" }) : problem(403, "auth.reauthentication-required")
      },
    })
    open()

    await fillForm()
    await send()
    await user.type(await screen.findByLabelText(/code/i, { selector: "#reauth-code" }), "123456")
    await user.click(screen.getByRole("button", { name: "Vérifier" }))

    expect(await screen.findByText("Vérification en cours")).toBeInTheDocument()
    expect(posts).toBe(2)
  })

  it("renvoie vers l’assistance quand un compte de paiement existe déjà pour ce numéro", async () => {
    fakeApi({ ...base, [`POST ${ACCOUNT}`]: () => problem(409, "payment-account.jeko-account-exists") })
    open()

    await fillForm()
    await send()

    expect(await screen.findByText(/a déjà un compte de paiement/)).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Contacter l’assistance" })).toBeInTheDocument()
    expect(screen.queryByText(/Jèko/i)).not.toBeInTheDocument()
  })

  it("propose de réessayer après un refus", async () => {
    const api = fakeApi({
      ...base,
      [`GET ${ACCOUNT}`]: account("KYC_FAILED"),
      [`POST ${ACCOUNT}/compliance`]: account("KYC_PENDING", { complianceUrl: COMPLIANCE_URL }),
    })
    open()

    expect(await screen.findByText("Vérification refusée (réessayer)")).toBeInTheDocument()
    await user.click(screen.getByRole("button", { name: "Réessayer" }))

    expect(await screen.findByRole("link", { name: "Ouvrir la vérification" })).toHaveAttribute("href", COMPLIANCE_URL)
    expect(api.find(`POST ${ACCOUNT}/compliance`)).toBeDefined()
  })

  it.each([
    ["READY", "Prêt"],
    ["SUSPENDED", "Suspendu"],
    ["CLOSED", "Fermé"],
  ])("affiche le statut %s sans formulaire", async (status, label) => {
    const api = fakeApi({ ...base, [`GET ${ACCOUNT}`]: account(status) })
    open()

    expect(await screen.findByText(label)).toBeInTheDocument()
    expect(screen.queryByLabelText("Numéro Wave")).not.toBeInTheDocument()
    expect(api.find(`GET ${ACCOUNT}/options`)).toBeUndefined()
  })

  it("est réservé au propriétaire", async () => {
    fakeApi({ ...base, [`GET ${ACCOUNT}`]: () => problem(403, "auth.forbidden") })
    open()

    expect(await screen.findByText(/Seul le propriétaire/)).toBeInTheDocument()
  })

  it("dit que le pays n’est pas encore ouvert", async () => {
    fakeApi({ ...base, [`GET ${ACCOUNT}/options`]: () => problem(409, "payment-account.country-unavailable") })
    open()

    await waitFor(() => expect(screen.getByText(/pas encore disponible dans votre pays/)).toBeInTheDocument())
  })
})

describe("nationalités", () => {
  it("envoie un code à trois lettres", () => {
    expect(alpha3("CI")).toBe("CIV")
    expect(countryOptions("fr")).toContainEqual({ value: "SEN", label: "Sénégal" })
  })
})
