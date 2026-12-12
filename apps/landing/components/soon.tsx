import { Badge } from "@butiki/ui/components/ui/badge"
import { cn } from "@butiki/ui/lib/utils"

/** Marque ce qui n'est pas encore livré. */
export function Soon({ label, className }: { label: string; className?: string }) {
  return (
    <Badge variant="warning" className={cn("rounded-full align-middle", className)}>
      {label}
    </Badge>
  )
}
