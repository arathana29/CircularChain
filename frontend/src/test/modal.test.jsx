import { describe, it, expect, vi } from 'vitest';
import { render, fireEvent } from '@testing-library/react';
import { I18nextProvider } from 'react-i18next';
import i18n from '../i18n/index.js';
import { Modal } from '../components/ui.jsx';

describe('Modal', () => {
  it('calls onClose when Escape is pressed', () => {
    const onClose = vi.fn();
    render(
      <I18nextProvider i18n={i18n}>
        <Modal open title="Test dialog" onClose={onClose}>
          <p>Body</p>
        </Modal>
      </I18nextProvider>
    );
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(onClose).toHaveBeenCalled();
  });

  it('renders nothing when closed', () => {
    const { container } = render(
      <I18nextProvider i18n={i18n}>
        <Modal open={false} title="Test" onClose={() => {}}>
          <p>Body</p>
        </Modal>
      </I18nextProvider>
    );
    expect(container.firstChild).toBeNull();
  });
});
