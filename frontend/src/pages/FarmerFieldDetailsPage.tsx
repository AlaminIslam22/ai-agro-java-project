import React, { useEffect, useState, useCallback, useId, useRef } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import axios from 'axios';
import { assignmentService } from '../services/assignmentService';
import {
  monitoringService,
  validateCropImageFile,
  type MonitoringRecord,
} from '../services/monitoringService';
import type { Field } from '../types/field';
import { StatusBadge } from '../components/ui/StatusBadge';
import { LoadingSkeleton } from '../components/ui/LoadingSkeleton';
import { DiseaseDetectionCard } from '../components/monitoring/DiseaseDetectionCard';
import {
  LeafDiseaseProcessingCard,
  type LeafProcessingStep,
} from '../components/monitoring/LeafDiseaseProcessingCard';
import { type HybridDiseaseResponse } from '../components/monitoring/HybridDiseaseResultsPanel';
import { resolveModelChoicePayload, type ModelChoice } from './UploadCropImagePage';
import { FieldMonitoringActionsBar } from '../components/monitoring/FieldMonitoringActionsBar';
import { IoTDeviceConnectionPanel } from '../components/monitoring/IoTDeviceConnectionPanel';
import heroAgricultureImg from '../assets/landing/hero-agriculture.webp';

function parseApiErrorMessage(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const status = err.response?.status;
    const msg = err.response?.data?.message;
    if (status === 401) {
      return 'Your session has expired. Please sign in again.';
    }
    if (status === 403) {
      if (typeof msg === 'string' && msg.trim()) {
        return msg;
      }
      return 'You do not have permission to submit data to this field.';
    }
    if (typeof msg === 'string' && msg.trim()) {
      return msg;
    }
  }
  if (err instanceof Error && err.message) {
    return err.message;
  }
  return fallback;
}

export interface FormMeasurements {
  n: string;
  p: string;
  k: string;
  temperature: string;
  humidity: string;
  ph: string;
  rainfall: string;
  soilMoisture: string;
}

const initialForm: FormMeasurements = {
  n: '',
  p: '',
  k: '',
  temperature: '',
  humidity: '',
  ph: '',
  rainfall: '',
  soilMoisture: '',
};

export function validateTelemetryMeasurements(formData: FormMeasurements): Partial<FormMeasurements> {
  const errors: Partial<FormMeasurements> = {};
  const n = parseFloat(formData.n);
  if (isNaN(n) || n < 0 || n > 1000) errors.n = 'N must be between 0 and 1000 mg/kg';

  const p = parseFloat(formData.p);
  if (isNaN(p) || p < 0 || p > 1000) errors.p = 'P must be between 0 and 1000 mg/kg';

  const k = parseFloat(formData.k);
  if (isNaN(k) || k < 0 || k > 1000) errors.k = 'K must be between 0 and 1000 mg/kg';

  const temp = parseFloat(formData.temperature);
  if (isNaN(temp) || temp < -20 || temp > 60) {
    errors.temperature = 'Temperature must be between -20 and 60 °C';
  }

  const hum = parseFloat(formData.humidity);
  if (isNaN(hum) || hum < 0 || hum > 100) errors.humidity = 'Humidity must be between 0 and 100 %';

  const ph = parseFloat(formData.ph);
  if (isNaN(ph) || ph < 0 || ph > 14) errors.ph = 'pH must be between 0 and 14';

  const rain = parseFloat(formData.rainfall);
  if (isNaN(rain) || rain < 0 || rain > 2000) {
    errors.rainfall = 'Rainfall must be between 0 and 2000 mm';
  }

  const sm = parseFloat(formData.soilMoisture);
  if (isNaN(sm) || sm < 0 || sm > 100) {
    errors.soilMoisture = 'Soil Moisture must be between 0 and 100 %';
  }

  return errors;
}

