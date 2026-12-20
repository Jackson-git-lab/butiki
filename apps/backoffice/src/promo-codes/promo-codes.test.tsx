import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { fromIso, normalizeCode, toIso } from "./promo-api"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const ORDER_ID = "0193a8f2-7c1e-7d4a-9b1c-dddddddddddd"
const PROMO_ID = "0193a8f2-7c1e-7d4a-9b1c-eeeeeeeeeeee"
const OTHER_ID = "0193a8f2-7c1e-7d4a-9b1c-ffffffffffff"

const promo = (extra: Record<string, unknown> = {}) => ({
  id: PROMO_ID,
  code: "BIENVENUE10",
  kind: "PERCENT",
  percentOff: 10,
  maxDiscountAmount: 5000,
  currency: "XOF",
  minOrderAmount: 10000,
  startsAt: "2026-12-01T08:00:00Z",
  maxUses: 100,
  usedCount: 12,
  active: true,
  status: "ACTIVE",
  version: 3,
  createdAt: "2026-11-30T10:00:00Z",
  ...extra,
})
const fixed = promo({
  id: OTHER_ID,
  code: "NOEL-5000",
  kind: "FIXED",
  percentOff: undefined,
  maxDiscountAmount: undefined,
  amountOff: 5000,
  minOrderAmount: 0,
  maxUses: undefined,
  usedCount: 0,
  active: false,
  status: "INACTIVE",
})

type Handler = (request: Request) => Response | Promise<Response>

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
      return handler ? handler(request) : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
  return {
    all: (key: string) => requests.filter((r) => keyOf(r) === key),
    find: (key: string) => requests.find((r) => keyOf(r) === key),
  }
}

const base = {
  "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID }),
  [`GET /shops/${SHOP_ID}`]: () =>
    Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT", country: "CI", currency: "XOF" }),
  [`GET /shops/${SHOP_ID}/legal`]: () =>
    Response.json({ sellerName: "Awa", address: "Cocody", email: "a@b.ci", phone: "+2250700000000" }),
}

const listKey = `GET /shops/${SHOP_ID}/promo-codes`
const createKey = `POST /shops/${SHOP_ID}/promo-codes`
const itemKey = `/shops/${SHOP_ID}/promo-codes/${PROMO_ID}`
const user = userEvent.setup({ delay: null })
const open = (path = "/codes-promo") =>
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)

afterEach(() => vi.unstubAllGlobals())

describe("liste des codes promo", () => {
  it("affiche code, valeur, utilisations, période et statut, et filtre par statut", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: (r) => {
        const status = new URL(r.url).searchParams.get("status")
        return Response.json(status === "inactive" ? [fixed] : [promo(), fixed])
      },
    })
    open()

    const row = (await screen.findByText("BIENVENUE10")).closest("li")!
    expect(within(row).getByText("Actif")).toBeInTheDocument()
    expect(within(row).getByText(/Pourcentage\s:\s10\s%, plafonné à 5.000/)).toBeInTheDocument()
    expect(within(row).getByText("12 / 100")).toBeInTheDocument()
    expect(within(row).getByText(/dès 10.000.+Depuis le/)).toBeInTheDocument()
    const other = screen.getByText("NOEL-5000").closest("li")!
    expect(within(other).getByText("Inactif")).toBeInTheDocument()
    expect(within(other).getByText("0 / ∞")).toBeInTheDocument()

    await user.click(screen.getByRole("button", { name: "Inactifs" }))
    await waitFor(() => expect(screen.queryByText("BIENVENUE10")).not.toBeInTheDocument())
    expect(new URL(api.all(listKey).at(-1)!.url).searchParams.get("status")).toBe("inactive")
    expect(screen.getByRole("button", { name: "Inactifs" })).toHaveAttribute("aria-pressed", "true")
  })

  it("active et désactive un code", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: () => Response.json([promo(), fixed]),
      [`POST ${itemKey}/deactivate`]: () => Response.json(promo({ active: false, status: "INACTIVE" })),
      [`POST /shops/${SHOP_ID}/promo-codes/${OTHER_ID}/activate`]: () => Response.json(promo({ id: OTHER_ID })),
    })
    open()
    await screen.findByText("BIENVENUE10")

    await user.click(screen.getByRole("button", { name: "Désactiver le code BIENVENUE10" }))
    await waitFor(() => expect(api.find(`POST ${itemKey}/deactivate`)).toBeDefined())
    await user.click(screen.getByRole("button", { name: "Activer le code NOEL-5000" }))
    await waitFor(() => expect(api.find(`POST /shops/${SHOP_ID}/promo-codes/${OTHER_ID}/activate`)).toBeDefined())
    // La liste est relue après chaque changement.
    await waitFor(() => expect(api.all(listKey).length).toBeGreaterThanOrEqual(3))
  })
})

