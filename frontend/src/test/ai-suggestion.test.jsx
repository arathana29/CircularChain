import { describe, it, expect, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { I18nextProvider } from 'react-i18next';
import i18n from '../i18n/index.js';
import AiSuggestion from '../components/AiSuggestion.jsx';

function renderWithI18n(ui) {
  return render(<I18nextProvider i18n={i18n}>{ui}</I18nextProvider>);
}

describe('AiSuggestion', () => {
  it('shows a suggestion without a confidence percentage and does not confirm by itself', () => {
    const onConfirm = vi.fn();
    renderWithI18n(
      <AiSuggestion
        result={{
          available: true,
          status: 'OK',
          materialId: 2,
          materialCode: 'CABLE',
          materialName: 'Cable',
          confidence: 0.91,
          modelVersion: 'v1',
        }}
        onConfirm={onConfirm}
      />
    );
    expect(screen.getByText('Cable')).toBeTruthy();
    expect(screen.queryByText(/91%/)).toBeNull();
    expect(screen.queryByText(/confidence/i)).toBeNull();
    expect(onConfirm).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: /confirm this material/i }));
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });

  it('shows unavailable without a fake label', () => {
    renderWithI18n(
      <AiSuggestion result={{ available: false, status: 'UNAVAILABLE' }} />
    );
    expect(screen.getByText(/not available/i)).toBeTruthy();
    expect(screen.queryByText(/Suggested material:/i)).toBeNull();
  });

  it('shows an uncertain result without a material', () => {
    renderWithI18n(
      <AiSuggestion
        result={{ available: true, status: 'UNCERTAIN', materialCode: null }}
        onRetry={() => {}}
      />
    );
    expect(screen.getByText(/not confident enough/i)).toBeTruthy();
    expect(screen.getByRole('button', { name: /try analysis again/i })).toBeTruthy();
  });

  it('shows an unsupported category clearly', () => {
    renderWithI18n(
      <AiSuggestion result={{ available: true, status: 'UNSUPPORTED_CATEGORY' }} />
    );
    expect(screen.getByText(/may not show a material the model knows/i)).toBeTruthy();
  });
});
