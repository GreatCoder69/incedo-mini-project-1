import { bootstrapApplication } from '@angular/platform-browser';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { AppComponent } from './app/app';
import { routes } from './app/routes';
import { sessionInterceptor } from './app/core';

bootstrapApplication(AppComponent, {
  providers: [provideHttpClient(withInterceptors([sessionInterceptor])), provideRouter(routes)]
}).catch(error => console.error('Application could not start', error));
