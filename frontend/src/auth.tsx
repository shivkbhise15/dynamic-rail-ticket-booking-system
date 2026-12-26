import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, getToken, login, register, setToken, type AuthResponse, type UserProfile } from './api'

interface AuthContextValue {
  user: UserProfile | null
  loading: boolean
  signIn: (email: string, password: string) => Promise<void>
  signUp: (email: string, password: string, fullName: string) => Promise<void>
  signOut: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null)
  const [loading, setLoading] = useState(Boolean(getToken()))

  useEffect(() => {
    if (!getToken()) return
    api<UserProfile>('/auth/me').then(setUser).catch(() => { setToken(null); setUser(null) }).finally(() => setLoading(false))
  }, [])

  const accept = (response: AuthResponse) => { setToken(response.accessToken); setUser(response.profile); setLoading(false) }
  const value = useMemo<AuthContextValue>(() => ({
    user, loading,
    signIn: async (email, password) => accept(await login(email, password)),
    signUp: async (email, password, fullName) => accept(await register(email, password, fullName)),
    signOut: () => { setToken(null); setUser(null) },
  }), [user, loading])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used within AuthProvider')
  return context
}
