import { File as BufferFile } from "node:buffer"
import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import { routes } from "../../routes"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const IMPORT = `POST /shops/${SHOP_ID}/products/import`
const TEMPLATE = `GET /shops/${SHOP_ID}/products/import/template.csv`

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
  return { all: (key: string) => requests.filter((r) => keyOf(r) === key) }
}

const me = () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID })
const shop = () => Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT" })
const template = () => new Response("reference;nom;prix\n", { headers: { "Content-Type": "text/csv" } })
const planBlocked = () => Response.json({ status: 403, code: "plan.feature-unavailable" }, { status: 403 })
const user = userEvent.setup({ delay: null })

const withErrors = {
  dryRun: true,
  totalLines: 3,
  created: 1,
  updated: 0,
  unchanged: 0,
  failed: 2,
  skipped: 0,
  categoriesCreated: ["Robes"],
  lines: [
    { line: 2, sku: "ROBE", status: "CREATED", errors: [], warnings: [] },
    {
      line: 3,
      sku: "BAD",
      status: "ERROR",
      errors: [{ column: "price", code: "invalid-number", message: "x" }],
      warnings: [],
    },
    {
      line: 4,
      sku: "F-1",
      status: "ERROR",
      errors: [{ column: "name", code: "formula", message: "x" }],
      warnings: [{ column: "image", code: "image-ignored", message: "x" }],
    },
  ],
}

function renderPage() {
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/produits/import"] })} />)
}

/** File de Node, vu comme un File du DOM pour le typage. */
const NodeFile = BufferFile as unknown as typeof File

const csv = (name = "produits.csv") =>
  new NodeFile(["reference;nom;prix\nROBE;Robe;15000\n"], name, { type: "text/csv" })
const fileInput = () => document.querySelector<HTMLInputElement>('input[type="file"]')!

