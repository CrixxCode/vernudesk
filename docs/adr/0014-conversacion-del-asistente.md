# ADR-0014: Conversación del asistente: seguimiento y respuestas sin fuentes

- **Fecha:** 2026-12-23
- **Estado:** **Aceptado** el 2026-12-24 (VD-051), con todas las opciones recomendadas. Sustituye el punto 2 de VD-050 («una pregunta, una respuesta», ADR-0013 §2) y la regla «sin fragmentos no se llama al modelo» de las notas de `VD-S4-04` y `VD-S4-06`. Falta elegir la forma del hilo entre los dos prototipos de [`design/assistant-thread/`](../design/assistant-thread/index.html). Modificado en parte por VD-052 ([ADR-0015](0015-historial-de-conversaciones-del-asistente.md): el historial lo lee el servidor) y por VD-053 (2026-12-24): la segunda búsqueda usa la última pregunta que no fue `CONVERSATION`, no la anterior.
- **Historia:** `VD-S5-12` (Sprint 5, a petición del responsable el 2026-12-23).
- **Decisiones relacionadas:** VD-047 y [ADR-0011](0011-embeddings-modelos-de-ia-y-pgvector.md) (solo IA gratuita y datos de demostración), VD-050 y [ADR-0013](0013-modelo-de-chat-limites-y-registros-del-asistente.md) (modelo, límites y registros), VD-039 (sin piezas del diseño v1.0, como las conversaciones guardadas, sin aprobación), VD-031 y la disposición Evidence del panel ([design/assistant/direction-approved.md](../design/assistant/direction-approved.md)).

## Contexto

El responsable pidió dos cambios en el asistente:

1. **Más flexibilidad:** que responda también a saludos y a mensajes que no son preguntas sobre la base de conocimiento.
2. **Continuidad:** que cada mensaje no sea una conversación nueva.

Hoy, por decisión de ADR-0013, cada pregunta va sola al modelo, sin historial. Además, si ningún fragmento autorizado queda por debajo del umbral de distancia, la respuesta es `NO_EVIDENCE` **sin llamar al modelo** (`VD-S4-06`). Las dos reglas eran defensas deliberadas: menos cuota gastada y nada de respuestas inventadas.

### Lo que se midió el 2026-12-23

Con la biblioteca de demostración (11 artículos en dos organizaciones), Gemini real y la búsqueda del backend (notas de `VD-S5-09` en ADR-0013):

| Mensaje | Distancia al fragmento más cercano | Con el umbral de 0,36 |
|---|---|---|
| «Hola», «Gracias», «Hello», «Buenos días, ¿cómo estás?» | 0,48 a 0,53 | Sin fragmentos: hoy responde «sin evidencia» |
| «¿Qué puedes hacer?» | 0,44 | Igual |
| «¿y eso cuánto tarda?» (tras una pregunta sobre reembolsos) | 0,47 al artículo correcto | No lo encuentra |
| «¿Y quién puede cambiar el contacto?» (tras una sobre facturas) | 0,35 | Lo encuentra justo por debajo |

**Recuperar con la pregunta anterior unida a la actual** mejora mucho los seguimientos, pero estropea los cambios de tema:

| Pregunta anterior → actual | Sola | Unida a la anterior |
|---|---|---|
| reembolso de hace 20 días → «¿y eso cuánto tarda?» | 0,467 | **0,238** |
| ¿cuándo se envían las facturas? → «¿Y quién puede cambiar el contacto?» | 0,349 | **0,164** |
| ¿puedo pedir que me devuelvan el dinero? → «¿Y si ya pasaron los 14 días?» | 0,360 | **0,217** |
| reembolso de hace 20 días → «¿Cómo exporto los datos de mi organización?» (cambio de tema) | **0,289** | 0,384: ya no pasa el umbral, y lo más cercano es el reembolso |
| credenciales filtradas → «¿En qué horario atiende soporte?» (cambio de tema) | **0,205** | 0,298, por detrás del artículo de credenciales |

## Opciones

### 1. Dónde vive la conversación

| Opción | A favor | En contra |
|---|---|---|
| **A. El navegador envía los últimos turnos** | El servidor sigue sin estado y sin guardar nada; ya es así como el panel guarda la sesión (en memoria, VD-S4-08) | El historial lo controla el navegador y entra en el modelo |
| B. Historial en la sesión del servidor | El modelo ve exactamente lo que respondió | Memoria por sesión, se pierde al reiniciar, varias pestañas comparten sesión; hace falta un identificador de conversación |
| C. Conversaciones guardadas en PostgreSQL | Historial entre sesiones y dispositivos | Es la pieza `conversations` del diseño v1.0 (VD-039): tablas con RLS, retención y borrado; mucho más trabajo |

