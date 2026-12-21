/**
 * Private binary objects, such as ticket attachments (ADR-0009, VD-043). This root package is the
 * module's public API. It depends on no other module and keeps no tables: the modules that own the
 * files keep their metadata and authorize every access.
 */
@ApplicationModule(allowedDependencies = {})
package com.vernudesk.storage;

import org.springframework.modulith.ApplicationModule;
