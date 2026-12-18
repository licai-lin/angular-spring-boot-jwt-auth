import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { expect, it } from 'vitest';
import { PasswordPage } from './password-page';

it('reveals each password independently without submitting the form', async () => {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideRouter([{ path: 'change', component: PasswordPage, data: { mode: 'change' } }]),
    ],
  });
  const harness = await RouterTestingHarness.create('/change');
  const form = harness.routeNativeElement!.querySelector('form')!;
  const fields = Array.from(form.querySelectorAll('input'));
  expect(fields).toHaveLength(3);
  for (const field of fields) {
    const button = field.parentElement!.querySelector('button')!;
    expect(button.type).toBe('button');
    field.value = 'example';
    button.click();
    harness.detectChanges();
    for (const input of fields) {
      expect(input.type).toBe(input === field ? 'text' : 'password');
    }
    button.click();
    harness.detectChanges();
    expect(field.type).toBe('password');
    expect(field.value).toBe('example');
  }
});
