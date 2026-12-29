import React, { useState } from 'react';

export type HybridModelStatus = 'AVAILABLE' | 'UNAVAILABLE' | 'UNSUPPORTED_CROP' | 'INFERENCE_ERROR';
export type HybridRunStatus = 'SUCCESS' | 'PARTIAL' | 'FAILED';

export interface HybridRankedPrediction {
  class_index: number;
  raw_label: string;
  crop: string;
  condition: string;
  normalized_condition: string;
  score: number;
  confidence_percent: number;
  within_crop_score?: number | null;
  within_crop_percent?: number | null;
  is_healthy: boolean;
}

export interface HybridModelResult {
  model_id: string;
  display_name: string;
  model_version: string;
  status: HybridModelStatus;
  available: boolean;
  predicted_class?: string | null;
  crop?: string | null;
  condition?: string | null;
  confidence_score?: number | null;
  confidence_percent?: number | null;
  confidence_threshold: number;
  low_confidence?: boolean | null;
  crop_mismatch?: boolean | null;
  is_healthy?: boolean | null;
  top_predictions?: HybridRankedPrediction[];
  selected_crop_predictions?: HybridRankedPrediction[];
  warnings?: string[];
  limitations?: string[];
  error_code?: string | null;
  error_message?: string | null;
  latency_ms?: number | null;
}

export interface HybridComparison {
  comparable: boolean;
  crop_agreement: 'AGREE' | 'DISAGREE' | 'CROP_ONLY_AGREE' | 'NOT_COMPARABLE';
  condition_agreement: 'AGREE' | 'DISAGREE' | 'CROP_ONLY_AGREE' | 'NOT_COMPARABLE';
  winner: null;
  explanation: string;
}

export interface HybridDiseaseResponse {
  status: HybridRunStatus;
  mode: 'AUTO_DUAL' | 'MANUAL';
  requested_model_id?: string | null;
  selected_crop?: string | null;
  partial?: boolean;
  models: Record<string, HybridModelResult>;
  comparison: HybridComparison;
  winner: null;
  warnings?: string[];
  message: string;
}

interface Props {
  result: HybridDiseaseResponse;
  defaultExpanded?: boolean;
}

const statusPillClass = (status: HybridModelStatus) => {
  switch (status) {
    case 'AVAILABLE':
      return 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-300 border-emerald-500/30';
    case 'UNSUPPORTED_CROP':
      return 'bg-amber-500/15 text-amber-800 dark:text-amber-300 border-amber-500/30';
    default:
      return 'bg-error-container text-error border-error/30';
  }
};

function getCompactSummary(result: HybridDiseaseResponse): string {
  const entries = Object.values(result.models || {});
  const availableCount = entries.filter((m) => m.status === 'AVAILABLE').length;
  if (result.status === 'FAILED' || availableCount === 0) return 'No valid model prediction';
  if (result.status === 'PARTIAL' || availableCount === 1) return 'One model unavailable / partial';
  if (result.comparison?.condition_agreement === 'AGREE') return 'Both models agree';
  if (result.comparison?.condition_agreement === 'DISAGREE') return 'Models disagree';
  return result.status;
}

