export function createCompactId(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  const binary = String.fromCharCode(...bytes)

  return btoa(binary)
    .replaceAll('+', '-')
    .replaceAll('/', '_')
    .replace(/=+$/, '')
}
