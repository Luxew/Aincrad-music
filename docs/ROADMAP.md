# Plan de implementación compartido

Estado a 27 de diciembre de 2026: Foundation v0.1 está hecha en CI. v0.2 Smart Mix tiene hechas en código las fases 1 a 4, que faltan por probar en el móvil: van todas en `v0.1.7-debug`, publicada el 27 de diciembre, que añade los bordes visibles y el español del reproductor, la Biblioteca y las hojas comunes. La siguiente es la fase 5.

- La rama de trabajo es `feat/foundation`, que integra Stash. Lo que se fusiona en ella llega a `main` con un PR aparte.
- El [registro de trabajo](HANDOFF.md) recoge compilaciones, pruebas y commits.
- [AGENTS.md](../AGENTS.md) › Progreso resume dónde está todo.
- El prototipo de interfaz no es un reproductor funcional.

Este archivo es el plan único. Junta el roadmap original, el documento «Aincrad Smart Mix» v2.0 del propietario (resumido en [SMART_MIX.md](SMART_MIX.md)) y el plan del 18 de diciembre. Desde el 19 de diciembre el plan vive aquí y no en ninguna conversación.

**Renumeración del 19 de diciembre de 2026**, decidida por el propietario:

| Antes | Ahora |
|---|---|
| — | v0.2 Smart Mix (nueva) |
| v0.2 Cardinal Sync | v0.3 |
| v0.3 Dual Blades | v0.4 |
| v0.4 Yui | v0.5 |

Las entradas anteriores de HANDOFF.md usan la numeración antigua.

## Referencias (congelar revisión antes de portar código)
| Fork | Commit revisado | Uso propuesto |
|---|---|---|
| Luxew/Stash | b473b6e6fbfd2b15ca0f85b5172872f5deb6c4a6 | Base, biblioteca, scheduler, CrossfadeEngine, pruebas |
| Luxew/BitChord | 06b658585891248bb7dafa117000b22540a96673 | UI, bit-perfect y animaciones |
| Luxew/Echo-Music | e58b8d6732c43dcc4ae78f8aa4aa505c17f5efa0 | Reconocimiento y conectividad, previa revisión de privacidad |
| Luxew/YumaPlayer | 2f27a8ca190f46ad5bf6f7373bedc38498f439c0 | DSP/AutoMix; adaptar al motor existente |
| Luxew/Meld | de5a4ccda42eaed5461fce82daf2f21e3fd0eaa9 | Edición de biblioteca y multiplataforma |
| Luxew/Natune | e4bfd88ba7979d2e562ee5ce2b0edea8c2f070d5 | Referencia KMP, incompleta |
| Luxew/melo | a500910d8191a5de1c8519e2092acac1004b9fc1 | UX y conversión |
| Luxew/Spotifeur | b2f66880d0aba8eec02831e7606d11318a7fbd7c | Conversión y listas mixtas; no duplicar Melo |
| Luxew/ArchiveTune | f2f5e2604a1fa717c98fc694bd5830a61c5ff389 | Android, backup y letras |

## v0.1 Foundation
1. Conservar el historial y avisos GPL de Stash. Integrar el commit fijado en una rama desde `main` mediante un merge de dos padres para preservar los historiales de ambos proyectos, resolver los conflictos y abrir un PR. Mantener ambos padres al fusionar el PR.
2. Compilar sin modificaciones funcionales usando el toolchain declarado por Stash: Java 17, SDK 35, AGP 8.9.1, Kotlin 2.3.0, Media3 1.9.2; revisar NDK y CMake requeridos por sus workflows. No actualizar a ciegas.
3. Ejecutar gradlew :app:assembleDebug y testDebugUnitTest (en Windows gradlew.bat). Registrar resultados reales, no prometer que pasan.
4. Auditar dependencias, servicios externos, marca, OAuth/redirects y licencias; cambiar applicationId y nombre de manera controlada, usando una firma propia. Mantener espacio de nombres internos temporalmente.
5. Portar NerveGear UI y Link Start a Compose bajo feature o core:ui sin reemplazar el servicio de audio. Validar accesibilidad y navegación.

### Estado de v0.1 (19 de diciembre)

