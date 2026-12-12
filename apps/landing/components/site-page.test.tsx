import { locales } from "@butiki/i18n"
import { fireEvent, render, screen, within } from "@testing-library/react"
import { describe, expect, it } from "vitest"
import { href, PAGES, resolveRoute } from "../lib/routes"
import { SitePage } from "./site-page"

const internalLinks = (container: HTMLElement) =>
  [...container.querySelectorAll("a")].map((a) => a.getAttribute("href")!).filter((to) => to.startsWith("/"))

describe("pages du site", () => {
  it.each(locales.flatMap((locale) => PAGES.map((page) => ({ locale, page }))))(
    "$locale /$page : un seul titre, et des liens qui mènent à une page existante",
    ({ locale, page }) => {
      const { container } = render(<SitePage locale={locale} page={page} />)
      expect(container.querySelectorAll("h1")).toHaveLength(1)
      expect(container.textContent).not.toMatch(/\{\w+\}|\[\[|\*\*/)
      for (const link of internalLinks(container)) {
        const path = link.split("#")[0]!.split("/").filter(Boolean)
        expect(resolveRoute(path), link).not.toBeNull()
      }
    },
  )

  it("présente le paiement à la livraison comme ouvert, Wave et la carte comme à venir", () => {
    render(<SitePage locale="fr" page="" />)
    const payments = document.getElementById("paiements")!
    for (const [name, soon] of [
      ["À la livraison", false],
      ["Wave", true],
      ["Carte Visa", true],
    ] as const) {
      const heading = within(payments).getByRole("heading", { name: new RegExp(`^${name}`) })
      expect(within(heading).queryByText("Bientôt") !== null, name).toBe(soon)
    }
  })

  it("s’affiche en anglais", () => {
    render(<SitePage locale="en" page="" />)
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Your online shop, ready tonight.")
    expect(screen.getByText("Senegal")).toBeInTheDocument()
  })

  it("laisse en évidence ce qui reste à compléter dans les mentions légales", () => {
    const { container } = render(<SitePage locale="fr" page="mentions" />)
    const todo = [...container.querySelectorAll("mark")].map((m) => m.textContent)
    expect(todo.join(" ")).toMatch(/RCCM|immatriculation/)
    expect(todo.every((x) => x?.startsWith("[à compléter"))).toBe(true)
  })

  it("cherche dans l’aide sans tenir compte des accents", () => {
    render(<SitePage locale="fr" page="aide" />)
    fireEvent.change(screen.getByRole("searchbox"), { target: { value: "telephone" } })
    expect(screen.getByText("1 article")).toBeInTheDocument()
    fireEvent.change(screen.getByRole("searchbox"), { target: { value: "zzz" } })
    expect(screen.getByText(/Aucun article/)).toBeInTheDocument()
  })

  it("donne les adresses attendues par le back-office", () => {
    expect(href("fr", "cgu")).toBe("/cgu/")
    expect(href("en", "confidentialite")).toBe("/en/confidentialite/")
    expect(href("en", "#modeles")).toBe("/en/#modeles")
    expect(resolveRoute(["en", "inconnue"])).toBeNull()
  })
})
