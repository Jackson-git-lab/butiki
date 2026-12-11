import type { CheckoutLabels } from "../lib/labels"

/** Les trois écrans de la commande : livraison, paiement, confirmation. */
export function CheckoutSteps({ current, labels }: { current: 1 | 2 | 3; labels: CheckoutLabels }) {
  const steps = [labels.steps.delivery, labels.steps.payment, labels.steps.confirmation]
  return (
    <ol className="flex items-center gap-2 text-sm" aria-label={labels.steps.label}>
      {steps.map((step, index) => {
        const number = index + 1
        const state = number < current ? "done" : number === current ? "current" : "todo"
        return (
          <li key={step} aria-current={state === "current" ? "step" : undefined} className="flex items-center gap-2">
            <span
              className={`grid size-6 place-items-center rounded-full text-xs font-semibold tabular-nums ${
                state === "todo" ? "bg-muted text-muted-foreground" : "bg-[var(--shop-color)] text-white"
              }`}
            >
              {number}
            </span>
            <span className={state === "current" ? "font-medium" : "hidden text-muted-foreground sm:inline"}>
              {step}
            </span>
            {number < steps.length && <span aria-hidden className="mx-1 h-px w-5 bg-border sm:w-8" />}
          </li>
        )
      })}
    </ol>
  )
}
