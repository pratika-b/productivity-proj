import { clsx } from 'clsx';

type LoadingVariant = 'spinner' | 'skeleton' | 'dots' | 'page';

export interface LoadingProps {
  variant?:  LoadingVariant;
  size?:     'sm' | 'md' | 'lg';
  text?:     string;
  className?: string;
}

/**
 * Flexible loading indicator with multiple visual styles.
 *
 * @example
 * // Full-page loader
 * <Loading variant="page" text="Loading dashboard..." />
 *
 * // Inline spinner
 * <Loading variant="spinner" size="sm" />
 *
 * // Skeleton block (use inside card)
 * <Loading variant="skeleton" />
 */
export default function Loading({
  variant  = 'spinner',
  size     = 'md',
  text,
  className,
}: LoadingProps) {
  if (variant === 'page') {
    return (
      <div className="fixed inset-0 z-40 flex flex-col items-center justify-center bg-white/80 backdrop-blur-sm">
        <SpinnerSVG size="lg" />
        {text && (
          <p className="mt-4 text-sm text-surface-500 animate-pulse">{text}</p>
        )}
      </div>
    );
  }

  if (variant === 'dots') {
    return (
      <div className={clsx('flex items-center gap-1', className)}>
        {[0, 1, 2].map((i) => (
          <span
            key={i}
            className={clsx(
              'rounded-full bg-primary-500 animate-bounce',
              size === 'sm' ? 'h-1.5 w-1.5' : size === 'lg' ? 'h-3 w-3' : 'h-2 w-2',
            )}
            style={{ animationDelay: `${i * 0.15}s` }}
          />
        ))}
      </div>
    );
  }

  if (variant === 'skeleton') {
    return (
      <div className={clsx('space-y-3 animate-pulse', className)}>
        <div className="h-4 bg-surface-200 rounded w-3/4" />
        <div className="h-4 bg-surface-200 rounded w-full" />
        <div className="h-4 bg-surface-200 rounded w-5/6" />
        <div className="h-4 bg-surface-200 rounded w-2/3" />
      </div>
    );
  }

  // spinner (default)
  return (
    <div className={clsx('flex items-center gap-2', className)}>
      <SpinnerSVG size={size} />
      {text && <span className="text-sm text-surface-500">{text}</span>}
    </div>
  );
}

// ── Shared SVG spinner ────────────────────────────────────────────────
function SpinnerSVG({ size }: { size: 'sm' | 'md' | 'lg' }) {
  const dim = size === 'sm' ? 'h-4 w-4' : size === 'lg' ? 'h-10 w-10' : 'h-6 w-6';
  return (
    <svg
      className={clsx(dim, 'animate-spin text-primary-500')}
      fill="none"
      viewBox="0 0 24 24"
    >
      <circle
        className="opacity-25"
        cx="12" cy="12" r="10"
        stroke="currentColor" strokeWidth="4"
      />
      <path
        className="opacity-75"
        fill="currentColor"
        d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z"
      />
    </svg>
  );
}
