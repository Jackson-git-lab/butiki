import type { NextConfig } from "next"

const config: NextConfig = {
  // Site entièrement statique : le dossier out/ se sert tel quel.
  output: "export",
  // Une page par dossier (tarifs/index.html) : aucune réécriture à prévoir sur le serveur.
  trailingSlash: true,
  transpilePackages: ["@butiki/ui", "@butiki/i18n"],
  experimental: { globalNotFound: true },
}

export default config
