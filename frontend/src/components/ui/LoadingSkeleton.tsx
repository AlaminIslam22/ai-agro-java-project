import React from 'react';
import { AgricultureLoader } from '../common/AgricultureLoader';

interface LoadingSkeletonProps {
  count?: number;
  type?: 'card' | 'row' | 'dashboard' | 'table';
  className?: string;
}

export const LoadingSkeleton: React.FC<LoadingSkeletonProps> = ({
  count = 3,
  type = 'card',
  className = '',
}) => {
  if (type === 'dashboard') {
    return (
      <div className={`space-y-4 ${className}`}>
        <AgricultureLoader
          mode="section"
          message="Loading your farm dashboard..."
          submessage="Fetching live field and operational records"
        />
      </div>
    );
  }

  if (type === 'row' || type === 'table') {
    return (
      <div className={`space-y-3 ${className}`} role="status" aria-label="Loading data records">
        <AgricultureLoader mode="inline" message="Loading records..." />
        {Array.from({ length: count }).map((_, i) => (
          <div
            key={i}
            className="h-16 w-full rounded-2xl bg-surface-container border border-outline-variant/40 px-6 py-3 flex items-center justify-between shadow-sm"
          >
            <div className="space-y-2">
              <div className="h-4 w-40 bg-outline-variant/50 rounded" />
              <div className="h-3 w-64 bg-outline-variant/30 rounded" />
            </div>
            <div className="h-8 w-24 bg-outline-variant/40 rounded-xl" />
          </div>
        ))}
      </div>
    );
  }

  return (
    <div className={`grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-6 animate-pulse ${className}`} role="status" aria-label="Loading cards">
      {Array.from({ length: count }).map((_, i) => (
        <div
          key={i}
          className="h-64 rounded-2xl bg-surface-container border border-outline-variant/40 p-6 flex flex-col justify-between shadow-sm"
        >
          <div className="space-y-3">
            <div className="flex items-center justify-between">
              <div className="h-4 w-28 bg-outline-variant/50 rounded" />
              <div className="h-6 w-16 bg-outline-variant/30 rounded-full" />
            </div>
            <div className="h-5 w-44 bg-outline-variant/60 rounded" />
            <div className="h-3.5 w-full bg-outline-variant/30 rounded" />
            <div className="h-3.5 w-3/4 bg-outline-variant/30 rounded" />
          </div>
          <div className="h-9 w-full bg-outline-variant/40 rounded-xl mt-4" />
        </div>
      ))}
    </div>
  );
};
