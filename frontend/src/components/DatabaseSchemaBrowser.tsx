import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  Alert,
  Button,
  Checkbox,
  Drawer,
  Empty,
  Input,
  Spin,
  Table,
  Tabs,
  Tag,
  Tooltip,
  Typography,
  type TableColumnsType,
} from 'antd'
import {
  ApartmentOutlined,
  DatabaseOutlined,
  EyeOutlined,
  KeyOutlined,
  MenuOutlined,
  ReloadOutlined,
  SearchOutlined,
  TableOutlined,
} from '@ant-design/icons'
import {
  getDatabaseCatalogs,
  getDatabaseTable,
  getDatabaseTables,
  type DatabaseCatalogSummary,
  type DatabaseColumnDetails,
  type DatabaseForeignKeyDetails,
  type DatabaseIndexDetails,
  type DatabaseTableDetails,
  type DatabaseTableSummary,
} from '../api/database'

const { Text, Title } = Typography

function namespaceKey(namespace: DatabaseCatalogSummary): string {
  return `${namespace.catalog ?? ''}\u0000${namespace.schema ?? ''}`
}

function tableTypeLabel(type: string): string {
  return type.toUpperCase().includes('VIEW') ? '视图' : '数据表'
}

function formatColumnType(column: DatabaseColumnDetails): string {
  const normalizedType = column.typeName.toUpperCase()
  const size = column.size
  if (size === null || size <= 0) return column.typeName

  if (normalizedType.includes('DECIMAL') || normalizedType.includes('NUMERIC')) {
    return `${column.typeName}(${size}, ${column.decimalDigits ?? 0})`
  }

  const hasLength = normalizedType.includes('CHAR') || normalizedType.includes('BINARY')
  const isLargeObject = normalizedType.includes('LOB') || size > 65_535
  if (hasLength && !isLargeObject) {
    return `${column.typeName}(${size})`
  }
  return column.typeName
}

function referencedTableName(foreignKey: DatabaseForeignKeyDetails): string {
  return [foreignKey.referencedCatalog, foreignKey.referencedSchema, foreignKey.referencedTable]
    .filter((part, index, parts) => part && parts.indexOf(part) === index)
    .join('.')
}