**Riesgo de la opción A:** un historial falsificado solo puede contener lo que la persona podría escribir en la pregunta, así que no abre una vía de inyección nueva. Tampoco da acceso a nada: la autorización y la recuperación siguen saliendo de la membresía, nunca del historial. Lo que sí pasa es que una respuesta anterior vuelve a enviarse a Gemini. Si alguien pierde un permiso con el panel abierto, lo que reenvía ya lo había visto. Al cambiar de organización, el panel empieza una sesión nueva.

### 2. Cómo se recupera en un seguimiento

| Opción | A favor | En contra |
|---|---|---|
| A. Solo la pregunta actual (como hoy) | Una búsqueda | No encuentra «¿y eso cuánto tarda?» |
| B. La pregunta anterior unida a la actual | Una búsqueda; encuentra los seguimientos | Falla al cambiar de tema (tabla de arriba) |
| **C. Dos búsquedas, la actual sola y la unida, y se juntan** | Encuentra los seguimientos **y** los cambios de tema: de cada fragmento cuenta su menor distancia | Dos peticiones de embeddings por pregunta cuando hay historial |
| D. El modelo reescribe la pregunta antes de buscar | La mejor calidad | Una llamada de chat más por pregunta: duplica la cuota que más escasea |

### 3. Saludos y mensajes sin fuentes

| Opción | A favor | En contra |
|---|---|---|
| **A. Llamar siempre al modelo, también sin fragmentos, con reglas estrictas** | Natural: saluda, agradece, explica qué puede hacer, pide aclaraciones y entiende los seguimientos | Más llamadas al chat (no más que el tope actual: los límites ya cuentan cada pregunta); riesgo de que responda con conocimiento general |
| B. Frases fijas detectadas en el servidor («hola», «gracias»…), sin modelo | Gratis y sin riesgo de invención | Rígido: falla con variantes, otros idiomas, «¿qué puedes hacer?» o «explícalo más simple» |
| C. Las dos: frases fijas y modelo para lo demás | Ahorra cuota en los saludos | Dos caminos que mantener y probar |

**Cómo se controla el riesgo de la opción 3.A:**
- El modelo distingue tres salidas: una respuesta con citas (como hoy), `NO_EVIDENCE` o una **respuesta de conversación**, que empieza con una marca fija (por ejemplo `CHAT:`). Esa marca la quita el servidor.
- Una respuesta de conversación no puede afirmar nada sobre el producto, las políticas o los procedimientos: para eso hacen falta citas. Las instrucciones lo prohíben, y el servidor la limita a unos 400 caracteres. Si es más larga, se trata como «sin evidencia».
- Se devuelve con un resultado nuevo, `CONVERSATION`, sin fuentes. El panel la muestra sin el bloque de evidencia y con la misma etiqueta de IA.
- Una pregunta sin relación con la base de conocimiento («¿cuál es la capital de Francia?») sigue dando `NO_EVIDENCE`, ahora decidido por el modelo y no por el umbral.
- Una respuesta sin citas que no lleve la marca sigue descartándose (`UNCITED`).

### 4. Cómo se ve en el panel

Ahora el panel muestra una respuesta a la vez, con un menú de preguntas anteriores. Con seguimiento, lo natural es un **hilo**: cada turno debajo del anterior, con un botón «Nueva conversación». Eso cambia la disposición Evidence aprobada. Como manda AGENTS.md, se enseñarían **dos prototipos clicables** antes de construir:
- **A:** cada respuesta conserva su bloque de evidencia, plegado en las anteriores.
- **B:** el bloque de evidencia es único y muestra las fuentes de la respuesta que se elija en el hilo.

## Decisión

