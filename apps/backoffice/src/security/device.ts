// L'ordre compte : Edge, Opera et Samsung Internet se disent aussi Chrome, qui se dit aussi Safari.
const BROWSERS: [RegExp, string][] = [
  [/Edg(e|A|iOS)?\//, "Edge"],
  [/OPR\/|OPiOS\/|Opera/, "Opera"],
  [/SamsungBrowser\//, "Samsung Internet"],
  [/Firefox\/|FxiOS\//, "Firefox"],
  [/Chrome\/|CriOS\//, "Chrome"],
  [/Safari\//, "Safari"],
]

// Android se dit aussi Linux, et iPhone « like Mac OS X ».
const SYSTEMS: [RegExp, string][] = [
  [/iPhone/, "iPhone"],
  [/iPad/, "iPad"],
  [/Android/, "Android"],
  [/Windows/, "Windows"],
  [/CrOS/, "ChromeOS"],
  [/Mac OS X|Macintosh/, "macOS"],
  [/Linux/, "Linux"],
]

const find = (list: [RegExp, string][], value: string) => list.find(([pattern]) => pattern.test(value))?.[1]

/** Navigateur et système devinés depuis l'en-tête User-Agent : seulement pour aider à reconnaître un appareil. */
export function describeDevice(userAgent: string | undefined) {
  const value = userAgent ?? ""
  return { browser: find(BROWSERS, value), system: find(SYSTEMS, value) }
}
