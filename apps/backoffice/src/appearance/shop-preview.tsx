import type { ShopTemplate } from "../onboarding/shop-api"
import { TemplatePreview } from "../onboarding/wizard-steps"

interface Props {
  name: string
  template: ShopTemplate
  color: string
  logoUrl: string | null
  bannerUrl: string | null
  tagline: string
  buttonLabel: string
}

/** Aperçu en direct de l'accueil de la boutique : il suit chaque changement, avant même l'enregistrement. */
export function ShopPreview({ name, template, color, logoUrl, bannerUrl, tagline, buttonLabel }: Props) {
  return (
    <div className="overflow-hidden rounded-xl bg-background shadow-[inset_0_0_0_1px_var(--border)]" aria-hidden>
      <div className="flex items-center gap-2 p-3">
        {logoUrl ? (
          <img src={logoUrl} alt="" className="size-8 rounded-md object-cover" />
        ) : (
          <span
            className="grid size-8 place-items-center rounded-md text-sm font-semibold text-white"
            style={{ background: color }}
          >
            {name.slice(0, 1).toUpperCase()}
          </span>
        )}
        <span className="truncate text-sm font-semibold">{name}</span>
      </div>
      <div className="relative h-28 bg-muted">
        {bannerUrl && <img src={bannerUrl} alt="" className="size-full object-cover" />}
      </div>
      <div className="flex items-start justify-between gap-3 p-3">
        <div className="flex min-w-0 flex-col gap-2">
          {tagline && <p className="line-clamp-2 text-sm text-muted-foreground">{tagline}</p>}
          <span
            className="self-start rounded-md px-3 py-1.5 text-xs font-medium text-white"
            style={{ background: color }}
          >
            {buttonLabel}
          </span>
        </div>
        <TemplatePreview template={template} color={color} />
      </div>
    </div>
  )
}
