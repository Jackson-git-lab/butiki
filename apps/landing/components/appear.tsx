"use client"

import { cn } from "@butiki/ui/lib/utils"
import { useEffect, useRef, type ReactNode } from "react"

/**
 * Apparition douce au premier passage. La page statique est entièrement visible ; seuls les blocs encore
 * sous l'écran sont masqués, puis révélés au défilement (rien ne bouge si l'on réduit les animations).
 */
export function Appear({
  children,
  className,
  delay = 0,
  as: Tag = "div",
}: {
  children: ReactNode
  className?: string
  delay?: number
  as?: "div" | "li"
}) {
  const ref = useRef<HTMLDivElement & HTMLLIElement>(null)
  useEffect(() => {
    const el = ref.current
    if (!el || typeof IntersectionObserver === "undefined" || el.getBoundingClientRect().top < window.innerHeight)
      return
    el.dataset.hidden = ""
    const io = new IntersectionObserver(
      ([entry]) => {
        if (!entry?.isIntersecting) return
        delete el.dataset.hidden
        io.disconnect()
      },
      { rootMargin: "0px 0px -8% 0px" },
    )
    io.observe(el)
    return () => io.disconnect()
  }, [])
  return (
    <Tag
      ref={ref}
      style={{ transitionDelay: `${delay}ms` }}
      className={cn(
        "transition-[opacity,transform] duration-700 ease-[var(--ease-apple)] motion-reduce:transition-none motion-safe:data-hidden:translate-y-6 motion-safe:data-hidden:opacity-0",
        className,
      )}
    >
      {children}
    </Tag>
  )
}
