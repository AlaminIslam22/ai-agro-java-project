import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import {
  HybridDiseaseResultsPanel,
  type HybridDiseaseResponse,
} from './HybridDiseaseResultsPanel';
import { DiseaseDetectionCard } from './DiseaseDetectionCard';

describe('HybridDiseaseResultsPanel', () => {
  it('renders collapsed by default with compact disagreement summary and preserves details when expanded', () => {
    const sample: HybridDiseaseResponse = {
      status: 'SUCCESS',
      mode: 'AUTO_DUAL',
      selected_crop: 'Rice',
      partial: false,
      winner: null,
      message: 'Dual-model prediction completed.',
      comparison: {
        comparable: true,
        crop_agreement: 'AGREE',
        condition_agreement: 'DISAGREE',
        winner: null,
        explanation: 'Scores are not calibrated across models.',
      },
      models: {
        su_0_1: {
          model_id: 'su_0_1',
          display_name: 'Su 0.1',
          model_version: 'su-0.1-tflite',
          status: 'AVAILABLE',
          available: true,
          crop: 'Rice',
          condition: 'Brownspot',
          confidence_percent: 82.5,
          confidence_threshold: 0.45,
        },
        v2_6: {
          model_id: 'v2_6',
          display_name: 'AgroAI V2.6',
          model_version: 'v2_6_94class_20261221_v2',
          status: 'AVAILABLE',
          available: true,
          crop: 'Rice',
          condition: 'Blast',
          confidence_percent: 71.2,
          confidence_threshold: 0.7,
        },
      },
    };

    const collapsedHtml = renderToStaticMarkup(<HybridDiseaseResultsPanel result={sample} />);
    expect(collapsedHtml).toContain('aria-expanded="false"');
    expect(collapsedHtml).toContain('Automatic Dual-Model Prediction');
    expect(collapsedHtml).toContain('Models disagree');
    expect(collapsedHtml).not.toContain('Automatic Winner: None');

    const expandedHtml = renderToStaticMarkup(<HybridDiseaseResultsPanel result={sample} defaultExpanded />);
    expect(expandedHtml).toContain('aria-expanded="true"');
    expect(expandedHtml).toContain('Su 0.1');
    expect(expandedHtml).toContain('AgroAI V2.6');
    expect(expandedHtml).toContain('Condition Agreement: DISAGREE');
    expect(expandedHtml).toContain('Automatic Winner: None');
  });

  it('renders partial status and unsupported crop message when expanded', () => {
    const sample: HybridDiseaseResponse = {
      status: 'PARTIAL',
      mode: 'AUTO_DUAL',
      selected_crop: 'Potato',
      partial: true,
      winner: null,
      message: 'Partial result: only one model returned a valid prediction.',
      comparison: {
        comparable: false,
        crop_agreement: 'NOT_COMPARABLE',
        condition_agreement: 'NOT_COMPARABLE',
        winner: null,
        explanation: 'Comparison requires valid predictions from two models.',
      },
      models: {
        su_0_1: {
          model_id: 'su_0_1',
          display_name: 'Su 0.1',
          model_version: 'su-0.1-tflite',
          status: 'AVAILABLE',
          available: true,
          crop: 'Potato',
          condition: 'Dry Rot',
          confidence_percent: 76.0,
          confidence_threshold: 0.45,
        },
        v2_6: {
          model_id: 'v2_6',
          display_name: 'AgroAI V2.6',
          model_version: 'v2_6_94class_20261221_v2',
          status: 'UNSUPPORTED_CROP',
          available: true,
          confidence_threshold: 0.7,
          error_message: 'AgroAI V2.6 does not support crop Potato.',
        },
      },
    };

    const html = renderToStaticMarkup(<HybridDiseaseResultsPanel result={sample} defaultExpanded />);
    expect(html).toContain('PARTIAL');
    expect(html).toContain('UNSUPPORTED_CROP');
    expect(html).toContain('AgroAI V2.6 does not support crop Potato.');
  });

  it('populates primary prediction and research trigger inside DiseaseDetectionCard when both models agree', () => {
    const hybridRecord = {
      analysisId: 'analysis_hybrid_123',
      status: 'SUCCESS',
      mode: 'AUTO_DUAL',
      selected_crop: 'Rice',
      partial: false,
      winner: null,
      message: 'Dual-model prediction completed.',
      comparison: {
        comparable: true,
        crop_agreement: 'AGREE',
        condition_agreement: 'AGREE',
        winner: null,
        explanation: 'Both models agree on Rice brown_spot.',
      },
      models: {
        su_0_1: {
          model_id: 'su_0_1',
          display_name: 'Su 0.1',
          model_version: 'su-0.1-tflite',
          status: 'AVAILABLE',
          available: true,
          crop: 'Rice',
          condition: 'Brownspot',
          confidence_percent: 88.0,
          confidence_threshold: 0.45,
        },
        v2_6: {
          model_id: 'v2_6',
          display_name: 'AgroAI V2.6',
          model_version: 'v2_6_94class_20261221_v2',
          status: 'AVAILABLE',
          available: true,
          crop: 'Rice',
          condition: 'Brown spot',
          confidence_percent: 91.5,
          confidence_threshold: 0.7,
        },
      },
    };

    const html = renderToStaticMarkup(
      <DiseaseDetectionCard
        analysis={hybridRecord}
        fieldCropType="RICE"
        onTriggerResearch={() => {}}
      />
    );
    expect(html).toContain('Disease Intelligence');
    expect(html).toContain('analysis_hybrid_123');
    expect(html).toContain('Brown spot');
    expect(html).toContain('91.5%');
    expect(html).toContain('not requested');
    expect(html).toContain('aria-expanded="false"');
  });

  it('shows disagreement warning without inventing a winner when models differ', () => {
    const hybridRecord = {
      analysisId: 'analysis_hybrid_diff',
      status: 'SUCCESS',
      mode: 'AUTO_DUAL',
      selected_crop: 'Rice',
      partial: false,
      winner: null,
      message: 'Dual-model prediction completed.',
      comparison: {
        comparable: true,
        crop_agreement: 'AGREE',
        condition_agreement: 'DISAGREE',
        winner: null,
        explanation: 'Models disagree on condition.',
      },
      models: {
        su_0_1: {
          model_id: 'su_0_1',
          display_name: 'Su 0.1',
          model_version: 'su-0.1-tflite',
          status: 'AVAILABLE',
          available: true,
          crop: 'Rice',
          condition: 'Brownspot',
          confidence_percent: 88.0,
          confidence_threshold: 0.45,
        },
        v2_6: {
          model_id: 'v2_6',
          display_name: 'AgroAI V2.6',
          model_version: 'v2_6_94class_20261221_v2',
          status: 'AVAILABLE',
          available: true,
          crop: 'Rice',
          condition: 'Blast',
          confidence_percent: 91.5,
          confidence_threshold: 0.7,
        },
      },
    };

    const html = renderToStaticMarkup(
      <DiseaseDetectionCard analysis={hybridRecord} fieldCropType="RICE" onTriggerResearch={() => {}} />
    );
    expect(html).toContain('Provisional Primary Prediction');
    expect(html).toContain('Comparison Status: Models Disagree');
    expect(html).toContain('Selected Model: AgroAI V2.6');
    expect(html).toContain('Blast');
    expect(html).toContain('Other Model Prediction (Su 0.1)');
    expect(html).toContain('Brownspot');
    expect(html).toContain('Selection Reason:');
    expect(html).toContain('aria-expanded="false"');
  });
});