export function DatabaseSchemaBrowser() {
  const [catalogs, setCatalogs] = useState<DatabaseCatalogSummary[]>([])
  const [selectedCatalogKey, setSelectedCatalogKey] = useState('')
  const [tables, setTables] = useState<DatabaseTableSummary[]>([])
  const [selectedTableName, setSelectedTableName] = useState('')
  const [tableDetails, setTableDetails] = useState<DatabaseTableDetails | null>(null)
  const [query, setQuery] = useState('')
  const [includeSystem, setIncludeSystem] = useState(false)
  const [loadingCatalogs, setLoadingCatalogs] = useState(true)
  const [loadingTables, setLoadingTables] = useState(false)
  const [loadingDetails, setLoadingDetails] = useState(false)
  const [directoryOpen, setDirectoryOpen] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const tableRequestId = useRef(0)
  const detailRequestId = useRef(0)

  const selectedCatalog = catalogs.find(
    (catalog) => namespaceKey(catalog) === selectedCatalogKey,
  ) ?? null

  const loadCatalogs = useCallback(async (showSystem: boolean) => {
    setLoadingCatalogs(true)
    setError(null)
    try {
      const nextCatalogs = await getDatabaseCatalogs(showSystem)
      setCatalogs(nextCatalogs)
      setSelectedCatalogKey((current) => (
        nextCatalogs.some((catalog) => namespaceKey(catalog) === current)
          ? current
          : (nextCatalogs[0] ? namespaceKey(nextCatalogs[0]) : '')
      ))
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : '数据库列表加载失败')
    } finally {
      setLoadingCatalogs(false)
    }
  }, [])

  useEffect(() => {
    void loadCatalogs(includeSystem)
  }, [includeSystem, loadCatalogs])

  useEffect(() => {
    if (selectedCatalog === null) {
      setTables([])
      setSelectedTableName('')
      setTableDetails(null)
      return
    }

    const requestId = ++tableRequestId.current
    setLoadingTables(true)
    setSelectedTableName('')
    setTableDetails(null)
    setQuery('')
    void getDatabaseTables(selectedCatalog)
      .then((nextTables) => {
        if (requestId !== tableRequestId.current) return
        setTables(nextTables)
        setSelectedTableName(nextTables[0]?.name ?? '')
        setError(null)
      })
      .catch((loadError) => {
        if (requestId !== tableRequestId.current) return
        setTables([])
        setError(loadError instanceof Error ? loadError.message : '数据表列表加载失败')
      })
      .finally(() => {
        if (requestId === tableRequestId.current) setLoadingTables(false)
      })
  }, [selectedCatalogKey]) // selectedCatalog is resolved from this stable key

  useEffect(() => {
    if (selectedCatalog === null || !selectedTableName) {
      setTableDetails(null)
      return
    }

    const requestId = ++detailRequestId.current
    setLoadingDetails(true)
    void getDatabaseTable(selectedCatalog, selectedTableName)
      .then((details) => {
        if (requestId !== detailRequestId.current) return
        setTableDetails(details)
        setError(null)
      })
      .catch((loadError) => {
        if (requestId !== detailRequestId.current) return
        setTableDetails(null)
        setError(loadError instanceof Error ? loadError.message : '数据表结构加载失败')
      })
      .finally(() => {
        if (requestId === detailRequestId.current) setLoadingDetails(false)
      })
  }, [selectedCatalogKey, selectedTableName]) // catalog identity is included in the key

  const filteredTables = useMemo(() => {
    const normalizedQuery = query.trim().toLowerCase()
    if (!normalizedQuery) return tables
    return tables.filter((table) => (
      table.name.toLowerCase().includes(normalizedQuery)
      || table.remarks?.toLowerCase().includes(normalizedQuery)
    ))
  }, [query, tables])

  const primaryKeyColumns = useMemo(
    () => new Set(tableDetails?.primaryKeys.map((key) => key.columnName) ?? []),
    [tableDetails],
  )

  const columnColumns: TableColumnsType<DatabaseColumnDetails> = [
    {
      title: '字段',
      dataIndex: 'name',
      key: 'name',
      fixed: 'left',
      width: 210,
      render: (name: string, column) => (
        <div className="database-column-name">
          <Text code>{name}</Text>
          {primaryKeyColumns.has(name) && <Tag color="gold" icon={<KeyOutlined />}>主键</Tag>}
          {column.autoIncrement && <Tag>自增</Tag>}
        </div>
      ),
    },
    {
      title: '类型',
      key: 'type',
      width: 190,
      render: (_, column) => <Text code>{formatColumnType(column)}</Text>,
    },
    {
      title: '允许为空',
      dataIndex: 'nullable',
      key: 'nullable',
      width: 100,
      render: (nullable: boolean) => (
        <Tag color={nullable ? 'default' : 'blue'}>{nullable ? '是' : '否'}</Tag>
      ),
    },
    {
      title: '默认值',
      dataIndex: 'defaultValue',
      key: 'defaultValue',
      width: 170,
      render: (value: string | null) => value === null
        ? <Text type="secondary">无</Text>
        : <Text code>{value}</Text>,
    },
    {
      title: '说明',
      dataIndex: 'remarks',
      key: 'remarks',
      render: (remarks: string | null) => remarks || <Text type="secondary">-</Text>,
    },
  ]

  const indexColumns: TableColumnsType<DatabaseIndexDetails> = [
    { title: '索引名', dataIndex: 'name', key: 'name', render: (name: string) => <Text code>{name}</Text> },
    {
      title: '唯一性',
      dataIndex: 'unique',
      key: 'unique',
      width: 110,
      render: (unique: boolean) => <Tag color={unique ? 'green' : 'default'}>{unique ? '唯一' : '普通'}</Tag>,
    },
    { title: '类型', dataIndex: 'type', key: 'type', width: 120 },
    { title: '字段', dataIndex: 'columns', key: 'columns', render: (columns: string[]) => columns.join(', ') || '-' },
  ]

  const foreignKeyColumns: TableColumnsType<DatabaseForeignKeyDetails> = [
    { title: '外键名', dataIndex: 'name', key: 'name', render: (name: string | null) => name ? <Text code>{name}</Text> : '-' },
    { title: '本表字段', dataIndex: 'columnName', key: 'columnName', render: (name: string) => <Text code>{name}</Text> },
    {
      title: '引用字段',
      key: 'reference',
      render: (_, key) => <Text code>{referencedTableName(key)}.{key.referencedColumn}</Text>,
    },
    { title: '更新规则', dataIndex: 'updateRule', key: 'updateRule', width: 120 },
    { title: '删除规则', dataIndex: 'deleteRule', key: 'deleteRule', width: 120 },
  ]

  const selectTable = (tableName: string) => {
    setSelectedTableName(tableName)
    setDirectoryOpen(false)
  }

  const directory = (
    <div className="database-directory-content">
      <div className="database-directory-heading">
        <div>
          <Text strong>数据库</Text>
          <Text type="secondary">{catalogs.length}</Text>
        </div>
        <Checkbox checked={includeSystem} onChange={(event) => setIncludeSystem(event.target.checked)}>
          显示系统库
        </Checkbox>
      </div>

      {loadingCatalogs && catalogs.length === 0 ? (
        <div className="database-directory-loading"><Spin size="small" /><Text type="secondary">正在读取</Text></div>
      ) : catalogs.length === 0 ? (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有可见数据库" />
      ) : (
        <div className="database-catalog-list">
          {catalogs.map((catalog) => {
            const key = namespaceKey(catalog)
            const selected = key === selectedCatalogKey
            return (
              <div className={`database-catalog${selected ? ' is-selected' : ''}`} key={key}>
                <button type="button" onClick={() => setSelectedCatalogKey(key)}>
                  <DatabaseOutlined />
                  <span>{catalog.displayName}</span>
                  <small>{catalog.tableCount}</small>
                </button>
                {selected && (
                  <div className="database-table-directory">
                    <Input
                      allowClear
                      size="small"
                      value={query}
                      prefix={<SearchOutlined />}
                      placeholder="搜索表或视图"
                      aria-label="搜索数据表"
                      onChange={(event) => setQuery(event.target.value)}
                    />
                    {loadingTables ? (
                      <div className="database-table-loading"><Spin size="small" /></div>
                    ) : filteredTables.length === 0 ? (
                      <Text className="database-table-empty" type="secondary">没有匹配的数据表</Text>
                    ) : filteredTables.map((table) => (
                      <button
                        className={`database-table-item${table.name === selectedTableName ? ' is-selected' : ''}`}
                        key={table.name}
                        type="button"
                        onClick={() => selectTable(table.name)}
                      >
                        {table.type.toUpperCase().includes('VIEW') ? <EyeOutlined /> : <TableOutlined />}
                        <span>{table.name}</span>
                      </button>
                    ))}
                  </div>
                )}
              </div>
            )
          })}
        </div>
      )}
    </div>
  )

  const detailTabs = tableDetails ? [
    {
      key: 'columns',
      label: `字段 ${tableDetails.columns.length}`,
      children: (
        <Table
          className="database-structure-table"
          rowKey="name"
          columns={columnColumns}
          dataSource={tableDetails.columns}
          pagination={false}
          scroll={{ x: 900 }}
          size="middle"
        />
      ),
    },
    {
      key: 'indexes',
      label: `索引 ${tableDetails.indexes.length}`,
      children: tableDetails.indexes.length > 0 ? (
        <Table
          className="database-structure-table"
          rowKey="name"
          columns={indexColumns}
          dataSource={tableDetails.indexes}
          pagination={false}
          scroll={{ x: 640 }}
        />
      ) : <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="该表没有索引" />,
    },
    {
      key: 'foreign-keys',
      label: `外键 ${tableDetails.foreignKeys.length}`,
      children: tableDetails.foreignKeys.length > 0 ? (
        <Table
          className="database-structure-table"
          rowKey={(key) => `${key.name ?? ''}-${key.columnName}-${key.keySequence}`}
          columns={foreignKeyColumns}
          dataSource={tableDetails.foreignKeys}
          pagination={false}
          scroll={{ x: 760 }}
        />
      ) : <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="该表没有外键" />,
    },
  ] : []

  return (
    <main className="database-browser">
      <header className="database-page-header">
        <div>
          <Title level={2}>数据库结构</Title>
        </div>
        <Button
          icon={<ReloadOutlined spin={loadingCatalogs} />}
          disabled={loadingCatalogs}
          onClick={() => void loadCatalogs(includeSystem)}
        >
          刷新结构
        </Button>
      </header>

      <section className="database-browser-content">
        <div className="database-summary-band">
          <span className="database-summary-icon"><DatabaseOutlined /></span>
          <div>
            <Text strong>{catalogs.length} 个可见数据库</Text>
            <Text type="secondary">当前连接共发现 {catalogs.reduce((sum, catalog) => sum + catalog.tableCount, 0)} 张表与视图</Text>
          </div>
          <Tag color="green">只读元数据</Tag>
        </div>

        {error && (
          <Alert
            className="database-alert"
            type="error"
            showIcon
            title={error}
            action={<Button size="small" danger onClick={() => void loadCatalogs(includeSystem)}>重新加载</Button>}
          />
        )}

        <Button
          className="database-mobile-directory"
          icon={<MenuOutlined />}
          onClick={() => setDirectoryOpen(true)}
        >
          选择数据库和表
        </Button>

        <div className="database-workbench">
          <aside className="database-directory" aria-label="数据库和数据表目录">
            {directory}
          </aside>

          <section className="database-definition" aria-live="polite">
            {loadingDetails ? (
              <div className="database-definition-loading"><Spin /><Text type="secondary">正在读取表结构</Text></div>
            ) : tableDetails === null ? (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="选择一张数据表查看结构" />
            ) : (
              <>
                <header className="database-definition-header">
                  <div className="database-definition-title">
                    <span>{tableDetails.type.toUpperCase().includes('VIEW') ? <EyeOutlined /> : <TableOutlined />}</span>
                    <div>
                      <Title level={3}>{tableDetails.name}</Title>
                      <Text type="secondary">{selectedCatalog?.displayName}</Text>
                    </div>
                  </div>
                  <div className="database-definition-tags">
                    <Tag color={tableDetails.type.toUpperCase().includes('VIEW') ? 'gold' : 'green'}>
                      {tableTypeLabel(tableDetails.type)}
                    </Tag>
                    {tableDetails.primaryKeys.length > 0 && (
                      <Tooltip title={tableDetails.primaryKeys.map((key) => key.columnName).join(', ')}>
                        <Tag icon={<KeyOutlined />}>{tableDetails.primaryKeys.length} 个主键字段</Tag>
                      </Tooltip>
                    )}
                  </div>
                </header>

                {tableDetails.remarks && <Text className="database-table-remarks">{tableDetails.remarks}</Text>}

                <Tabs
                  className="database-definition-tabs"
                  defaultActiveKey="columns"
                  items={detailTabs}
                  tabBarExtraContent={{
                    right: <Text type="secondary"><ApartmentOutlined /> 结构元数据</Text>,
                  }}
                />
              </>
            )}
          </section>
        </div>
      </section>

      <Drawer
        className="database-directory-drawer"
        title="数据库和数据表"
        placement="left"
        size="min(360px, 92vw)"
        open={directoryOpen}
        onClose={() => setDirectoryOpen(false)}
      >
        {directory}
      </Drawer>
    </main>
  )
}
