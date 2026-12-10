import { expect, it } from "vitest"
import { fill, plural } from "./labels"

it("remplit les variables et choisit le pluriel selon la langue", () => {
  expect(fill("Passer à {count}", { count: 2 })).toBe("Passer à 2")
  expect(fill("Bonjour {name}", {})).toBe("Bonjour {name}")
  expect(plural("fr", 1, "# article", "# articles")).toBe("1 article")
  expect(plural("fr", 0, "# article", "# articles")).toBe("0 article")
  expect(plural("en", 0, "# item", "# items")).toBe("0 items")
})
