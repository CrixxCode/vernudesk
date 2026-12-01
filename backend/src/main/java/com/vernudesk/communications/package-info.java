/** Incoming email and outgoing notifications. This root package is the module's public API. */
@ApplicationModule(allowedDependencies = { "organizations", "tickets" })
package com.vernudesk.communications;

import org.springframework.modulith.ApplicationModule;
