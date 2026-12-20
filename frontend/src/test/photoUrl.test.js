import { describe, it, expect, afterEach, vi } from 'vitest';
import { photoUrl } from '../utils/format.js';

describe('photoUrl', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it('keeps signed media URLs relative when no API base URL is configured', () => {
    vi.stubEnv('VITE_API_BASE_URL', '');
    expect(photoUrl('/api/media?p=lots/2026/12/a.jpg')).toBe('/api/media?p=lots/2026/12/a.jpg');
    expect(photoUrl('api/media?p=lots/2026/12/a.jpg')).toBe('/api/media?p=lots/2026/12/a.jpg');
  });

  it('resolves signed media URLs against a separate API origin', () => {
    vi.stubEnv('VITE_API_BASE_URL', 'https://api.example.org/');
    expect(photoUrl('/api/media?p=lots/2026/12/a.jpg')).toBe(
      'https://api.example.org/api/media?p=lots/2026/12/a.jpg'
    );
  });

  it('leaves absolute and empty values untouched', () => {
    vi.stubEnv('VITE_API_BASE_URL', 'https://api.example.org');
    expect(photoUrl('https://cdn.example.org/a.jpg')).toBe('https://cdn.example.org/a.jpg');
    expect(photoUrl(null)).toBeNull();
    expect(photoUrl('')).toBeNull();
  });
});
