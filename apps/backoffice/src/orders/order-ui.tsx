import { Badge } from "@butiki/ui/components/ui/badge"
import {
  ArrowTurnBackwardIcon,
  Cancel01Icon,
  CheckmarkCircle02Icon,
  Clock01Icon,
  DeliveryTruck01Icon,
  PackageIcon,
} from "@hugeicons/core-free-icons"
import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/react"
import { useTranslation } from "react-i18next"
import type { OrderStatus } from "./orders-api"

type Tone = "neutral" | "success" | "warning" | "danger" | "info"

/** Libellé, couleur et icône de chaque statut : jamais la couleur seule. */
const STATUS: Record<OrderStatus, [Tone, IconSvgElement]> = {
  PENDING_PAYMENT: ["warning", Clock01Icon],
  PAID: ["success", CheckmarkCircle02Icon],
  PREPARING: ["info", PackageIcon],
  SHIPPED: ["info", DeliveryTruck01Icon],
  DELIVERED: ["neutral", CheckmarkCircle02Icon],
  CANCELLED: ["danger", Cancel01Icon],
  REFUNDED: ["neutral", ArrowTurnBackwardIcon],
}

export function StatusBadge({ status }: { status: OrderStatus }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  const [tone, icon] = STATUS[status]
  return (
    <Badge variant={tone} className="h-6 gap-1 rounded-full pr-2.5 pl-1.5 text-[12px]">
      <HugeiconsIcon icon={icon} strokeWidth={2} className="size-3.5!" />
      {t(`status.${status}`)}
    </Badge>
  )
}
