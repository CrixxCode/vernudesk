/// <reference types="@angular/localize" />

// Date and number formats for Spanish (es-CO, ADR-0012); English ones are built in.
import '@angular/common/locales/global/es-CO';

import { startLanguage } from './app/i18n/language';

// Translations load before the application is imported: `$localize` translates each message the
// first time it runs, including constants evaluated when a module loads (VD-049).
startLanguage()
  .then(() => import('./app/bootstrap'))
  .then(({ bootstrap }) => bootstrap())
  .catch((err) => console.error(err));
