# ADR-0001 — Adoptar Angular como frontend de VernuDesk

- **Fecha:** 2026-11-30
- **Estado:** Aceptado
- **Decisión relacionada:** VD-014 en [`VERNUDESK_DECISIONES_TECNICAS.md`](../VERNUDESK_DECISIONES_TECNICAS.md)
- **Sustituye:** propuesta previa de React + TypeScript como frontend
- **Alcance:** interfaz web del MVP; **no** modifica la arquitectura del backend

## Contexto

VernuDesk es un SaaS B2B de soporte, con portal para clientes y panel para agentes y administradores. Durante la planificación inicial se propuso React + TypeScript. El responsable del proyecto ha decidido cambiarlo a **Angular** antes de comenzar el desarrollo documentado. El objetivo principal continúa siendo el aprendizaje y portafolio.

## Decisión

Se adoptará **Angular + TypeScript** para implementar **una sola aplicación frontend**, que consumirá la API HTTP/REST del backend Java/Spring Boot. React deja de ser el framework planificado para el MVP.

El backend conserva una **única aplicación Spring Boot basada en monolito modular**, seis módulos de dominio y PostgreSQL + pgvector. No se modifica el alcance funcional, la seguridad multiempresa, el modelo de identidad ni el plan de procesamiento RAG.

## Alternativas consideradas

- **React + TypeScript:** propuesta anterior, reemplazada por preferencia explícita del responsable.
- **Angular + TypeScript:** elección actual, con ecosistema integrado para rutas, formularios y consumo HTTP.
- No se reconsideran NestJS, Vue ni otros frameworks en esta decisión.

## Consecuencias positivas

- Oportunidad de aprender Angular en un proyecto real con roles, rutas y formularios.
- Un stack TypeScript en la interfaz, independiente de los módulos del backend.
- La decisión se puede documentar y comprobar en las historias de frontend sin ampliar el MVP.

## Costes y riesgos

- Curva de aprendizaje de Angular y herramientas asociadas.
- Elegir precipitadamente bibliotecas de UI o gestión de estado podría introducir sobreingeniería.
- De existir frontend React en un repositorio real, será necesario inspeccionar y planificar una migración; **este ADR no supone que ya se haya realizado**.

## Recomendaciones de implementación (no confirmadas como requisitos rígidos)

- Aplicación Angular única; organización por funcionalidades.
- Componentes *standalone*, Angular Router, `HttpClient`, formularios reactivos y TypeScript estricto.
- Mantener simples los servicios de estado; evitar librerías de estado global salvo necesidad.
- Coordinar autenticación web con la decisión todavía pendiente sobre sesiones/cookies/CSRF y topología de despliegue.
- Los *guards* y controles de UI no sustituyen las verificaciones de organización, rol y recurso en el backend.

## Plan de adopción

1. Registrar Angular en contexto, decisiones, sprints, instrucciones del agente y sprint vigente.
2. **Sprint 0:** mantener el alcance backend; no crear frontend por obligación.
3. **Sprint 1 / VD-S1-07:** comprobar versiones compatibles de Angular y Node, generar el proyecto y construir login/selector de organización/invitación mínimos.
4. **Sprints 2–5:** incorporar pantallas por historias ya aprobadas, con pruebas y build reales.
5. **Sprint 6:** verificar navegación, integración HTTP, manejo de errores y controles de seguridad de extremo a extremo.

## Validación

- Revisar que no queden referencias a React como tecnología **vigente** en los documentos.
- Al implementar el frontend, ejecutar compilación y pruebas configuradas y documentar resultados.
- No declarar la adopción implementada hasta confirmar la existencia y verificación del código Angular en el repositorio real.
