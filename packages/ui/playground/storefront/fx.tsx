import { useEffect, useRef, useState, type CSSProperties, type ElementType, type ReactNode } from "react"

import { cn } from "../../src/lib/utils"

/** Vrai une fois que l'élément est entré à l'écran (une seule fois). */
export function useInView<T extends Element>(margin = "0px 0px -10% 0px") {
  const ref = useRef<T>(null)
  const [inView, setInView] = useState(false)
  useEffect(() => {
    const el = ref.current
    if (!el || inView) return
    if (typeof IntersectionObserver === "undefined") {
      setInView(true)
      return
    }
    const io = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          setInView(true)
          io.disconnect()
        }
      },
      { rootMargin: margin },
    )
    io.observe(el)
    return () => io.disconnect()
  }, [inView, margin])
  return [ref, inView] as const
}

/** Apparition douce au défilement. Ne cache jamais le contenu sans JavaScript ni avec « réduire les animations ». */
export function Reveal({ as: Tag = "div", delay = 0, className, children, ...rest }: { as?: ElementType; delay?: number; className?: string; children: ReactNode } & Record<string, unknown>) {
  const [ref, inView] = useInView<HTMLElement>()
  return (
    <Tag ref={ref} className={cn("sf-reveal", inView && "is-in", className)} style={{ "--sf-delay": `${delay}ms` } as CSSProperties} {...rest}>
      {children}
    </Tag>
  )
}

/** Image avec un reflet pendant le chargement, puis un fondu. */
export function SmartImage({ className, wrapperClassName, ...img }: React.ImgHTMLAttributes<HTMLImageElement> & { wrapperClassName?: string }) {
  const [loaded, setLoaded] = useState(false)
  return (
    <span className={cn("relative block overflow-hidden", !loaded && "sf-shimmer", wrapperClassName)}>
      <img
        {...img}
        onLoad={(e) => {
          setLoaded(true)
          img.onLoad?.(e)
        }}
        className={cn("transition-opacity duration-500", loaded ? "opacity-100" : "opacity-0", className)}
      />
    </span>
  )
}

/** Bandeau défilant en boucle ; s'arrête au survol, au focus, et avec « réduire les animations ». */
export function Marquee({ items, className, speed = 32, separator }: { items: ReactNode[]; className?: string; speed?: number; separator?: ReactNode }) {
  const [paused, setPaused] = useState(false)
  const row = (hidden: boolean) => (
    <ul className="flex shrink-0 items-center" aria-hidden={hidden || undefined}>
      {items.map((it, i) => (
        <li key={i} className="flex items-center whitespace-nowrap">
          <span className="px-6">{it}</span>
          {separator}
        </li>
      ))}
    </ul>
  )
  return (
    <div className={cn("sf-marquee relative flex overflow-hidden", className)} data-paused={paused}>
      <div className="sf-marquee-track flex w-max" style={{ "--sf-marquee-duration": `${speed}s` } as CSSProperties}>
        {row(false)}
        {row(true)}
        {row(true)}
        {row(true)}
      </div>
      <button
        type="button"
        onClick={() => setPaused((p) => !p)}
        className="absolute inset-y-0 right-0 grid w-10 place-items-center bg-inherit text-xs opacity-0 focus-visible:opacity-100 focus-visible:outline-none"
        aria-label={paused ? "Reprendre le défilement des annonces" : "Mettre en pause le défilement des annonces"}
      >
        {paused ? "▶" : "❚❚"}
      </button>
    </div>
  )
}

/** Compte à rebours « 2 j 14 h 05 min 12 s », mis à jour chaque seconde. */
export function useCountdown(endsAt: number | null) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    if (!endsAt) return
    const t = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(t)
  }, [endsAt])
  const left = endsAt ? Math.max(0, endsAt - now) : 0
  return {
    left,
    days: Math.floor(left / 86_400_000),
    hours: Math.floor((left % 86_400_000) / 3_600_000),
    minutes: Math.floor((left % 3_600_000) / 60_000),
    seconds: Math.floor((left % 60_000) / 1000),
  }
}
