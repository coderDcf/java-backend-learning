export interface DatabaseCatalogSummary {
  catalog: string | null
  schema: string | null
  displayName: string
  tableCount: number
  system: boolean
}

export interface DatabaseTableSummary {
  name: string
  type: string
  remarks: string | null
}

export interface DatabaseColumnDetails {
  name: string
  typeName: string
  jdbcType: number
  size: number | null
  decimalDigits: number | null
  nullable: boolean
  defaultValue: string | null
  autoIncrement: boolean
  ordinalPosition: number
  remarks: string | null
}

export interface DatabasePrimaryKeyDetails {
  name: string | null
  columnName: string
  keySequence: number
}

export interface DatabaseIndexDetails {
  name: string
  unique: boolean
  type: string
  columns: string[]
}

export interface DatabaseForeignKeyDetails {
  name: string | null
  columnName: string
  referencedCatalog: string | null
  referencedSchema: string | null
  referencedTable: string
  referencedColumn: string
  keySequence: number
  updateRule: string
  deleteRule: string
}

export interface DatabaseTableDetails extends DatabaseTableSummary {
  catalog: string | null
  schema: string | null
  columns: DatabaseColumnDetails[]
  primaryKeys: DatabasePrimaryKeyDetails[]
  indexes: DatabaseIndexDetails[]
  foreignKeys: DatabaseForeignKeyDetails[]
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string): Promise<T> {
  let response: Response
  try {
    response = await fetch(url)
  } catch {
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }

  const body = await response.json().catch(() => null) as ApiResponse<T> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

function namespaceQuery(namespace: DatabaseCatalogSummary): URLSearchParams {
  const query = new URLSearchParams()
  if (namespace.catalog !== null) query.set('catalog', namespace.catalog)
  if (namespace.schema !== null) query.set('schema', namespace.schema)
  return query
}

export function getDatabaseCatalogs(includeSystem = false): Promise<DatabaseCatalogSummary[]> {
  return request<DatabaseCatalogSummary[]>(`/api/database/catalogs?includeSystem=${includeSystem}`)
}

export function getDatabaseTables(
  namespace: DatabaseCatalogSummary,
): Promise<DatabaseTableSummary[]> {
  return request<DatabaseTableSummary[]>(`/api/database/tables?${namespaceQuery(namespace)}`)
}

export function getDatabaseTable(
  namespace: DatabaseCatalogSummary,
  tableName: string,
): Promise<DatabaseTableDetails> {
  const query = namespaceQuery(namespace)
  query.set('name', tableName)
  return request<DatabaseTableDetails>(`/api/database/table?${query}`)
}
