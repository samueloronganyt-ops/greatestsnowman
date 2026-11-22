# Festive UI components

`theme.css` defines the palette, type, spacing, radius, shadow, and layer tokens. Import it after the existing game stylesheet; Fredoka and Nunito are bundled locally from `@fontsource`.

Use `ui-panel ui-plank` for a flat wood panel, `ui-sign` for the snow-capped sign, and `ui-parchment` for readable content. Add `ui-primary`, `ui-secondary`, `ui-wood`, or `ui-danger` to `ui-button`; use `ui-disabled` and the native `disabled` attribute for unavailable actions. `ui-tabs` uses `.is-active` plus `aria-selected`. `ui-icon-button` takes the inline sprite pattern `<svg><use href="#ui-sound"/></svg>`.

Parchment fields use `.ui-field` or can sit in `.ui-parchment`; add `.has-error` to an input and place `.ui-error` beneath it. `ui-scroll`, `ui-badge`, `ui-progress`, `ui-toast`, `ui-tooltip`, `ui-toggle`, `ui-slider`, and `ui-check` cover the remaining common states. Keep touch targets at least 48px and provide the matching accessible label/state.

During a Vite development run, open `/#styleguide` to view the desktop samples and the fixed 360×640 mobile preview. Only the title, login, and main-menu surfaces use the new system in Phase 6A; lobby, pause, and match styling is left for Phase 6B.
