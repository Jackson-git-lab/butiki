// @vitest-environment node
import { existsSync, readdirSync, readFileSync } from "node:fs"
import { dirname, join, resolve } from "node:path"
import { describe, expect, it } from "vitest"

const root = resolve(import.meta.dirname, "..")
const ui = resolve(root, "../../packages/ui/src")

const read = (file: string) => readFileSync(file, "utf8")

const sources = ["app", "components", "lib"].flatMap((dir) =>
  readdirSync(join(root, dir), { recursive: true, encoding: "utf8" })
    .filter((name) => /\.tsx?$/.test(name) && !/\.test\./.test(name))
    .map((name) => join(root, dir, name)),
)

/** Composants de @butiki/ui affichés par la vitrine, y compris ceux qu'ils importent entre eux. */
function usedComponents() {
  const found = new Set<string>()
  const visit = (file: string) => {
    for (const [, path] of read(file).matchAll(/from "(@butiki\/ui\/components\/[^"]+|\.\.?\/[^"]+)"/g)) {
      const target = path!.startsWith("@")
        ? join(ui, path!.replace("@butiki/ui/", "") + ".tsx")
        : resolve(dirname(file), path + ".tsx")
      // Les modules sans JSX (.ts) n'ont aucune classe à générer.
      if (target.startsWith(join(ui, "components")) && !found.has(target) && existsSync(target)) {
        found.add(target)
        visit(target)
      }
    }
  }
  sources.forEach(visit)
  return [...found]
}

describe("feuille de style de la vitrine", () => {
  it("déclare la source de chaque composant de @butiki/ui affiché", () => {
    const css = read(join(root, "app/globals.css"))
    const declared = [...css.matchAll(/@source "([^"]+)"/g)].map(([, path]) => resolve(root, "app", path!))
    expect(usedComponents().length).toBeGreaterThan(0)
    expect(declared).toEqual(expect.arrayContaining(usedComponents()))
  })
})