export const FarmerFieldDetailsPage: React.FC = () => {
  const { fieldId } = useParams<{ fieldId: string }>();
  const navigate = useNavigate();

  const [field, setField] = useState<Field | null>(null);
  const [assignedFields, setAssignedFields] = useState<Field[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Tabular Form State
  const [formData, setFormData] = useState<FormMeasurements>(initialForm);
  const [formErrors, setFormErrors] = useState<Partial<FormMeasurements>>({});
  const [submittingData, setSubmittingData] = useState(false);
  const [dataSuccessMsg, setDataSuccessMsg] = useState<string | null>(null);
  const [dataErrorMsg, setDataErrorMsg] = useState<string | null>(null);

  // Leaf Image Upload & Disease Detection State
  const [imageFile, setImageFile] = useState<File | null>(null);
  const [imagePreview, setImagePreview] = useState<string | null>(null);
  const [imageFileError, setImageFileError] = useState<string | null>(null);
  const [dragActive, setDragActive] = useState(false);
  const [analyzingDisease, setAnalyzingDisease] = useState(false);
  const [diseaseStep, setDiseaseStep] = useState<LeafProcessingStep>('idle');
  const [diseaseResult, setDiseaseResult] = useState<MonitoringRecord | null>(null);
  const [modelChoice, setModelChoice] = useState<ModelChoice>('AUTO_DUAL');
  const [manualSectionOpen, setManualSectionOpen] = useState<boolean>(false);
  const [hybridResult, setHybridResult] = useState<HybridDiseaseResponse | null>(null);
  const [diseaseAnalyses, setDiseaseAnalyses] = useState<MonitoringRecord[]>([]);
  const [diseaseAvailability, setDiseaseAvailability] = useState<{
    available?: boolean;
    status?: string;
  } | null>(null);
  const [diseaseError, setDiseaseError] = useState<string | null>(null);
  const [researchBusy, setResearchBusy] = useState(false);

  // AI Analysis State
  const [runningAnalysis, setRunningAnalysis] = useState(false);
  const [latestAnalysis, setLatestAnalysis] = useState<MonitoringRecord | null>(null);
  const [analysisError, setAnalysisError] = useState<string | null>(null);

  const fileInputId = useId();
  const reqSeqRef = useRef(0);

  const loadFieldAndHistory = useCallback(async () => {
    const seq = ++reqSeqRef.current;
    setField(null);
    setLatestAnalysis(null);
    setDiseaseAnalyses([]);
    setDiseaseResult(null);
    setDiseaseAvailability(null);
    setDataSuccessMsg(null);
    setDataErrorMsg(null);
    setAnalysisError(null);
    setDiseaseError(null);
    if (!fieldId) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await assignmentService.fetchMyAssignedField(fieldId);
      if (seq !== reqSeqRef.current) return;
      const fieldData = res.data || null;
      setField(fieldData);

      if (fieldData) {
        const farmId = fieldData.farmId;
        const [analRes, diseaseRes, availRes] = await Promise.allSettled([
          monitoringService.listAgriculturalAnalyses(farmId, fieldId, null, 10),
          monitoringService.analyses(farmId, fieldId, null, 10),
          monitoringService.diseaseAvailability(farmId, fieldId),
        ]);
        if (seq !== reqSeqRef.current) return;

        const items = analRes.status === 'fulfilled' ? analRes.value?.data?.items || [] : [];
        setLatestAnalysis(items.length > 0 ? items[0] : null);

        const dItems = diseaseRes.status === 'fulfilled' ? diseaseRes.value?.data?.items || [] : [];
        setDiseaseAnalyses(dItems);
        setDiseaseResult(dItems.length > 0 ? dItems[0] : null);

        setDiseaseAvailability(
          availRes.status === 'fulfilled' && availRes.value?.data
            ? (availRes.value.data as { available?: boolean; status?: string })
            : null
        );

        assignmentService
          .fetchMyActiveAssignments()
          .then(async (aRes) => {
            if (seq !== reqSeqRef.current) return;
            const list = aRes.data?.items || [];
            if (list.length <= 1) {
              setAssignedFields([fieldData]);
              return;
            }
            const loaded = await Promise.all(
              list.map((a) =>
                a.fieldId === fieldData.fieldId
                  ? Promise.resolve(fieldData)
                  : assignmentService
                      .fetchMyAssignedField(a.fieldId)
                      .then((r) => r.data)
                      .catch(() => null)
              )
            );
            if (seq !== reqSeqRef.current) return;
            setAssignedFields(loaded.filter((f): f is Field => Boolean(f)));
          })
          .catch(() => {
            if (seq === reqSeqRef.current) setAssignedFields([fieldData]);
          });
      }
    } catch (e: unknown) {
      if (seq === reqSeqRef.current) {
        setError(
          e instanceof Error
            ? e.message
            : 'Failed to load field details. You may not be assigned to this field.'
        );
      }
    } finally {
      if (seq === reqSeqRef.current) {
        setLoading(false);
      }
    }
  }, [fieldId]);

  useEffect(() => {
    loadFieldAndHistory();
  }, [loadFieldAndHistory]);

  // Refresh the authorized field's latest automatic evaluation while its page is open.
  useEffect(() => {
    if (!field?.farmId || !field.fieldId) return;
    const requestSequence = reqSeqRef.current;
    let mounted = true;
    let requestPending = false;
    const timer = window.setInterval(async () => {
      if (requestPending || requestSequence !== reqSeqRef.current) return;
      requestPending = true;
      try {
        const response = await monitoringService.listAgriculturalAnalyses(
          field.farmId,
          field.fieldId,
          null,
          1
        );
        if (!mounted || requestSequence !== reqSeqRef.current) return;
        const latest = response.data?.items?.[0] || null;
        const latestFieldId = latest?.fieldId ? String(latest.fieldId) : null;
        const belongsToField = !latestFieldId || latestFieldId === field.fieldId ||
          latestFieldId === field.localFieldId;
        if (belongsToField) setLatestAnalysis(latest);
      } catch {
        // Keep the last field-scoped result visible and retry on the next interval.
      } finally {
        requestPending = false;
      }
    }, 20000);
    return () => {
      mounted = false;
      window.clearInterval(timer);
    };
  }, [field?.farmId, field?.fieldId, field?.localFieldId, fieldId]);

  const validateFieldData = (): boolean => {
    const errors = validateTelemetryMeasurements(formData);
    setFormErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmitData = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!field || submittingData || !validateFieldData()) return;

    setSubmittingData(true);
    setDataSuccessMsg(null);
    setDataErrorMsg(null);

    const now = new Date().toISOString();
    const clientBatch = `batch_${Date.now()}`;

    const itemsToSubmit = [
      { measurementType: 'NITROGEN', value: parseFloat(formData.n), unit: 'mg/kg' },
      { measurementType: 'PHOSPHORUS', value: parseFloat(formData.p), unit: 'mg/kg' },
      { measurementType: 'POTASSIUM', value: parseFloat(formData.k), unit: 'mg/kg' },
      { measurementType: 'AIR_TEMPERATURE', value: parseFloat(formData.temperature), unit: 'C' },
      { measurementType: 'RELATIVE_HUMIDITY', value: parseFloat(formData.humidity), unit: '%' },
      { measurementType: 'SOIL_PH', value: parseFloat(formData.ph), unit: 'pH' },
      { measurementType: 'RAINFALL', value: parseFloat(formData.rainfall), unit: 'mm' },
      { measurementType: 'SOIL_MOISTURE', value: parseFloat(formData.soilMoisture), unit: '%' },
    ];

    const targetFarmId =
      field.farmId || (fieldId && fieldId.includes('--') ? fieldId.split('--')[0] : '');
    const targetFieldId = field.fieldId || fieldId || '';

    try {
      try {
        await monitoringService.submitTelemetryBatch(
          targetFarmId,
          targetFieldId,
          itemsToSubmit.map((item) => ({
            measurementType: item.measurementType,
            value: item.value,
            unit: item.unit,
            observedAt: now,
            source: 'MANUAL',
            clientEventId: `${clientBatch}_${item.measurementType}`,
          })),
          { destination: 'AI Analysis', idempotencyKey: clientBatch }
        );
      } catch {
        await Promise.all(
          itemsToSubmit.map((item) =>
            monitoringService.submitTelemetry(targetFarmId, targetFieldId, {
              measurementType: item.measurementType,
              value: item.value,
              unit: item.unit,
              observedAt: now,
              source: 'MANUAL',
              clientEventId: `${clientBatch}_${item.measurementType}`,
            })
          )
        );
      }

      setDataSuccessMsg(
        'Measurements recorded. Automatic field evaluation will run when fresh, valid real readings satisfy all required model inputs.'
      );
    } catch (err: unknown) {
      setDataErrorMsg(parseApiErrorMessage(err, 'Failed to record telemetry measurements.'));
    } finally {
      setSubmittingData(false);
    }
  };

  const processSelectedFile = (selectedFile: File | null | undefined) => {
    setImageFileError(null);
    setDiseaseError(null);
    if (!selectedFile) return;

    const validationErr = validateCropImageFile(selectedFile);
    if (validationErr) {
      setImageFileError(validationErr);
      setImageFile(null);
      setImagePreview(null);
      return;
    }

    setImageFile(selectedFile);
    const reader = new FileReader();
    reader.onloadend = () => {
      setImagePreview(reader.result as string);
    };
    reader.readAsDataURL(selectedFile);
  };

  const handleImageSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    processSelectedFile(e.target.files?.[0]);
  };

  const handleClearImage = () => {
    setImageFile(null);
    setImagePreview(null);
    setImageFileError(null);
    setDiseaseError(null);
  };

  const handleUploadAndDetectDisease = async () => {
    if (!field || !imageFile || analyzingDisease) return;
    setAnalyzingDisease(true);
    setDiseaseStep('uploading');
    setDiseaseError(null);
    setHybridResult(null);

    const targetFarmId =
      field.farmId || (fieldId && fieldId.includes('--') ? fieldId.split('--')[0] : '');
    const targetFieldId = field.fieldId || fieldId || '';

    try {
      const attemptKey = `leaf_${Date.now()}_${imageFile.size}`;
      const uploadRes = await monitoringService.uploadImage(targetFarmId, targetFieldId, imageFile, {
        category: 'LEAF',
        destination: 'Disease Detection',
        idempotencyKey: `${attemptKey}_img`,
      });
      const imageId = String(uploadRes.data?.imageId || uploadRes.data?.id || '');
      if (!imageId) throw new Error('Image uploaded but server did not return an image ID.');

      setDiseaseStep('inferring');
      const payload = resolveModelChoicePayload(modelChoice, field.cropType);
      const hybridRes = await monitoringService.analyzeDiseaseHybrid(
        targetFarmId,
        targetFieldId,
        imageId,
        payload
      );
      if (hybridRes.data) {
        const data = hybridRes.data as unknown as HybridDiseaseResponse;
        setHybridResult(data);
        setDiseaseResult(hybridRes.data as MonitoringRecord);
        if (data.status === 'FAILED') {
          setDiseaseError(data.message || 'The selected model could not complete this prediction.');
        }
      } else {
        setDiseaseError('Disease analysis returned an empty response.');
      }

      try {
        const diseaseRes = await monitoringService.analyses(targetFarmId, targetFieldId, null, 10);
        if (diseaseRes?.data?.items) {
          setDiseaseAnalyses(diseaseRes.data.items);
        }
      } catch {
        // Keep the fresh hybrid result visible even if history list refresh fails
      }
    } catch (err: unknown) {
      setDiseaseError(parseApiErrorMessage(err, 'Disease analysis request failed.'));
    } finally {
      setAnalyzingDisease(false);
      setDiseaseStep('idle');
    }
  };

  const handleTriggerResearch = async (analysisId: string) => {
    if (!field || !analysisId) return;
    const targetFarmId =
      field.farmId || (fieldId && fieldId.includes('--') ? fieldId.split('--')[0] : '');
    const targetFieldId = field.fieldId || fieldId || '';
    setResearchBusy(true);
    try {
      await monitoringService.triggerDiseaseResearch(targetFarmId, targetFieldId, analysisId);
      const updated = await monitoringService.analysis(targetFarmId, targetFieldId, analysisId);
      if (updated.data) setDiseaseResult(updated.data);
    } catch (err: unknown) {
      setDiseaseError(parseApiErrorMessage(err, 'Could not trigger disease research.'));
    } finally {
      setResearchBusy(false);
    }
  };

  useEffect(() => {
    if (!field || !diseaseResult) return;
    const rStatus = String(diseaseResult.researchStatus || '').toUpperCase();
    const analysisId = String(diseaseResult.analysisId || diseaseResult.id || '');
    if (!analysisId || (rStatus !== 'PENDING' && rStatus !== 'PROCESSING')) return;

    const targetFarmId =
      field.farmId || (fieldId && fieldId.includes('--') ? fieldId.split('--')[0] : '');
    const targetFieldId = field.fieldId || fieldId || '';
    const timer = window.setInterval(async () => {
      try {
        const res = await monitoringService.analysis(targetFarmId, targetFieldId, analysisId);
        if (res.data) {
          setDiseaseResult(res.data);
          const nextStatus = String(res.data.researchStatus || '').toUpperCase();
          if (nextStatus !== 'PENDING' && nextStatus !== 'PROCESSING') {
            window.clearInterval(timer);
          }
        }
      } catch {
        // Keep polling silently until terminal state or unmount
      }
    }, 3000);
    return () => window.clearInterval(timer);
  }, [field, fieldId, diseaseResult]);

  const handleRunAiAnalysis = async () => {
    if (!field || runningAnalysis) return;
    setRunningAnalysis(true);
    setAnalysisError(null);

    const targetFarmId =
      field.farmId || (fieldId && fieldId.includes('--') ? fieldId.split('--')[0] : '');
    const targetFieldId = field.fieldId || fieldId || '';

    try {
      const res = await monitoringService.listAgriculturalAnalyses(targetFarmId, targetFieldId, null, 1);
      setLatestAnalysis(res.data?.items?.[0] || null);
    } catch (err: unknown) {
      setAnalysisError(parseApiErrorMessage(err, 'AI analysis invocation failed.'));
    } finally {
      setRunningAnalysis(false);
    }
  };

  const fieldOverviewCards = field
    ? [
        {
          icon: 'eco',
          label: 'Designated Crop',
          value: field.cropType || 'Not specified',
          tone: 'text-emerald-700 dark:text-emerald-300 bg-emerald-500/15',
        },
        {
          icon: 'terrain',
          label: 'Soil Classification',
          value: field.soilType || 'Loam',
          tone: 'text-amber-700 dark:text-amber-300 bg-amber-500/15',
        },
        {
          icon: 'square_foot',
          label: 'Surface Area',
          value: field.areaHectares !== undefined ? `${field.areaHectares} hectares` : '—',
          tone: 'text-primary bg-primary/15',
        },
        {
          icon: 'water_drop',
          label: 'Irrigation System',
          value: field.irrigationType || 'DRIP',
          tone: 'text-sky-700 dark:text-sky-300 bg-sky-500/15',
        },
        {
          icon: 'tag',
          label: 'Local Field Reference',
          value: field.localFieldId || '—',
          tone: 'text-violet-700 dark:text-violet-300 bg-violet-500/15',
        },
        {
          icon: 'calendar_today',
          label: 'Registered At',
          value: field.createdAt ? new Date(field.createdAt).toLocaleDateString() : '—',
          tone: 'text-on-surface-variant bg-surface-container',
        },
      ]
    : [];
  const evaluationStatus = String(latestAnalysis?.status || '').toUpperCase();
  const tabularStatus = String(latestAnalysis?.tabularStatus || '').toUpperCase();
  const missingMeasurements = Array.isArray(latestAnalysis?.missingMeasurements)
    ? latestAnalysis.missingMeasurements.map(String)
    : [];
  const hasTabularOutput = Boolean(
    latestAnalysis?.predictedWaterNeed || latestAnalysis?.waterNeed ||
    latestAnalysis?.predictedFieldStatus || latestAnalysis?.fieldStatus
  );
  const heroStatusLabel =
    runningAnalysis ||
    evaluationStatus === 'PENDING' ||
    evaluationStatus === 'PROCESSING' ||
    tabularStatus === 'PENDING' ||
    tabularStatus === 'PROCESSING'
      ? 'Analyzing…'
      : latestAnalysis && (evaluationStatus === 'FAILED' || tabularStatus === 'FAILED')
        ? 'Failed'
        : latestAnalysis && tabularStatus === 'MODEL_UNAVAILABLE'
          ? 'Unavailable'
          : latestAnalysis && hasTabularOutput
            ? String(
                latestAnalysis.predictedFieldStatus ||
                  latestAnalysis.fieldStatus ||
                  'Normal'
              )
            : 'Pending Data';
  const heroWaterNeed =
    latestAnalysis && hasTabularOutput
      ? String(latestAnalysis.predictedWaterNeed || latestAnalysis.waterNeed || '—')
      : '—';
  const heroRecommendedCrop =
    latestAnalysis && hasTabularOutput
      ? String(latestAnalysis.recommendedCrop || field?.cropType || '—')
      : field?.cropType || '—';
  const heroDiseaseEngine = diseaseResult?.status
    ? String(diseaseResult.status)
    : diseaseAvailability?.available
      ? 'AVAILABLE'
      : String(latestAnalysis?.diseaseDetectionStatus || 'READY');
  const heroMeterPercent =
    heroStatusLabel === 'Optimal' || heroStatusLabel === 'Normal' || heroStatusLabel === 'Healthy'
      ? 92
      : heroStatusLabel === 'Attention' || heroStatusLabel === 'Warning'
        ? 68
        : heroStatusLabel === 'Critical' || heroStatusLabel === 'Failed'
          ? 30
          : heroStatusLabel === 'Analyzing…'
            ? 50
            : 0;

  return (
    <div className="space-y-4 sm:space-y-5 max-w-[1480px] mx-auto pb-12">
      {loading && <LoadingSkeleton type="dashboard" />}

      {!loading && error && (
        <div className="p-8 rounded-3xl bg-error/10 border border-error/30 text-center space-y-3">
          <span className="material-symbols-outlined text-[48px] text-error">lock_clock</span>
          <h2 className="text-base font-bold text-error">Access Restricted</h2>
          <p className="text-xs text-on-surface-variant max-w-md mx-auto">{error}</p>
          <Link
            to="/farmer/fields"
            className="inline-block mt-2 px-5 py-2.5 bg-primary text-on-primary rounded-xl text-xs font-bold shadow-sm no-underline"
          >
            Return to Authorized Fields
          </Link>
        </div>
      )}

      {!loading && !error && field && (
        <>
          {/* C. Compact Forest-Green Gradient Hero + Glass Status Card */}
          <section
            id="overview"
            className="agro-hero-enter relative overflow-hidden rounded-[22px] text-white shadow-md border border-[#176b3a]/40"
            style={{
              background: 'linear-gradient(115deg, #103f24, #197341 62%, #67b64e)',
            }}
          >
            <img
              src={heroAgricultureImg}
              alt=""
              aria-hidden="true"
              className="absolute inset-0 w-full h-full object-cover object-center opacity-15 mix-blend-luminosity pointer-events-none"
            />
            <div className="relative z-10 grid grid-cols-1 lg:grid-cols-[minmax(0,1.55fr)_minmax(240px,0.72fr)] gap-4 p-4 sm:p-6 items-center">
              <div className="space-y-2.5 min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <Link
                    to="/farmer/fields"
                    className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 hover:bg-white/25 border border-white/25 text-white text-[11px] font-bold no-underline transition-colors"
                  >
                    <span className="material-symbols-outlined text-[14px]">arrow_back</span>
                    <span>Assigned Fields</span>
                  </Link>
                  {assignedFields.length > 1 && (
                    <select
                      id="default-field-switcher"
                      aria-label="Switch Field"
                      value={field.fieldId}
                      onChange={(e) => navigate(`/farmer/fields/${encodeURIComponent(e.target.value)}`)}
                      className="h-7 px-2.5 rounded-full bg-white/15 text-white text-[11px] font-semibold border border-white/25 cursor-pointer"
                    >
                      {assignedFields.map((f) => (
                        <option key={f.fieldId} value={f.fieldId} className="text-on-surface bg-surface-container-lowest">
                          {f.name} ({f.cropType})
                        </option>
                      ))}
                    </select>
                  )}
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  <StatusBadge status={field.status || 'ACTIVE'} />
                  {field.cropType && (
                    <span className="inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-bold bg-white/15 border border-white/25 text-white">
                      <span className="material-symbols-outlined text-[13px]">eco</span>
                      <span>{field.cropType}</span>
                    </span>
                  )}
                  {field.localFieldId && (
                    <span className="inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-bold bg-white/15 border border-white/25 text-white">
                      <span className="material-symbols-outlined text-[13px]">location_on</span>
                      <span>{field.localFieldId}</span>
                    </span>
                  )}
                </div>

                <h1 className="text-2xl sm:text-[32px] font-bold leading-tight tracking-tight text-white break-words">
                  {field.name}
                </h1>
                <p className="text-xs sm:text-[13px] text-[#e1f1e4]">
                  Field health, latest insights and next actions in one place.
                </p>

                <div className="flex flex-wrap items-center gap-2 pt-0.5">
                  <span
                    title={field.farmId}
                    className="max-w-full truncate rounded-lg bg-black/20 px-2.5 py-1 text-[11px] font-mono text-white/95"
                  >
                    Farm: {field.farmId}
                  </span>
                  <span
                    title={field.fieldId}
                    className="max-w-full truncate rounded-lg bg-black/20 px-2.5 py-1 text-[11px] font-mono text-white/95"
                  >
                    Sector: {field.fieldId}
                  </span>
                </div>
              </div>

              <aside
                aria-label="Latest field status"
                className="rounded-[18px] bg-white/15 border border-white/30 backdrop-blur-md p-3.5 sm:p-4 text-white shadow-sm"
              >
                <div className="flex items-center gap-1.5 text-[11px] text-[#e4f2e6]">
                  <span className="material-symbols-outlined text-[14px]">monitoring</span>
                  <span>Latest field status</span>
                </div>
                <strong className="block text-xl sm:text-2xl font-bold mt-0.5 truncate">
                  {heroStatusLabel}
                </strong>
                <div
                  role="progressbar"
                  aria-valuenow={heroMeterPercent}
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-label="Field status indicator"
                  className="h-1.5 rounded-full bg-white/25 overflow-hidden my-2.5"
                >
                  <div
                    className={`h-full rounded-full bg-[#c5ed8d] transition-all duration-500 ${
                      heroStatusLabel === 'Analyzing…' ? 'agro-indeterminate-bar w-2/5' : ''
                    }`}
                    style={
                      heroStatusLabel === 'Analyzing…'
                        ? undefined
                        : { width: `${heroMeterPercent}%` }
                    }
                  />
                </div>
                <div className="space-y-1 text-xs">
                  <div className="flex justify-between gap-2">
                    <span className="text-[#e2f0e4]">Water need</span>
                    <b className="truncate">{heroWaterNeed}</b>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-[#e2f0e4]">Recommended crop</span>
                    <b className="capitalize truncate">{heroRecommendedCrop}</b>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-[#e2f0e4]">Disease engine</span>
                    <b className="truncate">{heroDiseaseEngine}</b>
                  </div>
                </div>
                <div className="text-[11px] text-[#e4f2e6]/90 mt-2.5 pt-2 border-t border-white/15">
                  {latestAnalysis?.createdAt
                    ? `Evaluated ${new Date(String(latestAnalysis.createdAt)).toLocaleString()}`
                    : 'No evaluation recorded yet'}
                </div>
              </aside>
            </div>
          </section>

          {/* C2. Field-Specific Monitoring Action Buttons (4-card dynamic nav bar) */}
          <FieldMonitoringActionsBar
            role="farmer"
            fieldId={field.fieldId}
            farmId={field.farmId}
          />
          {field.source === 'AUTOMATIC_IOT' && (
            <IoTDeviceConnectionPanel
              key={field.fieldId}
              farmId={field.farmId}
              fieldId={field.fieldId}
            />
          )}

          {/* D & E. BENTO ROW 1: Field Overview (7 cols) + AI Decision (5 cols) */}
          <div className="agro-hero-enter-delay-1 grid grid-cols-1 lg:grid-cols-12 gap-4 items-stretch">
            {/* Field Overview Card (span-7) */}
            <section className="lg:col-span-7 bg-surface-container-lowest rounded-[20px] border border-outline-variant/30 p-4 sm:p-5 shadow-sm flex flex-col gap-3.5 min-w-0">
              <div className="flex flex-wrap items-center gap-3">
                <div className="w-10 h-10 rounded-[13px] bg-primary/10 text-primary flex items-center justify-center shrink-0">
                  <span className="material-symbols-outlined text-[20px]">eco</span>
                </div>
                <div className="min-w-0">
                  <h2 className="text-sm sm:text-base font-bold text-on-surface leading-tight">
                    1. Field Overview &amp; Parameters
                  </h2>
                  <p className="text-[11px] text-on-surface-variant">
                    Essential field information
                  </p>
                </div>
                <button
                  type="button"
                  onClick={handleRunAiAnalysis}
                  disabled={runningAnalysis}
                  className="ml-auto h-9 px-3.5 rounded-full bg-surface-container-low hover:bg-primary/10 border border-outline-variant/40 text-on-surface font-bold text-xs flex items-center gap-1.5 cursor-pointer transition-colors disabled:opacity-50"
                >
                  <span
                    className={`material-symbols-outlined text-[16px] text-primary ${
                      runningAnalysis ? 'animate-spin' : ''
                    }`}
                  >
                    {runningAnalysis ? 'progress_activity' : 'refresh'}
                  </span>
                  <span>{runningAnalysis ? 'Refreshing...' : 'Refresh Field AI Status'}</span>
                </button>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
                {fieldOverviewCards.map((item) => (
                  <div
                    key={item.label}
                    className="min-w-0 min-h-[92px] p-3 rounded-[15px] bg-surface-container-low/70 border border-outline-variant/25 flex flex-col justify-between gap-1.5"
                  >
                    <div
                      className={`w-7 h-7 rounded-lg ${item.tone} flex items-center justify-center shrink-0`}
                    >
                      <span className="material-symbols-outlined text-[16px]">{item.icon}</span>
                    </div>
                    <div className="min-w-0">
                      <span className="block text-[10px] font-bold uppercase tracking-wider text-on-surface-variant truncate">
                        {item.label}
                      </span>
                      <span className="block text-sm sm:text-[15px] font-bold text-on-surface break-words mt-0.5">
                        {item.value}
                      </span>
                    </div>
                  </div>
                ))}
              </div>

              {field.notes && (
                <div className="p-3 rounded-2xl bg-surface-container-low border border-outline-variant/20 text-xs">
                  <span className="font-bold text-on-surface">Agronomic Notes: </span>
                  <span className="text-on-surface-variant">{field.notes}</span>
                </div>
              )}
            </section>

            {/* AI Decision Card (span-5) */}
            <section
              id="ai-decision"
              className="lg:col-span-5 bg-surface-container-lowest rounded-[20px] border border-outline-variant/30 p-4 sm:p-5 shadow-sm flex flex-col justify-between gap-3.5 min-w-0"
            >
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-[13px] bg-primary/10 text-primary flex items-center justify-center shrink-0">
                  <span className="material-symbols-outlined text-[20px]">psychology</span>
                </div>
                <div className="min-w-0">
                  <h2 className="text-sm sm:text-base font-bold text-on-surface leading-tight">
                    AI Agronomic Decision
                  </h2>
                  <p className="text-[11px] text-on-surface-variant">Latest evaluation</p>
                </div>
              </div>

              {analysisError && (
                <div
                  role="alert"
                  className="p-3 rounded-2xl bg-error/10 border border-error/30 text-xs text-error flex items-center gap-2"
                >
                  <span className="material-symbols-outlined text-[16px]">error</span>
                  <span>{analysisError}</span>
                </div>
              )}

              {runningAnalysis ||
              evaluationStatus === 'PENDING' ||
              evaluationStatus === 'PROCESSING' ||
              tabularStatus === 'PENDING' ||
              tabularStatus === 'PROCESSING' ? (
                <div
                  role="status"
                  aria-live="polite"
                  className="p-4 rounded-[15px] bg-secondary/10 border border-secondary/30 text-xs text-on-surface flex items-center gap-3"
                >
                  <span className="material-symbols-outlined text-[24px] text-secondary animate-spin shrink-0">
                    sync
                  </span>
                  <div>
                    <p className="font-bold text-secondary">AI Agronomic Analysis in Progress</p>
                    <p className="text-[11px] text-on-surface-variant mt-0.5">
                      The backend is evaluating eligible real field measurements.
                    </p>
                  </div>
                </div>
              ) : latestAnalysis && (evaluationStatus === 'FAILED' || tabularStatus === 'FAILED') ? (
                <div
                  role="status"
                  className="p-4 rounded-[15px] bg-error/10 border border-error/30 text-xs text-error flex items-start gap-2.5"
                >
                  <span className="material-symbols-outlined text-[22px] shrink-0">error</span>
                  <div>
                    <p className="font-bold">Evaluation Failed</p>
                    <p className="text-[11px] mt-0.5 opacity-90">
                      The real telemetry remains saved; a later eligible reading can retry evaluation.
                    </p>
                  </div>
                </div>
              ) : latestAnalysis && tabularStatus === 'MODEL_UNAVAILABLE' ? (
                <div
                  role="status"
                  className="p-4 rounded-[15px] bg-[#fef9e7] dark:bg-[#2a2410] border border-[#f4e3a1] dark:border-[#5c4d18] text-xs text-on-surface flex items-start gap-2.5"
                >
                  <span className="material-symbols-outlined text-[22px] text-amber-700 dark:text-amber-300 shrink-0">
                    warning
                  </span>
                  <div>
                    <p className="font-bold">MODEL_UNAVAILABLE — no prediction generated</p>
                    <p className="mt-0.5 text-[11px] text-on-surface-variant">
                      Required real measurements are available, but the configured tabular model could not provide an evaluated result.
                    </p>
                  </div>
                </div>
              ) : latestAnalysis &&
                (evaluationStatus === 'INSUFFICIENT_DATA' ||
                  tabularStatus === 'INSUFFICIENT_DATA' ||
                  tabularStatus === 'INSUFFICIENT_TELEMETRY' ||
                  !hasTabularOutput) ? (
                <div
                  role="status"
                  className="p-4 rounded-[15px] bg-[#fef9e7] dark:bg-[#2a2410] border border-[#f4e3a1] dark:border-[#5c4d18] text-xs text-on-surface flex items-start gap-2.5"
                >
                  <span className="material-symbols-outlined text-[22px] text-amber-700 dark:text-amber-300 shrink-0">
                    warning
                  </span>
                  <div>
                    <p className="font-bold">INSUFFICIENT_DATA — no recommendation generated</p>
                    <p className="mt-0.5 text-[11px] text-on-surface-variant">
                      Fresh, valid real measurements required by the existing eight-input model are missing.
                    </p>
                    {missingMeasurements.length > 0 && (
                      <p className="mt-1 text-[11px] text-on-surface-variant">
                        Missing: {missingMeasurements.join(', ')}
                      </p>
                    )}
                  </div>
                </div>
              ) : latestAnalysis && hasTabularOutput ? (
                <div className="p-4 rounded-[15px] bg-primary/10 border border-primary/25 flex items-center gap-3">
                  <span className="material-symbols-outlined text-[26px] text-primary shrink-0">
                    verified
                  </span>
                  <div className="min-w-0">
                    <span className="block text-[10px] font-bold uppercase tracking-wider text-on-surface-variant">
                      Overall status
                    </span>
                    <b className="block text-lg font-bold text-on-surface truncate">
                      {heroStatusLabel}
                    </b>
                  </div>
                </div>
              ) : (
                <div className="p-4 rounded-[15px] bg-[#fef9e7] dark:bg-[#2a2410] border border-[#f4e3a1] dark:border-[#5c4d18] flex items-start gap-2.5">
                  <span className="material-symbols-outlined text-[22px] text-amber-700 dark:text-amber-300 shrink-0">
                    warning
                  </span>
                  <div>
                    <p className="text-xs font-bold text-on-surface">
                      INSUFFICIENT_DATA — no eligible evaluation is available yet
                    </p>
                    <p className="text-[11px] text-on-surface-variant mt-0.5">
                      {field.source === 'AUTOMATIC_IOT'
                        ? 'Only FC-28 soil moisture is currently real sensor data; DHT11 remains disabled. Simulated values are excluded. Eight fresh, valid real measurements are required; none are fabricated.'
                        : 'Evaluation runs automatically when fresh, valid real measurements satisfy the model inputs. Use Refresh Field AI Status to reload the latest result.'}
                    </p>
                  </div>
                </div>
              )}

              <div className="grid grid-cols-3 gap-2">
                <div className="rounded-[14px] bg-surface-container-low/70 border border-outline-variant/25 p-2.5 text-center min-w-0">
                  <span className="material-symbols-outlined text-[18px] text-sky-600 dark:text-sky-300">
                    water_drop
                  </span>
                  <b className="block text-xs sm:text-[13px] text-on-surface truncate mt-0.5">
                    {heroWaterNeed}
                  </b>
                  <small className="text-[10px] text-on-surface-variant">Water</small>
                </div>
                <div className="rounded-[14px] bg-surface-container-low/70 border border-outline-variant/25 p-2.5 text-center min-w-0">
                  <span className="material-symbols-outlined text-[18px] text-emerald-600 dark:text-emerald-300">
                    eco
                  </span>
                  <b className="block text-xs sm:text-[13px] text-on-surface capitalize truncate mt-0.5">
                    {heroRecommendedCrop}
                  </b>
                  <small className="text-[10px] text-on-surface-variant">Crop</small>
                </div>
                <div className="rounded-[14px] bg-surface-container-low/70 border border-outline-variant/25 p-2.5 text-center min-w-0">
                  <span className="material-symbols-outlined text-[18px] text-primary">
                    biotech
                  </span>
                  <b className="block text-[11px] sm:text-xs text-on-surface truncate mt-0.5">
                    {heroDiseaseEngine}
                  </b>
                  <small className="text-[10px] text-on-surface-variant">Disease AI</small>
                </div>
              </div>

              {latestAnalysis && (
                <div className="flex flex-wrap items-center justify-between gap-2 text-[10px] text-on-surface-variant pt-1 border-t border-outline-variant/20">
                  {Boolean(latestAnalysis.analysisId) && (
                    <span className="font-mono bg-surface-container px-2 py-0.5 rounded">
                      ID: {String(latestAnalysis.analysisId).substring(0, 16)}...
                    </span>
                  )}
                  {Boolean(latestAnalysis.createdAt) && (
                    <span>
                      Evaluated: {new Date(String(latestAnalysis.createdAt)).toLocaleString()}
                    </span>
                  )}
                </div>
              )}
            </section>
          </div>

          {/* F & G. BENTO ROW 2: Soil & Telemetry (7 cols) + Leaf Disease Detection Upload (5 cols) */}
          <div className="agro-hero-enter-delay-2 grid grid-cols-1 lg:grid-cols-12 gap-4 items-stretch">
            {/* LEFT COLUMN (span-7): 2. Upload Agricultural Field Data */}
            {field.source === 'AUTOMATIC_IOT' ? (
              <section id="soil" className="lg:col-span-7 rounded-[20px] border border-primary/20 bg-primary/5 p-5 sm:p-6 flex flex-col justify-center text-sm text-on-surface">
                <div className="flex items-center gap-2.5">
                  <div className="w-10 h-10 rounded-[13px] bg-primary/15 text-primary flex items-center justify-center shrink-0">
                    <span className="material-symbols-outlined text-[20px]">sensors</span>
                  </div>
                  <div>
                    <h2 className="text-sm sm:text-base font-bold text-on-surface">
                      Automatic sensor collection is enabled
                    </h2>
                    <p className="text-xs text-on-surface-variant mt-0.5">
                      Temperature, relative humidity, and soil moisture arrive from the field device. Manual agricultural field data upload is available on Regular Fields.
                    </p>
                  </div>
                </div>
              </section>
            ) : (
              <section id="soil" className="lg:col-span-7 bg-surface-container-lowest rounded-[20px] border border-outline-variant/30 p-4 sm:p-5 shadow-sm flex flex-col justify-between gap-4 min-w-0">
                <div className="space-y-3.5">
                  <div className="flex items-center gap-3">
                    <div className="w-10 h-10 rounded-[13px] bg-primary/10 text-primary flex items-center justify-center shrink-0">
                      <span className="material-symbols-outlined text-[20px]">science</span>
                    </div>
                    <div>
                      <h2 className="text-sm sm:text-base font-bold text-on-surface leading-tight">
                        2. Upload Agricultural Field Data
                      </h2>
                      <p className="text-[11px] text-on-surface-variant">
                        Review or enter physical and soil telemetry collected from this field sector.
                      </p>
                    </div>
                  </div>

                  {dataSuccessMsg && (
                    <div
                      role="status"
                      className="p-3 rounded-xl bg-primary/10 border border-primary/30 text-xs font-semibold text-primary flex items-center gap-2"
                    >
                      <span className="material-symbols-outlined text-[16px]">check_circle</span>
                      <span>{dataSuccessMsg}</span>
                    </div>
                  )}

                  {dataErrorMsg && (
                    <div
                      role="alert"
                      className="p-3 rounded-xl bg-error/10 border border-error/30 text-xs font-semibold text-error flex items-center gap-2"
                    >
                      <span className="material-symbols-outlined text-[16px]">error</span>
                      <span>{dataErrorMsg}</span>
                    </div>
                  )}

                  <form onSubmit={handleSubmitData} className="space-y-3.5">
                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
                      {(
                        [
                          { id: 'field-n', key: 'n', label: 'Nitrogen', unit: 'mg/kg', step: '0.01', placeholder: '90' },
                          { id: 'field-p', key: 'p', label: 'Phosphorus', unit: 'mg/kg', step: '0.01', placeholder: '42' },
                          { id: 'field-k', key: 'k', label: 'Potassium', unit: 'mg/kg', step: '0.01', placeholder: '43' },
                          { id: 'field-temp', key: 'temperature', label: 'Temperature', unit: '°C', step: '0.1', placeholder: '24.5' },
                          { id: 'field-hum', key: 'humidity', label: 'Humidity', unit: '%', step: '0.1', placeholder: '78.0' },
                          { id: 'field-ph', key: 'ph', label: 'Soil pH', unit: '0–14', step: '0.01', placeholder: '6.5' },
                          { id: 'field-rain', key: 'rainfall', label: 'Rainfall', unit: 'mm', step: '0.1', placeholder: '150.0' },
                          { id: 'field-moist', key: 'soilMoisture', label: 'Moisture', unit: '%', step: '0.1', placeholder: '45.2' },
                        ] as const
                      ).map((inp) => (
                        <div
                          key={inp.id}
                          className={`min-w-0 rounded-[14px] bg-surface-container-low/70 border p-2.5 transition-colors focus-within:border-primary/60 ${
                            formErrors[inp.key] ? 'border-error' : 'border-outline-variant/30'
                          }`}
                        >
                          <label
                            htmlFor={inp.id}
                            className="flex items-center justify-between gap-1 text-[10px] font-bold text-on-surface-variant"
                          >
                            <span className="truncate">{inp.label}</span>
                            <span className="text-[9px] bg-surface-container-lowest border border-outline-variant/30 px-1.5 py-0.5 rounded-full whitespace-nowrap shrink-0">
                              {inp.unit}
                            </span>
                          </label>
                          <input
                            id={inp.id}
                            type="number"
                            step={inp.step}
                            placeholder={inp.placeholder}
                            value={formData[inp.key]}
                            onChange={(e) =>
                              setFormData({ ...formData, [inp.key]: e.target.value })
                            }
                            className="w-full min-w-0 bg-transparent border-0 outline-none text-lg sm:text-xl font-extrabold text-on-surface mt-1.5 placeholder:text-on-surface-variant/40"
                          />
                          {formErrors[inp.key] && (
                            <p className="text-[10px] text-error font-medium mt-0.5">
                              {formErrors[inp.key]}
                            </p>
                          )}
                        </div>
                      ))}
                    </div>

                    <button
                      type="submit"
                      disabled={submittingData}
                      className="w-full h-11 rounded-full bg-gradient-to-r from-[#104526] to-[#229653] hover:from-[#155a36] hover:to-[#27a85d] text-white font-bold text-xs flex items-center justify-center gap-2 cursor-pointer shadow-sm active:scale-[0.99] transition-all disabled:opacity-50"
                    >
                      <span
                        className={`material-symbols-outlined text-[16px] ${
                          submittingData ? 'animate-spin' : ''
                        }`}
                      >
                        {submittingData ? 'progress_activity' : 'send'}
                      </span>
                      <span>
                        {submittingData ? 'Submitting Measurements...' : 'Submit Field Telemetry'}
                      </span>
                    </button>
                  </form>
                </div>
              </section>
            )}

            {/* RIGHT COLUMN (span-5): 3. Leaf Disease Detection Upload */}
            <section id="leaf" className="lg:col-span-5 bg-surface-container-lowest rounded-[20px] border border-outline-variant/30 p-4 sm:p-5 shadow-sm flex flex-col gap-3 min-w-0">
              {analyzingDisease ? (
                <LeafDiseaseProcessingCard
                  imagePreview={imagePreview}
                  fileName={imageFile?.name}
                  step={diseaseStep}
                />
              ) : (
                <>
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-[13px] bg-primary/10 text-primary flex items-center justify-center shrink-0">
                  <span className="material-symbols-outlined text-[20px]">image_search</span>
                </div>
                <div className="min-w-0">
                  <h2 className="text-sm sm:text-base font-bold text-on-surface leading-tight">
                    3. Leaf Disease Detection Upload
                  </h2>
                  <p className="text-[11px] text-on-surface-variant">
                    PNG or JPEG · max 8 MiB
                  </p>
                </div>
              </div>

              {/* Dropzone */}
              <label
                htmlFor={fileInputId}
                onDragOver={(e) => {
                  e.preventDefault();
                  setDragActive(true);
                }}
                onDragLeave={() => setDragActive(false)}
                onDrop={(e) => {
                  e.preventDefault();
                  setDragActive(false);
                  processSelectedFile(e.dataTransfer.files?.[0]);
                }}
                className={`border-2 border-dashed rounded-[17px] p-4 flex flex-col items-center justify-center text-center cursor-pointer transition-colors ${
                  dragActive
                    ? 'border-primary bg-primary/5 scale-[1.01]'
                    : 'border-[#9bc8a3] dark:border-emerald-700/60 bg-surface-container-low/60 hover:border-primary hover:bg-surface-container-low'
                }`}
              >
                <div className="w-9 h-9 rounded-xl bg-primary/10 text-primary flex items-center justify-center mb-1.5">
                  <span className="material-symbols-outlined text-[22px]">
                    add_photo_alternate
                  </span>
                </div>
                <span className="text-xs font-bold text-on-surface">
                  Drag &amp; drop or click to select leaf image
                </span>
                <span className="text-[10px] text-on-surface-variant mt-0.5">
                  PNG or JPEG format (max 8 MiB)
                </span>
                <input
                  id={fileInputId}
                  type="file"
                  accept="image/png,image/jpeg"
                  onChange={handleImageSelect}
                  className="hidden"
                />
              </label>

              {/* Select AI Detection Model — Automatic Default Visible + Manual Single-Model Collapsible */}
              <div className="space-y-2 rounded-2xl bg-surface-container-low/70 p-3 border border-outline-variant/30">
                <div className="text-[11px] font-bold text-on-surface">
                  Select AI Detection Model
                </div>

                {/* Primary Default Option: Always Visible */}
                <button
                  type="button"
                  role="radio"
                  aria-checked={modelChoice === 'AUTO_DUAL'}
                  onClick={() => setModelChoice('AUTO_DUAL')}
                  className={`w-full rounded-xl border p-2.5 text-left transition-colors cursor-pointer flex items-start gap-2.5 ${
                    modelChoice === 'AUTO_DUAL'
                      ? 'border-primary bg-primary/10 ring-1 ring-primary'
                      : 'border-outline-variant/40 bg-surface-container-lowest hover:bg-surface-container'
                  }`}
                >
                  <span
                    className={`mt-0.5 w-3.5 h-3.5 rounded-full border-2 shrink-0 flex items-center justify-center ${
                      modelChoice === 'AUTO_DUAL' ? 'border-primary' : 'border-outline'
                    }`}
                  >
                    {modelChoice === 'AUTO_DUAL' && (
                      <span className="w-1.5 h-1.5 rounded-full bg-primary" />
                    )}
                  </span>
                  <span className="min-w-0">
                    <span className="block text-xs font-bold text-on-surface leading-snug">
                      Automatic Dual-Model — Su 0.1 + AgroAI V2.6
                    </span>
                    <span className="block text-[10px] text-on-surface-variant mt-0.5">
                      Runs both models in parallel and displays transparent comparison inside Disease Intelligence.
                    </span>
                  </span>
                </button>

                {/* Collapsible Manual Single-Model Prediction (Minimized by Default) */}
                <div className="rounded-xl border border-outline-variant/35 bg-surface-container-lowest overflow-hidden">
                  <button
                    type="button"
                    aria-expanded={manualSectionOpen}
                    onClick={() => setManualSectionOpen((prev) => !prev)}
                    className="w-full px-3 py-2 flex items-center justify-between gap-2 text-left text-xs font-semibold text-on-surface hover:bg-surface-container-low transition-colors cursor-pointer"
                  >
                    <span>Manual Single-Model Prediction</span>
                    <span className="flex items-center gap-1.5 text-[10px] text-on-surface-variant">
                      {modelChoice !== 'AUTO_DUAL' && (
                        <span className="px-2 py-0.5 rounded-full bg-primary/10 text-primary font-bold">
                          {modelChoice === 'SU_0_1_ONLY' ? 'Su 0.1 Only' : 'AgroAI V2.6 Only'}
                        </span>
                      )}
                      <span className="material-symbols-outlined text-[18px]">
                        {manualSectionOpen ? 'expand_less' : 'expand_more'}
                      </span>
                    </span>
                  </button>

                  {manualSectionOpen && (
                    <div
                      role="radiogroup"
                      aria-label="Manual Single-Model Prediction"
                      className="p-2 pt-1.5 grid grid-cols-1 sm:grid-cols-2 gap-2 border-t border-outline-variant/25"
                    >
                      {(
                        [
                          {
                            value: 'SU_0_1_ONLY' as ModelChoice,
                            label: 'Su 0.1 Only',
                            hint: 'Runs only Su 0.1 (94 classes, includes Potato).',
                          },
                          {
                            value: 'V2_6_ONLY' as ModelChoice,
                            label: 'AgroAI V2.6 Only',
                            hint: 'Runs only AgroAI V2.6 (94 classes, 16 crops).',
                          },
                        ]
                      ).map((opt) => {
                        const active = modelChoice === opt.value;
                        return (
                          <button
                            key={opt.value}
                            type="button"
                            role="radio"
                            aria-checked={active}
                            onClick={() => setModelChoice(opt.value)}
                            className={`rounded-xl border p-2 text-left transition-colors cursor-pointer flex items-start gap-2 ${
                              active
                                ? 'border-primary bg-primary/10 ring-1 ring-primary'
                                : 'border-outline-variant/40 bg-surface-container-low/40 hover:bg-surface-container'
                            }`}
                          >
                            <span
                              className={`mt-0.5 w-3.5 h-3.5 rounded-full border-2 shrink-0 flex items-center justify-center ${
                                active ? 'border-primary' : 'border-outline'
                              }`}
                            >
                              {active && <span className="w-1.5 h-1.5 rounded-full bg-primary" />}
                            </span>
                            <span className="min-w-0">
                              <span className="block text-xs font-bold text-on-surface leading-snug">
                                {opt.label}
                              </span>
                              <span className="block text-[10px] text-on-surface-variant mt-0.5">
                                {opt.hint}
                              </span>
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>
              </div>

              {/* Upload & Analyze Action */}
              <button
                type="button"
                onClick={handleUploadAndDetectDisease}
                disabled={!imageFile || analyzingDisease}
                className="w-full h-10 rounded-full bg-gradient-to-r from-[#104526] to-[#229653] hover:from-[#155a36] hover:to-[#27a85d] text-white font-bold text-xs flex items-center justify-center gap-1.5 cursor-pointer shadow-sm active:scale-[0.98] transition-all disabled:opacity-50"
              >
                <span
                  className={`material-symbols-outlined text-[16px] ${
                    analyzingDisease ? 'animate-spin' : ''
                  }`}
                >
                  {analyzingDisease ? 'progress_activity' : 'document_scanner'}
                </span>
                <span>
                  {diseaseStep === 'uploading'
                    ? 'Uploading...'
                    : diseaseStep === 'inferring'
                      ? 'Scanning leaf...'
                      : 'Upload & Analyze'}
                </span>
              </button>

              {/* Leaf Preview */}
              {imagePreview ? (
                <div className="relative min-h-[140px] max-h-[190px] rounded-2xl overflow-hidden border border-outline-variant/30 bg-[#0d1f14]/5 dark:bg-[#0d1f14]/60 flex items-center justify-center p-2">
                  <img
                    src={imagePreview}
                    alt="Leaf Preview"
                    className="max-h-[168px] max-w-full object-contain rounded-xl"
                  />
                </div>
              ) : (
                <div className="min-h-[82px] rounded-2xl border border-outline-variant/25 bg-surface-container-low/50 flex flex-col items-center justify-center text-on-surface-variant text-[11px] p-2 text-center">
                  <span className="material-symbols-outlined text-[22px] mb-0.5">preview</span>
                  <span>No image selected</span>
                </div>
              )}

              {imageFileError && (
                <p role="alert" className="text-xs text-error font-semibold">
                  {imageFileError}
                </p>
              )}

              {imageFile && (
                <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-surface-container-low border border-outline-variant/25 text-xs">
                  <span className="font-semibold text-on-surface truncate max-w-[180px]">
                    {imageFile.name}
                  </span>
                  <div className="flex items-center gap-2 shrink-0">
                    <span className="text-on-surface-variant">
                      {(imageFile.size / 1024).toFixed(1)} KB
                    </span>
                    <button
                      type="button"
                      onClick={handleClearImage}
                      className="text-[11px] font-bold text-error hover:underline cursor-pointer"
                    >
                      Remove
                    </button>
                  </div>
                </div>
              )}

              {imageFile && diseaseResult && (
                <button
                  type="button"
                  onClick={handleClearImage}
                  className="w-full h-10 rounded-full bg-primary/10 hover:bg-primary/20 border border-primary/35 text-primary font-bold text-xs flex items-center justify-center gap-1.5 cursor-pointer transition-colors"
                >
                  <span className="material-symbols-outlined text-[16px]">add_photo_alternate</span>
                  <span>Replace with a new image</span>
                </button>
              )}

              {diseaseError && (
                <div
                  role="alert"
                  className="p-3 rounded-xl bg-error/10 border border-error/30 text-xs text-error flex items-center justify-between gap-2"
                >
                  <div className="flex items-center gap-2">
                    <span className="material-symbols-outlined text-[16px]">error</span>
                    <span>{diseaseError}</span>
                  </div>
                  {imageFile && (
                    <button
                      type="button"
                      onClick={handleUploadAndDetectDisease}
                      className="px-2.5 py-1 rounded-lg bg-primary text-on-primary text-[11px] font-bold cursor-pointer shrink-0"
                    >
                      Retry
                    </button>
                  )}
                </div>
              )}
                </>
              )}
            </section>
          </div>

          {/* INLINE DISEASE INTELLIGENCE SUMMARY + RESEARCH + COLLAPSED DUAL-MODEL COMPARISON */}
          <div id="full-disease-intelligence" className="space-y-4">
            <DiseaseDetectionCard
              analysis={diseaseResult}
              hybridResult={hybridResult}
              fieldCropType={field.cropType}
              onRetry={imageFile ? handleUploadAndDetectDisease : undefined}
              onTriggerResearch={handleTriggerResearch}
              researchBusy={researchBusy}
              researchHistory={diseaseAnalyses}
            />
          </div>

          {/* RECENT ACTIVITY CARD (real field events only — matches HTML #history) */}
          <section
            id="recent-activity"
            className="bg-surface-container-lowest rounded-[20px] border border-outline-variant/30 p-4 sm:p-5 shadow-sm space-y-3"
          >
            <div className="flex flex-wrap items-center gap-3">
              <div className="w-10 h-10 rounded-[13px] bg-primary/10 text-primary flex items-center justify-center shrink-0">
                <span className="material-symbols-outlined text-[20px]">history</span>
              </div>
              <div className="min-w-0">
                <h2 className="text-sm sm:text-base font-bold text-on-surface leading-tight">
                  Recent activity
                </h2>
                <p className="text-[11px] text-on-surface-variant">
                  Latest field events from persisted records
                </p>
              </div>
              <Link
                to={`/farmer/fields/${encodeURIComponent(field.fieldId)}/field-activity-log`}
                className="ml-auto inline-flex items-center gap-1 px-3 py-1.5 rounded-full bg-surface-container-low hover:bg-primary/10 border border-outline-variant/40 text-xs font-bold text-on-surface no-underline transition-colors"
              >
                <span>Full activity log</span>
                <span className="material-symbols-outlined text-[14px]">north_east</span>
              </Link>
            </div>

            {!latestAnalysis && diseaseAnalyses.length === 0 ? (
              <p className="text-xs text-on-surface-variant py-2">
                No recent evaluations or leaf analyses recorded yet for this field.
              </p>
            ) : (
              <div className="divide-y divide-outline-variant/25">
                {latestAnalysis && (
                  <div className="flex items-start gap-3 py-2.5 text-xs">
                    <span className="material-symbols-outlined text-[18px] text-primary shrink-0 mt-0.5">
                      psychology
                    </span>
                    <div className="min-w-0 flex-1">
                      <b className="block text-on-surface">AI evaluation</b>
                      <small className="block text-on-surface-variant">
                        {latestAnalysis.createdAt
                          ? `${new Date(String(latestAnalysis.createdAt)).toLocaleString()} · `
                          : ''}
                        {heroStatusLabel}
                        {heroWaterNeed !== '—' ? ` · ${heroWaterNeed} water` : ''}
                      </small>
                    </div>
                  </div>
                )}
                {diseaseAnalyses.slice(0, 4).map((item, idx) => {
                  const id = String(item.analysisId || item.id || idx);
                  const dName = item.diseaseName || item.predictedClass || 'Leaf analysis';
                  const dStatus = String(item.status || 'RECORDED');
                  const dTime = item.completedAt || item.updatedAt || item.createdAt;
                  const rawConf =
                    typeof item.confidence === 'number'
                      ? item.confidence <= 1
                        ? item.confidence * 100
                        : item.confidence
                      : typeof item.confidenceScore === 'number'
                        ? item.confidenceScore <= 1
                          ? item.confidenceScore * 100
                          : item.confidenceScore
                        : null;
                  return (
                    <div key={id} className="flex items-start gap-3 py-2.5 text-xs">
                      <span className="material-symbols-outlined text-[18px] text-emerald-600 dark:text-emerald-300 shrink-0 mt-0.5">
                        eco
                      </span>
                      <div className="min-w-0 flex-1">
                        <b className="block text-on-surface truncate">
                          Leaf analysis · {String(dName).replace(/_/g, ' ')}
                        </b>
                        <small className="block text-on-surface-variant">
                          {dTime ? `${new Date(String(dTime)).toLocaleString()} · ` : ''}
                          {dStatus}
                          {rawConf !== null ? ` · ${rawConf.toFixed(1)}%` : ''}
                        </small>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </section>

          {/* MOBILE QUICK DOCK (matches HTML .dock on small viewports) */}
          <nav
            aria-label="Quick field navigation"
            className="md:hidden fixed left-2.5 right-2.5 bottom-2.5 z-30 flex items-center justify-around rounded-[18px] bg-[#103e24]/95 text-white px-2 py-1.5 shadow-xl backdrop-blur-md border border-white/15"
          >
            {[
              { href: '#overview', icon: 'eco', label: 'Field' },
              { href: '#soil', icon: 'science', label: 'Soil' },
              { href: '#leaf', icon: 'image_search', label: 'Leaf' },
              { href: '#full-disease-intelligence', icon: 'biotech', label: 'AI' },
              { href: '#recent-activity', icon: 'history', label: 'Log' },
            ].map((item) => (
              <a
                key={item.href}
                href={item.href}
                className="flex flex-col items-center gap-0.5 px-2.5 py-1 rounded-xl text-[10px] font-bold text-white/90 hover:bg-white/15 no-underline"
              >
                <span className="material-symbols-outlined text-[17px]">{item.icon}</span>
                <span>{item.label}</span>
              </a>
            ))}
          </nav>
        </>
      )}
    </div>
  );
};
