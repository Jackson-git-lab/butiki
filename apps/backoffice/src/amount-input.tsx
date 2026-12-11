import { getCountry } from "@butiki/ui/lib/countries"
import { InputGroupInput } from "@butiki/ui/components/ui/input-group"
import { useState, type ComponentProps } from "react"
import { formatAmount, parseAmount } from "./amount"

type Props = Omit<ComponentProps<typeof InputGroupInput>, "value" | "onChange"> & {
  /** Montant en unités mineures de la devise de la boutique. */
  value: number | null
  onChange: (value: number | null) => void
}

/**
 * Champ de montant : sans décimale (FCFA, GNF, UGX) il se regroupe à la frappe ; avec décimales (GMD, SLE) la saisie
 * reste libre (« 15,5 ») et se met en forme en quittant le champ.
 */
export function AmountInput({ value, onChange, ...props }: Props) {
  const exponent = getCountry().currencyExponent
  const [typed, setTyped] = useState(value)
  const [text, setText] = useState(value == null ? "" : formatAmount(value, exponent))

  // Valeur changée de l'extérieur (ouverture d'un autre produit, remise à zéro) : on réécrit le texte.
  if (value !== parseAmount(text, exponent) && value !== typed) {
    setTyped(value)
    setText(value == null ? "" : formatAmount(value, exponent))
  }

  return (
    <InputGroupInput
      {...props}
      inputMode={exponent === 0 ? "numeric" : "decimal"}
      autoComplete="off"
      value={text}
      onChange={(e) => {
        const parsed = parseAmount(e.target.value, exponent)
        setText(
          exponent === 0 ? (parsed == null ? "" : formatAmount(parsed, 0)) : e.target.value.replace(/[^\d.,\s]/g, ""),
        )
        setTyped(parsed)
        onChange(parsed)
      }}
      onBlur={(e) => {
        if (exponent > 0 && value != null) setText(formatAmount(value, exponent))
        props.onBlur?.(e)
      }}
    />
  )
}
