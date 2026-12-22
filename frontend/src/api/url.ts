type QueryValue = string | number | boolean | null | undefined

export function apiUrl(
  path: string,
  parameters: Record<string, QueryValue> = {},
): string {
  const query = new URLSearchParams()
  Object.entries(parameters).forEach(([name, value]) => {
    if (value !== null && value !== undefined) query.set(name, String(value))
  })

  const queryString = query.toString()
  return queryString ? `${path}?${queryString}` : path
}
