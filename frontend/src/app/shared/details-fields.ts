import { Component, input } from '@angular/core';
import { Details } from '../core/account';

@Component({
  selector: 'app-details',
  template: `
    <label for="name">Display name <span class="font-normal text-muted">(optional)</span></label>
    <input
      id="name"
      name="displayName"
      autocomplete="nickname"
      placeholder="Your name"
      maxlength="100"
      [value]="details()?.displayName ?? ''"
    />
    @if (details(); as profile) {
      <label for="zone">Time zone</label>
      <input
        id="zone"
        name="timezone"
        list="zones"
        required
        maxlength="100"
        [value]="profile.timezone"
      />
      <datalist id="zones">
        @for (zone of zones; track zone) {
          <option [value]="zone"></option>
        }
      </datalist>
    }
  `,
})

export class DetailsFields {
  details = input<Details>();
  zones = ['UTC', ...(Intl.supportedValuesOf?.('timeZone') ?? [])];
}

export function readDetails(data: FormData): Details {
  return {
    displayName: String(data.get('displayName')).trim() || null,
    timezone: String(data.get('timezone')).trim(),
  };
}
