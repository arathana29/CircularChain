import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { I18nextProvider } from 'react-i18next';
import i18n from '../i18n/index.js';
import { ToastProvider } from '../context/ToastContext.jsx';

vi.mock('../services/admin.js', () => ({
  listRecyclers: vi.fn(),
  approveRecycler: vi.fn(),
  rejectRecycler: vi.fn(),
  updateRecycler: vi.fn(),
  listMaterials: vi.fn(),
  createMaterial: vi.fn(),
  updateMaterial: vi.fn(),
  listPrices: vi.fn(),
  createPrice: vi.fn(),
}));

import {
  createMaterial,
  listMaterials,
  listPrices,
  listRecyclers,
} from '../services/admin.js';
import AdminRecyclers from '../pages/admin/Recyclers.jsx';
import AdminMaterials from '../pages/admin/Materials.jsx';
import AdminPrices from '../pages/admin/Prices.jsx';

function renderPage(ui) {
  return render(
    <I18nextProvider i18n={i18n}>
      <ToastProvider>{ui}</ToastProvider>
    </I18nextProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe('AdminRecyclers status labels', () => {
  it('shows Active for an active recycler, not the Activate action label', async () => {
    listRecyclers.mockResolvedValue([
      {
        id: 1,
        name: 'QA Recyclers',
        phone: '9876500999',
        authorizationNo: 'QA/1',
        city: 'Coimbatore',
        authorized: true,
        active: true,
        reliability: 0.9,
        minQuantityKg: 5,
        createdAt: '2026-12-16T08:00:00Z',
      },
    ]);

    renderPage(<AdminRecyclers />);

    expect(await screen.findByText('QA Recyclers')).toBeTruthy();
    expect(screen.getByText('Active', { exact: true })).toBeTruthy();
    expect(screen.queryByText('Activate', { exact: true })).toBeNull();
    expect(screen.getByRole('button', { name: 'Deactivate' })).toBeTruthy();
  });
});

describe('AdminMaterials validation', () => {
  it('rejects empty and whitespace-only required fields before saving', async () => {
    listMaterials.mockResolvedValue([]);
    createMaterial.mockResolvedValue({ id: 9 });
    renderPage(<AdminMaterials />);

    await screen.findByRole('button', { name: 'Add material' });
    fireEvent.click(screen.getByRole('button', { name: 'Add material' }));
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(screen.getByText('Code and name are required.')).toBeTruthy();

    const fields = document.querySelectorAll('.modal-backdrop .field');
    fireEvent.change(fields[0].querySelector('input'), { target: { value: 'QA_TEST' } });
    fireEvent.change(fields[1].querySelector('input'), { target: { value: '   ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(screen.getByText('Code and name are required.')).toBeTruthy();
    expect(createMaterial).not.toHaveBeenCalled();
  });
});

describe('AdminPrices validation and material labels', () => {
  it('shows a clear error for missing material and uses the material code translation', async () => {
    listMaterials.mockResolvedValue([
      { id: 2, code: 'CABLE', name: 'Server Cable Name', active: true },
    ]);
    listPrices.mockResolvedValue({
      records: [
        {
          id: 1,
          materialId: 2,
          materialCode: 'CABLE',
          materialName: 'Server Cable Name',
          pricePerKg: 320,
          location: 'Coimbatore',
          kind: 'SOURCED',
          source: 'QA source',
          sourceDate: '2026-12-16',
        },
      ],
      sourcedCount: 1,
      simulatedCount: 0,
    });
    renderPage(<AdminPrices />);

    await screen.findAllByText('Cable');
    const tbody = document.querySelector('tbody');
    expect(tbody.textContent).toContain('Cable');
    expect(tbody.textContent).not.toContain('Server Cable Name');

    fireEvent.click(screen.getByRole('button', { name: 'Add' }));
    expect(screen.getByText('Choose a material to begin.')).toBeTruthy();

    const form = document.querySelector('form');
    const material = form.querySelector('select');
    fireEvent.change(material, { target: { value: '2' } });
    const price = form.querySelector('input[type="number"]');
    fireEvent.change(price, { target: { value: '0' } });
    fireEvent.click(screen.getByRole('button', { name: 'Add' }));
    expect(screen.getByText('Enter a price greater than zero.')).toBeTruthy();
  });
});
