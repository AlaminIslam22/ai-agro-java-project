import { describe, expect, it } from 'vitest';
import { AxiosError, AxiosHeaders } from 'axios';
import { getApiErrorMessage } from './apiError';

describe('getApiErrorMessage', () => {
  it('prefers backend ApiResponse.message from AxiosError responses', () => {
    const err = new AxiosError(
      'Request failed with status code 400',
      'ERR_BAD_REQUEST',
      undefined,
      undefined,
      {
        status: 400,
        statusText: 'Bad Request',
        headers: new AxiosHeaders(),
        config: { headers: new AxiosHeaders() },
        data: { success: false, message: 'Expected unit C for AIR_TEMPERATURE' },
      }
    );
    expect(getApiErrorMessage(err, 'Fallback')).toBe('Expected unit C for AIR_TEMPERATURE');
  });

  it('falls back to Error.message when no backend message is present', () => {
    expect(getApiErrorMessage(new Error('Network Error'), 'Fallback')).toBe('Network Error');
  });

  it('returns fallback for unknown non-Error values', () => {
    expect(getApiErrorMessage(null, 'Fallback')).toBe('Fallback');
  });

  it('maps Firestore quota exhaustion messages to a clear temporary-unavailability message', () => {
    const err = new AxiosError(
      'Request failed with status code 503',
      'ERR_BAD_RESPONSE',
      undefined,
      undefined,
      {
        status: 503,
        statusText: 'Service Unavailable',
        headers: new AxiosHeaders(),
        config: { headers: new AxiosHeaders() },
        data: { success: false, message: 'Database quota temporarily exceeded. Please wait for quota reset.' },
      }
    );
    expect(getApiErrorMessage(err, 'Fallback')).toBe(
      'Database quota is temporarily exceeded. Real data could not be loaded right now; please try again after quota resets.'
    );
  });

  it('provides a friendly message for bare HTTP 503 responses', () => {
    const err = new AxiosError(
      'Request failed with status code 503',
      'ERR_BAD_RESPONSE',
      undefined,
      undefined,
      {
        status: 503,
        statusText: 'Service Unavailable',
        headers: new AxiosHeaders(),
        config: { headers: new AxiosHeaders() },
        data: {},
      }
    );
    expect(getApiErrorMessage(err, 'Fallback')).toBe(
      'The database or backend service is temporarily unavailable. Please try again shortly.'
    );
  });
});
