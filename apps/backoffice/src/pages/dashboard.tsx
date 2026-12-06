import { Card, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"

export function DashboardPage() {
  return (
    <div className="flex flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">Tableau de bord</h1>
      <Card>
        <CardHeader>
          <CardTitle>Votre boutique</CardTitle>
          <CardDescription>Les commandes, les produits et les ventes apparaîtront ici.</CardDescription>
        </CardHeader>
      </Card>
    </div>
  )
}
