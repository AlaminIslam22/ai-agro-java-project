import React, { createContext, useContext, useEffect, useState, useCallback, useMemo } from 'react';
import { useAuth } from './AuthContext';
import { farmService } from '../services/farmService';
import type {
  Farm,
  CreateFarmPayload,
  UpdateFarmPayload,
  UpdateFarmVisibilityPayload,
} from '../types/farm';

interface FarmContextType {
  farms: Farm[];
  activeFarm: Farm | null;
  loading: boolean;
  error: string | null;
  setActiveFarmId: (farmId: string) => void;
  refreshFarms: () => Promise<void>;
  createFarm: (payload: CreateFarmPayload) => Promise<Farm>;
  updateFarm: (farmId: string, payload: UpdateFarmPayload) => Promise<Farm>;
  updateVisibility: (farmId: string, payload: UpdateFarmVisibilityPayload) => Promise<Farm>;
  archiveFarm: (farmId: string, expectedVersion?: number) => Promise<void>;
}

const FarmContext = createContext<FarmContextType | undefined>(undefined);

export const FarmProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { isAuthenticated, user, refreshProfile } = useAuth();
  const [farms, setFarms] = useState<Farm[]>([]);
  const [activeFarmId, setActiveFarmIdState] = useState<string | null>(null);
  const [loading, setLoading] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);

  const userUid = user?.uid ?? null;

  const setActiveFarmId = useCallback((farmId: string) => {
    setActiveFarmIdState(farmId);
    if (userUid) {
      localStorage.setItem(`agroai_active_farm_${userUid}`, farmId);
    }
  }, [userUid]);

  const refreshFarms = useCallback(async () => {
    if (!isAuthenticated || !userUid) {
      setFarms([]);
      setActiveFarmIdState(null);
      return;
    }

    setLoading(true);
    setError(null);
    try {
      const resp = await farmService.fetchMyFarms();
      const loadedFarms = resp.data || [];
      setFarms(loadedFarms);

      // Restore active farm or select first active farm
      if (loadedFarms.length > 0) {
        setActiveFarmIdState((prev) => {
          const exists = loadedFarms.some((f) => f.farmId === prev && f.status === 'ACTIVE');
          if (exists && prev) {
            return prev;
          }
          const savedKey = `agroai_active_farm_${userUid}`;
          const savedId = localStorage.getItem(savedKey);
          const savedExists = loadedFarms.some((f) => f.farmId === savedId && f.status === 'ACTIVE');
          const chosenId = savedExists && savedId ? savedId : (loadedFarms.find((f) => f.status === 'ACTIVE') || loadedFarms[0]).farmId;
          localStorage.setItem(savedKey, chosenId);
          return chosenId;
        });
      } else {
        setActiveFarmIdState(null);
        localStorage.removeItem(`agroai_active_farm_${userUid}`);
      }
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Failed to load farms';
      setError(msg);
      console.error('Error fetching user farms:', err);
    } finally {
      setLoading(false);
    }
  }, [isAuthenticated, userUid]);

  useEffect(() => {
    if (isAuthenticated && userUid) {
      const savedKey = `agroai_active_farm_${userUid}`;
      const savedId = localStorage.getItem(savedKey);
      setActiveFarmIdState(savedId);
      refreshFarms();
    } else {
      setFarms([]);
      setActiveFarmIdState(null);
    }
  }, [isAuthenticated, userUid, refreshFarms]);

  const activeFarm = useMemo(
    () => farms.find((f) => f.farmId === activeFarmId) || null,
    [farms, activeFarmId]
  );

  const handleCreateFarm = useCallback(async (payload: CreateFarmPayload): Promise<Farm> => {
    const resp = await farmService.createFarm(payload);
    if (!resp.data) {
      throw new Error(resp.message || 'Failed to create farm');
    }
    const newFarm = resp.data;
    await Promise.allSettled([refreshFarms(), refreshProfile()]);
    setActiveFarmId(newFarm.farmId);
    return newFarm;
  }, [refreshFarms, refreshProfile, setActiveFarmId]);

  const handleUpdateFarm = useCallback(async (farmId: string, payload: UpdateFarmPayload): Promise<Farm> => {
    const resp = await farmService.updateFarm(farmId, payload);
    if (!resp.data) {
      throw new Error(resp.message || 'Failed to update farm');
    }
    const updated = resp.data;
    setFarms((prev) => prev.map((f) => (f.farmId === farmId ? updated : f)));
    return updated;
  }, []);

  const handleUpdateVisibility = useCallback(async (
    farmId: string,
    payload: UpdateFarmVisibilityPayload
  ): Promise<Farm> => {
    const resp = await farmService.updateFarmVisibility(farmId, payload);
    if (!resp.data) {
      throw new Error(resp.message || 'Failed to update visibility');
    }
    const updated = resp.data;
    setFarms((prev) => prev.map((f) => (f.farmId === farmId ? updated : f)));
    return updated;
  }, []);

  const handleArchiveFarm = useCallback(async (farmId: string, expectedVersion?: number): Promise<void> => {
    await farmService.archiveFarm(farmId, expectedVersion);
    await refreshFarms();
  }, [refreshFarms]);

  const value = useMemo<FarmContextType>(
    () => ({
      farms,
      activeFarm,
      loading,
      error,
      setActiveFarmId,
      refreshFarms,
      createFarm: handleCreateFarm,
      updateFarm: handleUpdateFarm,
      updateVisibility: handleUpdateVisibility,
      archiveFarm: handleArchiveFarm,
    }),
    [
      farms,
      activeFarm,
      loading,
      error,
      setActiveFarmId,
      refreshFarms,
      handleCreateFarm,
      handleUpdateFarm,
      handleUpdateVisibility,
      handleArchiveFarm,
    ]
  );

  return (
    <FarmContext.Provider value={value}>
      {children}
    </FarmContext.Provider>
  );
};

export const useFarm = (): FarmContextType => {
  const context = useContext(FarmContext);
  if (!context) {
    throw new Error('useFarm must be used within a FarmProvider');
  }
  return context;
};
