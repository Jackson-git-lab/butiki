import * as React from "react"
import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/react"

import { cn } from "../lib/utils"

/**
 * Bandeau d'information pleine largeur sous la barre du haut (essai, compte en pause…).
 * Un seul à la fois ; le texte dit ce qui se passe, le bouton dit quoi faire.
 */
export function NoticeBar({
  icon,
  tone = "info",
  children,
  action,
  className,
}: {
  icon?: IconSvgElement
  tone?: "info" | "warning"
  children: React.ReactNode
  action?: React.ReactNode
  className?: string
}) {
  return (
    <div
      role="status"
      className={cn(
        "border-b print:hidden",
        tone === "info" ? "border-info/15 bg-info-soft text-info" : "border-warning/15 bg-warning-soft text-warning",
        className,
      )}
    >
      <div className="mx-auto flex w-full max-w-[1100px] flex-wrap items-center gap-x-3 gap-y-2 px-4 py-2.5 text-sm md:px-8">
        {icon && <HugeiconsIcon icon={icon} strokeWidth={2} className="size-4 shrink-0" />}
        <p className="min-w-0 flex-1 font-medium">{children}</p>
        {action}
      </div>
    </div>
  )
}