| Pieza | Estado |
|---|---|
| Pasos 1 a 5 | Hechos en CI (PR #1 a #21). En el móvil solo consta que el propietario vio que «la app funciona» (17 de diciembre, APK de la ejecución 44). |
| Que sirva a diario (bloque A del plan del 18 de diciembre) | A.1 a A.5: vuelven yt-dlp y los tokens PO (PR #26). A.6: clave debug estable (PR #31); los dos secretos existen. A.7: actualizaciones desde este repositorio, versión 0.1.2 (PR #32). Todo está en `main` por el PR #33. |
| Pre-release `v0.1.2-debug` | [Publicada](https://github.com/Luxew/Aincrad-music/releases/tag/v0.1.2-debug) el 19 de diciembre desde la ejecución 57, firmada con la clave estable. Antes hubo que arreglar «Debug pre-release» (PR #36). |
| Prueba en el móvil | Pendiente; la hace el propietario. Hay que desinstalar `v0.1.1-debug` una última vez, porque cambia la clave. |

Qué probar en el móvil:

- archivos del móvil;
- YouTube Music y Spotify: conectar, sincronizar, reproducir y descargar;
- Link Start, los temas y el menú al lado y abajo;
- sin red;
- una llamada y quitar los auriculares;
- el aviso de actualización cuando salga la siguiente pre-release.

## v0.2 Smart Mix

Se cumple la especificación de [SMART_MIX.md](SMART_MIX.md):

- Last.fm solo para scrobbling, Now Playing y conectar la cuenta;
- el historial y las estadísticas, en el móvil;
- metadatos de fuentes abiertas;
- mezclas y radios generadas por Aincrad.

**Regla de migración:** primero aislar, luego sustituir y probar, y solo al final retirar. Nada se borra antes de que su sustituto esté probado. Antes de cada borrado grande se deja una etiqueta de referencia en Git.

| Fase | Trabajo | Para avanzar | Necesita del propietario |
|---|---|---|---|
| 0 · Auditoría | Solo lectura. Entrega `docs/AUDITORIA_SMART_MIX.md` (detalle abajo). | El informe, sin tocar código. | Revisarlo y aprobar la tabla. |
| 1 · Last.fm mínimo | `LastFmApiClient` solo deja salir los cuatro métodos; cualquier otro falla sin tocar la red. Sus usuarios usan lo que ya tenían guardado o no muestran nada, nunca un error. | Prueba real: conectar la cuenta, ver Now Playing, un scrobble, y modo avión con vuelta a la red sin duplicados. | Escribir su clave en Ajustes y probar en el móvil. |
| 2 · Historial local | El recap y Tu registro dejan de leer Last.fm: su fuente `LASTFM` se oculta ahora y se borra en la fase 5. Estadísticas e integridad de SMART_MIX.md. Se reutilizan `ListeningStatsCalculator`, el mapa de calor y `RecapDeck`. Se queda el importador de Spotify. | Pruebas de que las cifras cuadran con los eventos, sobreviven a migraciones y se recalculan al borrar. | No. |
| 3 · Enriquecimiento | Identidad por MBID con nivel de confianza. Busca en este orden: el MBID que ya traiga la pista, el ISRC y, por último, título y artista normalizados. Proveedores con una interfaz común; MusicBrainz en una sola cola. Caché con procedencia (migración de Room). Portadas de Cover Art Archive; si no hay, la incrustada, la local o la manual. Biografías de Wikipedia, Wikidata y Commons, con licencia. `ArtistAboutEnricher` mantiene su contrato. Las etiquetas de MusicBrainz sustituyen a las de Last.fm. | Fichas de artista y álbum con su procedencia; si un proveedor falla, se usa lo que ya había. | No. |
| 4 · Smart Mix | Candidatos (biblioteca, relaciones de MusicBrainz, radio de ListenBrainz por artista y etiquetas con GET públicos). Puntuación, filtros, los seis tipos, Similar Artists, «Descubrimiento», el porqué y los controles. Repositorio de mezclas con semilla. Sustituye a `LastFmRadioEngine`, `LastFmRecommendationSource` y la parte de Last.fm de `StashRadioEngine`. | Mezclas que suenan con todas las fuentes caídas y criterios de SMART_MIX.md en verde. | Probar las mezclas y opinar. |
| 5 · Retirada | Se borra lo marcado REMOVE-LATER en la auditoría aprobada. La lista concreta, con lo que se queda, el orden y las decisiones, está en [BORRADO_FASE_5.md](BORRADO_FASE_5.md) (propuesta, sin aprobar). La CI comprueba que no queda ninguna lectura de Last.fm ni ningún host de Stash. | Build limpio y regresión superada. | Aprobar el borrado. |
| 6 · Afinado | Medir repetición, duplicados, tiempo de generación, modo avión y batería en el POCO X7 Pro. Ajustar pesos, caché y experiencia. | Recomendaciones más útiles con su escucha real. | Opinar. |

### Detalle de las fases

**Fase 0 · Auditoría.** Mira:

- `core/data/lastfm/` y `lastfm/recap/`;
- `mix/LastFmRecommendationSource`;
- `radio/LastFmRadioEngine` y `radio/v2/StashRadioEngine`;
- `cache/ArtistAboutEnricher`;
- `feature/record/`, `feature/listening/` y Ajustes;
- CI, build, manifest, base de datos y pruebas.

Entrega:

- mapa de dependencias;
- tabla KEEP / REPLACE / REMOVE-LATER / UNKNOWN, que incluye las piezas sociales y los servidores de Stash;
- flujo desde la reproducción hasta el scrobble y la base de datos;
- credenciales: dónde se inyectan y si son de Aincrad o de Stash, sin mostrar ningún valor;
- interfaces de proveedores, sin código;
- plan en commits pequeños y reversibles, con riesgos y pruebas.

**Fase 1 · Last.fm mínimo.**

- **La clave.** La que ya existe se queda en `app/build.gradle.kts` y `LastFmCredentialsModule`. Además, se puede escribir en Ajustes › Last.fm, cifrada en el móvil con Android Keystore y con prioridad sobre la del build. Así la pre-release no lleva ningún secreto dentro y nada pasa por Git ni por la CI.
  - Si la clave es de Stash, no se usa sin permiso de su autor.
  - No se crea una clave nueva, porque exige Pro.
- **El estado del scrobble.** Migración de Room con `scrobble_status`: pendiente, enviado, rechazado o no elegible. Hoy `listening_events.scrobbled` es un booleano y no distingue enviado de rechazado.
  - Se reutilizan la cola, el candado y la espera de `LastFmScrobbler`.
  - Al volver la red, se reintenta con WorkManager.
- **Ajustes › Last.fm.**
  - Se queda: conectar, scrobbling sí o no, Now Playing sí o no, «solo el primer artista», «sincronizar ahora» y desconectar borrando la sesión.
  - Last.fm deja de ser destino de «me gusta», porque `track.love` no está entre los cuatro métodos.
- **Registros.** Ningún log lleva el secreto, la sesión, el token ni la firma.

**Fase 2 · Historial local.** En tres PR:

| Parte | Trabajo | Estado |
|---|---|---|
| 2.1 | El recap sale solo del historial del teléfono. Borrar días o todo se lleva también los saltos y rehace las mezclas. Pruebas de las cifras y [qué cuenta en cada una](HISTORIAL_LOCAL.md). | Hecho (PR #60) |
| 2.2 | Lo más saltado, los favoritos y lo redescubierto. Recap semanal. Rachas y horarios, solo si el usuario los activa. | Hecho (PR #61) |
| 2.3 | Evolución de los gustos por artista, y por género cuando se conoce el de la mitad del mes. El estado de ánimo espera a las etiquetas de la fase 3. | Hecho (PR #62) |

**Fase 3 · Peticiones a fuentes externas.**

- Cada proveedor tiene tiempo de espera, límite de frecuencia, caché y un corte automático si falla seguido.
- MusicBrainz, como mucho una petición por segundo.
- User-Agent `AincradMusic/<versión> (https://github.com/Luxew/Aincrad-music)` en MusicBrainz, Cover Art Archive, Discogs y LRCLIB. Sustituye al `Stash/1.0` que llevan hoy.
- Lo dudoso queda para que lo revise el usuario.
- Un 404 o una respuesta vacía nunca borra lo que ya hay, y lo manual no se sobrescribe.

Va en cuatro PR, que siguen los commits 8 a 11 de la [auditoría](AUDITORIA_SMART_MIX.md):

| Parte | Trabajo | Estado |
|---|---|---|
| 3.1 | Base común de las peticiones: nombre propio, ritmo por proveedor, corte automático y respuestas guardadas. La usan MusicBrainz, Cover Art Archive, Discogs y LRCLIB. | Hecho (PR #70) |
| 3.2 | Saber qué grabación y qué artista de MusicBrainz es cada canción: por ISRC y, si no hay, por título y artista con su duración o su álbum. Se guarda de dónde sale y con qué seguridad. Lo dudoso queda en una lista para revisar. | Hecho (PR #71) |
| 3.3 | Géneros de MusicBrainz y portadas de Cover Art Archive, en lugar de los trabajos que dependían de Last.fm y están parados. | Hecho (PR #72) |
| 3.4 | Biografías de Wikipedia, con su enlace, su licencia y su idioma. | Hecho (PR #73) |

**Fase 4 · Mezclas.**

- **Qué entra.**
  - Las mezclas solo usan lo que se puede reproducir: descargas, archivos del móvil, YouTube Music y Spotify. Lo demás va a «Descubrimiento».
  - Se reutilizan `DuplicateRules`, `ArtistFamilies`, `Freshness`, `DailyShuffle` y `GenreNormalizer`.
  - Hay un tope por artista y por álbum.
  - Sin red, solo entra lo que suena sin conexión.
- **Cuándo se renuevan.** Weekly Mix se renueva cada semana con WorkManager. Al regenerar una mezcla, la anterior no se pierde.
- **Controles.**
  - me gusta;
  - no me interesa;
  - no recomendar este artista;
  - menos de este artista o género;
  - más variedad o más familiaridad;
  - regenerar;
  - «¿Por qué?».
- **ListenBrainz.** Su endpoint de recomendaciones personales solo se usaría si el propietario decide vincular una cuenta. Enviarle escuchas sigue siendo opcional y viene apagado.

Va en cuatro PR, que siguen los commits 12 y 13 de la [auditoría](AUDITORIA_SMART_MIX.md):

| Parte | Trabajo | Estado |
|---|---|---|
| 4.1 | Radio de artista y de canción sin Last.fm: los candidatos salen de la biblioteca, YouTube Music y ListenBrainz, y un motor propio los puntúa y los ordena. La biblioteca va primero. Sin red, la radio sale de lo que hay en el teléfono. | Hecho (PR #76) |
| 4.2 | My Taste, Weekly Mix, Genre Mix y Discover Mix, guardadas con su fecha, su semilla y la mezcla anterior. Se ven en Explore y en Status. | Hecho (PR #77) |
| 4.3 | «¿Por qué?», los controles y «Descubrimiento». | Hecho (PR #78) |
| 4.4 | Daily Discover y las mezclas del Mix Builder dejan de depender de Last.fm. Un interruptor por fuente, «Solo local» y Similar Artists. | Hecho (PR #79) |

### Dónde aparece en NerveGear

Las secciones son las del menú del PR #16:

| Sección | Qué lleva |
|---|---|
| Explore (Home) | Las mezclas y radios, en el hueco que dejó «Made for you». |
| Status | My Taste, las estadísticas y el recap local. |
| Ficha de artista | Similar Artists. |
| System › Ajustes | Un interruptor por fuente, «Solo local» y Last.fm (clave, conexión, scrobbling y Now Playing). |
| Party | Sin cambios hasta v0.5. |

### Restos de Stash (en paralelo con las fases)

El PR #19 ya quitó de la interfaz:

- compartir;
- Listen Together;
- Community;
- «Made for you»;
- la cinta de donantes.

El bloque C.1 (`feat/sin-restos-stash`) quitó de Ajustes:

- la tarjeta «Support Stash»;
- «Export for / Import from Stash on the web» y «Send to computer» (Stash de escritorio);
- «Star Stash on GitHub», que pasa a «Aincrad Music en GitHub» y «Basado en Stash» (el crédito y la GPL).

El bloque C.2 (`feat/textos-aincrad`) cambió los textos:

- «Stash» como nombre de la app pasa a «Aincrad Music» en todos los idiomas, y en los textos fijos del código que se ven (avisos, notificaciones, Discord, ListenBrainz, la etiqueta del codificador y las letras `.lrc`);
- los nombres de función pasan a «Aincrad»: «Aincrad Mixes», las radios «Aincrad» y «Aincrad Classic»;
- siguen diciendo «Stash» los créditos y la GPL, lo que solo existe con servicios de Stash (su web, sus cuentas, su Tidal, sus donaciones, Listen Together, Community) y la carpeta «Stash» de Google Drive, que es el nombre real de la carpeta.

El bloque C.3 (`feat/graficos-aincrad`) cambió los gráficos:

- la notificación lleva el anillo y la nota de Aincrad (`ic_stat_aincrad`) en lugar del vinilo de Stash;
- Discord muestra el icono de Aincrad cuando la canción no tiene portada (`docs/brand/aincrad-music-discord.png`);
- el logotipo en modo claro usa el texto de Aincrad Original (`#343D43`) en lugar del morado de Stash (`#1E0742`);
- el widget y los tonos fijos `#06060C` y `#0D0D18` pasan a los de NerveGear.

Queda:

- la página de Tu registro, un paquete web ya compilado de Stash con su propio fondo `#06060c`: cambiarlo obliga a recompilar ese paquete;
- el logotipo de Stash (`wordmark_stash`) en la pantalla de cuentas de Stash, que está oculta;
- los User-Agent `Stash/…` de los complementos y del audio y las letras de otras fuentes. Los de los catálogos abiertos cambiaron en la fase 3.1;
- el botón «Ask Stash Bot» del Mix Builder, que abre un servicio de Stash apagado. El propietario decidió el 26 de diciembre que espera a la fase 5, como corte 0 de [BORRADO_FASE_5.md](BORRADO_FASE_5.md);
- el código sin entradas (`stashSongLink`, `LocalCreateTrackLink`, la hoja de compartir mezclas, las pantallas sociales), que se borra en la fase 5.

### Bloque D: la música en el teléfono, para cualquier reproductor

Pedido por el propietario el 23 de diciembre; va antes de la fase 2. Una copia de sus canciones en `Music/Aincrad Music`, que lee cualquier reproductor. La app conserva su archivo y no pide permisos nuevos. OfflineTune solo inspira la idea: no tiene licencia.

| Parte | Trabajo | Estado |
|---|---|---|
| D.1 | «Guardar en el teléfono» en cada canción, interruptor para las descargas nuevas, guardar las que ya hay, progreso y Cancelar. | Hecho (PR #50; en `main` con el PR #51) |
| D.2 | Lo mismo en álbum, playlist y selección múltiple; playlists `.m3u8` al día y letras `.lrc` (Android 11 o superior). | Hecho (PR #52; en `main` con el PR #53) |
| D.3 | MP3 a 320 kbps como formato de la copia, con sus etiquetas y su portada. | Hecho (PR #54; en `main` con el PR #55) |

Reglas: una copia borrada desde otra app no se rehace sola, borrar una canción en Aincrad deja la copia, y al desinstalar las copias se quedan.

### Orden

| Orden | Trabajo | Necesita del propietario |
|---|---|---|
| 1 | Publicar `v0.1.2-debug` (hecho el 19 de diciembre) | Nada más. |
| 2 | Prueba en el móvil, en paralelo con la fase 0 | Probar. |
| 3 | Fase 0 | Revisarla y aprobar la tabla. |
| 4 | Fase 1 | Clave en Ajustes y prueba del scrobble. |
| 5 | Restos de Stash, bloque C (hecho el 20 de diciembre) | Verlo en el móvil. |
| 6 | Bloques C y D | Probar `v0.1.4-debug`, publicada el 23 de diciembre. |
| 7 | Fase 2 (hecha en CI el 25 de diciembre) | Probar `v0.1.5-debug`, publicada el 25 de diciembre. |
| 8 | Fase 3 | Hecha en CI el 25 de diciembre (PR #75). Probarla en `v0.1.6-debug` o posterior. |
| 9 | Fase 4 | Hecha en CI el 25 de diciembre (PR #81). Probar las mezclas en `v0.1.6-debug` o posterior y opinar. |
| 10 | Fases 5 y 6 | Aprobar la [lista de borrado](BORRADO_FASE_5.md) y sus cinco decisiones, después de probar las mezclas. |

### Cómo se comprueba

- **Pruebas JVM** de los criterios de [SMART_MIX.md](SMART_MIX.md#criterios-de-aceptación):
  - Last.fm solo usa los cuatro métodos;
  - cada escucha se envía una vez;
  - las estadísticas cuadran;
  - nunca se emparejan homónimos;
  - la cola de MusicBrainz no pasa de una petición por segundo;
  - con todas las fuentes caídas sigue saliendo una mezcla.
- **Migraciones de Room** probadas.
- **CI** con `unit`, `debug` y `native` en verde y las cifras reales.
- **En el móvil**, nada se da por probado sin que lo haya visto el propietario.

## v0.3 Cardinal Sync
Biblioteca local, identificadores de proveedor, sincronización autorizada, conversión de playlists con revisión de coincidencias dudosas, conflictos y backup. No asumir que Spotify o YouTube permiten sincronización bidireccional completa: validar capacidades, términos y permisos primero.

## v0.4 Dual Blades / Sword Skills
Conservar Media3 y el motor doble de Stash; comparar DSP de YumaPlayer y BitChord con pruebas A/B. Bit-perfect y AutoMix son modos incompatibles cuando hay DSP activo. Medir batería, latencia, estabilidad.

## v0.5 Yui / Party / Memory Crystal
Reconocimiento musical autorizado, letras con derechos adecuados, IA opcional, sincronización de dispositivos con emparejamiento y cifrado, copias de seguridad. KMP/TV/Wear OS después de Android estable.

## Pendientes que cruzan versiones

**Pulido y accesibilidad.**

- Bordes de botón a 3:1 en Black Swordsman: hecho (PR #86), también en chips, campos de texto e interruptores apagados. El propietario pidió lo mismo para Aincrad Original, y va en el mismo PR. Sin ver en un móvil.
- TalkBack en español: hecho (PR #87) en Biblioteca, el reproductor, Búsqueda y las piezas comunes. Sin oír en un móvil. Queda fuera lo que se borra en la fase 5.
- Español de los textos visibles: hecho en el reproductor y la Biblioteca (PR #88 y #89) y en las hojas comunes de `core/ui` (PR #90), menos lo que se borra en la fase 5. Sin ver en un móvil. Falta:
  - Los demás módulos. Recursos sin español: Ajustes 318, Comunidad 147, Inicio 78, `core/data` 20, Búsqueda 18, `core/media` 11 y `app` 1. Textos en el código, a ojo de un escaneo que también cuenta algunos nombres propios: Sincronizar 58, Búsqueda 49, Ajustes 45, Comunidad 13, Inicio 12, Tu registro 8 y Tu escucha 5.
  - Los 189 recursos del reproductor que quedan se van con la fase 5. Comunidad espera a la decisión 4 de docs/BORRADO_FASE_5.md: si se borra, no hay que traducirla.
- Letra grande: hecho (PR #94, 27 de diciembre) para las letras de hasta 2,0, menos en lo que se borra en la fase 5. Sin ver en un móvil. La historia del recap crece solo hasta 1,3, porque es una lámina de tamaño fijo.
- Modo horizontal: hecho en `feat/modo-horizontal` (28 de diciembre), menos en lo que se borra en la fase 5. Sin ver en un móvil. Queda una cosa pequeña: al girar el móvil se cierran las hojas y los diálogos que estuvieran abiertos en el reproductor.
- Tablet con `WindowSizeClass`.
- Una fuente de títulos con licencia SIL OFL, que elegirá el propietario entre tres propuestas.
- Animaciones de panel de 160 a 240 ms.

**Más adelante.**

- Revisar las coincidencias dudosas de Spotify a YouTube (v0.3).
- Copia de seguridad local.
- Varias carpetas de archivos del móvil, con edición de etiquetas y portada.

**Pueden esperar.**

- Cuenta de ListenBrainz.
- Sincronización cifrada entre dispositivos.
- Exportar las estadísticas a CSV o JSON.
- IA opcional para listas narrativas.

**Antes de publicar una release.**

- Firma release probada.
- Alineación de 16 KiB: `libffmpeg`, `libffprobe` y `libpython` no la cumplen.
- Licencias de MusicBrainz y de las imágenes.
- Política de privacidad propia.

## Entrega por fase
PR pequeño, revisión mutua, resultado de build y tests, notas de riesgos, atribuciones y pasos reproducibles. No usar archivos de medios del anime sin licencia. No publicar APK hasta una revisión de seguridad y pruebas de dispositivo. Hay una excepción decidida por el propietario el 17 y el 18 de diciembre: el APK debug como artefacto de la CI y como pre-release de GitHub (ver AGENTS.md).