describe("création", () => {
  it("crée un code en pourcentage après validation, avec le décalage horaire du navigateur", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: () => Response.json([]),
      [createKey]: async (r) => Response.json({ ...promo(), ...(await r.json()) }, { status: 201 }),
    })
    open()
    await user.click(await screen.findByRole("button", { name: /Créer un code/ }))
    const dialog = await screen.findByRole("dialog")

    await user.click(within(dialog).getByRole("button", { name: "Créer le code" }))
    expect(
      await within(dialog).findByText("Saisissez 3 à 32 caractères : lettres, chiffres ou tirets."),
    ).toBeInTheDocument()
    expect(within(dialog).getByText("Saisissez un pourcentage entre 1 et 100.")).toBeInTheDocument()
    expect(api.find(createKey)).toBeUndefined()

    const code = within(dialog).getByLabelText("Code")
    await user.type(code, "bienvenue 10!")
    expect(code).toHaveValue("BIENVENUE10")
    await user.type(
      within(dialog).getByLabelText("Pourcentage", { selector: "input[type=text], input:not([type])" }),
      "150",
    )
    await user.click(within(dialog).getByRole("button", { name: "Créer le code" }))
    expect(await within(dialog).findByText("Saisissez un pourcentage entre 1 et 100.")).toBeInTheDocument()
    expect(api.find(createKey)).toBeUndefined()

    const percent = within(dialog).getByLabelText("Pourcentage", { selector: "input[type=text], input:not([type])" })
    await user.clear(percent)
    await user.type(percent, "10")
    await user.type(within(dialog).getByLabelText("Remise maximale"), "5000")
    await user.type(within(dialog).getByLabelText("Commande minimale"), "10000")
    await user.type(within(dialog).getByLabelText("Utilisations au total"), "100")
    await user.type(within(dialog).getByLabelText("Utilisations par client"), "1")
    await user.type(within(dialog).getByLabelText("Début"), "2026-12-24T08:00")
    await user.type(within(dialog).getByLabelText("Fin"), "2026-12-31T23:30")
    await user.click(within(dialog).getByRole("button", { name: "Créer le code" }))

    await waitFor(() => expect(api.find(createKey)).toBeDefined())
    const body = await api.find(createKey)!.json()
    expect(body).toMatchObject({
      code: "BIENVENUE10",
      kind: "PERCENT",
      percentOff: 10,
      maxDiscountAmount: 5000,
      minOrderAmount: 10000,
      maxUses: 100,
      maxUsesPerCustomer: 1,
      active: true,
    })
    expect(body.amountOff).toBeUndefined()
    expect(body.startsAt).toMatch(/^2026-12-24T08:00:00[+-]\d{2}:\d{2}$/)
    expect(body.endsAt).toMatch(/^2026-12-31T23:30:00[+-]\d{2}:\d{2}$/)
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument())
  })

  it("crée un code à montant fixe et refuse une fin avant le début", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: () => Response.json([]),
      [createKey]: async (r) => Response.json({ ...fixed, ...(await r.json()) }, { status: 201 }),
    })
    open()
    await user.click(await screen.findByRole("button", { name: /Créer un code/ }))
    const dialog = await screen.findByRole("dialog")

    await user.click(within(dialog).getByRole("radio", { name: "Montant fixe" }))
    expect(within(dialog).queryByLabelText("Remise maximale")).not.toBeInTheDocument()
    await user.type(within(dialog).getByLabelText("Code"), "noel-5000")
    await user.click(within(dialog).getByRole("button", { name: "Créer le code" }))
    expect(await within(dialog).findByText("Saisissez un montant supérieur à zéro.")).toBeInTheDocument()

    await user.type(within(dialog).getByLabelText("Montant de la remise"), "5000")
    await user.type(within(dialog).getByLabelText("Début"), "2026-12-24T08:00")
    await user.type(within(dialog).getByLabelText("Fin"), "2026-12-23T08:00")
    await user.click(within(dialog).getByRole("button", { name: "Créer le code" }))
    expect(await within(dialog).findByText("La fin doit être après le début.")).toBeInTheDocument()
    expect(api.find(createKey)).toBeUndefined()

    await user.clear(within(dialog).getByLabelText("Fin"))
    await user.click(within(dialog).getByRole("switch", { name: /Actif dès la création/ }))
    await user.click(within(dialog).getByRole("button", { name: "Créer le code" }))
    await waitFor(() => expect(api.find(createKey)).toBeDefined())
    const body = await api.find(createKey)!.json()
    expect(body).toMatchObject({ code: "NOEL-5000", kind: "FIXED", amountOff: 5000, minOrderAmount: 0, active: false })
    expect(body.percentOff).toBeUndefined()
    expect(body.maxDiscountAmount).toBeUndefined()
    expect(body.endsAt).toBeUndefined()
  })

  it("annonce les champs refusés par l'API et un code déjà pris", async () => {
    let answer: Response = Response.json(
      { status: 400, code: "promo.invalid", fields: ["percentOff"] },
      { status: 400 },
    )
    fakeApi({ ...base, [listKey]: () => Response.json([]), [createKey]: () => answer.clone() })
    open()
    await user.click(await screen.findByRole("button", { name: /Créer un code/ }))
    const dialog = await screen.findByRole("dialog")
    await user.type(within(dialog).getByLabelText("Code"), "PROMO")
    await user.type(within(dialog).getByLabelText("Pourcentage", { selector: "input:not([type])" }), "10")
    await user.click(within(dialog).getByRole("button", { name: "Créer le code" }))
    const alert = await within(dialog).findByRole("alert")
    expect(alert).toHaveTextContent("Valeur refusée, vérifiez ce champ.")
    expect(within(dialog).getByLabelText("Pourcentage", { selector: "input:not([type])" })).toHaveAttribute(
      "aria-invalid",
      "true",
    )

    answer = Response.json({ status: 409, code: "promo.code-taken" }, { status: 409 })
    await user.click(within(dialog).getByRole("button", { name: "Créer le code" }))
    expect(await within(dialog).findByText("Ce code existe déjà dans votre boutique.")).toBeInTheDocument()
    expect(within(dialog).getByLabelText("Code")).toHaveAttribute("aria-invalid", "true")
  })
})

