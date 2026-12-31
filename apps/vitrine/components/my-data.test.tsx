import { messages } from "@butiki/i18n"
import { fireEvent, render, screen, waitFor } from "@testing-library/react"
import { NextIntlClientProvider } from "next-intl"
import { beforeEach, describe, expect, it, vi } from "vitest"

const actions = vi.hoisted(() => ({
  sendCode: vi.fn(),
  verifyCode: vi.fn(),
  verifyFactor: vi.fn(),
  loadAccount: vi.fn(),
  exportData: vi.fn(),
  requestDeletion: vi.fn(),
  cancelDeletion: vi.fn(),
  signOut: vi.fn(),
}))
vi.mock("../app/boutique/[slug]/(shop)/mes-donnees/actions", () => actions)

const { MyData } = await import("./my-data")

const ok = (data: unknown = {}) => ({ ok: true, data })
const refused = (code: string) => ({ ok: false, failure: { code } })
const account = (deletion: object | null = { available: true }, mfaEnabled = false) => ok({ mfaEnabled, deletion })

const open = (props: Partial<Parameters<typeof MyData>[0]> = {}) =>
  render(
    <NextIntlClientProvider locale="fr" messages={messages.fr}>
      <MyData
        initialStep="account"
        phoneOpen={false}
        country="CI"
        shopPhone="+225 07 00 00 00 00"
        privacyUrl="https://butiki.ci/confidentialite/"
        {...props}
      />
    </NextIntlClientProvider>,
  )

const type = (label: string | RegExp, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } })
const click = async (name: string) => fireEvent.click(await screen.findByRole("button", { name }))

beforeEach(() => {
  for (const action of Object.values(actions)) action.mockReset()
  actions.loadAccount.mockResolvedValue(account())
  actions.signOut.mockResolvedValue(undefined)
})

describe("mes données", () => {
  it("se connecte par e-mail, et donne les contacts quand les SMS sont fermés", async () => {
    actions.sendCode.mockResolvedValue(ok())
    actions.verifyCode.mockResolvedValue(ok({ factor: false }))
    open({ initialStep: "identify" })

    expect(screen.getByRole("link", { name: /Contacter la boutique/ })).toHaveAttribute("href", "tel:+2250700000000")
    expect(screen.getByRole("link", { name: /Contacter Butiki/ })).toBeInTheDocument()
    expect(screen.queryByRole("radio")).not.toBeInTheDocument()

    type("Adresse e-mail", "awa@exemple.ci")
    await click("Recevoir le code")
    const codeTitle = await screen.findByRole("heading", { name: "Saisissez le code" })
    await waitFor(() => expect(codeTitle).toHaveFocus())
    type("Code à 6 chiffres", "123456")
    await click("Se connecter")

    const title = await screen.findByRole("heading", { name: "Votre compte" })
    await waitFor(() => expect(title).toHaveFocus())
    expect(actions.verifyCode).toHaveBeenCalledWith("email", "awa@exemple.ci", "123456")
  })

  it("porte le focus sur le champ en erreur", async () => {
    open({ initialStep: "identify" })

    await click("Recevoir le code")

    expect(screen.getByRole("alert")).toHaveTextContent("adresse e-mail valide")
    await waitFor(() => expect(screen.getByLabelText("Adresse e-mail")).toHaveFocus())
  })

  it("demande puis annule la suppression", async () => {
    actions.requestDeletion.mockResolvedValue(ok({ executeAt: "2027-01-07T10:00:00Z" }))
    actions.cancelDeletion.mockResolvedValue(ok())
    open()

    await click("Supprimer mon compte")
    await waitFor(() => expect(screen.getByRole("heading", { name: "Confirmer la suppression" })).toHaveFocus())
    await click("Demander la suppression")
    const status = await screen.findByText(/Elle commencera le 7 janvier 2027/)
    await waitFor(() => expect(status).toHaveFocus())

    await click("Annuler la suppression")
    expect(await screen.findByText(/a été annulée/)).toBeInTheDocument()
  })

  it("désactivée : dit où écrire, sans bouton de suppression", async () => {
    actions.loadAccount.mockResolvedValue(account({ available: false }))
    open()

    expect(await screen.findByText(/n’est pas encore disponible/)).toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Supprimer mon compte" })).not.toBeInTheDocument()
  })

  it("sans second facteur, une action refusée demande de se reconnecter", async () => {
    actions.exportData.mockResolvedValue(refused("auth.reauthentication-required"))
    open()

    await click("Télécharger")

    expect(await screen.findByText(/connexion récente/)).toBeInTheDocument()
    expect(actions.signOut).toHaveBeenCalled()
  })

  it("avec second facteur, reprend l'action après le code", async () => {
    actions.loadAccount.mockResolvedValue(account({ available: true }, true))
    actions.exportData.mockResolvedValueOnce(refused("mfa.required")).mockResolvedValue(refused("unavailable"))
    actions.verifyFactor.mockResolvedValue(ok())
    open()

    await waitFor(() => expect(screen.getByRole("button", { name: "Supprimer mon compte" })).toBeInTheDocument())
    await click("Télécharger")
    await screen.findByLabelText(/Code de l’application/)
    type(/Code de l’application/, "123456")
    await click("Vérifier")

    expect(await screen.findByRole("alert")).toHaveTextContent("Le serveur ne répond pas")
    expect(actions.exportData).toHaveBeenCalledTimes(2)
  })
})
