// API publique de démonstration pour mesurer la vitrine sans lancer Commerce (Lighthouse CI).
// Une boutique « demo » de 24 produits, des images SVG générées. Usage : node perf/demo-api.mjs [port]
import { createServer } from "node:http"

const port = Number(process.argv[2] ?? 8099)
const base = `http://127.0.0.1:${port}`
const colors = ["#d8c3a5", "#8e8d8a", "#e98074", "#e85a4f", "#6b8f71", "#3a2fa8"]
const image = (i) => ({
  mediaId: `00000000-0000-4000-8000-${String(i).padStart(12, "0")}`,
  url: `${base}/img/${i}-800.svg`,
  srcset: [320, 640, 800].map((w) => `${base}/img/${i}-${w}.svg ${w}w`).join(", "),
})
const products = Array.from({ length: 24 }, (_, i) => ({
  id: `10000000-0000-4000-8000-${String(i + 1).padStart(12, "0")}`,
  name:
    ["Robe en wax", "Sac cabas tressé", "Pagne kita", "Sandales cuir", "Boubou brodé", "Foulard bogolan"][i % 6] +
    ` ${i + 1}`,
  description: "Fabriqué à Abidjan, en petite série. Coton imprimé, lavable à 30 °C.",
  priceAmount: 5000 + i * 750,
  compareAtAmount: i % 5 === 0 ? 9000 + i * 750 : null,
  currency: "XOF",
  categoryId: null,
  images: [image(i), image(i + 100)],
  options: i % 2 ? { Taille: ["S", "M", "L"] } : {},
  inStock: i % 7 !== 3,
  lowStock: i % 4 === 1,
}))
const shop = {
  id: "20000000-0000-4000-8000-000000000001",
  slug: "demo",
  name: "Chez Awa",
  country: "CI",
  currency: "XOF",
  locale: "fr",
  template: "FASHION",
  status: "ACTIVE",
  published: true,
  sellerName: "Awa Koné",
  theme: {
    primaryColor: "#0f766e",
    tagline: "Pagnes et accessoires faits main à Abidjan",
    about: "Une petite boutique familiale de Cocody.",
    bannerUrl: `${base}/img/banner-1600.svg`,
    contact: { phone: "+225 07 12 34 56 78", address: "Cocody, Abidjan", hours: "Lun–Sam, 9 h – 19 h" },
  },
}

const json = (res, body, status = 200) => {
  res.writeHead(status, { "Content-Type": "application/json" })
  res.end(JSON.stringify(body))
}

createServer((req, res) => {
  const url = new URL(req.url ?? "/", base)
  const path = url.pathname
  const svg = path.match(/^\/img\/([\w]+)-(\d+)\.svg$/)
  if (svg) {
    const [, id, width] = svg
    const color = colors[(Number.parseInt(id, 10) || 0) % colors.length]
    res.writeHead(200, { "Content-Type": "image/svg+xml", "Cache-Control": "public, max-age=31536000" })
    return res.end(
      `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${width}"><rect width="100%" height="100%" fill="${color}"/></svg>`,
    )
  }
  if (!path.startsWith("/public/shops/demo")) return json(res, { code: "not-found" }, 404)
  const rest = path.slice("/public/shops/demo".length)
  if (rest === "") return json(res, shop)
  if (rest === "/categories") return json(res, [])
  if (rest === "/delivery") {
    const zones = [
      {
        id: "40000000-0000-4000-8000-000000000001",
        name: "Abidjan nord",
        areas: ["Cocody", "Bingerville"],
        feeAmount: 1500,
        delay: "2 h",
      },
      {
        id: "40000000-0000-4000-8000-000000000002",
        name: "Abidjan sud",
        areas: ["Koumassi", "Port-Bouët"],
        feeAmount: 2000,
        delay: "24 h",
      },
    ]
    return json(res, { pickup: true, cashOnDelivery: true, zones, paymentMethods: ["CASH_ON_DELIVERY"] })
  }
  if (rest === "/products") {
    const q = url.searchParams.get("q")?.toLowerCase()
    const items = q ? products.filter((p) => p.name.toLowerCase().includes(q)) : products
    return json(res, { items, page: 0, size: 24, totalItems: items.length, totalPages: 1 })
  }
  const product = products.find((p) => rest === `/products/${p.id}`)
  if (product) {
    const variants = (product.options.Taille ?? []).map((size, i) => ({
      id: `30000000-0000-4000-8000-${String(i + 1).padStart(12, "0")}`,
      options: { Taille: size },
      priceAmount: product.priceAmount,
      inStock: i !== 2,
    }))
    return json(res, { product, attributes: { Matière: "Coton wax", Origine: "Côte d’Ivoire" }, variants })
  }
  return json(res, { code: "not-found" }, 404)
}).listen(port, "127.0.0.1", () => console.log(`API de démonstration sur ${base}`))
