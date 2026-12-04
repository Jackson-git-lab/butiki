import * as React from "react"
import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/react"
import { Menu01Icon, Notification01Icon, Search01Icon, ViewIcon } from "@hugeicons/core-free-icons"

import { cn } from "../lib/utils"
import { Logo, LogoMark } from "./logo"
import { Avatar, AvatarFallback } from "./ui/avatar"
import { Button } from "./ui/button"
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuLabel, DropdownMenuSeparator, DropdownMenuTrigger } from "./ui/dropdown-menu"
import { Kbd } from "./ui/kbd"
import { Popover, PopoverContent, PopoverTrigger } from "./ui/popover"
import { ThemeToggle } from "./theme-toggle"
import {
  Sidebar,
  SidebarContent,
  SidebarFooter,
  SidebarGroup,
  SidebarGroupContent,
  SidebarGroupLabel,
  SidebarHeader,
  SidebarInset,
  SidebarMenu,
  SidebarMenuBadge,
  SidebarMenuButton,
  SidebarMenuItem,
  SidebarProvider,
  useSidebar,
} from "./ui/sidebar"

export interface ShellNavItem {
  id: string
  label: string
  href: string
  icon: IconSvgElement
  /** Pastille numérique (ex. commandes à traiter). */
  badge?: number
  /** Apparaît dans la barre d'onglets du bas sur mobile (4 au plus). */
  tab?: boolean
}

export interface ShellNavGroup {
  label?: string
  items: ShellNavItem[]
}

export interface AdminShellProps {
  nav: ShellNavGroup[]
  current: string
  shop: { name: string; url?: string; color?: string; href?: string; live?: boolean }
  user: { name: string; initials: string; email?: string | null; via?: string }
  /** Centre de notifications (cloche de la barre du haut). */
  notifications?: { items: ShellNotification[]; onOpen?: (id: string) => void; onReadAll: () => void }
  /** Lien vers la sécurité du compte et action de déconnexion. */
  account?: { securityHref: string; onSignOut: () => void }
  onSearch?: () => void
  footer?: React.ReactNode
  /** Bandeau sous la barre du haut (ex. essai gratuit). */
  banner?: React.ReactNode
  /** Nom du menu latéral pour les lecteurs d'écran. */
  navLabel?: string
  children: React.ReactNode
}

/**
 * Coque de l'espace commerçant.
 * - Bureau : barre latérale fixe (même fond que la page, élément actif en carte blanche),
 *   barre du haut translucide avec la recherche au centre (⌘K).
 * - Mobile : barre d'onglets en bas (pouces), « Plus » ouvre le menu complet en feuille.
 */
export interface ShellNotification {
  id: string
  icon: IconSvgElement
  tone?: string
  title: string
  text: string
  when: string
  href: string
  unread: boolean
}

export function AdminShell({ nav, current, shop, user, account, notifications, onSearch, footer, banner, navLabel = "Menu de la boutique", children }: AdminShellProps) {
  return (
    <SidebarProvider>
      <Sidebar variant="sidebar" collapsible="offcanvas" className="border-r-0 print:hidden">
        <nav aria-label={navLabel} className="flex min-h-0 flex-1 flex-col">
        <SidebarHeader className="px-4 pt-4 pb-2">
          <a href="#/" className="flex items-center gap-2 rounded-lg focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
            <Logo className="h-6" />
          </a>
          <div className="mt-3 flex items-center gap-2.5 rounded-2xl bg-card p-2 pr-2.5 shadow-card">
            <span
              className={cn("relative grid size-9 shrink-0 place-items-center rounded-[10px] text-[14px] font-semibold", shop.color ? "text-white" : "bg-primary-ink/12 text-primary-ink")}
              style={shop.color ? { background: `linear-gradient(145deg, color-mix(in oklab, ${shop.color} 82%, white), ${shop.color})` } : undefined}
            >
              {shop.name.slice(0, 1).toUpperCase()}
              {shop.live !== undefined && (
                <span className={cn("absolute -right-0.5 -bottom-0.5 size-3 rounded-full ring-2 ring-card", shop.live ? "bg-success" : "bg-muted-foreground/50")} aria-hidden />
              )}
            </span>
            <span className="min-w-0 flex-1">
              <span className="block truncate text-sm font-semibold">{shop.name}</span>
              {shop.url && <span className="block truncate text-xs text-muted-foreground">{shop.url}</span>}
            </span>
            {shop.href && (
              <a href={shop.href} aria-label={`Voir ${shop.name}`} className="grid size-8 shrink-0 place-items-center rounded-lg text-muted-foreground transition-colors hover:bg-accent hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
                <HugeiconsIcon icon={ViewIcon} strokeWidth={1.8} className="size-[18px]" />
              </a>
            )}
          </div>
        </SidebarHeader>
        <SidebarContent className="px-2">
          {nav.map((group, gi) => (
            <SidebarGroup key={gi} className="py-1">
              {group.label && <SidebarGroupLabel className="text-[11px] font-semibold tracking-wide text-muted-foreground">{group.label}</SidebarGroupLabel>}
              <SidebarGroupContent>
                <SidebarMenu className="gap-0.5">
                  {group.items.map((item) => (
                    <SidebarMenuItem key={item.id}>
                      <NavLink item={item} active={item.id === current} />
                      {item.badge ? (
                        <SidebarMenuBadge className="rounded-full bg-primary-ink/12 px-1.5 text-[11px] font-semibold text-primary-ink tabular">
                          {item.badge}
                          <span className="sr-only"> à traiter</span>
                        </SidebarMenuBadge>
                      ) : null}
                    </SidebarMenuItem>
                  ))}
                </SidebarMenu>
              </SidebarGroupContent>
            </SidebarGroup>
          ))}
        </SidebarContent>
        {footer && <SidebarFooter className="p-3">{footer}</SidebarFooter>}
        </nav>
      </Sidebar>

      <SidebarInset className="min-w-0 bg-background">
        <TopBar user={user} account={account} notifications={notifications} onSearch={onSearch} />
        {banner}
        <main className="mx-auto w-full max-w-[1100px] flex-1 px-4 pt-4 pb-28 md:px-8 md:pt-6 md:pb-12">{children}</main>
        <BottomTabs nav={nav} current={current} />
      </SidebarInset>
    </SidebarProvider>
  )
}

