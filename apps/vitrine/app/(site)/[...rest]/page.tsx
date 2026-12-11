import { notFound } from "next/navigation"

/** Avec deux mises en page racines, une adresse inconnue doit passer par une route pour garder sa page 404. */
export default function UnknownPage() {
  notFound()
}
