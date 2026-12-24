import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import {
  getCurrentUser,
  login as loginRequest,
  logout as logoutRequest,
  type CurrentUser,
} from '../api/auth'

interface AuthContextValue {
  user: CurrentUser | null
  loading: boolean
  error: string | null
  isAdmin: boolean
  login: (username: string, password: string) => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<CurrentUser | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    void getCurrentUser()
      .then((currentUser) => {
        if (active) setUser(currentUser)
      })
      .catch((loadError) => {
        if (active) setError(loadError instanceof Error ? loadError.message : '登录状态读取失败')
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    const handleUnauthorized = () => setUser(null)
    window.addEventListener('auth:unauthorized', handleUnauthorized)
    return () => window.removeEventListener('auth:unauthorized', handleUnauthorized)
  }, [])

  const login = useCallback(async (username: string, password: string) => {
    setError(null)
    try {
      setUser(await loginRequest(username, password))
    } catch (loginError) {
      const message = loginError instanceof Error ? loginError.message : '登录失败'
      setError(message)
      throw loginError
    }
  }, [])

  const logout = useCallback(async () => {
    setError(null)
    try {
      await logoutRequest()
    } finally {
      setUser(null)
    }
  }, [])

  const value = useMemo<AuthContextValue>(() => ({
    user,
    loading,
    error,
    isAdmin: user?.role === 'ADMIN',
    login,
    logout,
  }), [error, loading, login, logout, user])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth 必须在 AuthProvider 中使用')
  return context
}
