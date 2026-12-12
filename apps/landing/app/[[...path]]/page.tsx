import type { Metadata } from "next"
import { notFound } from "next/navigation"
import { SitePage } from "../../components/site-page"
import { pageMetadata } from "../../lib/metadata"
import { allRoutes, resolveRoute } from "../../lib/routes"

type Props = { params: Promise<{ path?: string[] }> }

// Toutes les pages sont connues au build : une adresse inconnue donne la page 404.
export const dynamicParams = false

export function generateStaticParams() {
  return allRoutes()
}

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const route = resolveRoute((await params).path)
  return route ? pageMetadata(route.locale, route.page) : {}
}

export default async function Page({ params }: Props) {
  const route = resolveRoute((await params).path)
  if (!route) notFound()
  return <SitePage {...route} />
}
