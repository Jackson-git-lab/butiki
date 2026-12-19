// Les tests lisent le service worker tel quel (import Vite avec ?raw).
declare module "*?raw" {
  const content: string
  export default content
}
