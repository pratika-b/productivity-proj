import { forwardRef, useId } from 'react';
import { clsx } from 'clsx';

export interface InputProps
  extends React.InputHTMLAttributes<HTMLInputElement> {
  label?:     string;
  error?:     string;
  hint?:      string;
  leftAddon?: React.ReactNode;
  rightAddon?: React.ReactNode;
  wrapperClassName?: string;
}

/**
 * Controlled text input with label, error, hint, and icon addon support.
 *
 * @example
 * <Input
 *   label="Email"
 *   type="email"
 *   placeholder="you@example.com"
 *   error={errors.email?.message}
 *   leftAddon={<MailIcon className="h-4 w-4" />}
 * />
 */
const Input = forwardRef<HTMLInputElement, InputProps>(
  (
    {
      label,
      error,
      hint,
      leftAddon,
      rightAddon,
      wrapperClassName,
      className,
      id,
      ...rest
    },
    ref,
  ) => {
    const generatedId = useId();
    const inputId     = id ?? generatedId;

    return (
      <div className={clsx('flex flex-col gap-1', wrapperClassName)}>
        {label && (
          <label
            htmlFor={inputId}
            className="text-sm font-medium text-surface-700"
          >
            {label}
            {rest.required && (
              <span className="ml-0.5 text-danger" aria-hidden>*</span>
            )}
          </label>
        )}

        <div className="relative flex items-center">
          {leftAddon && (
            <span className="absolute left-3 text-surface-400 pointer-events-none">
              {leftAddon}
            </span>
          )}

          <input
            ref={ref}
            id={inputId}
            className={clsx(
              // Base
              'w-full rounded-lg border bg-white text-surface-900 text-sm',
              'placeholder:text-surface-400',
              'transition-colors duration-150',
              'focus:outline-none focus:ring-2 focus:ring-offset-0',
              // Addons
              leftAddon  ? 'pl-9'  : 'pl-3',
              rightAddon ? 'pr-9'  : 'pr-3',
              'py-2 h-9',
              // State
              error
                ? 'border-danger focus:ring-danger/30 focus:border-danger'
                : 'border-surface-300 focus:ring-primary-500/30 focus:border-primary-500',
              'disabled:bg-surface-50 disabled:text-surface-400 disabled:cursor-not-allowed',
              className,
            )}
            aria-invalid={!!error}
            aria-describedby={
              error ? `${inputId}-error` : hint ? `${inputId}-hint` : undefined
            }
            {...rest}
          />

          {rightAddon && (
            <span className="absolute right-3 text-surface-400 pointer-events-none">
              {rightAddon}
            </span>
          )}
        </div>

        {error && (
          <p id={`${inputId}-error`} className="text-xs text-danger" role="alert">
            {error}
          </p>
        )}
        {!error && hint && (
          <p id={`${inputId}-hint`} className="text-xs text-surface-400">
            {hint}
          </p>
        )}
      </div>
    );
  },
);

Input.displayName = 'Input';
export default Input;
