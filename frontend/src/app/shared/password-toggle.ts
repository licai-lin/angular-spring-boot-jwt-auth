import { Component, input, signal } from '@angular/core';

@Component({
  selector: 'button[appPasswordToggle]',
  host: {
    type: 'button',
    class: 'absolute inset-y-0 right-0 px-4 text-muted hover:text-forest',
    '[attr.aria-label]': "(visible() ? 'Hide ' : 'Show ') + appPasswordToggle()",
    '(click)': 'visible.set(!visible())',
  },
  template: `
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path d="M2 12Q12 -4 22 12Q12 28 2 12Z" />
      <circle cx="12" cy="12" r="3" />
      @if (visible()) {
        <path d="M3 3 21 21" />
      }
    </svg>
  `,
})
export class PasswordToggle {
  readonly appPasswordToggle = input.required<string>();
  readonly visible = signal(false);
}
