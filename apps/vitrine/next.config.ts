import type { NextConfig } from "next"
import createNextIntlPlugin from "next-intl/plugin"

const config: NextConfig = {
  // Demandé par l'image de production : un serveur autonome, avec les seuls fichiers nécessaires.
  output: process.env.NEXT_OUTPUT === "standalone" ? "standalone" : undefined,
  // Les paquets du dépôt sont livrés en TypeScript : Next les compile avec l'application.
  transpilePackages: ["@butiki/ui", "@butiki/api-client", "@butiki/i18n"],
  // Ne pas annoncer le serveur utilisé.
  poweredByHeader: false,
  // Adresse courte des liens de suivi envoyés par message.
  redirects: async () => [{ source: "/s/:code", destination: "/suivi/:code", permanent: false }],
}

export default createNextIntlPlugin("./i18n/request.ts")(config)
