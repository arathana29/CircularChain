import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { I18nextProvider } from 'react-i18next';
import i18n from '../i18n/index.js';
import LanguageSwitcher from '../components/LanguageSwitcher.jsx';

describe('LanguageSwitcher', () => {
  it('renders', () => {
    render(
      <MemoryRouter>
        <I18nextProvider i18n={i18n}>
          <LanguageSwitcher />
        </I18nextProvider>
      </MemoryRouter>
    );
    expect(screen.getByRole('combobox', { name: /language/i })).toBeTruthy();
  });
});