describe("modification", () => {
  it("envoie la version dans If-Match et verrouille le nom d'un code déjà utilisé", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: () => Response.json([promo()]),
      [`PUT ${itemKey}`]: async (r) => Response.json({ ...promo(), ...(await r.json()), version: 4 }),
    })
    open()
    await user.click(await screen.findByRole("button", { name: "Modifier le code BIENVENUE10" }))
    const dialog = await screen.findByRole("dialog")
    expect(within(dialog).getByLabelText("Code")).toBeDisabled()
    expect(within(dialog).getByRole("radio", { name: "Montant fixe" })).toBeDisabled()
    expect(within(dialog).getByLabelText("Pourcentage", { selector: "input:not([type])" })).toHaveValue("10")

    const percent = within(dialog).getByLabelText("Pourcentage", { selector: "input:not([type])" })
    await user.clear(percent)
    await user.type(percent, "15")
    await user.click(within(dialog).getByRole("button", { name: "Enregistrer" }))

    await waitFor(() => expect(api.find(`PUT ${itemKey}`)).toBeDefined())
    const request = api.find(`PUT ${itemKey}`)!
    expect(request.headers.get("If-Match")).toBe('"3"')
    expect(await request.json()).toMatchObject({ code: "BIENVENUE10", kind: "PERCENT", percentOff: 15 })
  })

  it("explique un conflit de version et recharge la liste", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: () => Response.json([promo()]),
      [`PUT ${itemKey}`]: () => Response.json({ status: 409, code: "promo.conflict" }, { status: 409 }),
    })
    open()
    await user.click(await screen.findByRole("button", { name: "Modifier le code BIENVENUE10" }))
    const dialog = await screen.findByRole("dialog")
    await user.click(within(dialog).getByRole("button", { name: "Enregistrer" }))

    expect(await within(dialog).findByRole("alert")).toHaveTextContent("modifié ailleurs")
    const before = api.all(listKey).length
    await user.click(within(dialog).getByRole("button", { name: "Recharger la liste" }))
    await waitFor(() => expect(api.all(listKey).length).toBe(before + 1))
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument())
  })
})

