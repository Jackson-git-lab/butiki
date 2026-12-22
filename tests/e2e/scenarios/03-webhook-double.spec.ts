import { expect, test } from "@playwright/test"
import { merchantOrder } from "../support/api"
import { env } from "../support/env"
import { injectFault, paymentIdOf, webhooksFor } from "../support/jeko"
import { messagesTo, subjectOfMailTo } from "../support/mailbox"
import { placeWaveOrder } from "../support/order"
import { seedShop, type SeededShop } from "../support/seed"
import { eventually } from "../support/wait"

let shop: SeededShop

test.beforeAll(async () => {
  shop = await seedShop({ onlinePayments: true })
})

test.afterAll(async () => {
  await shop?.api.dispose()
})

test("un webhook reçu en double ne paie ni ne notifie deux fois", async () => {
  const order = await placeWaveOrder(shop)

  // L'adresse de paiement est donnée une fois la demande enregistrée chez Jèko.
  const payment = await eventually(async () => {
    const response = await fetch(`${env.api}/payments/public/${order.paymentToken}`)
    if (!response.ok) return undefined
    return ((await response.json()) as { redirectUrl?: string }).redirectUrl
  }, "l'adresse de paiement Wave")
  const paymentId = paymentIdOf(payment)

  await injectFault("WEBHOOK_DUPLICATE")
  const paid = await fetch(`${env.jeko}/sim/pay/${paymentId}/pay`, { method: "POST", redirect: "manual" })
  expect(paid.status).toBeLessThan(400)

  await eventually(
    async () => (await merchantOrder(shop.api, shop.shopId, order.id)).status === "PAID",
    "la commande payée",
  )

  // Jèko a bien envoyé le webhook deux fois, et les deux ont été acceptés.
  const sent = await eventually(async () => {
    const deliveries = await webhooksFor(paymentId)
    return deliveries.length >= 2 && deliveries.every((d) => d.statuses.at(-1) === 200) && deliveries
  }, "les deux envois du webhook")
  expect(sent.length).toBeGreaterThanOrEqual(2)

  // Un seul passage à « payée », et un seul e-mail de nouvelle commande, malgré le doublon.
  const detail = await merchantOrder(shop.api, shop.shopId, order.id)
  expect(detail.history.filter((change) => change.to === "PAID")).toHaveLength(1)
  // L'e-mail part en différé (événement, puis passage du répartiteur) : on l'attend avant de compter.
  await subjectOfMailTo(
    shop.email,
    (subject) => subject.includes(order.number) && subject.includes("nouvelle commande"),
    `l'e-mail de nouvelle commande ${order.number}`,
  )
  const alerts = (await messagesTo(shop.email)).filter((m) => m.Subject.includes(order.number))
  expect(alerts.filter((m) => m.Subject.includes("nouvelle commande"))).toHaveLength(1)
  expect(alerts.filter((m) => m.Subject.includes("reversement")).length).toBeLessThanOrEqual(1)
})
