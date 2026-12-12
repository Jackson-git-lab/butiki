"use client"

import type { Locale } from "@butiki/i18n"
import type { SiteMessages } from "@butiki/i18n/site"
import { Logo } from "@butiki/ui/components/logo"
import { ThemeToggle } from "@butiki/ui/components/theme-toggle"
import { Button } from "@butiki/ui/components/ui/button"
import { Sheet, SheetClose, SheetContent, SheetDescription, SheetTitle } from "@butiki/ui/components/ui/sheet"
import { cn } from "@butiki/ui/lib/utils"
import { Cancel01Icon, Menu01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useEffect, useState, useSyncExternalStore } from "react"
import { SIGN_IN_URL, SIGN_UP_URL } from "../lib/config"
import { href, type Page } from "../lib/routes"
import { focusRing } from "./styles"

type Labels = Pick<SiteMessages, "common" | "nav">

/** Sections de l'accueil (ancre) ou pages du site. */
const NAV = [
  { key: "how", to: "#fonctionnement", mobileOnly: true },
  { key: "templates", to: "#modeles" },
  { key: "payments", to: "#paiements" },
  { key: "security", to: "#securite" },
  { key: "examples", to: "exemples" },
  { key: "pricing", to: "tarifs" },
  { key: "help", to: "aide" },
] as const

const noSubscription = () => () => {}

/** Le thème choisi n'est connu que dans le navigateur : le bouton n'est rendu qu'après l'hydratation. */
function Theme({ labels }: { labels: Labels["common"]["theme"] }) {
  const mounted = useSyncExternalStore(
    noSubscription,
    () => true,
    () => false,
  )
  return mounted ? <ThemeToggle labels={labels} /> : <span aria-hidden className="block size-10" />
}

/** En-tête du site. Sur l'accueil, transparent et en blanc tant qu'il est posé sur la photo. */
export function SiteHeader({ locale, page, labels }: { locale: Locale; page: Page; labels: Labels }) {
  const { common, nav } = labels
  const [menu, setMenu] = useState(false)
  const [atTop, setAtTop] = useState(true)
  const overlay = page === ""
  useEffect(() => {
    if (!overlay) return
    const onScroll = () => setAtTop(window.scrollY < 24)
    onScroll()
    window.addEventListener("scroll", onScroll, { passive: true })
    return () => window.removeEventListener("scroll", onScroll)
  }, [overlay])
  const onPhoto = overlay && atTop
  const current = (to: string) => (to === page || (to === "aide" && page.startsWith("aide/")) ? "page" : undefined)
  const other: Locale = locale === "fr" ? "en" : "fr"
  const link = cn(
    "inline-flex min-h-8 items-center aria-[current=page]:underline aria-[current=page]:underline-offset-[10px]",
    onPhoto
      ? "text-white/75 hover:text-white aria-[current=page]:text-white"
      : "text-muted-foreground hover:text-foreground aria-[current=page]:text-foreground",
  )
  const mobileLink = cn(
    "flex min-h-12 items-center rounded-xl px-3 text-lg hover:bg-accent aria-[current=page]:font-semibold",
    focusRing,
  )

  return (
    <header
      className={cn(
        "sticky top-0 z-40 border-b transition-[background-color,border-color,color] duration-300",
        onPhoto
          ? "border-white/10 bg-transparent text-white [--primary-ink:#b9b0ff]"
          : "border-border/60 bg-background/80 backdrop-blur-xl",
      )}
    >
      <a
        href="#contenu"
        className="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:rounded-lg focus:bg-card focus:px-4 focus:py-2 focus:text-foreground focus:shadow-pop"
      >
        {common.skip}
      </a>

      <div className="mx-auto flex h-16 max-w-6xl items-center gap-3 px-3 sm:gap-6 sm:px-4 md:px-8">
        <a href={href(locale)} className={cn("shrink-0 rounded-md", focusRing)} aria-label={common.homeAria}>
          <Logo className="h-6 sm:h-7" title="Butiki" />
        </a>
        <nav aria-label={common.mainMenu} className="hidden lg:block">
          <ul className="flex gap-5 text-sm whitespace-nowrap">
            {NAV.filter((n) => !("mobileOnly" in n)).map((n) => (
              <li key={n.key}>
                <a href={href(locale, n.to)} aria-current={current(n.to)} className={link}>
                  {nav[n.key]}
                </a>
              </li>
            ))}
          </ul>
        </nav>
        <div className="ml-auto flex items-center gap-1.5">
          <a
            href={href(other, page)}
            hrefLang={other}
            lang={other}
            className={cn(link, "hidden px-2 text-sm sm:inline-flex")}
          >
            {common.otherLanguage}
          </a>
          <span className={cn("hidden sm:block", onPhoto && "[&_button]:text-white [&_button:hover]:bg-white/10")}>
            <Theme labels={common.theme} />
          </span>
          <Button
            asChild
            variant="ghost"
            className={cn(
              "hidden h-10 rounded-full px-4 xl:inline-flex",
              onPhoto && "text-white hover:bg-white/10 hover:text-white",
            )}
          >
            <a href={SIGN_IN_URL}>{common.signIn}</a>
          </Button>
          <Button asChild className="h-10 rounded-full px-3.5 sm:px-4">
            <a href={SIGN_UP_URL}>{common.createShop}</a>
          </Button>
          <button
            type="button"
            aria-label={common.openMenu}
            aria-expanded={menu}
            onClick={() => setMenu(true)}
            className={cn(
              "grid size-11 place-items-center rounded-full xl:hidden",
              onPhoto ? "hover:bg-white/10" : "hover:bg-accent",
              focusRing,
            )}
          >
            <HugeiconsIcon icon={Menu01Icon} strokeWidth={1.8} className="size-6" />
          </button>
        </div>
      </div>

      <Sheet open={menu} onOpenChange={setMenu}>
        <SheetContent side="right" showCloseButton={false} className="w-[85%] gap-0 overflow-y-auto sm:max-w-sm">
          <div className="flex items-center justify-between px-5 py-3">
            <SheetTitle>
              <Logo className="h-6" title="Butiki" />
            </SheetTitle>
            <SheetClose
              aria-label={common.closeMenu}
              className={cn(
                "-mr-2 grid size-11 place-items-center rounded-full text-muted-foreground hover:bg-accent",
                focusRing,
              )}
            >
              <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-5" />
            </SheetClose>
          </div>
          <SheetDescription className="sr-only">{common.menuDescription}</SheetDescription>
          <nav aria-label={common.menu} className="flex flex-col gap-0.5 px-2 pb-4">
            {NAV.map((n) => (
              <a
                key={n.key}
                href={href(locale, n.to)}
                onClick={() => setMenu(false)}
                aria-current={current(n.to)}
                className={mobileLink}
              >
                {nav[n.key]}
              </a>
            ))}
            <div className="my-2 h-px bg-border/70" />
            <a href={SIGN_IN_URL} className={cn(mobileLink, "text-base text-muted-foreground")}>
              {common.signIn}
            </a>
            <a
              href={href(other, page)}
              hrefLang={other}
              lang={other}
              className={cn(mobileLink, "text-base text-muted-foreground")}
            >
              {common.otherLanguage}
            </a>
            <div className="flex items-center justify-between px-3 py-2 text-base text-muted-foreground">
              {common.theme.title}
              <Theme labels={common.theme} />
            </div>
          </nav>
        </SheetContent>
      </Sheet>
    </header>
  )
}
