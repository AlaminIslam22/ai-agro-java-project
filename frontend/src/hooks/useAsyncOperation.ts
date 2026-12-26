import { useCallback, useEffect, useRef, useState } from 'react';
import { getApiErrorMessage } from '../utils/apiError';

export interface AsyncOperationState<T> {
  loading: boolean;
  error: string | null;
  data: T | null;
  execute: <R = T>(fn: () => Promise<R>, fallbackError?: string) => Promise<R | null>;
  clearError: () => void;
  reset: () => void;
}

/**
 * Reusable async transaction hook with:
 * - mounted guard (prevents state updates after unmount)
 * - duplicate-submission guard (blocks concurrent invocations)
 * - guaranteed finally cleanup so loading never gets stuck
 */
export function useAsyncOperation<T = unknown>(): AsyncOperationState<T> {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [data, setData] = useState<T | null>(null);
  const mountedRef = useRef(true);
  const inFlightRef = useRef(false);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const execute = useCallback(async <R = T>(fn: () => Promise<R>, fallbackError = 'Request failed'): Promise<R | null> => {
    if (inFlightRef.current) {
      return null;
    }
    inFlightRef.current = true;
    if (mountedRef.current) {
      setLoading(true);
      setError(null);
    }
    try {
      const result = await fn();
      if (mountedRef.current) {
        setData(result as unknown as T);
      }
      return result;
    } catch (err) {
      if (mountedRef.current) {
        setError(getApiErrorMessage(err, fallbackError));
      }
      return null;
    } finally {
      inFlightRef.current = false;
      if (mountedRef.current) {
        setLoading(false);
      }
    }
  }, []);

  const clearError = useCallback(() => {
    if (mountedRef.current) setError(null);
  }, []);

  const reset = useCallback(() => {
    if (mountedRef.current) {
      setLoading(false);
      setError(null);
      setData(null);
    }
  }, []);

  return { loading, error, data, execute, clearError, reset };
}