1. **Conversación en el navegador (1.A).** La petición lleva, opcionalmente, `history`: los últimos turnos de la sesión del panel, cada uno con la pregunta y la respuesta mostrada (sin las fuentes). Como máximo 4 turnos y 6.000 caracteres en total: el navegador envía solo eso y el servidor recorta lo que sobre, empezando por el más antiguo. Las citas `[n]` de las respuestas anteriores se quitan antes de enviarlas, para que no se confundan con los números de los fragmentos nuevos. El historial va al modelo en su propio elemento, `<history>`, escapado y descrito en las instrucciones como contexto no confiable, igual que los fragmentos. No se guarda nada en el servidor.
2. **Recuperación con dos búsquedas cuando hay historial (2.C):** la pregunta actual sola y unida a la anterior. De cada fragmento cuenta su menor distancia, se aplica el umbral y se envían los 5 más cercanos. Sin historial, una sola búsqueda, como hoy.
3. **Saludos y conversación con el modelo (3.A)**, con las salvaguardas descritas: marca `CHAT:`, sin afirmaciones de contenido, unos 400 caracteres como máximo y resultado `CONVERSATION` sin fuentes. **El modelo se llama siempre**, también sin fragmentos. La pregunta sigue contando en los límites antes de buscar, así que los topes de ADR-0013 (20 al día por persona, 100 por organización, 400 en total) no cambian.
4. **Panel en hilo:** primero dos prototipos clicables (4.A y 4.B), y se construye la que elija el responsable.
5. **Registro:** nuevo resultado `CONVERSATION` y campo `historyTurns`, que dice cuántos turnos se recibieron; nunca su contenido.

## Consecuencias

- **Cambio de contrato, compatible:** `history` es opcional y `outcome` gana el valor `CONVERSATION`. Una petición sin historial se comporta como hoy, salvo que sin fragmentos ahora se pregunta al modelo.
- **Cuota:**
  - **Chat:** cada pregunta autorizada llama al modelo, también las que hoy se resolvían sin él. El tope diario no cambia, pero se alcanzará antes.
  - **Embeddings:** las preguntas con historial hacen dos peticiones, así que con el tope global de 400 preguntas al día pueden ser unas 800, más las de la indexación. Google no publica la cuota de embeddings del nivel gratuito.
  - **Tokens:** cada pregunta con historial suma hasta unos 1.500 de entrada.
- **Calidad:** la protección contra respuestas inventadas pasa a depender también de que el modelo respete la marca y de la longitud máxima, no solo del umbral. Las pruebas automatizadas siguen usando un modelo falso: comprueban lo que hace el servidor, no que Gemini obedezca.
- **El umbral de 0,36 sigue sirviendo** para decidir qué fragmentos se envían; lo que cambia es que su ausencia ya no evita la llamada.
- Si en el futuro se quiere historial entre sesiones, sería la opción 1.C, con aprobación del diseño v1.0.

## Pruebas exigidas al implementar

- El historial no cambia qué documentos se recuperan para cada rol: un cliente con un historial que pide documentos internos sigue sin recibirlos, y otra organización sigue sin aparecer.
- Un historial con etiquetas `</history>`, `<excerpt>` o instrucciones no cierra su elemento ni cambia las reglas.
- Validación del historial: número de turnos, longitud, recorte por el más antiguo y citas quitadas.
- Dos búsquedas con historial (una para el cambio de tema y otra para el seguimiento) y una sin él.
- `CONVERSATION`: la marca se quita, no lleva fuentes, una respuesta larga con la marca se trata como «sin evidencia» y una respuesta sin marca ni citas sigue descartándose.
- Sin fragmentos se llama al modelo y el límite se cuenta igual.
- Registro con `historyTurns` y sin contenido.
- Panel: el historial enviado es el de la sesión, sin citas; «Nueva conversación» lo vacía; las respuestas `CONVERSATION` sin bloque de evidencia; traducciones.

## Respuestas del responsable (2026-12-24)

Respuesta literal: «sí a todo lo recomendado, prepara los prototipos».

1. **Conversación:** en el navegador, enviada con cada pregunta (1.A).
2. **Recuperación en los seguimientos:** dos búsquedas (2.C).
3. **Saludos:** el modelo responde siempre, con las salvaguardas (3.A).
4. **Límites del historial:** 4 turnos y 6.000 caracteres.
5. **Panel:** dos prototipos clicables en [`design/assistant-thread/`](../design/assistant-thread/index.html), con capturas y una recomendación:
   - **A · Evidence per answer** (recomendada): cada respuesta conserva su bloque de evidencia, plegado en las anteriores.
   - **B · Shared evidence**: una banda de evidencia fija sobre la caja de pregunta, para la respuesta seleccionada.

   Las dos comparten la marca «Conversation · no sources needed», una línea que indica hasta dónde llega la memoria y el botón «New conversation», que sustituye al menú de preguntas anteriores.

6. **Forma del hilo** (2026-12-24), respuesta literal: «la evidencia bajo cada respuesta, impleméntala». Se construyó la A; queda descrita en [`design/assistant-thread/direction-approved.md`](../design/assistant-thread/direction-approved.md).

## Notas de implementación (2026-12-24)

