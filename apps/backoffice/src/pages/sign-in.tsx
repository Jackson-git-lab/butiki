import { Logo } from "@butiki/ui/components/logo"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Field, FieldDescription, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { examplePhone, formatPhone, phoneError } from "@butiki/ui/lib/countries"
import { useForm } from "react-hook-form"

type SignInForm = { phone: string }

/** Connexion par numéro de téléphone : le numéro est vérifié ici, l'envoi du code viendra avec l'API d'identité. */
export function SignInPage({ onSubmit = () => {} }: { onSubmit?: (form: SignInForm) => void }) {
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<SignInForm>({ defaultValues: { phone: "" } })

  return (
    <main className="grid min-h-svh place-items-center bg-background px-4">
      <Card className="w-full max-w-sm">
        <CardHeader className="gap-3">
          <Logo className="h-7" />
          <CardTitle className="text-xl">Se connecter</CardTitle>
          <CardDescription>Nous vous envoyons un code par SMS.</CardDescription>
        </CardHeader>
        <CardContent>
          <form noValidate onSubmit={handleSubmit(onSubmit)} className="flex flex-col gap-5">
            <Field data-invalid={!!errors.phone}>
              <FieldLabel htmlFor="phone">Numéro de téléphone</FieldLabel>
              <Input
                id="phone"
                type="tel"
                autoComplete="tel"
                inputMode="tel"
                aria-invalid={!!errors.phone}
                placeholder={formatPhone(examplePhone())}
                {...register("phone", { validate: (value) => phoneError(value) ?? true })}
              />
              {errors.phone ? (
                <FieldError errors={[errors.phone]} />
              ) : (
                <FieldDescription>Le numéro de votre compte commerçant.</FieldDescription>
              )}
            </Field>
            <Button type="submit" size="lg" disabled={isSubmitting}>
              Recevoir le code
            </Button>
          </form>
        </CardContent>
      </Card>
    </main>
  )
}
