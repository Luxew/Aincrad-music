# Aincrad Smart Mix · especificación de v0.2

Resumen del documento del propietario «Aincrad Music Smart Mix · Documentación funcional, técnica y plan de migración», versión 2.0, del 17 de diciembre de 2026. El documento no está en el repositorio.

- La decisión está anotada en [AGENTS.md](../AGENTS.md) desde el 18 de diciembre.
- Las fases y su estado están en [ROADMAP.md › v0.2](ROADMAP.md#v02-smart-mix).
- Si este resumen choca con el documento, manda el documento. Si choca con una decisión posterior del propietario anotada en AGENTS.md, manda la decisión.
- La versión 2.0 sustituye a la especificación anterior, que proponía quitar Last.fm del todo.

## Idea

Aincrad Music es de uso personal. Las mezclas y radios las decide un motor propio, Aincrad Smart Mix, que corre en el móvil. Last.fm solo recibe las escuchas. Las estadísticas se calculan con el historial local.

Las fuentes externas aportan metadatos y candidatos, pero la decisión es siempre de Aincrad. Si un proveedor cae, cambia su API o se restringe:

- la música sigue sonando;
- las mezclas locales se siguen generando.

Ningún paso del núcleo necesita un servidor propio, un Worker de Stash ni una IA de pago.

## Alcance

### Lo que se queda de Last.fm

| Método | Para qué |
|---|---|
| `auth.getToken`, `auth.getSession` | Conectar la cuenta del usuario. |
| `track.updateNowPlaying` | Decir qué suena ahora. |
| `track.scrobble` | Registrar una escucha que cumple las condiciones. |

Desde el 1 de diciembre de 2026, según el equipo de Last.fm ([R1](#referencias)):

- **Claves existentes:** siguen usando esos cuatro métodos gratis.
- **Claves nuevas o cualquier otro método:** exigen cuenta Pro.
- **Clave creada con Pro:** sirve para scrobbling aunque la suscripción termine.

### Lo que deja de depender de Last.fm

- Artistas y canciones similares.
- Biografías y metadatos (`artist.getInfo` y demás lecturas).
- Recomendaciones por género o popularidad.
- Radios y mezclas que salían de Last.fm o de Stash.
- El recap y las estadísticas leídos de Last.fm: el historial, los tops y lo demás.

### Fuera de alcance

Las funciones sociales de Stash no vuelven:

- Listen Together, Sessions y Community;
- salas compartidas, mezclas seguidas y enlaces sociales;
- el enlace web con `play.stashfm.app` y el alias `/link`;
- la cinta de donantes y Support Stash.

## Last.fm: solo de salida

- **Nunca se lee de Last.fm** para decidir qué suena, completar metadatos o calcular estadísticas.
- **La clave.**
  - La clave API identifica la app.
  - El API Secret firma los métodos autenticados y es una credencial sensible.
  - La sesión del usuario también se protege.
- **Clave de Stash.** Una clave o un secreto de Stash no pasa a ser de Aincrad porque aparezca en el código o en una rama. Reutilizarla fuera de lo autorizado exige permiso expreso de su autor.
  - Nunca se copian el secreto, las sesiones ni las URL de proxy a un repositorio público, a un APK compartido ni a la CI.
- **Clave nueva.** No se crea una esperando que sea gratis: hoy exige Pro.
- **Proxy.** No se usa el de Stash para el scrobbling propio.
- **Registros.** Nada de lo siguiente aparece en logs, informes de fallo ni telemetría:
  - el secreto;
  - la sesión;
  - los tokens;
  - las firmas;
  - los datos privados.
- **Cada escucha llega una sola vez.**
  - Una cola local guarda lo pendiente sin red.
  - Los reintentos esperan cada vez más (*backoff*).
  - Se controlan los duplicados.
- **Secretos dentro del APK.** Se pueden extraer de la app. Con uso estrictamente personal el riesgo es menor, pero no desaparece. Si el APK se reparte, hay que revisarlo.
- **Historial antiguo.** No se puede traer con la API gratuita. Solo entra si el usuario tiene datos locales o una exportación propia compatible.

## Historial local

El historial del móvil es la única fuente para:

- las estadísticas;
- el recap;
- la personalización.

El evento lo genera el motor de reproducción de Aincrad, no una respuesta de Last.fm.

### Campos mínimos

| Campo | Contenido |
|---|---|
| `track_id` / `recording_mbid` | Id interno y, si se conoce, el MBID de la grabación. |
| `artist_id` / `artist_mbid` | Artista y su MBID cuando se resuelve. |
| `album_id` / `release_mbid` | Álbum o lanzamiento, si existe. |
| `track_title`, `artist_name`, `album_title` | El texto tal como se mostró al sonar. |
| `started_at` / `played_at` | Fecha y hora, normalizadas entre local y UTC. |
| `duration_ms` / `listened_ms` | Duración total y tiempo escuchado de verdad. |
| `completion_ratio` | Parte escuchada, calculada siempre igual. |
| `event_type` | `started`, `progress`, `completed`, `skipped`, `liked` o `disliked`. |
| `source` | Archivo local, proveedor, URL o biblioteca de origen. |
| `scrobble_status` | Pendiente, enviado, rechazado o no elegible. |

### Estadísticas

- Top de artistas, canciones, álbumes y géneros, por periodo y de siempre.
- Tiempo escuchado por día, semana, mes y año.
- Rachas y horarios, solo si el usuario los activa.
- Lo más repetido, lo más saltado, los favoritos y lo redescubierto.
- La evolución de los gustos por artista, género y estado de ánimo. El estado de ánimo se infiere con prudencia.
- Recap semanal, mensual y anual.

### Integridad

- Cada evento se guarda una vez, con un id estable.
- Las escuchas reales y los reintentos de scrobble van separados.
- Si se borra historial, las estadísticas y las mezclas se recalculan con lo que queda.
- El historial completo nunca se envía a un proveedor de metadatos.
- Queda escrito qué evento cuenta para cada métrica y qué condición dispara el scrobble.

## Fuentes de apoyo

Ninguna fuente es el único motor de decisión. Aincrad guarda los datos normalizados y su procedencia.

| Fuente | Aporta | Límites |
|---|---|---|
| MusicBrainz | Artistas, lanzamientos, grabaciones, MBID, relaciones y etiquetas. | Gratis para uso no comercial y sin clave. User-Agent que identifique la app. Como máximo una petición por segundo ([R2, R3](#referencias)). |
| Cover Art Archive | Portadas por MBID de release o de release-group. | No todo lanzamiento tiene portada. Las imágenes siguen siendo de sus titulares. Hay que manejar 404, 429 y 503 ([R4, R5](#referencias)). |
| ListenBrainz | Candidatos por filtrado colaborativo, popularidad y descubrimiento. | Su endpoint de recomendaciones es experimental y puede no devolver nada. Es opcional y siempre tiene un plan B local ([R6](#referencias)). |
| Wikidata | Datos estructurados e identificadores del artista. | Licencia CC0. Consultas acotadas, nunca SPARQL como búsqueda difusa de texto ([R7](#referencias)). |
| Wikipedia | Biografía y contexto. | Licencia y atribución de cada contenido. Se guardan URL, idioma y fecha ([R8](#referencias)). |
| Wikimedia Commons | Fotos de artistas. | Licencia distinta por archivo. Se comprueban autor, licencia y atribución antes de mostrarla ([R9](#referencias)). |

### Orden de resolución

1. **Identidad.** Primero se confirma el MBID. Un homónimo nunca se asocia solo por el nombre.
2. **Metadatos y relaciones.** Se piden a MusicBrainz y se guarda el origen de cada dato.
3. **Portada.** Se pide a Cover Art Archive con el MBID del release. Si no hay, se queda la que había. Nunca se muestra una imagen cualquiera como si fuera la oficial.
4. **Biografía y datos estructurados.** Se piden a Wikipedia y Wikidata, guardando idioma, URL, fecha y atribución.
5. **Candidatos de ListenBrainz.** Solo si hay perfil y datos. Si no los hay, Smart Mix no se bloquea.

Cada dato enriquecido lleva fuente, id de la entidad, fecha y nivel de confianza. Si dos fuentes discrepan, el orden de preferencia es:

1. el MBID que coincide;
2. lo que el usuario confirmó a mano.

Además, el usuario puede corregir el dato a mano.

## Las mezclas

| Mezcla | Parte de | Qué hace |
|---|---|---|
| Artist Radio | Un artista | Mezcla sus canciones con las de artistas relacionados, primero lo que hay en la biblioteca. |
| Track Radio | Una canción | Busca grabaciones compatibles por artista, etiquetas, relaciones o rasgos. |
| Genre Mix | Uno o varios géneros | Equilibra esos géneros y sus subgéneros cercanos. |
| Discover Mix | Perfil y escucha reciente | Canciones poco escuchadas por el usuario que encajan con sus gustos. |
| Weekly Mix | La semana | Resume los hábitos recientes y varía para no repetir. |
| My Taste | Favoritos e historial largo | Los gustos estables del usuario. |

### Puntuación inicial

Son hipótesis de partida para probar. Se ajustan desde la configuración interna y se calibran con la escucha real.

| Señal | Peso | Ejemplos |
|---|---|---|
| Relación musical | 25 % | Artista relacionado, similitud de grabación, MBID o relaciones en común. |
| Género | 20 % | Etiquetas iguales o cercanas. |
| Comportamiento de escucha | 25 % | Reproducciones, tiempo escuchado, recencia, saltos y repetición. |
| Preferencias explícitas | 15 % | Favoritos, me gusta, bloqueos y elección manual. |
| Descubrimiento | 10 % | Novedad para el usuario y poca exposición previa. |
| Diversidad | 5 % | Penaliza el exceso del mismo artista, álbum o subgénero. |

- **Positivas:** favorito, escucha completa, repetir a propósito, artista fijado y género preferido.
- **Negativas:** salto temprano, rechazo explícito, exceso de repetición reciente, y artista o género bloqueado.
- **Neutras:** sin escuchar o con metadatos incompletos. No se toma como desagrado.
- **Recencia:** lo que sonó mucho hace poco baja un tiempo.
- **Diversidad:** tope de canciones seguidas del mismo artista o álbum, y estilos repartidos.

### Reproducible o «Descubrimiento»

Que un proveedor recomiende una canción no significa que Aincrad pueda reproducirla.

- Las mezclas usan primero lo que está en la biblioteca o en una fuente de reproducción ya integrada.
- Lo demás se muestra aparte, como sugerencia de descubrimiento.

### El porqué

Cuando se pueda, cada canción muestra una razón breve. Por ejemplo:

- «porque escuchas a…»;
- «género relacionado»;
- «parecida a la canción de partida»;
- «hace tiempo que no la oyes».

Una inferencia débil nunca se presenta como un hecho.

## Arquitectura

| Componente | Hace | Depende de |
|---|---|---|
| Playback Event Collector | Genera los eventos de reproducción y progreso. | El motor de audio. |
| Local Listening Repository | Guarda historial, favoritos, rechazos y métricas. | La base de datos local. |
| Last.fm Scrobble Adapter | Autentica y envía scrobbles y Now Playing. | Una clave autorizada, el secreto y la sesión. |
| Metadata Provider Interface | Contrato común para pedir metadatos. | Nada concreto. |
| MusicBrainz Provider | MBID, entidades y relaciones. | La API de MusicBrainz. |
| Cover Art Provider | Portadas de lanzamientos. | Cover Art Archive. |
| Artist Bio Provider | Biografías e imágenes. | Wikipedia, Wikidata y Commons. |
| Discovery Candidate Providers | Grabaciones candidatas. | ListenBrainz y los datos locales. |
| Smart Mix Engine | Puntúa, filtra y ordena. | El historial local y los proveedores opcionales. |
| Mix/Radio Repository | Guarda mezclas, semilla y preferencias. | La base de datos local. |

### Principios

- La interfaz consume contratos, no clases de Last.fm.
- Last.fm es un adaptador aislado. Smart Mix no depende de él.
- Cada fuente externa tiene:
  - tiempo de espera;
  - límite de frecuencia;
  - caché;
  - un corte automático si falla seguido.
- Un fallo externo nunca impide reproducir ni regenerar una mezcla local.
- Los metadatos se pasan a modelos propios y conservan su procedencia.
- Cada mezcla guarda fecha, semilla, parámetros y candidatos, para poder repetirla o depurarla.
- No hace falta ningún Worker de Cloudflare. Un proxy propio solo se plantea si una necesidad concreta lo justifica.
- **Caché.**
  - Se separan los datos estables (MBID, relaciones, biografía) de los variables (popularidad, candidatos).
  - Cada proveedor tiene su propia caducidad, que se puede configurar.
  - Se respeta `Cache-Control`.
  - Ante 404, 429 y 503, se reintenta con prudencia.

## Privacidad y coste

- **Privacidad.**
  - El historial detallado se queda en el móvil.
  - Last.fm solo recibe los scrobbles y el Now Playing que el usuario haya activado.
  - A las fuentes de metadatos se les mandan identificadores o nombres, nunca el historial.
  - Vincular una cuenta de ListenBrainz es opcional y viene apagado. Por defecto no se le envían escuchas.
  - Se puede desconectar Last.fm y borrar la sesión guardada.
- **Coste.**
  - Smart Mix, MusicBrainz, Cover Art Archive, ListenBrainz, Wikidata, Wikipedia y Commons no piden cuota en uso normal y no comercial, siempre que se respeten sus políticas.
  - El scrobbling con una clave existente no exige Pro.
  - La IA externa no hace falta. Solo se plantearía como función opcional en el futuro.

## Criterios de aceptación

### Last.fm

- Con una clave existente y autorizada, la conexión se completa y la sesión se guarda de forma segura.
- Now Playing se actualiza al empezar una canción.
- Una escucha que cumple las condiciones se envía una sola vez, también si se reintenta tras quedarse sin red.
- Si Last.fm falla o está apagado, la reproducción sigue igual.
- No queda ninguna llamada de lectura a Last.fm.

### Historial y recap

- Cada reproducción genera un evento coherente y sin duplicados.
- Las estadísticas de un periodo cuadran con los eventos guardados.
- Sobreviven a reinicios y actualizaciones de la app.
- Al borrar historial, los totales y las mezclas personales se recalculan bien.

### Smart Mix

- Artist Radio y Track Radio dan listas válidas con entradas conocidas.
- Genre Mix usa etiquetas normalizadas y no mezcla géneros por un parecido débil de texto.
- Discover Mix repite menos lo ya muy escuchado.
- Weekly Mix usa una ventana de tiempo explícita y explicable.
- My Taste refleja los favoritos y los hábitos de largo plazo.
- Con todos los proveedores caídos, sigue saliendo una mezcla local.
- Lo no reproducible aparece como sugerencia, no como canción disponible.

### Enriquecimiento

- Ningún dato de un homónimo se asigna sin confirmar la identidad.
- Las etiquetas y portadas manuales no se sobrescriben sin permiso o una regla explícita.
- Cada imagen y biografía guarda su URL de origen y su licencia o atribución.
- Un 404 o una respuesta vacía nunca borra lo que ya había.

## Riesgos

| Riesgo | Tratamiento |
|---|---|
| La clave de Last.fm que haya es de Stash. | Sin permiso de su autor no se usa: hace falta autorización expresa o una clave propia válida. |
| Ni la CI ni el APK tienen credenciales. | No hay scrobbling hasta configurarlas de forma segura, sin imprimir valores. |
| La clave antigua no aparece o no vale. | Se comprueban titular, fecha y validez. Una clave nueva exige Pro. |
| ListenBrainz cambia su API. | Su endpoint de recomendaciones se trata como experimental, con plan B local. |
| Parte de la biblioteca no tiene MBID. | Búsqueda asistida, normalización y confirmación del usuario. |
| Una portada o foto no tiene licencia clara. | Se guardan licencia y atribución. No toda imagen encontrada es reutilizable. |
| El historial antiguo solo está en Last.fm. | Se empieza a contar desde la migración, o se importa una exportación propia. |
| Las métricas viven en módulos compartidos. | Se mapean las dependencias y se cambia poco a poco, con pruebas. |

**Decisiones que pueden esperar:**

- vincular una cuenta de ListenBrainz o usar solo sus endpoints públicos;
- sincronización cifrada entre dispositivos;
- exportar las estadísticas a CSV o JSON;
- una IA externa opcional para listas narrativas, que nunca será requisito del algoritmo.

## Referencias

Las políticas y las API cambian. Antes de cada fase que dependa de un proveedor, hay que volver a leer su documentación oficial. El documento las consultó el 17 de diciembre de 2026.

- **R1** · Equipo de Last.fm: [API update: Pro will not be required to use scrobbling methods](https://www.reddit.com/r/lastfm/comments/1y5yhq8/api_update_pro_will_not_be_required_to_use/).
- **R2** · [MusicBrainz API](https://musicbrainz.org/doc/MusicBrainz_API).
- **R3** · [MusicBrainz API: rate limiting](https://musicbrainz.org/doc/MusicBrainz_API/Rate_Limiting).
- **R4** · [Cover Art Archive API](https://musicbrainz.org/doc/Cover_Art_Archive/API).
- **R5** · [Cover Art Archive](https://beta.coverartarchive.org/): el proyecto y los derechos de las imágenes.
- **R6** · [ListenBrainz: Recommendations API](https://listenbrainz.readthedocs.io/en/latest/users/api/recommendation.html).
- **R7** · [Wikidata: Data access](https://www.wikidata.org/wiki/Wikidata:Data_access).
- **R8** · [Wikimedia APIs: Access policy](https://www.mediawiki.org/wiki/Wikimedia_APIs/Access_policy).
- **R9** · [API: Etiquette](https://www.mediawiki.org/wiki/API:Etiquette).
