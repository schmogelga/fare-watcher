import type { ReactNode } from 'react'

export type StatusKind = 'empty' | 'error' | 'info'

export type StatusMessageProps = {
  kind: StatusKind
  title: string
  children?: ReactNode
}

export function StatusMessage({ kind, title, children }: StatusMessageProps) {
  return (
    <div
      className={`status status-${kind}`}
      role={kind === 'error' ? 'alert' : 'status'}
      data-testid={`status-${kind}`}
    >
      <strong>{title}</strong>
      {children ? <div className="status-body">{children}</div> : null}
    </div>
  )
}
