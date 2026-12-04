"use client"

import * as React from "react"
import { cn } from "../../lib/utils"
import { HugeiconsIcon } from "@hugeicons/react"
import { Cancel01Icon } from "@hugeicons/core-free-icons"
import { Dialog as SheetPrimitive } from "radix-ui"

function Sheet({ ...props }: React.ComponentProps<typeof SheetPrimitive.Root>) {
  return <SheetPrimitive.Root data-slot="sheet" {...props} />
}

function SheetTrigger({
  ...props
}: React.ComponentProps<typeof SheetPrimitive.Trigger>) {
  return <SheetPrimitive.Trigger data-slot="sheet-trigger" {...props} />
}

function SheetClose({
  ...props
}: React.ComponentProps<typeof SheetPrimitive.Close>) {
  return <SheetPrimitive.Close data-slot="sheet-close" {...props} />
}

function SheetPortal({
  ...props
}: React.ComponentProps<typeof SheetPrimitive.Portal>) {
  return <SheetPrimitive.Portal data-slot="sheet-portal" {...props} />
}

function SheetOverlay({
  className,
  ...props
}: React.ComponentProps<typeof SheetPrimitive.Overlay>) {
  return (
    <SheetPrimitive.Overlay
      data-slot="sheet-overlay"
      className={cn(
        "fixed inset-0 z-50 bg-black/50 data-[state=closed]:animate-out data-[state=closed]:fade-out-0 data-[state=open]:animate-in data-[state=open]:fade-in-0",
        className
      )}
      {...props}
    />
  )
}

function SheetContent({
  className,
  children,
  side = "right",
  showCloseButton = true,
  ...props
}: React.ComponentProps<typeof SheetPrimitive.Content> & {
  side?: "top" | "right" | "bottom" | "left"
  showCloseButton?: boolean
}) {
  const closeRef = React.useRef<HTMLButtonElement>(null)
  const swipe = useSwipeToClose(side, closeRef)
  return (
    <SheetPortal>
      <SheetOverlay />
      <SheetPrimitive.Content
        data-slot="sheet-content"
        ref={swipe.ref}
        onPointerDown={swipe.onPointerDown}
        onPointerMove={swipe.onPointerMove}
        onPointerUp={swipe.onPointerUp}
        onPointerCancel={swipe.onPointerUp}
        className={cn(
          "fixed z-50 flex flex-col gap-4 bg-background shadow-lg ease-[var(--ease-apple)] data-[state=closed]:animate-out data-[state=closed]:duration-250 data-[state=open]:animate-in data-[state=open]:duration-400",
          (side === "left" || side === "right") && "touch-pan-y",
          side === "right" &&
            "inset-y-0 right-0 h-full w-3/4 border-l data-[state=closed]:slide-out-to-right data-[state=open]:slide-in-from-right sm:max-w-sm",
          side === "left" &&
            "inset-y-0 left-0 h-full w-3/4 border-r data-[state=closed]:slide-out-to-left data-[state=open]:slide-in-from-left sm:max-w-sm",
          side === "top" &&
            "inset-x-0 top-0 h-auto border-b data-[state=closed]:slide-out-to-top data-[state=open]:slide-in-from-top",
          side === "bottom" &&
            "inset-x-0 bottom-0 h-auto border-t data-[state=closed]:slide-out-to-bottom data-[state=open]:slide-in-from-bottom",
          className
        )}
        {...props}
      >
        {children}
        <SheetPrimitive.Close ref={closeRef} tabIndex={-1} aria-hidden className="hidden" />
        {showCloseButton && (
          <SheetPrimitive.Close className="absolute top-2.5 right-2.5 grid size-10 place-items-center rounded-full text-muted-foreground transition-colors hover:bg-accent hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:pointer-events-none">
            <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-5" />
            <span className="sr-only">Fermer</span>
          </SheetPrimitive.Close>
        )}
      </SheetPrimitive.Content>
    </SheetPortal>
  )
}

/**
 * Glisser pour fermer (panneaux latéraux, au doigt) : suivi 1:1 du doigt, seuil de 10 px,
 * projection de l'élan à la manière d'Apple, puis fermeture ou retour en place.
 */
