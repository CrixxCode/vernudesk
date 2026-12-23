import { bootstrapApplication } from '@angular/platform-browser';

import { App } from './app';
import { appConfig } from './app.config';

/** Imported by `main.ts` only once the interface language is ready. */
export function bootstrap() {
  return bootstrapApplication(App, appConfig);
}
