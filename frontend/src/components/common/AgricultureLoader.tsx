import React, { Component, Suspense, lazy, useEffect, useState } from 'react';

export type AgricultureLoaderMode = 'compact' | 'inline' | 'section' | 'fullPage';
export type AgricultureLoaderSize = 'xs' | 'sm' | 'md' | 'lg';

export interface AgricultureLoaderProps {
  message?: string;
  submessage?: string;
  mode?: AgricultureLoaderMode;
  size?: AgricultureLoaderSize;
  className?: string;
}

const TRACTOR_LOTTIE_SRC = '/lotties/tractor-loader.lottie';

const LazyDotLottie = lazy(() =>
  import('@lottiefiles/dotlottie-react').then((mod) => ({
    default: mod.DotLottieReact,
  }))
);

class LottieErrorBoundary extends Component<
  { fallback: React.ReactNode; children: React.ReactNode },
  { hasError: boolean }
> {
  state = { hasError: false };

  static getDerivedStateFromError() {
    return { hasError: true };
  }

  render() {
    if (this.state.hasError) {
      return this.props.fallback;
    }
    return this.props.children;
  }
}

function usePrefersReducedMotion(): boolean {
  const [reduced, setReduced] = useState(false);

  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
      return;
    }
    const mq = window.matchMedia('(prefers-reduced-motion: reduce)');
    setReduced(mq.matches);
    const onChange = (e: MediaQueryListEvent) => setReduced(e.matches);
    mq.addEventListener?.('change', onChange);
    return () => mq.removeEventListener?.('change', onChange);
  }, []);

  return reduced;
}

const SIZE_CLASSES: Record<AgricultureLoaderSize, string> = {
  xs: 'w-6 h-6',
  sm: 'w-10 h-10',
  md: 'w-24 h-24 sm:w-28 sm:h-28',
  lg: 'w-32 h-32 sm:w-40 sm:h-40',
};

const FALLBACK_ICON_SIZES: Record<AgricultureLoaderSize, string> = {
  xs: 'text-[16px]',
  sm: 'text-[22px]',
  md: 'text-[40px]',
  lg: 'text-[52px]',
};

export const AgricultureLoader: React.FC<AgricultureLoaderProps> = ({
  message = 'Loading your farm...',
  submessage,
  mode = 'section',
  size,
  className = '',
}) => {
  const reducedMotion = usePrefersReducedMotion();
  const [canMountLottie, setCanMountLottie] = useState(false);
  const [lottieFailed, setLottieFailed] = useState(false);

  useEffect(() => {
    // Only mount the WebAssembly/Canvas DotLottie player on the client.
    setCanMountLottie(true);
  }, []);

  const resolvedSize: AgricultureLoaderSize =
    size ||
    (mode === 'compact'
      ? 'xs'
      : mode === 'inline'
        ? 'sm'
        : mode === 'fullPage'
          ? 'lg'
          : 'md');

  const fallbackBadge = (
    <div
      className={`${SIZE_CLASSES[resolvedSize]} rounded-2xl bg-emerald-50 border border-emerald-200/80 text-emerald-700 flex items-center justify-center shrink-0`}
      aria-hidden="true"
    >
      <span
        className={`material-symbols-outlined ${FALLBACK_ICON_SIZES[resolvedSize]} ${
          reducedMotion ? '' : 'animate-pulse'
        }`}
      >
        agriculture
      </span>
    </div>
  );

  const player =
    !canMountLottie || lottieFailed || reducedMotion ? (
      fallbackBadge
    ) : (
      <LottieErrorBoundary fallback={fallbackBadge}>
        <Suspense fallback={fallbackBadge}>
          <div className={`${SIZE_CLASSES[resolvedSize]} shrink-0 flex items-center justify-center`}>
            <LazyDotLottie
              src={TRACTOR_LOTTIE_SRC}
              autoplay
              loop
              aria-hidden="true"
              style={{ width: '100%', height: '100%' }}
              dotLottieRefCallback={(instance) => {
                if (!instance) return;
                instance.addEventListener?.('loadError', () => {
                  setLottieFailed(true);
                });
              }}
            />
          </div>
        </Suspense>
      </LottieErrorBoundary>
    );

  if (mode === 'compact') {
    return (
      <span
        role="status"
        aria-live="polite"
        aria-busy="true"
        className={`inline-flex items-center gap-2 ${className}`}
      >
        {player}
        {message && <span className="text-xs font-semibold">{message}</span>}
      </span>
    );
  }

  if (mode === 'inline') {
    return (
      <div
        role="status"
        aria-live="polite"
        aria-busy="true"
        className={`inline-flex items-center gap-3 px-3.5 py-2 rounded-2xl bg-surface-container-low/80 border border-outline-variant/30 ${className}`}
      >
        {player}
        <div className="text-left">
          <p className="text-xs font-bold text-on-surface">{message}</p>
          {submessage && <p className="text-[11px] text-on-surface-variant">{submessage}</p>}
        </div>
      </div>
    );
  }

  if (mode === 'fullPage') {
    return (
      <div
        role="status"
        aria-live="polite"
        aria-busy="true"
        className={`min-h-[65vh] w-full flex flex-col items-center justify-center px-6 py-12 text-center bg-surface/60 ${className}`}
      >
        <div className="bg-surface-container-lowest rounded-3xl px-8 py-7 border border-outline-variant/30 shadow-sm flex flex-col items-center gap-3 max-w-sm w-full">
          {player}
          <p className="text-sm sm:text-base font-bold text-[#07254d]">{message}</p>
          {submessage && <p className="text-xs text-on-surface-variant">{submessage}</p>}
        </div>
      </div>
    );
  }

  // Default: section mode
  return (
    <div
      role="status"
      aria-live="polite"
      aria-busy="true"
      className={`w-full py-10 px-4 flex flex-col items-center justify-center text-center rounded-3xl bg-surface-container-lowest border border-outline-variant/30 ${className}`}
    >
      {player}
      <p className="mt-2 text-sm font-bold text-[#07254d]">{message}</p>
      {submessage && <p className="mt-0.5 text-xs text-on-surface-variant">{submessage}</p>}
    </div>
  );
};
