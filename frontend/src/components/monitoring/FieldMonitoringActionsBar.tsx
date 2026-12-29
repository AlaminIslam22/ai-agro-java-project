import React from 'react';
import { Link, useLocation } from 'react-router-dom';
import { useLanguage } from '../../context/LanguageContext';
import { useFieldActivityCount } from '../../hooks/useScopedFieldSelection';
import { prefetchRoute } from '../../utils/routePrefetch';

export type MonitoringModuleSlug =
  | 'overview'
  | 'evaluation-history'
  | 'field-diagnostics'
  | 'field-activity-log';

interface FieldMonitoringActionsBarProps {
  role: 'owner' | 'farmer';
  fieldId: string;
  farmId?: string | null;
}

export const FieldMonitoringActionsBar: React.FC<FieldMonitoringActionsBarProps> = ({
  role,
  fieldId,
  farmId,
}) => {
  const { t } = useLanguage();
  const location = useLocation();
  const activityBadge = useFieldActivityCount(farmId, fieldId);

  const prefix = role === 'farmer' ? '/farmer' : '/dashboard';
  const encodedFieldId = encodeURIComponent(fieldId);

  const buttons: {
    slug: MonitoringModuleSlug;
    to: string;
    label: string;
    icon: string;
    primaryHighlight?: boolean;
    badge?: string | null;
  }[] = [
    {
      slug: 'overview',
      to: `${prefix}/fields/${encodedFieldId}/overview`,
      label: t('nav.viewFieldDashboard'),
      icon: 'dashboard',
      primaryHighlight: true,
    },
    {
      slug: 'evaluation-history',
      to: `${prefix}/fields/${encodedFieldId}/evaluation-history`,
      label: t('nav.evaluationHistory'),
      icon: 'history_edu',
    },
    {
      slug: 'field-diagnostics',
      to: `${prefix}/fields/${encodedFieldId}/field-diagnostics`,
      label: t('nav.fieldDiagnostics'),
      icon: 'tune',
    },
    {
      slug: 'field-activity-log',
      to: `${prefix}/fields/${encodedFieldId}/field-activity-log`,
      label: t('nav.fieldActivityLog'),
      icon: 'list_alt',
      badge: activityBadge ? `${activityBadge.count}${activityBadge.hasMore ? '+' : ''}` : null,
    },
  ];

  return (
    <div
      role="navigation"
      aria-label="Field monitoring actions"
      className="grid grid-cols-2 lg:grid-cols-4 gap-2.5"
    >
      {buttons.map((btn) => {
        const isActive = location.pathname === btn.to || location.pathname.endsWith(`/${btn.slug}`);
        const className = isActive
          ? 'bg-primary text-on-primary border-primary shadow-md'
          : btn.primaryHighlight
            ? 'bg-surface-container-lowest text-on-surface border-[#8dc59a]/70 dark:border-emerald-700/70 hover:border-primary'
            : 'bg-surface-container-lowest text-on-surface border-outline-variant/35 hover:border-primary/60';
        const iconBoxClass = isActive
          ? 'bg-white/20 text-white'
          : 'bg-primary/10 text-primary';

        return (
          <Link
            key={btn.slug}
            to={btn.to}
            aria-current={isActive ? 'page' : undefined}
            onMouseEnter={() => prefetchRoute(btn.to)}
            onFocus={() => prefetchRoute(btn.to)}
            className={`group flex items-center gap-2.5 px-3 py-2.5 sm:px-3.5 sm:py-3 rounded-[15px] text-xs sm:text-[13px] font-bold border transition-all duration-150 hover:-translate-y-0.5 no-underline shadow-sm min-w-0 ${className}`}
          >
            <span className={`w-8 h-8 sm:w-9 sm:h-9 rounded-[11px] flex items-center justify-center shrink-0 ${iconBoxClass}`}>
              <span className="material-symbols-outlined text-[18px]">{btn.icon}</span>
            </span>
            <span className="truncate leading-tight">{btn.label}</span>
            {btn.badge !== null && btn.badge !== undefined && (
              <span
                className={`px-1.5 py-0.5 rounded-full text-[10px] font-bold shrink-0 ${
                  isActive ? 'bg-white/20 text-white' : 'bg-primary/10 text-primary'
                }`}
              >
                {btn.badge}
              </span>
            )}
            <span
              aria-hidden="true"
              className={`material-symbols-outlined text-[15px] ml-auto shrink-0 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 ${
                isActive ? 'text-white/80' : 'text-on-surface-variant'
              }`}
            >
              north_east
            </span>
          </Link>
        );
      })}
    </div>
  );
};
