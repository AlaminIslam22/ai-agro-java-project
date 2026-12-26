import axios from 'axios';

/**
 * Extracts a safe, user-facing error message from an Axios/API error response
 * so backend validation messages are shown instead of generic "Request failed with status code 400".
 */
export function getApiErrorMessage(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const status = err.response?.status;
    const data = err.response?.data as { message?: unknown; error?: unknown } | undefined;
    const rawMsg =
      typeof data?.message === 'string' && data.message.trim()
        ? data.message.trim()
        : typeof data?.error === 'string' && data.error.trim()
          ? data.error.trim()
          : '';
    if (rawMsg) {
      const upper = rawMsg.toUpperCase();
      if (upper.includes('RESOURCE_EXHAUSTED') || upper.includes('QUOTA')) {
        return 'Database quota is temporarily exceeded. Real data could not be loaded right now; please try again after quota resets.';
      }
      return rawMsg;
    }
    if (status === 503) {
      return 'The database or backend service is temporarily unavailable. Please try again shortly.';
    }
  }
  if (err instanceof Error && err.message) {
    return err.message;
  }
  return fallback;
}