export const HybridDiseaseResultsPanel: React.FC<Props> = ({ result, defaultExpanded = false }) => {
  const [expanded, setExpanded] = useState<boolean>(defaultExpanded);
  const entries = Object.values(result.models || {});
  const summary = getCompactSummary(result);
  const runBannerClass =
    result.status === 'SUCCESS'
      ? 'bg-emerald-500/10 border-emerald-500/30 text-emerald-800 dark:text-emerald-200'
      : result.status === 'PARTIAL'
      ? 'bg-amber-500/10 border-amber-500/30 text-amber-900 dark:text-amber-200'
      : 'bg-error-container border-error/30 text-error';

  return (
    <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant/30 overflow-hidden shadow-sm">
      <button
        type="button"
        aria-expanded={expanded}
        onClick={() => setExpanded((prev) => !prev)}
        className="w-full px-4 py-3 flex flex-wrap items-center justify-between gap-2 text-left hover:bg-surface-container-low/60 transition-colors cursor-pointer"
      >
        <div className="flex flex-wrap items-center gap-2 min-w-0">
          <h3 className="text-xs sm:text-sm font-bold text-on-surface">
            {result.mode === 'AUTO_DUAL' ? 'Automatic Dual-Model Prediction' : 'Manual Single-Model Prediction'}
          </h3>
          <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold border ${runBannerClass}`}>
            {result.status}
          </span>
          <span className="text-[11px] font-medium text-on-surface-variant">
            {summary}
          </span>
        </div>
        <span className="material-symbols-outlined text-[18px] text-on-surface-variant shrink-0">
          {expanded ? 'expand_less' : 'expand_more'}
        </span>
      </button>

      {expanded && (
        <div className="p-4 pt-2 border-t border-outline-variant/25 space-y-4">
          <p className="text-xs text-on-surface-variant">{result.message}</p>

      {result.mode === 'AUTO_DUAL' && (
        <div className="p-4 rounded-xl bg-surface-container-low border border-outline-variant/30 space-y-1.5 text-xs">
          <div className="flex flex-wrap items-center gap-2 font-bold text-on-surface">
            <span>Crop Agreement: {result.comparison.crop_agreement}</span>
            <span>•</span>
            <span>Condition Agreement: {result.comparison.condition_agreement}</span>
            <span>•</span>
            <span>Automatic Winner: None (scores not calibrated across models)</span>
          </div>
          <p className="text-on-surface-variant leading-relaxed">{result.comparison.explanation}</p>
        </div>
      )}

      {entries.length === 0 ? (
        <div className="p-4 rounded-xl bg-error-container text-error text-xs font-medium">
          No model returned a result. Please verify that the AI service is running and try again.
        </div>
      ) : (
        <div className={`grid grid-cols-1 ${entries.length > 1 ? 'md:grid-cols-2' : ''} gap-4`}>
          {entries.map((m) => (
            <div
              key={m.model_id}
              className="rounded-xl border border-outline-variant/40 bg-surface-container-low/60 p-4 space-y-3"
            >
              <div className="flex items-start justify-between gap-2">
                <div>
                  <h3 className="text-sm font-bold text-on-surface">{m.display_name}</h3>
                  <p className="text-[11px] text-on-surface-variant">{m.model_version}</p>
                </div>
                <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold border ${statusPillClass(m.status)}`}>
                  {m.status}
                </span>
              </div>

              {m.status === 'AVAILABLE' ? (
                <>
                  <div className="grid grid-cols-2 gap-2 text-xs">
                    <div className="p-2.5 rounded-lg bg-surface-container-lowest">
                      <span className="text-[10px] text-on-surface-variant uppercase font-semibold block">Crop</span>
                      <span className="font-bold text-on-surface">{m.crop || '—'}</span>
                    </div>
                    <div className="p-2.5 rounded-lg bg-surface-container-lowest">
                      <span className="text-[10px] text-on-surface-variant uppercase font-semibold block">Confidence</span>
                      <span className="font-bold text-on-surface">
                        {typeof m.confidence_percent === 'number' ? `${m.confidence_percent.toFixed(1)}%` : '—'}
                      </span>
                    </div>
                  </div>

                  <div className="p-2.5 rounded-lg bg-surface-container-lowest text-xs">
                    <span className="text-[10px] text-on-surface-variant uppercase font-semibold block">Predicted Condition</span>
                    <span className="font-bold text-on-surface">{m.condition || m.predicted_class || '—'}</span>
                  </div>

                  {m.top_predictions && m.top_predictions.length > 0 && (
                    <div className="space-y-1 text-[11px]">
                      <div className="font-semibold text-on-surface-variant">
                        Top {m.top_predictions.length} Predictions
                      </div>
                      {m.top_predictions.map((p) => (
                        <div key={`${m.model_id}-${p.class_index}`} className="flex justify-between gap-2 text-on-surface">
                          <span className="truncate">{p.crop} — {p.condition}</span>
                          <span className="font-semibold shrink-0">{p.confidence_percent.toFixed(1)}%</span>
                        </div>
                      ))}
                    </div>
                  )}

                  {m.selected_crop_predictions && m.selected_crop_predictions.length > 0 && (
                    <div className="space-y-1 text-[11px] pt-2 border-t border-outline-variant/20">
                      <div className="font-semibold text-on-surface-variant">
                        Within-Crop Scores ({result.selected_crop})
                      </div>
                      {m.selected_crop_predictions.map((p) => (
                        <div key={`${m.model_id}-crop-${p.class_index}`} className="flex justify-between gap-2 text-on-surface">
                          <span className="truncate">{p.condition}</span>
                          <span className="font-semibold shrink-0">
                            {typeof p.within_crop_percent === 'number' ? `${p.within_crop_percent.toFixed(1)}%` : '—'}
                          </span>
                        </div>
                      ))}
                    </div>
                  )}
                </>
              ) : (
                <p className="text-xs text-on-surface-variant">
                  {m.error_message || `Model status: ${m.status}`}
                </p>
              )}

              {m.warnings && m.warnings.length > 0 && (
                <div className="p-2.5 rounded-lg bg-amber-500/10 text-amber-900 dark:text-amber-200 text-[11px] space-y-1">
                  {m.warnings.map((w, i) => (
                    <div key={i}>{w}</div>
                  ))}
                </div>
              )}
            </div>
          ))}
        </div>
      )}

          <p className="text-[11px] text-on-surface-variant leading-relaxed">
            Disclaimer: AI-assisted screening only. Neither Su 0.1 nor AgroAI V2.6 reliably rejects unrelated or non-leaf images.
            Raw confidence scores are not directly comparable across models.
          </p>
        </div>
      )}
    </div>
  );
};
