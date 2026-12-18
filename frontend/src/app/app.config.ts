import { apiInterceptor } from './core/api';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { routes } from './app.routes';

// main.ts passes appConfig to Angular when the app starts.
// ApplicationConfig is the TypeScript type that describes the allowed settings.
export const appConfig: ApplicationConfig = {
  
  // Providers tell Angular how to set up services and features for the whole app.
  providers: [
    // Send uncaught browser errors and unhandled promise rejections to Angular's ErrorHandler.
    provideBrowserGlobalErrorListeners(),

    // Let components and services request an HttpClient to make HTTP calls, such as fetching API data.
    provideHttpClient(withInterceptors([apiInterceptor])),

    // Use the routes from app.routes.ts to decide which component to show for each URL.
    provideRouter(routes),
  ],
};
