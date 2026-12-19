/** Données structurées d'une page. Le `<` est échappé : un texte saisi par le commerçant ne peut pas fermer la balise. */
export function JsonLd({ data }: { data: object }) {
  return (
    <script
      type="application/ld+json"
      dangerouslySetInnerHTML={{ __html: JSON.stringify(data).replace(/</g, "\\u003c") }}
    />
  )
}
