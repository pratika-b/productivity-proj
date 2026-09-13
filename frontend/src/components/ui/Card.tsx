import { clsx } from 'clsx';

export interface CardProps extends React.HTMLAttributes<HTMLDivElement> {
  /** Extra padding variant */
  padding?: 'none' | 'sm' | 'md' | 'lg';
  /** Remove border */
  flat?: boolean;
}

const paddingClasses = {
  none: '',
  sm:   'p-4',
  md:   'p-5',
  lg:   'p-6',
};

/**
 * Base card container.
 *
 * @example
 * <Card padding="md">
 *   <Card.Header>
 *     <h3>Goal Summary</h3>
 *   </Card.Header>
 *   <Card.Body>...</Card.Body>
 *   <Card.Footer>...</Card.Footer>
 * </Card>
 */
function Card({ padding = 'md', flat = false, className, children, ...rest }: CardProps) {
  return (
    <div
      className={clsx(
        'bg-white rounded-xl',
        !flat && 'border border-surface-200 shadow-card',
        paddingClasses[padding],
        className,
      )}
      {...rest}
    >
      {children}
    </div>
  );
}

// ── Sub-components ────────────────────────────────────────────────────

function CardHeader({ className, children, ...rest }: React.HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={clsx(
        'flex items-center justify-between px-5 py-4 border-b border-surface-100',
        className,
      )}
      {...rest}
    >
      {children}
    </div>
  );
}

function CardBody({ className, children, ...rest }: React.HTMLAttributes<HTMLDivElement>) {
  return (
    <div className={clsx('p-5', className)} {...rest}>
      {children}
    </div>
  );
}

function CardFooter({ className, children, ...rest }: React.HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={clsx(
        'flex items-center px-5 py-3 border-t border-surface-100 bg-surface-50 rounded-b-xl',
        className,
      )}
      {...rest}
    >
      {children}
    </div>
  );
}

Card.Header = CardHeader;
Card.Body   = CardBody;
Card.Footer = CardFooter;

export default Card;