beforeEach(async () => {
  // Vitest ne sait pas relire les octets d'un fichier jsdom (jsdom 31.3) quand un FormData jsdom passe dans une
  // requête : on utilise le FormData et le File de Node, que fetch comprend nativement.
  const NodeFormData = (
    await new Response("a=1", { headers: { "content-type": "application/x-www-form-urlencoded" } }).formData()
  ).constructor
  vi.stubGlobal("FormData", NodeFormData)
  // jsdom ne sait pas ouvrir un lien de téléchargement.
  HTMLAnchorElement.prototype.click = vi.fn()
  URL.createObjectURL = vi.fn(() => "blob:modele")
  URL.revokeObjectURL = vi.fn()
})

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe("import de produits", () => {
  it("invite à passer à l'offre Pro quand l'offre n'inclut pas l'import", async () => {
    fakeApi({ "GET /me": me, [`GET /shops/${SHOP_ID}`]: shop, [TEMPLATE]: planBlocked })
    renderPage()

    expect(await screen.findByText("L’import de produits est inclus dans l’offre Pro")).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Voir les offres" })).toHaveAttribute("href", "/offres")
    expect(document.querySelector('input[type="file"]')).toBeNull()
  })

  it("réserve l'import au propriétaire", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [TEMPLATE]: () => Response.json({ status: 403, code: "auth.forbidden" }, { status: 403 }),
    })
    renderPage()

    expect(
      await screen.findByText("Seul le propriétaire de la boutique peut importer des produits."),
    ).toBeInTheDocument()
  })

  it("simule l'import, liste les erreurs par ligne, puis importe après confirmation", async () => {
    const api = fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [TEMPLATE]: template,
      [IMPORT]: (request) =>
        new URL(request.url).searchParams.get("dryRun") === "true"
          ? Response.json(withErrors)
          : Response.json({ ...withErrors, dryRun: false, failed: 2 }),
    })
    renderPage()

    await user.click(await screen.findByRole("button", { name: "Télécharger le modèle" }))
    expect(URL.createObjectURL).toHaveBeenCalledTimes(1)
    expect(screen.getByRole("button", { name: "Vérifier le fichier" })).toBeDisabled()

    await user.upload(fileInput(), csv())
    expect(screen.getByText("Fichier choisi : produits.csv")).toBeInTheDocument()
    await user.click(screen.getByRole("button", { name: "Vérifier le fichier" }))

    expect(await screen.findByText("2 lignes en erreur.")).toBeInTheDocument()
    const table = screen.getByRole("table")
    const rows = within(table).getAllByRole("row")
    expect(within(rows[1]!).getByText("3")).toBeInTheDocument()
    expect(within(rows[1]!).getByText("Prix")).toBeInTheDocument()
    expect(within(rows[1]!).getByText("Nombre illisible.")).toBeInTheDocument()
    expect(within(table).getByText(/Ne peut pas commencer par/)).toBeInTheDocument()
    expect(within(table).getByText("Image non importée : ajoutez-la depuis la fiche du produit.")).toBeInTheDocument()
    expect(screen.getByText("Catégories créées : Robes")).toBeInTheDocument()
    expect(screen.getByText(/Les lignes en erreur ne seront pas importées/)).toBeInTheDocument()
    expect(api.all(IMPORT)).toHaveLength(1)
    expect(new URL(api.all(IMPORT)[0]!.url).searchParams.get("dryRun")).toBe("true")

    await user.click(screen.getByRole("button", { name: "Importer 1 produit" }))

    expect(await screen.findByRole("heading", { name: "Import terminé" })).toBeInTheDocument()
    expect(new URL(api.all(IMPORT)[1]!.url).searchParams.get("dryRun")).toBe("false")
    const form = await api.all(IMPORT)[1]!.formData()
    expect(await (form.get("file") as Blob).text()).toBe("reference;nom;prix\nROBE;Robe;15000\n")
    expect(screen.getByRole("link", { name: "Voir les produits" })).toHaveAttribute("href", "/produits")
  })

  it("annonce un fichier sans erreur et propose de l'importer", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [TEMPLATE]: template,
      [IMPORT]: () =>
        Response.json({
          ...withErrors,
          failed: 0,
          created: 3,
          categoriesCreated: [],
          lines: withErrors.lines.slice(0, 1),
        }),
    })
    renderPage()
    await screen.findByRole("button", { name: "Télécharger le modèle" })

    await user.upload(fileInput(), csv())
    await user.click(screen.getByRole("button", { name: "Vérifier le fichier" }))

    expect(await screen.findByText("Aucune erreur : le fichier est prêt à être importé.")).toBeInTheDocument()
    expect(screen.queryByRole("table")).toBeNull()
    expect(screen.getByRole("button", { name: "Importer 3 produits" })).toBeEnabled()
  })

  it("explique le refus du plafond de produits", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [TEMPLATE]: template,
      [IMPORT]: () =>
        Response.json({ status: 409, code: "catalog.quota-reached", remaining: 2, requested: 3 }, { status: 409 }),
    })
    renderPage()
    await screen.findByRole("button", { name: "Télécharger le modèle" })

    await user.upload(fileInput(), csv())
    await user.click(screen.getByRole("button", { name: "Vérifier le fichier" }))

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Votre offre n’accepte plus que 2 produits de plus, et le fichier en crée 3.",
    )
  })

  it("nomme les colonnes manquantes", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [TEMPLATE]: template,
      [IMPORT]: () =>
        Response.json({ status: 400, code: "import.missing-columns", columns: ["sku", "price"] }, { status: 400 }),
    })
    renderPage()
    await screen.findByRole("button", { name: "Télécharger le modèle" })

    await user.upload(fileInput(), csv())
    await user.click(screen.getByRole("button", { name: "Vérifier le fichier" }))

    expect(await screen.findByRole("alert")).toHaveTextContent(/Colonnes obligatoires absentes\s*: Référence, Prix\./)
  })

  it("refuse sans l'envoyer un fichier de plus de 2 Mo", async () => {
    const api = fakeApi({ "GET /me": me, [`GET /shops/${SHOP_ID}`]: shop, [TEMPLATE]: template, [IMPORT]: template })
    renderPage()
    await screen.findByRole("button", { name: "Télécharger le modèle" })

    await user.upload(
      fileInput(),
      new NodeFile([new Uint8Array(2 * 1024 * 1024 + 1)], "gros.csv", { type: "text/csv" }),
    )

    expect(await screen.findByRole("alert")).toHaveTextContent(/dépasse 2/)
    expect(screen.getByRole("button", { name: "Vérifier le fichier" })).toBeDisabled()
    await waitFor(() => expect(api.all(IMPORT)).toHaveLength(0))
  })
})
