import type { NextConfig } from "next"

const config: NextConfig = {
  // Les paquets du dépôt sont livrés en TypeScript : Next les compile avec l'application.
  transpilePackages: ["@butiki/ui", "@butiki/api-client"],
}

export default config
