import type { ComponentProps } from "react"

/*
 * Boutons et champs de la page « Mes données », en éléments natifs : importer ceux de @butiki/ui dans un composant
 * client ajoute leur outillage de classes au JavaScript de la fiche produit et de la commande, hors budget.
 */

const BUTTON = "min-h-11 rounded-[var(--shop-radius)] px-4 text-sm font-semibold disabled:opacity-50"
const STYLES = {
  primary: "bg-primary text-primary-foreground",
  outline: "shadow-[inset_0_0_0_1px_var(--border)]",
  destructive: "bg-danger-soft text-danger",
  link: "underline underline-offset-4",
}

export function Button({
  variant = "primary",
  type = "button",
  className = "",
  ...props
}: ComponentProps<"button"> & { variant?: keyof typeof STYLES }) {
  return <button type={type} className={`${BUTTON} ${STYLES[variant]} ${className}`} {...props} />
}

/** Libellé, champ et message d'erreur, reliés pour les lecteurs d'écran. */
export function Field({
  id,
  label,
  error,
  ...props
}: ComponentProps<"input"> & { id: string; label: string; error?: string | null }) {
  return (
    <div className="flex w-full flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-medium">
        {label}
      </label>
      <input
        id={id}
        className="h-12 w-full rounded-[var(--shop-radius)] bg-background px-3 text-base shadow-[inset_0_0_0_1px_var(--border)] aria-invalid:shadow-[inset_0_0_0_1px_var(--danger)]"
        aria-invalid={!!error || undefined}
        aria-describedby={error ? `${id}-error` : undefined}
        {...props}
      />
      {error && (
        <p id={`${id}-error`} role="alert" className="text-sm text-danger">
          {error}
        </p>
      )}
    </div>
  )
}
