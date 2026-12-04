import Keycloak from 'keycloak-js'

/** Login corporativo con Keycloak (OIDC + PKCE). El token viaja como Bearer a las APIs vía el gateway. */
export const keycloak = new Keycloak({
  url: `${window.location.origin}/auth`,
  realm: 'vanguard',
  clientId: 'scenario-web',
})

export async function iniciarSesion(): Promise<void> {
  await keycloak.init({ onLoad: 'login-required', pkceMethod: 'S256', checkLoginIframe: false })
  setInterval(() => {
    keycloak.updateToken(60).catch(() => keycloak.login())
  }, 30_000)
}

export function usuario(): string {
  return (keycloak.tokenParsed?.preferred_username as string) ?? ''
}

export function nombreUsuario(): string {
  const t = keycloak.tokenParsed as { given_name?: string; family_name?: string } | undefined
  return [t?.given_name, t?.family_name].filter(Boolean).join(' ') || usuario()
}

export function tieneRol(rol: string): boolean {
  const roles = (keycloak.tokenParsed?.realm_access?.roles as string[] | undefined) ?? []
  return roles.includes(rol)
}

export const ROL = {
  adminMaestro: 'scn-admin-maestro',
  planificador: 'scn-planificador',
  aprobador: 'scn-aprobador',
  consulta: 'scn-consulta',
  adminManoObra: 'scn-admin-mano-obra',
} as const
