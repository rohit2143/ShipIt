import React from 'react';
import { clsx } from 'clsx';
import { twMerge } from 'tailwind-merge';

export interface BadgeProps extends React.HTMLAttributes<HTMLSpanElement> {
  variant?: 'success' | 'purple' | 'blue' | 'cyan' | 'warning' | 'danger' | 'neutral';
  size?: 'xs' | 'sm' | 'md';
  dot?: boolean;
  pulse?: boolean;
}

export const Badge: React.FC<BadgeProps> = ({
  className,
  variant = 'neutral',
  size = 'sm',
  dot = false,
  pulse = false,
  children,
  ...props
}) => {
  const variants = {
    success: 'bg-[#DCFCE7] text-[#15803D] border-[#BBF7D0]',
    purple: 'bg-[#FDF2E9] text-[#9A3412] border-[#E8C5B0]',
    blue: 'bg-[#DBEAFE] text-[#1D4ED8] border-[#BFDBFE]',
    cyan: 'bg-[#E0F2FE] text-[#0369A1] border-[#BAE6FD]',
    warning: 'bg-[#FEF3C7] text-[#B45309] border-[#FDE68A]',
    danger: 'bg-[#FEE2E2] text-[#B91C1C] border-[#FECACA]',
    neutral: 'bg-[#F5EBE2] text-[#5C4B46] border-[#E5D3C5]',
  };

  const dotColors = {
    success: 'bg-[#16A34A]',
    purple: 'bg-[#C2410C]',
    blue: 'bg-[#2563EB]',
    cyan: 'bg-[#0284C7]',
    warning: 'bg-[#D97706]',
    danger: 'bg-[#DC2626]',
    neutral: 'bg-[#7D6963]',
  };

  const sizes = {
    xs: 'text-[10px] px-1.5 py-0.5 rounded font-mono gap-1',
    sm: 'text-[11px] px-2 py-0.5 rounded-md font-mono gap-1.5',
    md: 'text-xs px-2.5 py-1 rounded-md font-medium gap-1.5',
  };

  return (
    <span
      className={twMerge(
        clsx(
          'inline-flex items-center border font-medium select-none',
          variants[variant],
          sizes[size],
          className
        )
      )}
      {...props}
    >
      {dot && (
        <span
          className={clsx(
            'w-1.5 h-1.5 rounded-full shrink-0',
            dotColors[variant],
            pulse && 'animate-pulse'
          )}
        />
      )}
      <span>{children}</span>
    </span>
  );
};
