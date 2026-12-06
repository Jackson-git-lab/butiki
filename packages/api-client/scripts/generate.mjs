// Génère les types TypeScript de l'API à partir des documents OpenAPI de contracts/openapi.
// Les documents sont exportés des services par tools/openapi/export.sh.
import { mkdir, readdir, readFile, writeFile } from "node:fs/promises"
import openapiTS, { astToString } from "openapi-typescript"

const source = new URL("../../../contracts/openapi/", import.meta.url)
const target = new URL("../src/schema/", import.meta.url)

await mkdir(target, { recursive: true })
for (const file of (await readdir(source)).filter((f) => f.endsWith(".json")).sort()) {
  const document = JSON.parse(await readFile(new URL(file, source), "utf8"))
  const ast = await openapiTS(document)
  const header = `// Généré depuis contracts/openapi/${file} par \`pnpm api:generate\`. Ne pas modifier à la main.\n\n`
  await writeFile(new URL(file.replace(/\.json$/, ".ts"), target), header + astToString(ast))
  console.log(`${file} -> src/schema/${file.replace(/\.json$/, ".ts")}`)
}
