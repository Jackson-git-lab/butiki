import { Empty, EmptyDescription, EmptyHeader, EmptyTitle } from "@butiki/ui/components/ui/empty"

export function ShopsPage() {
  return (
    <div className="flex flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">Boutiques</h1>
      <Empty className="border">
        <EmptyHeader>
          <EmptyTitle>Aucune boutique pour l’instant</EmptyTitle>
          <EmptyDescription>
            Les boutiques créées sur Butiki apparaîtront ici, avec leur état de vérification.
          </EmptyDescription>
        </EmptyHeader>
      </Empty>
    </div>
  )
}
