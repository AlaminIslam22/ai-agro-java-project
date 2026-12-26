import React from 'react';
import { AgricultureLoader } from './AgricultureLoader';

export interface AgricultureLoadingOverlayProps {
  visible: boolean;
  message?: string;
  submessage?: string;
  className?: string;
  children?: React.ReactNode;
}

/**
 * Preserves surrounding/underlying UI while displaying a clean translucent tractor loader overlay.
 */
export const AgricultureLoadingOverlay: React.FC<AgricultureLoadingOverlayProps> = ({
  visible,
  message = 'Processing your request...',
  submessage,
  className = '',
  children,
}) => {
  return (
    <div className={`relative ${className}`}>
      {children}
      {visible && (
        <div
          className="absolute inset-0 z-20 rounded-3xl bg-white/80 backdrop-blur-[2px] flex items-center justify-center p-4 transition-opacity"
          aria-live="polite"
          aria-busy="true"
        >
          <div className="bg-white rounded-2xl px-6 py-4 shadow-md border border-outline-variant/30 flex flex-col items-center text-center">
            <AgricultureLoader mode="section" size="sm" message={message} submessage={submessage} className="!border-0 !py-2 !bg-transparent" />
          </div>
        </div>
      )}
    </div>
  );
};
