import type { NextConfig } from "next"
import createNextIntlPlugin from "next-intl/plugin"

const config: NextConfig = {
  // Les paquets du dépôt sont livrés en TypeScript : Next les compile avec l'application.
  transpilePackages: ["@butiki/ui", "@butiki/api-client", "@butiki/i18n"],
}

export default createNextIntlPlugin("./i18n/request.ts")(config)
