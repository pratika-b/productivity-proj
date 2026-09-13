// Central export barrel for all UI primitives.
// Import like: import { Button, Card, Input } from '@/components/ui';

export { default as Button }  from './Button';
export { default as Card }    from './Card';
export { default as Input }   from './Input';
export { default as Loading } from './Loading';
export { default as Modal }   from './Modal';
export { default as Table }   from './Table';

export type { ButtonProps }   from './Button';
export type { InputProps }    from './Input';
export type { CardProps }     from './Card';
export type { ModalProps }    from './Modal';
export type { TableProps, Column } from './Table';
export type { LoadingProps }  from './Loading';
