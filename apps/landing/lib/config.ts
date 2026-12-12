/** Adresses fixées au build : le site est statique. */
export const SITE_URL = process.env.NEXT_PUBLIC_SITE_URL ?? "https://butiki.ci"
export const APP_URL = process.env.NEXT_PUBLIC_APP_URL ?? "https://pro.butiki.ci"
export const SIGN_UP_URL = `${APP_URL}/bienvenue`
export const SIGN_IN_URL = `${APP_URL}/connexion`

export const CONTACT = { email: "koffijackson21@gmail.com", phone: "+225 05 95 06 91 49", tel: "+2250595069149" }

export const TRIAL_DAYS = 14
