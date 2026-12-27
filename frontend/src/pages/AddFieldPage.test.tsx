import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { AddFieldPage } from './AddFieldPage';

const authState = vi.hoisted(() => ({
  uid: 'owner-1',
  activeRoles: ['FARM_OWNER'] as string[],
}));

vi.mock('../context/FarmContext', () => ({
  useFarm: () => ({ activeFarm: { farmId: 'farm-1', name: 'North Farm', ownerUid: 'owner-1' } }),
}));
vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({ user: { uid: authState.uid, activeRoles: authState.activeRoles } }),
}));

describe('AddFieldPage creation choices', () => {
  it('offers regular and Automatic IoT field creation without removing the existing field form', () => {
    authState.uid = 'owner-1';
    authState.activeRoles = ['FARM_OWNER'];
    const html = renderToStaticMarkup(<MemoryRouter><AddFieldPage /></MemoryRouter>);
    expect(html).toContain('Regular Field');
    expect(html).toContain('Automatic IoT Field');
    expect(html).toContain('Field / Zone Identifier');
    expect(html).toContain('Create Field Zone');
  });

  it('offers Automatic IoT field creation when the user owns the active farm even if activeRoles is stale', () => {
    authState.uid = 'owner-1';
    authState.activeRoles = ['GENERAL_USER'];
    const html = renderToStaticMarkup(<MemoryRouter><AddFieldPage /></MemoryRouter>);
    expect(html).toContain('Automatic IoT Field');
    authState.activeRoles = ['FARM_OWNER'];
  });

  it('keeps one-time IoT provisioning unavailable to non-owners', () => {
    authState.uid = 'manager-1';
    authState.activeRoles = ['FARM_MANAGER'];
    const html = renderToStaticMarkup(<MemoryRouter><AddFieldPage /></MemoryRouter>);
    expect(html).toContain('Regular Field');
    expect(html).not.toContain('Automatic IoT Field');
    authState.uid = 'owner-1';
    authState.activeRoles = ['FARM_OWNER'];
  });
});