function useSwipeToClose(side: "top" | "right" | "bottom" | "left", closeRef: React.RefObject<HTMLButtonElement | null>) {
  const ref = React.useRef<HTMLDivElement>(null)
  const g = React.useRef<{ x0: number; y0: number; axis: "x" | "y" | null; hist: Array<[number, number]>; id: number } | null>(null)
  const sign = side === "right" ? 1 : side === "left" ? -1 : 0
  const project = (v: number, d = 0.998) => ((v / 1000) * d) / (1 - d)
  return {
    ref,
    onPointerDown: (e: React.PointerEvent) => {
      if (!sign || e.pointerType === "mouse") return
      g.current = { x0: e.clientX, y0: e.clientY, axis: null, hist: [[e.clientX, e.timeStamp]], id: e.pointerId }
    },
    onPointerMove: (e: React.PointerEvent) => {
      const s = g.current
      const el = ref.current
      if (!s || !el || e.pointerId !== s.id) return
      const dx = e.clientX - s.x0
      const dy = e.clientY - s.y0
      if (!s.axis) {
        if (Math.hypot(dx, dy) < 10) return
        s.axis = Math.abs(dx) > Math.abs(dy) ? "x" : "y"
        if (s.axis === "x") {
          try {
            el.setPointerCapture(e.pointerId)
          } catch {
            /* pointeur déjà relâché */
          }
        }
      }
      if (s.axis !== "x") return
      s.hist = [...s.hist.slice(-4), [e.clientX, e.timeStamp]]
      const toward = dx * sign
      // Vers la fermeture : 1:1 ; dans l'autre sens : résistance progressive (rubber-band).
      const w = el.offsetWidth
      const off = toward >= 0 ? toward : -((-toward * w * 0.55) / (w + 0.55 * -toward))
      el.style.transition = "none"
      el.style.transform = `translateX(${off * sign}px)`
    },
    onPointerUp: (e: React.PointerEvent) => {
      const s = g.current
      const el = ref.current
      g.current = null
      if (!s || !el || s.axis !== "x") return
      const [[xa, ta] = [0, 0]] = s.hist
      const [xb, tb] = s.hist[s.hist.length - 1] ?? [xa, ta]
      const v = ((xb - xa) / Math.max(tb - ta, 1)) * 1000 * sign
      const toward = (e.clientX - s.x0) * sign
      const w = el.offsetWidth
      if (toward + project(v) > w * 0.5) {
        el.style.transition = "transform 240ms var(--ease-apple)"
        el.style.transform = `translateX(${w * sign}px)`
        el.style.animation = "none"
        window.setTimeout(() => closeRef.current?.click(), 230)
      } else {
        el.style.transition = "transform 320ms var(--ease-apple)"
        el.style.transform = ""
        window.setTimeout(() => el && (el.style.transition = ""), 330)
      }
    },
  }
}

function SheetHeader({ className, ...props }: React.ComponentProps<"div">) {
  return (
    <div
      data-slot="sheet-header"
      className={cn("flex flex-col gap-1.5 p-4", className)}
      {...props}
    />
  )
}

function SheetFooter({ className, ...props }: React.ComponentProps<"div">) {
  return (
    <div
      data-slot="sheet-footer"
      className={cn("mt-auto flex flex-col gap-2 p-4", className)}
      {...props}
    />
  )
}

function SheetTitle({
  className,
  ...props
}: React.ComponentProps<typeof SheetPrimitive.Title>) {
  return (
    <SheetPrimitive.Title
      data-slot="sheet-title"
      className={cn("font-semibold text-foreground", className)}
      {...props}
    />
  )
}

function SheetDescription({
  className,
  ...props
}: React.ComponentProps<typeof SheetPrimitive.Description>) {
  return (
    <SheetPrimitive.Description
      data-slot="sheet-description"
      className={cn("text-sm text-muted-foreground", className)}
      {...props}
    />
  )
}

export {
  Sheet,
  SheetTrigger,
  SheetClose,
  SheetContent,
  SheetHeader,
  SheetFooter,
  SheetTitle,
  SheetDescription,
}
