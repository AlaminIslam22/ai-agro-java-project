import { beforeEach, describe, expect, it } from 'vitest';
import {
  getPrefetchedRouteCount,
  prefetchRoute,
  resetPrefetchedRoutesForTest,
} from './routePrefetch';

describe('routePrefetch', () => {
  beforeEach(() => {
    resetPrefetchedRoutesForTest();
  });

  it('ignores unknown paths without throwing or tracking them', () => {
    prefetchRoute('/does-not-exist');
    expect(getPrefetchedRouteCount()).toBe(0);
  });

  it('deduplicates repeated prefetch calls for the same route including query/hash', () => {
    prefetchRoute('/explore');
    prefetchRoute('/explore?tab=all');
    prefetchRoute('/explore#top');
    expect(getPrefetchedRouteCount()).toBe(1);
  });
});