/** Lien de navigation : referme la feuille du menu sur mobile une fois la destination choisie. */
function NavLink({ item, active }: { item: ShellNavItem; active: boolean }) {
  const { isMobile, setOpenMobile } = useSidebar()
  return (
    <SidebarMenuButton asChild isActive={active}>
      <a href={item.href} aria-current={active ? "page" : undefined} onClick={() => isMobile && setOpenMobile(false)}>
        <HugeiconsIcon icon={item.icon} strokeWidth={active ? 2 : 1.8} className={active ? "text-primary-ink" : "text-foreground/70"} />
        <span>{item.label}</span>
      </a>
    </SidebarMenuButton>
  )
}

function TopBar({ user, account, notifications, onSearch }: Pick<AdminShellProps, "user" | "account" | "notifications" | "onSearch">) {
  const unread = notifications?.items.filter((n) => n.unread).length ?? 0
  return (
    <header className="sticky top-0 z-20 border-b print:hidden border-border/60 bg-background/75 pt-[env(safe-area-inset-top)] backdrop-blur-xl backdrop-saturate-150 supports-[not(backdrop-filter:blur(1px))]:bg-background">
      <div className="mx-auto flex h-14 w-full max-w-[1100px] items-center gap-3 px-4 md:px-8">
        <LogoMark className="size-7 md:hidden" title="Butiki" />
        <button
          type="button"
          onClick={onSearch}
          className="group flex h-9 min-w-0 flex-1 items-center gap-2 rounded-lg bg-foreground/[0.05] px-3 text-sm text-foreground/70 transition-colors hover:bg-foreground/[0.08] focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none md:max-w-md"
        >
          <HugeiconsIcon icon={Search01Icon} strokeWidth={2} className="size-4" />
          <span className="truncate">Rechercher</span>
          <Kbd className="ml-auto hidden md:inline-flex">⌘K</Kbd>
        </button>
        <div className="ml-auto flex items-center gap-1">
          <ThemeToggle />
          <Popover>
            <PopoverTrigger asChild>
              <Button variant="ghost" size="icon" aria-label={unread ? `Notifications\u00a0: ${unread} non lue${unread > 1 ? "s" : ""}` : "Notifications"} className="relative size-10 rounded-full">
                <HugeiconsIcon icon={Notification01Icon} strokeWidth={1.8} className="size-5" />
                {unread > 0 && (
                  <span aria-hidden className="absolute top-1.5 right-1.5 grid h-4 min-w-4 place-items-center rounded-full bg-danger px-1 text-[10px] font-semibold text-white tabular ring-2 ring-background">
                    {unread}
                  </span>
                )}
              </Button>
            </PopoverTrigger>
            <PopoverContent align="end" className="w-[min(380px,calc(100vw-1.5rem))] p-0">
              <div className="flex items-center justify-between border-b border-border/70 px-4 py-3">
                <p className="text-sm font-semibold">Notifications</p>
                {notifications && unread > 0 && (
                  <button type="button" onClick={notifications.onReadAll} className="min-h-8 rounded-md px-1 text-xs font-medium text-primary-ink hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
                    Tout marquer comme lu
                  </button>
                )}
              </div>
              {notifications && notifications.items.length ? (
                <ul className="max-h-[min(440px,70svh)] overflow-y-auto">
                  {notifications.items.map((n) => (
                    <li key={n.id} className="border-b border-border/60 last:border-0">
                      <a
                        href={n.href}
                        onClick={() => notifications.onOpen?.(n.id)}
                        className={cn("flex gap-3 px-4 py-3 transition-colors hover:bg-accent/60 focus-visible:bg-accent/60 focus-visible:outline-none", n.unread && "bg-primary/[0.04]")}
                      >
                        <span className="grid size-9 shrink-0 place-items-center rounded-xl bg-muted">
                          <HugeiconsIcon icon={n.icon} strokeWidth={1.8} className={cn("size-[18px]", n.tone)} />
                        </span>
                        <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                          <span className="flex items-start justify-between gap-2">
                            <span className={cn("text-sm", n.unread ? "font-semibold" : "font-medium")}>{n.title}</span>
                            <span className="shrink-0 text-[11px] text-muted-foreground">{n.when}</span>
                          </span>
                          <span className="text-[13px] text-pretty text-muted-foreground">{n.text}</span>
                        </span>
                        {n.unread && <span className="mt-1.5 size-2 shrink-0 rounded-full bg-primary" aria-label="Non lue" />}
                      </a>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="px-4 py-6 text-center text-sm text-muted-foreground">Aucune nouvelle notification.</p>
              )}
            </PopoverContent>
          </Popover>
          {account ? (
            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <Button variant="ghost" size="icon" className="size-10 rounded-full" aria-label={`Mon compte${"\u00a0"}: ${user.name}`}>
                  <Avatar className="size-8">
                    <AvatarFallback className="bg-primary text-[12px] font-semibold text-primary-foreground">{user.initials}</AvatarFallback>
                  </Avatar>
                </Button>
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end" className="w-64">
                <DropdownMenuLabel className="flex flex-col gap-0.5 font-normal">
                  <span className="font-medium">{user.name}</span>
                  {user.email && <span className="truncate text-xs text-muted-foreground">{user.email}</span>}
                  {user.via && <span className="text-xs text-muted-foreground">Connecté avec {user.via}</span>}
                </DropdownMenuLabel>
                <DropdownMenuSeparator />
                <DropdownMenuItem asChild>
                  <a href={account.securityHref}>Sécurité du compte</a>
                </DropdownMenuItem>
                <DropdownMenuItem onSelect={account.onSignOut}>Se déconnecter</DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          ) : (
            <>
              <Avatar className="size-8">
                <AvatarFallback className="bg-primary text-[12px] font-semibold text-primary-foreground">{user.initials}</AvatarFallback>
              </Avatar>
              <span className="sr-only">Connecté en tant que {user.name}</span>
            </>
          )}
        </div>
      </div>
    </header>
  )
}

/** Barre d'onglets façon iOS, visible sous 768 px. Le dernier onglet ouvre le menu complet. */
function BottomTabs({ nav, current }: { nav: ShellNavGroup[]; current: string }) {
  const { setOpenMobile } = useSidebar()
  const tabs = nav.flatMap((g) => g.items).filter((i) => i.tab).slice(0, 4)
  const inTabs = tabs.some((t) => t.id === current)
  return (
    <nav
      aria-label="Navigation principale"
      className="fixed inset-x-0 bottom-0 z-30 border-t print:hidden border-border/60 bg-background/80 pb-[env(safe-area-inset-bottom)] backdrop-blur-xl backdrop-saturate-150 md:hidden"
    >
      <ul className="mx-auto flex max-w-md">
        {tabs.map((t) => {
          const active = t.id === current
          return (
            <li key={t.id} className="flex-1">
              <a
                href={t.href}
                aria-current={active ? "page" : undefined}
                className={cn(
                  "flex h-14 flex-col items-center justify-center gap-0.5 text-[10.5px] font-medium tracking-[0.01em] transition-colors active:opacity-60",
                  active ? "text-primary-ink" : "text-muted-foreground",
                )}
              >
                <span className="relative">
                  <HugeiconsIcon icon={t.icon} strokeWidth={active ? 2 : 1.7} className="size-6" />
                  {t.badge ? (
                    <span className="absolute -top-1 left-[calc(100%-6px)] min-w-4 rounded-full bg-danger px-1 text-center text-[10px] leading-4 font-semibold text-white ring-2 ring-background tabular" aria-hidden>
                      {t.badge}
                    </span>
                  ) : null}
                </span>
                {t.label}
                {t.badge ? <span className="sr-only">, {t.badge} à traiter</span> : null}
              </a>
            </li>
          )
        })}
        <li className="flex-1">
          <button
            type="button"
            onClick={() => setOpenMobile(true)}
            aria-current={!inTabs ? "page" : undefined}
            className={cn(
              "flex h-14 w-full flex-col items-center justify-center gap-0.5 text-[10.5px] font-medium tracking-[0.01em] active:opacity-60",
              !inTabs ? "text-primary-ink" : "text-muted-foreground",
            )}
          >
            <HugeiconsIcon icon={Menu01Icon} strokeWidth={1.7} className="size-6" />
            Plus
          </button>
        </li>
      </ul>
    </nav>
  )
}
