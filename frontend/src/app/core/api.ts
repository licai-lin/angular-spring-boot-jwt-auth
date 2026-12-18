import { HttpErrorResponse, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { tap } from 'rxjs';
import { apiOrigin } from '../../api-origin';

interface Entry {
  method: string;
  path: string;
  status: number;
  ms: number;
}

@Injectable({ providedIn: 'root' })
export class RequestHistory {
  readonly entries = signal<Entry[]>([]);
}

// Only our own API requests use the configured backend. Never record the request
// body, query parameters, bearer header or token response in the inspector.
export const apiInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith('/api/v1/')) return next(request);
  const history = inject(RequestHistory);
  const start = performance.now();
  const record = (status: number) => {
    const path = request.url.split(/[?#]/)[0];
    const entry = {
      method: request.method,
      path,
      status,
      ms: Math.round(performance.now() - start),
    };
    history.entries.update((rows) => [entry, ...rows].slice(0, 20));
  };
  return next(request.clone({ url: apiOrigin + request.url, timeout: 20000 })).pipe(
    tap({
      next: (response) => {
        if (response instanceof HttpResponse) record(response.status);
      },
      error: (error) => record(error instanceof HttpErrorResponse ? error.status : 0),
    }),
  );
};
