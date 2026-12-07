import React from 'react';
import { clsx } from 'clsx';
import { twMerge } from 'tailwind-merge';

export interface CardProps extends React.HTMLAttributes<HTMLDivElement> {
  variant?: 'default' | 'elevated' | 'glass' | 'interactive';
}

export const Card = React.forwardRef<HTMLDivElement, CardProps>(
  ({ className, variant = 'default', children, ...props }, ref) => {
    const variants = {
      default: 'bg-white border border-[#ECD8C8] rounded-xl shadow-[0_1px_3px_rgba(78,26,53,0.04)]',
      elevated: 'bg-[#FFF8F2] border border-[#E5C8B3] rounded-xl shadow-md',
      glass: 'glass-panel rounded-xl shadow-sm',
      interactive:
        'bg-white border border-[#ECD8C8] rounded-xl shadow-[0_1px_3px_rgba(78,26,53,0.04)] hover:border-[#C2410C]/40 hover:shadow-[0_8px_24px_-6px_rgba(194,65,12,0.12)] transition-all duration-200 cursor-pointer',
    };

    return (
      <div
        ref={ref}
        className={twMerge(clsx(variants[variant], className))}
        {...props}
      >
        {children}
      </div>
    );
  }
);

Card.displayName = 'Card';

export const CardHeader = React.forwardRef<
  HTMLDivElement,
  React.HTMLAttributes<HTMLDivElement>
>(({ className, ...props }, ref) => (
  <div
    ref={ref}
    className={twMerge(clsx('flex flex-col space-y-1.5 p-5 pb-3 border-b border-[#F3E3D6]', className))}
    {...props}
  />
));
CardHeader.displayName = 'CardHeader';

export const CardTitle = React.forwardRef<
  HTMLHeadingElement,
  React.HTMLAttributes<HTMLHeadingElement>
>(({ className, ...props }, ref) => (
  <h3
    ref={ref}
    className={twMerge(
      clsx('text-sm font-bold text-[#1F1614] tracking-tight flex items-center gap-2', className)
    )}
    {...props}
  />
));
CardTitle.displayName = 'CardTitle';

export const CardDescription = React.forwardRef<
  HTMLParagraphElement,
  React.HTMLAttributes<HTMLParagraphElement>
>(({ className, ...props }, ref) => (
  <p
    ref={ref}
    className={twMerge(clsx('text-xs text-[#7D6963] mt-0.5', className))}
    {...props}
  />
));
CardDescription.displayName = 'CardDescription';

export const CardContent = React.forwardRef<
  HTMLDivElement,
  React.HTMLAttributes<HTMLDivElement>
>(({ className, ...props }, ref) => (
  <div ref={ref} className={twMerge(clsx('p-5', className))} {...props} />
));
CardContent.displayName = 'CardContent';

export const CardFooter = React.forwardRef<
  HTMLDivElement,
  React.HTMLAttributes<HTMLDivElement>
>(({ className, ...props }, ref) => (
  <div
    ref={ref}
    className={twMerge(
      clsx('flex items-center p-4 border-t border-[#F3E3D6] bg-[#FFF8F2] rounded-b-xl', className)
    )}
    {...props}
  />
));
CardFooter.displayName = 'CardFooter';