describe("suppression", () => {
  it("supprime un code jamais utilisé", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: () => Response.json([fixed]),
      [`DELETE /shops/${SHOP_ID}/promo-codes/${OTHER_ID}`]: () => new Response(null, { status: 204 }),
    })
    open()
    await user.click(await screen.findByRole("button", { name: "Modifier le code NOEL-5000" }))
    const dialog = await screen.findByRole("dialog")
    await user.click(within(dialog).getByRole("button", { name: "Supprimer" }))
    await user.click(within(dialog).getByRole("button", { name: "Confirmer la suppression" }))
    await waitFor(() => expect(api.find(`DELETE /shops/${SHOP_ID}/promo-codes/${OTHER_ID}`)).toBeDefined())
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument())
  })

  it("refuse de supprimer un code déjà utilisé et propose de le désactiver", async () => {
    const api = fakeApi({
      ...base,
      [listKey]: () => Response.json([promo()]),
      [`DELETE ${itemKey}`]: () => Response.json({ status: 409, code: "promo.in-use" }, { status: 409 }),
      [`POST ${itemKey}/deactivate`]: () => Response.json(promo({ active: false, status: "INACTIVE" })),
    })
    open()
    await user.click(await screen.findByRole("button", { name: "Modifier le code BIENVENUE10" }))
    const dialog = await screen.findByRole("dialog")
    await user.click(within(dialog).getByRole("button", { name: "Supprimer" }))
    await user.click(within(dialog).getByRole("button", { name: "Confirmer la suppression" }))

    const alert = await within(dialog).findByRole("alert")
    expect(alert).toHaveTextContent("a déjà servi")
    await user.click(within(alert).getByRole("button", { name: "Désactiver ce code" }))
    await waitFor(() => expect(api.find(`POST ${itemKey}/deactivate`)).toBeDefined())
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument())
  })
})

describe("remise sur la commande", () => {
  const order = (extra: Record<string, unknown> = {}) => ({
    id: ORDER_ID,
    number: "BK-1042",
    status: "PREPARING",
    paymentMethod: "CASH_ON_DELIVERY",
    createdAt: "2026-12-10T09:30:00Z",
    customer: { name: "Awa Traoré", phone: "+2250712345678" },
    delivery: { method: "HOME", area: "Koumassi", feeAmount: 1500, free: false },
    lines: [{ productId: "p1", name: "Robe wax", quantity: 2, unitPriceAmount: 10000, totalAmount: 20000 }],
    subtotalAmount: 20000,
    deliveryAmount: 1500,
    discountAmount: 0,
    totalAmount: 21500,
    currency: "XOF",
    history: [{ to: "PENDING_PAYMENT", actor: "CUSTOMER", changedAt: "2026-12-10T09:30:00Z" }],
    nextStatuses: [],
    ...extra,
  })
  const orderKey = `GET /shops/${SHOP_ID}/orders/${ORDER_ID}`

  it("montre la ligne Remise et le code dans le détail", async () => {
    fakeApi({
      ...base,
      [orderKey]: () => Response.json(order({ discountAmount: 2000, promoCode: "BIENVENUE10", totalAmount: 19500 })),
    })
    open(`/commandes/${ORDER_ID}`)
    expect(await screen.findByText("Remise (BIENVENUE10)")).toBeInTheDocument()
    expect(screen.getByText(/−\s2.000/)).toBeInTheDocument()
  })

  it("n'ajoute pas de ligne sans remise", async () => {
    fakeApi({ ...base, [orderKey]: () => Response.json(order()) })
    open(`/commandes/${ORDER_ID}`)
    await screen.findByText("Robe wax")
    expect(screen.queryByText(/^Remise/)).not.toBeInTheDocument()
  })

  it("montre la remise sur le bon de commande", async () => {
    fakeApi({
      ...base,
      [orderKey]: () => Response.json(order({ discountAmount: 2000, promoCode: "BIENVENUE10", totalAmount: 19500 })),
    })
    open(`/commandes/${ORDER_ID}/bon`)
    const slip = await screen.findByTestId("delivery-slip")
    expect(within(slip).getByText("Remise (BIENVENUE10)")).toBeInTheDocument()
    expect(within(slip).getByText(/−\s2.000/)).toBeInTheDocument()
    expect(within(slip).getByText(/19.500/)).toBeInTheDocument()
  })
})

describe("aides", () => {
  it("normalise le code en majuscules sans caractère interdit", () => {
    expect(normalizeCode("noël 5-000!")).toBe("NOL5-000")
  })

  it("convertit les dates avec le décalage du navigateur", () => {
    const iso = toIso("2026-12-24T08:00")!
    expect(iso).toMatch(/^2026-12-24T08:00:00[+-]\d{2}:\d{2}$/)
    expect(fromIso(iso)).toBe("2026-12-24T08:00")
    expect(toIso("")).toBeUndefined()
    expect(fromIso(undefined)).toBe("")
  })
})
