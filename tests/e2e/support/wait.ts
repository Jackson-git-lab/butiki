/** Rejoue la lecture jusqu'à obtenir une valeur (ni `undefined`, ni `null`, ni `false`), ou échoue après le délai. */
export async function eventually<T>(
  read: () => Promise<T | undefined | null | false>,
  what: string,
  { timeoutMs = 60_000, everyMs = 1_000 } = {},
): Promise<T> {
  const deadline = Date.now() + timeoutMs
  let lastError: unknown
  for (;;) {
    try {
      const value = await read()
      if (value) return value
    } catch (error) {
      lastError = error
    }
    if (Date.now() > deadline) {
      throw new Error(`Délai dépassé en attendant ${what}${lastError ? ` (${String(lastError)})` : ""}`)
    }
    await new Promise((resolve) => setTimeout(resolve, everyMs))
  }
}
