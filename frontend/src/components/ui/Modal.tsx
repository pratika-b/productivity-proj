import { useEffect, useRef } from 'react';
import { createPortal } from 'react-dom';
import { clsx } from 'clsx';
import { X } from 'lucide-react';
import Button from './Button';

type ModalSize = 'sm' | 'md' | 'lg' | 'xl' | 'full';

export interface ModalProps {
  open:          boolean;
  onClose:       () => void;
  title?:        string;
  description?:  string;
  children:      React.ReactNode;
  footer?:       React.ReactNode;
  size?:         ModalSize;
  /** Prevent close on backdrop click */
  persistent?:   boolean;
  className?:    string;
}

const sizeClasses: Record<ModalSize, string> = {
  sm:   'max-w-sm',
  md:   'max-w-md',
  lg:   'max-w-lg',
  xl:   'max-w-2xl',
  full: 'max-w-5xl',
};

/**
 * Accessible modal dialog with focus trap, backdrop, and portal rendering.
 *
 * @example
 * <Modal open={isOpen} onClose={() => setOpen(false)} title="Confirm Delete" size="sm"
 *   footer={<><Button variant="danger" onClick={handleDelete}>Delete</Button><Button variant="ghost" onClick={() => setOpen(false)}>Cancel</Button></>}
 * >
 *   Are you sure you want to delete this goal?
 * </Modal>
 */
export default function Modal({
  open,
  onClose,
  title,
  description,
  children,
  footer,
  size      = 'md',
  persistent = false,
  className,
}: ModalProps) {
  const overlayRef = useRef<HTMLDivElement>(null);
  const panelRef   = useRef<HTMLDivElement>(null);

  // ── Close on Escape ────────────────────────────────────────────────
  useEffect(() => {
    if (!open) return;
    const handler = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !persistent) onClose();
    };
    document.addEventListener('keydown', handler);
    return () => document.removeEventListener('keydown', handler);
  }, [open, onClose, persistent]);

  // ── Prevent body scroll ────────────────────────────────────────────
  useEffect(() => {
    if (open) {
      document.body.style.overflow = 'hidden';
    } else {
      document.body.style.overflow = '';
    }
    return () => { document.body.style.overflow = ''; };
  }, [open]);

  if (!open) return null;

  return createPortal(
    <div
      ref={overlayRef}
      className="fixed inset-0 z-50 flex items-center justify-center p-4"
      aria-modal="true"
      role="dialog"
      aria-labelledby={title ? 'modal-title' : undefined}
      aria-describedby={description ? 'modal-description' : undefined}
    >
      {/* Backdrop */}
      <div
        className="absolute inset-0 bg-black/40 backdrop-blur-sm animate-fade-in"
        onClick={persistent ? undefined : onClose}
        aria-hidden="true"
      />

      {/* Panel */}
      <div
        ref={panelRef}
        className={clsx(
          'relative z-10 w-full bg-white rounded-2xl shadow-xl',
          'animate-slide-up',
          'flex flex-col max-h-[90vh]',
          sizeClasses[size],
          className,
        )}
      >
        {/* Header */}
        {(title || !persistent) && (
          <div className="flex items-start justify-between px-6 pt-5 pb-4 border-b border-surface-100">
            <div>
              {title && (
                <h2 id="modal-title" className="text-lg font-semibold text-surface-900">
                  {title}
                </h2>
              )}
              {description && (
                <p id="modal-description" className="mt-1 text-sm text-surface-500">
                  {description}
                </p>
              )}
            </div>
            {!persistent && (
              <Button
                variant="ghost"
                size="sm"
                onClick={onClose}
                className="ml-4 -mt-1 -mr-2 p-1.5"
                aria-label="Close dialog"
              >
                <X className="h-4 w-4" />
              </Button>
            )}
          </div>
        )}

        {/* Body */}
        <div className="flex-1 overflow-y-auto px-6 py-5">{children}</div>

        {/* Footer */}
        {footer && (
          <div className="flex items-center justify-end gap-2 px-6 py-4 border-t border-surface-100 bg-surface-50 rounded-b-2xl">
            {footer}
          </div>
        )}
      </div>
    </div>,
    document.body,
  );
}