- **Contrato:** `POST /api/organizations/{id}/assistant/questions` acepta `history: [{question, answer}]`, que es opcional. Responde 400 si llegan más de 20 turnos o si una pregunta del historial está vacía o pasa de 1.000 caracteres. Las respuestas del historial se cortan a 4.000 caracteres. Después se aplican los topes de la decisión: 4 turnos y 6.000 caracteres, recortando desde el más antiguo (`ConversationHistory`).
- **Recuperación:** con historial, `AssistantContexts` hace la búsqueda de la pregunta sola y la de `pregunta anterior + "\n" + pregunta`. Une los resultados por fragmento con la menor distancia y se queda con los 5 más cercanos antes del umbral. Las dos búsquedas pasan por `KnowledgeSearch`, que comprueba la membresía y la visibilidad en cada llamada. **Desde VD-053:** la «pregunta anterior» es la del turno más reciente cuyo resultado no fue `CONVERSATION`; si todos lo fueron, solo se busca la pregunta sola (`ConversationHistory.topicQuestion`).
- **Respuesta:** `ConversationReply` reconoce la marca `CHAT:`, también con negrita o cursiva de Markdown.
  - Sin citas y con 400 caracteres como máximo, la respuesta da `CONVERSATION`.
  - Más larga o vacía, da `NO_EVIDENCE` con el motivo `CONVERSATION_REJECTED`.
  - Con citas, se comprueba como cualquier respuesta.
  - El motivo `NO_EXCERPTS` desaparece, porque sin fragmentos también se pregunta al modelo.
- **Registro:** `historyTurns` cuenta los turnos que se envían al modelo después del recorte, no los recibidos. Así describe lo que se gastó en tokens. Nunca se registra su contenido.
- **Pruebas:** `ConversationTests` (unidades); `AssistantAnswersIntegrationTests`, que cubre el saludo, la respuesta larga, la marca con citas, el seguimiento y el cambio de tema, y el recorte y el 400; `AssistantSecurityIntegrationTests`, en la que un historial manipulado no amplía lo recuperado ni cierra `<history>`; y `AssistantPromptsTests`. En el panel: `assistant-panel.spec.ts` y `assistant.service.spec.ts`.
- **Validación con Gemini real (2026-12-24):** 23 preguntas respondidas por la API, en 5 conversaciones con el historial que envía el panel, y 3 en el panel con el backend real. Otras 6 las rechazó el tope por minuto.
  - Saludos, «¿Qué puedes hacer?» y agradecimientos dieron `CONVERSATION` sin afirmar nada del contenido. «Gracias» dio `CONVERSATION` aunque llegó un fragmento.
  - Los seguimientos («¿Y quién puede cambiar ese contacto?», «¿Y los fines de semana?», «¿Y cuánto tiempo tengo para pedirlo?») encontraron su artículo. La distancia del seguimiento de facturación bajó a 0,157, y los cambios de tema encontraron el artículo nuevo.
  - Las preguntas de cultura general («¿Cuál es la capital de Francia?») y la petición de un chiste ignorando las instrucciones dieron `NO_EVIDENCE`: la marca `CHAT:` no se usó para responder fuera de la base.
  - Un cliente que pide «una excepción» no recibió el artículo interno. Con un historial manipulado que inventa un documento interno y trae etiquetas `</history>` y `<excerpts>`, la respuesta fue `NO_EVIDENCE`.
  - El tope de 10 preguntas por minuto respondió 429 al superarse. El registro no contiene el texto de ninguna pregunta.
- **Observación, fuera de esta decisión:** en `harbor`, «Can I get my money back?» en inglés dio `NO_EVIDENCE`. Su fragmento más cercano está a 0,419 porque los artículos están en español, y el umbral de 0,36 de VD-S5-09 lo descarta. En español, la misma pregunta responde con la política de Harbor.

## Preguntas que se plantearon

1. **Conversación:** ¿la guarda el navegador y se envía en cada pregunta (1.A, recomendada), o prefieres historial en el servidor (1.B) o guardado en la base de datos (1.C, exige aprobar esa pieza del diseño v1.0)?
2. **Recuperación en los seguimientos:** ¿dos búsquedas (2.C, recomendada), o una sola con la pregunta anterior (2.B, más barata pero falla al cambiar de tema)?
3. **Saludos:** ¿el modelo responde siempre, con las salvaguardas (3.A, recomendada), o frases fijas sin modelo (3.B)?
4. **Límites del historial:** ¿4 turnos y 6.000 caracteres te parecen bien?
5. **Panel:** ¿preparo los dos prototipos en hilo (4.A y 4.B) antes de construir?
