# CircularChain — Design System (Phase 1)

Status: tokens and shared-component styles refactored. Visual redesign of pages follows in Phases 2–3.

## Palette

Primary green (forest) ramps: `--green-50` … `--green-950` (50,100,200,300,400,500,600,700,800,900,950).
Secondary green ramp: `--secondary-50` … `--secondary-900` (same hue family, used for secondary actions).
Brand: `--forest` #14261B, `--primary` #1E3A2B, `--secondary` #3F7655, `--accent` #C87955, `--accent-dark` #A85F3E, `--accent-soft` #F7EAE2.
Surfaces: `--bg` #FAF8F5, `--surface` #FFFFFF, `--surface-2` #F6F3EE.
Borders: `--border` #E7E2D9, `--border-strong` #D5CFC2.
Text: `--text` #26332B, `--text-soft` #45524A, `--muted` #65706A (darkened from #748078 for WCAG AA).
Status: `--success`/`--success-soft`, `--danger`/`--danger-soft`, `--warn`/`--warn-soft`, `--info`/`--info-soft`.

## Spacing scale (4px base)

`--space-1` 4px, `--space-2` 8px, `--space-3` 12px, `--space-4` 16px, `--space-5` 20px, `--space-6` 24px, `--space-8` 32px, `--space-10` 40px, `--space-12` 48px, `--space-16` 64px.

## Radius scale

`--radius-xs` 6px, `--radius-sm` 9px, `--radius` 13px, `--radius-lg` 18px, `--radius-xl` 24px, `--radius-2xl` 32px, `--radius-pill` 999px.

## Border scale

`--border-1` 1px, `--border-2` 2px.

## Shadows

- `--shadow-xs`: 1px blur, subtle.
- `--shadow-sm`: 2px 8px, cards at rest.
- `--shadow-md` (alias `--shadow`): 10px 30px, elevated cards.
- `--shadow-lg`: 30px 60px, modals/hero panels.

## Typography

Font families: `--font-display` (serif: Iowan Old Style / Palatino / Georgia / Noto Serif incl. Tamil), `--font-sans` (system UI + Noto Sans Tamil).

Type scale (clamp-based):
- `.text-display` — clamp(2rem, 1.4rem+2.4vw, 3.2rem), serif, 600.
- `.text-page-title` — clamp(1.75rem, 1.2rem+1.6vw, 2.6rem), serif, 600.
- `h1` — clamp(1.75rem, 1.2rem+1.6vw, 2.6rem).
- `h2` — clamp(1.15rem, 1rem+0.4vw, 1.35rem).
- `h3` — 1.02rem.
- `.text-section` — 1.1rem, 650.
- `.text-card-title` — 0.98rem, 650.
- `.text-body` — 0.94rem, 1.55 line-height.
- `.text-supporting` — 0.86rem.
- `.text-label` — 0.76rem, uppercase, tracked.
- `.text-meta` — 0.76rem, muted.

Line-heights: headings 1.08–1.3, body 1.55. Letter-spacing negative on display headings.

Tamil wrapping: long Tamil strings rely on `max-width: 62ch` on `.page-head p` and `flex-wrap` on rows; verify per page in Phase 5 at 375px.

## Motion tokens

- Durations: `--duration-fast` 120ms, `--duration-base` 200ms, `--duration-slow` 320ms.
- Easings: `--ease-standard` (0.2,0,0,1), `--ease-emphasized` (0.2,0,0,1.2), `--ease-decelerate` (0,0,0.2,1), `--ease-accelerate` (0.4,0,1,1).

## Reduced motion

`@media (prefers-reduced-motion: reduce)` sets animation/transition durations to 0.01ms. All Phase 4 motion components must additionally check `useReducedMotion()` and fall back to static. Collector-critical screens (lot creation, price check, offline queue) use only light CSS micro-interactions and never block input.

## Shared components (restyled, backward compatible)

All props preserved; new props optional with safe defaults.

- **Button** (`.btn` + variants): `.btn-primary`, `.btn-secondary`, `.btn-accent`, `.btn-ghost`, `.btn-danger`; sizes `.btn-sm`, `.btn-lg`, `.btn-block`; `.is-loading` for spinner state. Min height 40px (48px on ≤720px).
- **Card** (`.card`): `.tight`, `.flat`; hover transition on border/shadow.
- **Stat** (`.stat`): `.accent`.
- **PageHead / SectionHead** (`.page-head`, `.section-head`).
- **Badge** (`.badge` + `.badge-{green,grey,amber,red,blue,terracotta}`).
- **Field / inputs** (`.field`, `.input`, `.select`, `.textarea`, `.field-error`, `.field-hint`).
- **Modal / ConfirmDialog** (`.modal-backdrop`, `.modal`, `.modal.wide`, `.modal-head`, `.modal-actions`).
- **EmptyState / LoadingBlock / Spinner / skeleton** (`.empty`, `.loading-block`, `.spinner`, `.skeleton`).
- **Toast** (`.toast`, `.toast.error`, `.toast.warn`).
- **Tile / MaterialOption** (`.tile`, `.material-option`).
- **Table** (`.table-wrap`, `table.data`).
- **List rows** (`.list`, `.list-row`, …).
- **Timeline** (`.timeline`, `.timeline-dot`, …).
- **Price meter** (`.price-meter`, …).

Focus: all interactive elements use `--focus-ring` box-shadow on `:focus-visible`. Touch targets ≥ 48px on mobile.

## Responsive rules

Breakpoints: 1080px (hero/auth collapse), 960px (sidebar becomes fixed drawer, mobile toggle), 720px (input-grid single column, tighter padding, 48px touch targets), 640px (collector bottom nav grid).

Collector mobile: `.mobile-nav` grid of 5, fixed bottom, safe-area-inset. `body.collector .content` bottom padding 96px.

## CSS file organisation

- `tokens.css` — `:root` variables.
- `base.css` — reset, typography, focus, reduced-motion.
- `layout.css` — utilities, shell, sidebar, topbar, content, offline bar, responsive.
- `components.css` — page headers, cards, buttons, forms, badges, tiles, tables, lists, timeline, price meter, empty/loading/modal/toast, public/auth pages, Phase 1 enhancements.
- `global.css` — aggregator importing the four in order (tokens → base → layout → components).

All original class names and selectors preserved; no selectors removed.

## Contrast (WCAG AA) — recorded issues

Computed ratios (normal text requires 4.5:1):

| Pair | Ratio | Status | Proposed alternative |
|---|---|---|---|
| `--muted` #748078 on `--surface` #FFFFFF | 4.12 | FAIL (normal) | Darken `--muted` to #65706A (5.15) — **applied** |
| white on `--accent` #C87955 | 3.32 | FAIL (normal) | Use `--accent-dark` #A85F3E (4.80) for solid accent buttons with white text; or dark text on `--accent-soft` |
| `--muted` on `--surface-2` #F6F3EE | 3.72 | FAIL (normal) | Covered by the muted darkening above (5.30) |
| All other recorded pairs | ≥ 4.5 | PASS | — |

`--muted` was darkened to #65706A in tokens. Accent button contrast will be revisited when buttons are restyled in Phase 2/3 (use accent-dark for filled accent buttons).
