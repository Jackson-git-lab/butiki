import { HugeiconsIcon } from "@hugeicons/react"
import { PencilEdit02Icon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Card } from "../../src/components/ui/card"
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "../../src/components/ui/empty"
import { PageHeader } from "../../src/components/commerce"

/** Écran prévu dans l'architecture mais pas encore dessiné : on le dit clairement. */
export function TodoPage({ title }: { title: string }) {
  return (
    <div className="flex flex-col gap-5">
      <PageHeader title={title} />
      <Card className="py-0">
        <Empty className="py-14">
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <HugeiconsIcon icon={PencilEdit02Icon} strokeWidth={2} />
            </EmptyMedia>
            <EmptyTitle>Écran à concevoir</EmptyTitle>
            <EmptyDescription>Cet écran est prévu dans l’architecture des interfaces. Il sera dessiné à l’étape des maquettes.</EmptyDescription>
          </EmptyHeader>
          <EmptyContent>
            <Button variant="outline" asChild>
              <a href="#/">Retour à l’accueil</a>
            </Button>
          </EmptyContent>
        </Empty>
      </Card>
    </div>
  )
}

export function NotFoundPage() {
  return (
    <div className="flex flex-col gap-5">
    <PageHeader title="Page introuvable" />
    <Card className="py-0">
      <Empty className="py-14">
        <EmptyHeader>
          <EmptyTitle>Cette page n’existe pas</EmptyTitle>
          <EmptyDescription>Le lien est peut-être incomplet. Revenez à l’accueil pour continuer.</EmptyDescription>
        </EmptyHeader>
        <EmptyContent>
          <Button asChild>
            <a href="#/">Retour à l’accueil</a>
          </Button>
        </EmptyContent>
      </Empty>
    </Card>
    </div>
  )
}
