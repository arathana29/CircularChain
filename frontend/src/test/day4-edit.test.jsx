import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { I18nextProvider } from 'react-i18next';
import i18n from '../i18n/index.js';
import { ToastProvider } from '../context/ToastContext.jsx';

vi.mock('../services/lots.js', () => ({
  getLot: vi.fn(),
  editLot: vi.fn(),
}));

vi.mock('../services/materials.js', () => ({
  listMaterials: vi.fn(),
}));

import { editLot, getLot } from '../services/lots.js';
import { listMaterials } from '../services/materials.js';
import EditLot from '../pages/collector/EditLot.jsx';

const lot = {
  id: 5,
  status: 'SYNCED',
  editable: true,
  editVersion: 0,
  estimatedWeightKg: 12,
  latitude: 11.0168,
  longitude: 76.9558,
  address: 'Kuniyamuthur',
  city: 'Coimbatore',
  district: 'Coimbatore',
  state: 'Tamil Nadu',
  notes: 'Original note',
  photoPath: null,
  items: [
    {
      id: 9,
      materialId: 1,
      materialCode: 'PCB',
      materialName: 'PCB',
      estimatedWeightKg: 12,
      verified: true,
    },
  ],
};

const materials = [
  { id: 1, code: 'PCB', name: 'PCB', active: true },
  { id: 2, code: 'CABLE', name: 'Cable', active: true },
];

function renderPage() {
  return render(
    <I18nextProvider i18n={i18n}>
      <MemoryRouter initialEntries={['/collector/lots/5/edit']}>
        <ToastProvider>
          <Routes>
            <Route path="/collector/lots/:id/edit" element={<EditLot />} />
            <Route path="/collector/lots/:id" element={<div>Lot detail page</div>} />
          </Routes>
        </ToastProvider>
      </MemoryRouter>
    </I18nextProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  getLot.mockResolvedValue(lot);
  listMaterials.mockResolvedValue(materials);
  editLot.mockResolvedValue({ ...lot, editVersion: 1 });
});

describe('EditLot page', () => {
  it('validates, requires material confirmation, prevents duplicate submit and sends one stable request id', async () => {
    renderPage();

    expect(await screen.findByRole('heading', { name: 'Edit lot' })).toBeTruthy();
    const weight = screen.getByLabelText('Estimated weight (kg)');
    fireEvent.change(weight, { target: { value: '0' } });
    fireEvent.click(screen.getByRole('button', { name: 'Review changes' }));
    expect(screen.getByText('Weight must be between 0.1 kg and 5000 kg.')).toBeTruthy();
    expect(editLot).not.toHaveBeenCalled();

    fireEvent.change(weight, { target: { value: '14.5' } });
    fireEvent.change(screen.getByLabelText('Material'), { target: { value: '2' } });
    fireEvent.change(screen.getByLabelText('Reason (optional)'), { target: { value: 'Corrected material' } });
    fireEvent.click(screen.getByRole('button', { name: 'Review changes' }));

    const dialog = await screen.findByRole('dialog');
    expect(dialog).toBeTruthy();
    const save = screen.getByRole('button', { name: 'Save changes' });
    expect(save.disabled).toBe(true);

    fireEvent.click(screen.getByRole('checkbox'));
    expect(save.disabled).toBe(false);
    fireEvent.click(save);
    fireEvent.click(save);

    await waitFor(() => expect(editLot).toHaveBeenCalledTimes(1));
    const [id, payload] = editLot.mock.calls[0];
    expect(id).toBe(5);
    expect(payload.materialId).toBe(2);
    expect(payload.estimatedWeightKg).toBe(14.5);
    expect(payload.reason).toBe('Corrected material');
    expect(payload.expectedVersion).toBe(0);
    expect(payload.confirmMaterialChange).toBe(true);
    expect(typeof payload.requestId).toBe('string');
    expect(payload.requestId.length).toBeGreaterThan(10);

    expect(await screen.findByText('Lot detail page')).toBeTruthy();
  });

  it('shows locked explanation for an ineligible lot and no edit form', async () => {
    getLot.mockResolvedValue({
      ...lot,
      status: 'MATCHED',
      editable: false,
      editBlockReason: 'STATUS_LOCKED',
    });
    renderPage();

    expect(await screen.findByText('Editing is locked for this lot.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Review changes' })).toBeNull();
  });

  it('shows the server error when saving fails and does not navigate away', async () => {
    editLot.mockRejectedValue(new Error('This lot changed after you opened it. Reload the lot and try again.'));
    renderPage();

    await screen.findByRole('heading', { name: 'Edit lot' });
    fireEvent.change(screen.getByLabelText('Estimated weight (kg)'), { target: { value: '13' } });
    fireEvent.click(screen.getByRole('button', { name: 'Review changes' }));
    await screen.findByRole('dialog');
    fireEvent.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(screen.getAllByText('This lot changed after you opened it. Reload the lot and try again.').length)
      .toBeGreaterThan(0);
    expect(screen.queryByText('Lot detail page')).toBeNull();
  });
});
