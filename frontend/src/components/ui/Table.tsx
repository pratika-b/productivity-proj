import { clsx } from 'clsx';

// ── Types ──────────────────────────────────────────────────────────────

export interface Column<T extends object> {
  /** Unique key matching a key of T, or arbitrary string for computed cols */
  key:         string;
  header:      React.ReactNode;
  /** Render the cell. Receives the row data object. */
  render?:     (row: T) => React.ReactNode;
  /** Optional accessor as fallback when render is omitted */
  accessor?:   keyof T;
  className?:  string;
  headerClassName?: string;
  align?:      'left' | 'center' | 'right';
}

export interface TableProps<T extends object> {
  columns:     Column<T>[];
  data:        T[];
  /** Key extractor for React reconciliation */
  rowKey:      (row: T) => string | number;
  onRowClick?: (row: T) => void;
  loading?:    boolean;
  emptyMessage?: string;
  className?:  string;
  stickyHeader?: boolean;
}

/**
 * Generic data table.
 *
 * @example
 * <Table
 *   columns={[
 *     { key: 'name',   header: 'Name',   accessor: 'fullName' },
 *     { key: 'status', header: 'Status', render: (row) => <Badge>{row.status}</Badge> },
 *   ]}
 *   data={goals}
 *   rowKey={(g) => g.id}
 *   onRowClick={(g) => navigate(`/goals/${g.id}`)}
 * />
 */
export default function Table<T extends object>({
  columns,
  data,
  rowKey,
  onRowClick,
  loading      = false,
  emptyMessage = 'No records found.',
  className,
  stickyHeader = false,
}: TableProps<T>) {
  const alignClass = (align?: 'left' | 'center' | 'right') =>
    align === 'center' ? 'text-center' : align === 'right' ? 'text-right' : 'text-left';

  return (
    <div className={clsx('overflow-x-auto rounded-xl border border-surface-200', className)}>
      <table className="w-full text-sm text-surface-700 border-collapse">
        {/* Head */}
        <thead
          className={clsx(
            'bg-surface-50 text-xs text-surface-500 uppercase tracking-wider',
            stickyHeader && 'sticky top-0 z-10',
          )}
        >
          <tr>
            {columns.map((col) => (
              <th
                key={col.key}
                className={clsx(
                  'px-4 py-3 font-semibold border-b border-surface-200',
                  alignClass(col.align),
                  col.headerClassName,
                )}
              >
                {col.header}
              </th>
            ))}
          </tr>
        </thead>

        {/* Body */}
        <tbody className="divide-y divide-surface-100">
          {loading ? (
            // Skeleton rows
            Array.from({ length: 5 }).map((_, i) => (
              <tr key={i} className="animate-pulse">
                {columns.map((col) => (
                  <td key={col.key} className="px-4 py-3">
                    <div className="h-4 bg-surface-200 rounded w-3/4" />
                  </td>
                ))}
              </tr>
            ))
          ) : data.length === 0 ? (
            <tr>
              <td
                colSpan={columns.length}
                className="px-4 py-12 text-center text-surface-400"
              >
                {emptyMessage}
              </td>
            </tr>
          ) : (
            data.map((row) => (
              <tr
                key={rowKey(row)}
                onClick={onRowClick ? () => onRowClick(row) : undefined}
                className={clsx(
                  'bg-white transition-colors duration-100',
                  onRowClick && 'cursor-pointer hover:bg-primary-50/60',
                )}
              >
                {columns.map((col) => (
                  <td
                    key={col.key}
                    className={clsx('px-4 py-3', alignClass(col.align), col.className)}
                  >
                    {col.render
                      ? col.render(row)
                      : col.accessor
                        ? String(row[col.accessor] ?? '')
                        : null}
                  </td>
                ))}
              </tr>
            ))
          )}
        </tbody>
      </table>
    </div>
  );
}
