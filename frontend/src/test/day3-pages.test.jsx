import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { I18nextProvider } from 'react-i18next';
import i18n from '../i18n/index.js';
import { ToastProvider } from '../context/ToastContext.jsx';

vi.mock('../services/admin.js', () => ({
  listAudit: vi.fn(),
  listLots: vi.fn(),
  getAdminLot: vi.fn(),
  adjustLedger: vi.fn(),
}));

vi.mock('../services/recycler.js', () => ({
  listTransactions: vi.fn(),
}));

import { adjustLedger, getAdminLot, listAudit, listLots } from '../services/admin.js';
import { listTransactions } from '../services/recycler.js';
import AdminAudit from '../pages/admin/Audit.jsx';
import AdminLedgerAdjustment from '../pages/admin/LedgerAdjustment.jsx';
import RecyclerHistory from '../pages/recycler/History.jsx';

function renderPage(ui) {
  return render(
    <I18nextProvider i18n={i18n}>
      <MemoryRouter>
        <ToastProvider>{ui}</ToastProvider>
      </MemoryRouter>
    </I18nextProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe('AdminAudit page', () => {
  it('renders actual audit rows, pagination state and hides credential-like metadata', async () => {
    listAudit.mockResolvedValue({
      items: [
        {
          id: 1,
          action: 'LEDGER_ADJUSTMENT',
          actorRole: 'ADMIN',
          actorPhone: '9000000000',
          entityType: 'ledger_entry',
          entityId: '7',
          requestId: 'req-1',
          metadata: 'lot=7 token=secret-value',
          createdAt: '2026-12-16T10:00:00Z',
        },
      ],
      page: 0,
      size: 20,
      totalItems: 1,
      totalPages: 1,
    });

    renderPage(<AdminAudit />);

    expect(await screen.findByText('LEDGER_ADJUSTMENT')).toBeTruthy();
    expect(screen.getByText('lot=7 token=[hidden]')).toBeTruthy();
    expect(screen.queryByText(/secret-value/)).toBeNull();
    expect(screen.getByText(/Page 1 of 1/)).toBeTruthy();
    expect(listAudit).toHaveBeenCalledWith(0, 20);
  });

  it('shows an empty state when the API has no audit rows', async () => {
    listAudit.mockResolvedValue({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 });
    renderPage(<AdminAudit />);
    expect(await screen.findByText('No audit events yet')).toBeTruthy();
  });
});

describe('RecyclerHistory page', () => {
  it('shows own transaction and payment record with the record-only disclaimer', async () => {
    listTransactions.mockResolvedValue([
      {
        handoverId: 5,
        lotId: 9,
        lotStatus: 'COMPLETED',
        collectorName: 'Test Collector',
        materialNames: 'Cable',
        actualWeightKg: 10,
        finalPricePerKg: 320,
        totalAmount: 3200,
        paymentMode: 'UPI',
        handoverStatus: 'COMPLETED',
        submittedAt: '2026-12-16T09:00:00Z',
        confirmedAt: '2026-12-16T10:00:00Z',
        payment: {
          status: 'PAID',
          mode: 'UPI',
          reference: 'UPI-123',
          receiptConfirmed: false,
        },
      },
    ]);

    renderPage(<RecyclerHistory />);

    expect(await screen.findByText('Cable')).toBeTruthy();
    expect(screen.getAllByText(/3,200/).length).toBeGreaterThan(0);
    expect(screen.getByText('UPI-123')).toBeTruthy();
    expect(screen.getByText('Receipt not confirmed')).toBeTruthy();
    expect(screen.getByText(/does not transfer money/i)).toBeTruthy();
  });

  it('shows an empty state when there are no records', async () => {
    listTransactions.mockResolvedValue([]);
    renderPage(<RecyclerHistory />);
    expect(await screen.findByText('No transaction history yet')).toBeTruthy();
  });
});

describe('AdminLedgerAdjustment page', () => {
  const context = {
    lot: {
      id: 7,
      collectorId: 3,
      collectorName: 'Test Collector',
      materialNames: 'PCB',
      estimatedWeightKg: 12,
      status: 'COMPLETED',
      city: 'Coimbatore',
      recyclerName: 'Test Recyclers',
      createdAt: '2026-12-16T08:00:00Z',
    },
    ledgerEntries: [
      {
        id: 1,
        entryType: 'EARNING',
        amount: 2520,
        description: 'Handover for lot #7 - PCB (12 kg)',
        createdAt: '2026-12-16T09:00:00Z',
      },
    ],
  };

  it('loads lot context, validates, confirms and submits one adjustment request id', async () => {
    listLots.mockResolvedValue({
      items: [{ id: 7, collectorName: 'Test Collector' }],
      page: 0,
      size: 20,
      totalItems: 1,
      totalPages: 1,
    });
    getAdminLot.mockResolvedValue(context);
    adjustLedger.mockResolvedValue({ id: 2, entryType: 'ADJUSTMENT' });

    renderPage(<AdminLedgerAdjustment />);

    fireEvent.change(await screen.findByLabelText('Lot id'), { target: { value: '7' } });
    fireEvent.click(screen.getByRole('button', { name: 'Load lot' }));
    expect(await screen.findAllByText('Test Collector')).toBeTruthy();
    expect(getAdminLot).toHaveBeenCalledWith(7);

    fireEvent.change(screen.getByLabelText('Adjustment amount (₹)'), { target: { value: '0' } });
    fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Moisture correction' } });
    fireEvent.click(screen.getByRole('button', { name: 'Review adjustment' }));
    expect(screen.getByText('The adjustment amount cannot be zero.')).toBeTruthy();
    expect(adjustLedger).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Adjustment amount (₹)'), { target: { value: '-25.5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Review adjustment' }));
    expect(screen.getByRole('dialog')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Add adjustment' }));

    await waitFor(() => expect(adjustLedger).toHaveBeenCalledTimes(1));
    const payload = adjustLedger.mock.calls[0][0];
    expect(payload.lotId).toBe(7);
    expect(payload.amount).toBe(-25.5);
    expect(payload.reason).toBe('Moisture correction');
    expect(typeof payload.requestId).toBe('string');
    expect(payload.requestId.length).toBeGreaterThan(10);
  });
});
