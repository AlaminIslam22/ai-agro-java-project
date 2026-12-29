import { describe, expect, it } from 'vitest';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { resolveModelChoicePayload } from './UploadCropImagePage';

describe('UploadCropImagePage model selection', () => {
  it('maps Automatic (Su 0.1 + V2.6) to AUTO_DUAL without forcing a single modelId', () => {
    expect(resolveModelChoicePayload('AUTO_DUAL')).toEqual({
      mode: 'AUTO_DUAL',
      modelId: undefined,
      selectedCrop: undefined,
    });
    expect(resolveModelChoicePayload('AUTO_DUAL', 'Rice')).toEqual({
      mode: 'AUTO_DUAL',
      modelId: undefined,
      selectedCrop: 'Rice',
    });
  });

  it('maps Su 0.1 Only to MANUAL with modelId su_0_1', () => {
    expect(resolveModelChoicePayload('SU_0_1_ONLY')).toEqual({
      mode: 'MANUAL',
      modelId: 'su_0_1',
      selectedCrop: undefined,
    });
    expect(resolveModelChoicePayload('SU_0_1_ONLY', 'Potato')).toEqual({
      mode: 'MANUAL',
      modelId: 'su_0_1',
      selectedCrop: 'Potato',
    });
  });

  it('maps V2.6 Only to MANUAL with modelId v2_6', () => {
    expect(resolveModelChoicePayload('V2_6_ONLY')).toEqual({
      mode: 'MANUAL',
      modelId: 'v2_6',
      selectedCrop: undefined,
    });
    expect(resolveModelChoicePayload('V2_6_ONLY', 'Tomato')).toEqual({
      mode: 'MANUAL',
      modelId: 'v2_6',
      selectedCrop: 'Tomato',
    });
  });

  it('renders all three model options visibly and never redirects manual Su 0.1 away from hybrid payload', () => {
    const src = readFileSync(path.resolve(__dirname, 'UploadCropImagePage.tsx'), 'utf8');
    expect(src).toContain('Automatic (Su 0.1 + V2.6)');
    expect(src).toContain('Su 0.1 Only');
    expect(src).toContain('V2.6 Only');
    expect(src).toContain('role="radiogroup"');
    expect(src).toContain('resolveModelChoicePayload(modelChoice, selectedCrop)');
    expect(src).toContain("if (data.status === 'FAILED')");
    // Ensure manual Su 0.1 is no longer silently redirected to /dashboard/ai/processing/
    expect(src).not.toContain('/dashboard/ai/processing/');
  });

  it('places Automatic option visibly and Manual Single-Model Prediction collapsed by default inside FarmerFieldDetailsPage', () => {
    const src = readFileSync(path.resolve(__dirname, 'FarmerFieldDetailsPage.tsx'), 'utf8');
    const headingIdx = src.indexOf('3. Leaf Disease Detection Upload');
    const selectorIdx = src.indexOf('Select AI Detection Model');
    const autoIdx = src.indexOf('Automatic Dual-Model — Su 0.1 + AgroAI V2.6');
    const manualToggleIdx = src.indexOf('Manual Single-Model Prediction');
    const suIdx = src.indexOf('Su 0.1 Only');
    const v26Idx = src.indexOf('AgroAI V2.6 Only');
    const uploadBtnIdx = src.indexOf("'Upload & Analyze'");
    const previewIdx = src.indexOf('alt="Leaf Preview"');

    expect(headingIdx).toBeGreaterThan(-1);
    expect(selectorIdx).toBeGreaterThan(headingIdx);
    expect(autoIdx).toBeGreaterThan(selectorIdx);
    expect(manualToggleIdx).toBeGreaterThan(autoIdx);
    expect(suIdx).toBeGreaterThan(manualToggleIdx);
    expect(v26Idx).toBeGreaterThan(manualToggleIdx);
    expect(uploadBtnIdx).toBeGreaterThan(selectorIdx);
    expect(previewIdx).toBeGreaterThan(uploadBtnIdx);
    expect(src).toContain('useState<boolean>(false)');
    expect(src).toContain('aria-expanded={manualSectionOpen}');
    expect(src).toContain('monitoringService.analyzeDiseaseHybrid(');
    expect(src).toContain('setDiseaseResult(hybridRes.data as MonitoringRecord)');
    expect(src).toContain('hybridResult={hybridResult}');
    // Ensure hybrid results are rendered inside DiseaseDetectionCard, not duplicated above it
    expect(src).not.toContain('<HybridDiseaseResultsPanel');
  });
});
