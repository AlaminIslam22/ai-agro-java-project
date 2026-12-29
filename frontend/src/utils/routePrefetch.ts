/**
 * Lightweight, deduplicated route-chunk prefetcher.
 * Preloads the lazy JS chunk for a route on link hover/focus so
 * clicking feels immediate without eagerly downloading every route.
 */
type Loader = () => Promise<unknown>;

const routeLoaders: Record<string, Loader> = {
  '/': () => import('../pages/LandingPage'),
  '/explore': () => import('../pages/ExploreFarmsPage'),
  '/jobs': () => import('../pages/JobsPage'),
  '/about': () => import('../pages/PlaceholderPages'),
  '/login': () => import('../pages/LoginPage'),
  '/register': () => import('../pages/RegistrationPage'),
  '/forgot-password': () => import('../pages/ForgotPasswordPage'),

  '/dashboard': () => import('../pages/DashboardPage'),
  '/dashboard/farms': () => import('../pages/MyFarmsPage'),
  '/dashboard/farms/new': () => import('../pages/RegisterFarmPage'),
  '/dashboard/fields': () => import('../pages/FieldManagementPage'),
  '/dashboard/fields/new': () => import('../pages/AddFieldPage'),
  '/dashboard/asset-requests': () => import('../pages/OwnerAssetRequestsPage'),
  '/dashboard/annual-audit': () => import('../pages/AnnualFarmAuditPage'),
  '/dashboard/ai': () => import('../pages/AIAnalysisDashboardPage'),
  '/dashboard/ai/upload': () => import('../pages/UploadCropImagePage'),
  '/dashboard/ai/history': () => import('../pages/AnalysisHistoryPage'),
  '/dashboard/monitoring': () => import('../pages/SoilMonitoringDashboardPage'),
  '/dashboard/monitoring/telemetry': () => import('../pages/TelemetryHistoryPage'),
  '/dashboard/irrigation': () => import('../pages/IrrigationDashboardPage'),
  '/dashboard/irrigation/new': () => import('../pages/CreateIrrigationPlanPage'),
  '/dashboard/irrigation/history': () => import('../pages/IrrigationHistoryPage'),
  '/dashboard/farmers': () => import('../pages/FarmerDirectoryPage'),
  '/dashboard/jobs': () => import('../pages/JobListPage'),
  '/dashboard/jobs/new': () => import('../pages/CreateJobPage'),
  '/dashboard/applications': () => import('../pages/ApplicationManagementPage'),
  '/dashboard/assignments': () => import('../pages/AssignmentManagementPage'),
  '/dashboard/assignments/new': () => import('../pages/CreateAssignmentPage'),
  '/dashboard/assignments/history': () => import('../pages/AssignmentHistoryPage'),
  '/dashboard/payments': () => import('../pages/PaymentDashboardPage'),
  '/dashboard/payments/ledger': () => import('../pages/PaymentLedgerPage'),
  '/dashboard/payments/new': () => import('../pages/RecordPaymentPage'),
  '/dashboard/reviews': () => import('../pages/ReviewManagementPage'),
  '/dashboard/reviews/new': () => import('../pages/CreateReviewPage'),
  '/dashboard/activity': () => import('../pages/ActivityDashboardPage'),
  '/dashboard/activity/full': () => import('../pages/FullHistoryPage'),
  '/dashboard/settings/farm': () => import('../pages/FarmSettingsPage'),
  '/dashboard/settings/security': () => import('../pages/AccountSecurityPage'),
  '/dashboard/settings/notifications': () => import('../pages/NotificationSettingsPage'),
  '/dashboard/profile': () => import('../pages/ProfilePage'),

  '/farmer/dashboard': () => import('../pages/FarmerDashboardPage'),
  '/farmer/fields': () => import('../pages/FarmerFieldsPage'),
  '/farmer/assignments': () => import('../pages/FarmerAssignmentsPage'),
  '/farmer/applications': () => import('../pages/MyApplicationsPage'),
  '/farmer/payments': () => import('../pages/FarmerPaymentsPage'),
  '/farmer/annual-audit': () => import('../pages/AnnualFarmAuditPage'),
  '/farmer/reviews': () => import('../pages/FarmerReviewsPage'),
  '/farmer/profile': () => import('../pages/ProfilePage'),
};

const dynamicRouteLoaders: { pattern: RegExp; key: string; loader: Loader }[] = [
  {
    pattern: /^\/farmer\/fields\/[^/]+$/,
    key: '/farmer/fields/:fieldId',
    loader: () => import('../pages/FarmerFieldDetailsPage'),
  },
  {
    pattern: /^\/dashboard\/fields\/[^/]+$/,
    key: '/dashboard/fields/:fieldId',
    loader: () => import('../pages/FieldDetailsPage'),
  },
  {
    pattern: /^\/(farmer|dashboard)\/fields\/[^/]+\/overview$/,
    key: '/fields/:fieldId/overview',
    loader: () => import('../pages/FieldDashboardOverviewPage'),
  },
  {
    pattern: /^\/(farmer|dashboard)\/fields\/[^/]+\/evaluation-history$/,
    key: '/fields/:fieldId/evaluation-history',
    loader: () => import('../pages/EvaluationHistoryPage'),
  },
  {
    pattern: /^\/(farmer|dashboard)\/fields\/[^/]+\/field-diagnostics$/,
    key: '/fields/:fieldId/field-diagnostics',
    loader: () => import('../pages/FieldDiagnosticsPage'),
  },
  {
    pattern: /^\/(farmer|dashboard)\/fields\/[^/]+\/field-activity-log$/,
    key: '/fields/:fieldId/field-activity-log',
    loader: () => import('../pages/FieldActivityLogPage'),
  },
  {
    pattern: /^\/(farmer|dashboard)\/fields\/[^/]+\/asset-supply$/,
    key: '/fields/:fieldId/asset-supply',
    loader: () => import('../pages/AssetSupplyCatalogPage'),
  },
  {
    pattern: /^\/(farmer|dashboard)\/fields\/[^/]+\/asset-orders$/,
    key: '/fields/:fieldId/asset-orders',
    loader: () => import('../pages/AssetOrdersPage'),
  },
  {
    pattern: /^\/(farmer|dashboard)\/fields\/[^/]+\/costs$/,
    key: '/fields/:fieldId/costs',
    loader: () => import('../pages/FieldCostsPage'),
  },
];

const prefetched = new Set<string>();

export function prefetchRoute(path: string): void {
  const cleanPath = path.split('?')[0].split('#')[0];
  if (prefetched.has(cleanPath)) return;

  const exactLoader = routeLoaders[cleanPath];
  if (exactLoader) {
    prefetched.add(cleanPath);
    exactLoader().catch(() => {
      // Allow retry if a transient network error occurred
      prefetched.delete(cleanPath);
    });
    return;
  }

  const matched = dynamicRouteLoaders.find((entry) => entry.pattern.test(cleanPath));
  if (!matched || prefetched.has(matched.key)) return;
  prefetched.add(matched.key);
  matched.loader().catch(() => {
    prefetched.delete(matched.key);
  });
}

export function getPrefetchedRouteCount(): number {
  return prefetched.size;
}

export function resetPrefetchedRoutesForTest(): void {
  prefetched.clear();
}
