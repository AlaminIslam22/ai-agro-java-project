import React from 'react';
import fs from 'node:fs';
import path from 'node:path';
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import { AgricultureLoader } from './AgricultureLoader';
import { AgricultureLoadingOverlay } from './AgricultureLoadingOverlay';
import { AppErrorBoundary } from './AppErrorBoundary';
import { PageSkeletonLoader } from './PageSkeletonLoader';
import { LoadingSkeleton } from '../ui/LoadingSkeleton';

describe('AgroAI Global Tractor Loading System', () => {
  it('local tractor-loader.lottie asset exists and is non-empty', () => {
    const assetPath = path.resolve(__dirname, '../../../public/lotties/tractor-loader.lottie');
    expect(fs.existsSync(assetPath)).toBe(true);
    const stat = fs.statSync(assetPath);
    expect(stat.size).toBeGreaterThan(1000);
  });

  it('AgricultureLoader renders compact, inline, section, and fullPage modes with accessible announcements', () => {
    const compact = renderToStaticMarkup(<AgricultureLoader mode="compact" message="Submitting asset request..." />);
    expect(compact).toContain('role="status"');
    expect(compact).toContain('Submitting asset request...');

    const inline = renderToStaticMarkup(<AgricultureLoader mode="inline" message="Loading records..." />);
    expect(inline).toContain('Loading records...');

    const section = renderToStaticMarkup(
      <AgricultureLoader mode="section" message="Loading your farm..." submessage="Please wait" />
    );
    expect(section).toContain('Loading your farm...');
    expect(section).toContain('Please wait');

    const fullPage = renderToStaticMarkup(<AgricultureLoader mode="fullPage" message="Loading AgroAI workspace..." />);
    expect(fullPage).toContain('Loading AgroAI workspace...');
  });

  it('AgricultureLoadingOverlay preserves surrounding/child content while visible', () => {
    const html = renderToStaticMarkup(
      <AgricultureLoadingOverlay visible={true} message="Processing your request...">
        <div>Existing Dashboard Section</div>
      </AgricultureLoadingOverlay>
    );
    expect(html).toContain('Existing Dashboard Section');
    expect(html).toContain('Processing your request...');
  });

  it('PageSkeletonLoader, ProtectedRoute, App.tsx, and LoadingSkeleton integrate AgricultureLoader & ErrorBoundary', () => {
    const skeletonHtml = renderToStaticMarkup(<PageSkeletonLoader />);
    expect(skeletonHtml).toContain('Loading AgroAI workspace...');

    const dashboardSkeleton = renderToStaticMarkup(<LoadingSkeleton type="dashboard" />);
    expect(dashboardSkeleton).toContain('Loading your farm dashboard...');

    const appSrc = fs.readFileSync(path.resolve(__dirname, '../../App.tsx'), 'utf8');
    expect(appSrc).toContain('AppErrorBoundary');
    expect(appSrc).toContain('<Suspense fallback={<PageSkeletonLoader />}>');

    const protectedSrc = fs.readFileSync(path.resolve(__dirname, '../auth/ProtectedRoute.tsx'), 'utf8');
    expect(protectedSrc).toContain('AgricultureLoader');
  });

  it('AgricultureLoader uses local /lotties/tractor-loader.lottie, ErrorBoundary, and reduced-motion fallback', () => {
    const src = fs.readFileSync(path.resolve(__dirname, 'AgricultureLoader.tsx'), 'utf8');
    expect(src).toContain("'/lotties/tractor-loader.lottie'");
    expect(src).toContain('LottieErrorBoundary');
    expect(src).toContain('prefers-reduced-motion: reduce');
    expect(src).toContain('loadError');
  });

  it('useAsyncOperation enforces in-flight duplicate guard and finally cleanup', () => {
    const hookSrc = fs.readFileSync(path.resolve(__dirname, '../../hooks/useAsyncOperation.ts'), 'utf8');
    expect(hookSrc).toContain('inFlightRef.current');
    expect(hookSrc).toContain('mountedRef.current');
    expect(hookSrc).toContain('finally');
  });

  it('AppErrorBoundary renders children normally without throwing', () => {
    const html = renderToStaticMarkup(
      <AppErrorBoundary>
        <div>Healthy AgroAI View</div>
      </AppErrorBoundary>
    );
    expect(html).toContain('Healthy AgroAI View');
  });
});
