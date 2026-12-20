import { messages } from "@butiki/i18n"
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { afterEach, beforeEach, expect, it, vi } from "vitest"
import { SearchBox } from "./search-box"

const labels = { ...messages.fr.vitrine.search, search: "Rechercher" }
const suggestions = [
  { productId: "p1", name: "Attiéké poisson" },
  { productId: "p2", name: "Attiéké simple" },
]

const answer = (status: number, body: unknown = {}, headers: Record<string, string> = {}) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers }))

const fetchMock = vi.fn<(url: string) => Promise<Response>>()

beforeEach(() => {
  fetchMock.mockReset()
  fetchMock.mockImplementation(() => answer(200, { suggestions }))
  vi.stubGlobal("fetch", fetchMock)
})
afterEach(() => vi.unstubAllGlobals())

function setup() {
  const navigate = vi.fn()
  render(<SearchBox labels={labels} locale="fr" navigate={navigate} />)
  return { navigate, input: screen.getByRole("combobox", { name: "Rechercher" }) }
}

async function type(input: HTMLElement, value: string) {
  fireEvent.change(input, { target: { value } })
  await waitFor(() => expect(fetchMock).toHaveBeenCalled(), { timeout: 2000 })
}

it("est un champ de recherche fermé tant que rien n'est tapé, et un formulaire qui marche sans JavaScript", () => {
  const { input } = setup()

  expect(input).toHaveAttribute("aria-expanded", "false")
  expect(input).toHaveAttribute("aria-autocomplete", "list")
  expect(input).toHaveAttribute("name", "q")
  expect(screen.getByRole("search")).toHaveAttribute("action", "/produits")
  expect(screen.queryByRole("option")).not.toBeInTheDocument()
  expect(fetchMock).not.toHaveBeenCalled()
})

it("propose des suggestions après la saisie et les annonce aux lecteurs d'écran", async () => {
  const { input } = setup()

  await type(input, "atti")

  expect(fetchMock).toHaveBeenCalledWith("/recherche/suggestions?q=atti", expect.anything())
  const options = await screen.findAllByRole("option")
  expect(options.map((o) => o.textContent)).toEqual(["Attiéké poisson", "Attiéké simple"])
  expect(input).toHaveAttribute("aria-expanded", "true")
  expect(input).toHaveAttribute("aria-controls", screen.getByRole("listbox").id)
  expect(screen.getByRole("status")).toHaveTextContent("2 suggestions disponibles")
  // La partie déjà tapée est en gras (« atti » couvre « Atti » de « Attiéké »).
  expect(options[0]!.querySelector("strong")).toHaveTextContent("Atti")
})

it("ne demande rien sous deux lettres", async () => {
  const { input } = setup()

  fireEvent.change(input, { target: { value: "a" } })
  await new Promise((r) => setTimeout(r, 350))

  expect(fetchMock).not.toHaveBeenCalled()
})

it("se pilote au clavier : flèches, Entrée, Échap", async () => {
  const { input, navigate } = setup()
  await type(input, "atti")
  const options = await screen.findAllByRole("option")

  fireEvent.keyDown(input, { key: "ArrowDown" })
  expect(input).toHaveAttribute("aria-activedescendant", options[0]!.id)
  expect(options[0]).toHaveAttribute("aria-selected", "true")
  fireEvent.keyDown(input, { key: "ArrowDown" })
  expect(input).toHaveAttribute("aria-activedescendant", options[1]!.id)
  fireEvent.keyDown(input, { key: "ArrowDown" })
  expect(input).toHaveAttribute("aria-activedescendant", options[0]!.id)
  fireEvent.keyDown(input, { key: "ArrowUp" })
  expect(input).toHaveAttribute("aria-activedescendant", options[1]!.id)

  fireEvent.keyDown(input, { key: "Enter" })
  expect(navigate).toHaveBeenCalledWith("/produits/p2")
  expect(input).toHaveAttribute("aria-expanded", "false")
})

it("laisse partir la recherche normale quand aucune suggestion n'est choisie", async () => {
  const { input, navigate } = setup()
  await type(input, "atti")
  await screen.findAllByRole("option")

  const notPrevented = fireEvent.keyDown(input, { key: "Enter" })

  expect(notPrevented).toBe(true)
  expect(navigate).not.toHaveBeenCalled()
})

it("se ferme avec Échap, puis efface le champ au second Échap", async () => {
  const { input } = setup()
  await type(input, "atti")
  await screen.findAllByRole("option")

  fireEvent.keyDown(input, { key: "Escape" })
  expect(input).toHaveAttribute("aria-expanded", "false")
  expect(input).toHaveValue("atti")
  fireEvent.keyDown(input, { key: "Escape" })
  expect(input).toHaveValue("")
})

it("va au produit quand on clique une suggestion", async () => {
  const { input, navigate } = setup()
  await type(input, "atti")

  fireEvent.click((await screen.findAllByRole("option"))[0]!)

  expect(navigate).toHaveBeenCalledWith("/produits/p1")
})

it("annonce l'absence de suggestion", async () => {
  fetchMock.mockImplementation(() => answer(200, { suggestions: [] }))
  const { input } = setup()

  await type(input, "zzz")

  await waitFor(() => expect(screen.getByRole("status")).toHaveTextContent("Aucune suggestion."))
  expect(input).toHaveAttribute("aria-expanded", "false")
})

it("redevient un simple champ quand l'offre de la boutique n'inclut pas les suggestions", async () => {
  fetchMock.mockImplementation(() => answer(403, { code: "search.not-included" }))
  const { input } = setup()
  await type(input, "atti")
  await waitFor(() => expect(input).toHaveAttribute("aria-expanded", "false"))

  fetchMock.mockClear()
  fireEvent.change(input, { target: { value: "attie" } })
  await new Promise((r) => setTimeout(r, 350))

  expect(fetchMock).not.toHaveBeenCalled()
  expect(input).toHaveValue("attie")
})

it("prévient quand il y a trop de recherches", async () => {
  fetchMock.mockImplementation(() => answer(429, { code: "search.too-many" }, { "Retry-After": "30" }))
  const { input } = setup()

  await type(input, "atti")

  await waitFor(() => expect(screen.getByRole("status")).toHaveTextContent("Trop de recherches"))
  expect(input).toHaveAttribute("aria-expanded", "false")
})

it("ignore la réponse d'une frappe dépassée", async () => {
  let release: (r: Response) => void = () => {}
  fetchMock.mockImplementationOnce(() => new Promise<Response>((resolve) => (release = resolve)))
  const { input } = setup()
  await type(input, "atti")

  fireEvent.change(input, { target: { value: "a" } }) // sous le minimum : annule la demande en cours
  await act(async () => release(new Response(JSON.stringify({ suggestions }), { status: 200 })))

  expect(screen.queryByRole("option")).not.toBeInTheDocument()
  expect(input).toHaveAttribute("aria-expanded", "false")
})
