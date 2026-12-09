# ADR-0002 — Inicialización de las aplicaciones

- **Fecha:** 2026-12-01
- **Estado:** Aceptado para la base de desarrollo
- **Historias:** VD-S0-01, VD-S0-02, VD-S0-03 (estructura) y adelanto limitado de VD-S1-09 por petición expresa del responsable

## Contexto

El repositorio solo contenía planificación. El responsable pidió inicializar backend y frontend para comenzar el desarrollo cuanto antes. El plan original situaba la creación de Angular en Sprint 1; esta instrucción actual autoriza adelantar únicamente el esqueleto de la aplicación.

## Decisión

- Un backend Maven/Spring Boot 4.2.0, compilado para Java 21 (desde el 2026-12-09, Java 25: véase VD-034), con Spring Modulith 2.2.0 y seis paquetes de módulos sin lógica de negocio. Cada paquete raíz es su API pública; sus paquetes `internal` son privados. Se declaran las dependencias permitidas según el grafo de diseño, sin crear interfaces o implementaciones ficticias antes de los casos de uso.
- Una sola aplicación Angular 22.3.0 con TypeScript, Router y pruebas generadas por Angular CLI. Node.js 24.20.0 cumple la [matriz oficial de Angular](https://angular.dev/reference/versions).
- El backend expone solo la salud de Actuator. Las funciones de identidad, tickets, RAG y comunicación se añadirán por historias posteriores.
- No se configura todavía el acceso entre navegador y API: la estrategia de autenticación sigue pendiente.

Spring Boot 4.2.0 y Spring Modulith 2.2.0 figuran como versiones estables en sus [documentaciones oficiales](https://docs.spring.io/spring-boot/) y [proyecto Spring Modulith](https://spring.io/projects/spring-modulith/). La compatibilidad práctica queda respaldada solo por las pruebas que se registran en `CURRENT_SPRINT.md`.

[Spring AI 2.1.0](https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/) declara que se construye sobre Spring Boot 4.2. Esta compatibilidad se verificó en documentación oficial; Spring AI todavía no está integrado ni probado en el proyecto.

## Consecuencias

La estructura permite empezar implementaciones pequeñas sobre ambos proyectos. El adelanto de Angular no completa VD-S1-09: faltan login, selección de organización y aceptación de invitación. PostgreSQL, Flyway y Testcontainers se completaron después de esta decisión; el resultado y la verificación desde un clon limpio constan en [`SPRINT_0_CIERRE.md`](../SPRINT_0_CIERRE.md).
