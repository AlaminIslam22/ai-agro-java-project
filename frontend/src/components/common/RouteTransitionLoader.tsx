import { useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';

/**
 * RouteTransitionLoader
 * Lightweight GPU-composited top progress bar during route changes.
 * Avoids artificial long delays and respects prefers-reduced-motion.
 */
export const RouteTransitionLoader = () => {
  const location = useLocation();
  const isFirstMount = useRef(true);
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    if (isFirstMount.current) {
      isFirstMount.current = false;
      return;
    }
    if (
      typeof window !== 'undefined' &&
      window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
    ) {
      return;
    }

    setVisible(true);
    const hideTimer = window.setTimeout(() => {
      setVisible(false);
    }, 180);

    return () => {
      window.clearTimeout(hideTimer);
    };
  }, [location.pathname, location.search]);

  if (!visible) return null;

  return (
    <div
      role="progressbar"
      aria-label="Page navigation loading"
      style={{
        position: 'fixed',
        top: 0,
        left: 0,
        width: '100%',
        height: '3px',
        zIndex: 999999,
        pointerEvents: 'none',
        backgroundColor: 'rgba(45, 106, 79, 0.15)',
      }}
    >
      <div
        className="agro-indeterminate-bar"
        style={{
          width: '45%',
          height: '100%',
          background: 'linear-gradient(90deg, #1B4332 0%, #2D6A4F 50%, #52B788 100%)',
          willChange: 'transform',
        }}
      />
    </div>
  );
};
