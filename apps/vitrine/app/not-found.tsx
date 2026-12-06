export default function NotFound() {
  return (
    <main className="mx-auto flex min-h-svh max-w-2xl flex-col justify-center gap-4 px-6">
      <h1 className="text-3xl font-semibold tracking-tight">Page introuvable</h1>
      <p className="text-muted-foreground">Ce produit ou cette page n’existe pas, ou plus.</p>
      <a href="/" className="underline underline-offset-4">
        Retour à la boutique
      </a>
    </main>
  )
}
