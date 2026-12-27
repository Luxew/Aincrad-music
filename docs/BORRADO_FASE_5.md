# Fase 5 · Lista de borrado para aprobar

**Estado: propuesta del 26 de diciembre de 2026, sin aprobar.** Este documento no borra nada. El borrado empieza cuando el propietario haya probado las mezclas y las radios nuevas en el móvil y apruebe la lista.

Se hizo leyendo el código de `feat/foundation` en `4e15cb8`, sin compilar ni ejecutar nada. Parte de la tabla de [AUDITORIA_SMART_MIX.md](AUDITORIA_SMART_MIX.md) y corrige lo que cambió desde entonces.

## Resumen

- Se irían unas 51.700 líneas de Kotlin de la app (223 archivos), algo más del 14 % del total. También se irían dos carpetas de servidores y web de Stash que la app no usa.
- Con ellas se van sus pruebas, unas 1.750. Las de lo que se queda no se tocan.
- Tu biblioteca, tus playlists, tu historial y tus «me gusta» no cambian. No se borra ninguna tabla ni columna con datos tuyos.
- Se queda lo que ya usas de Last.fm: conectar la cuenta, Now Playing y el scrobbling.
- Hay cinco decisiones tuyas, abajo. La primera ya está tomada.
- Dos restos de Stash siguen a la vista, y uno es un botón que no lleva a nada. Se queda hasta la fase 5 (decisión 1).

## Decisiones del propietario

| N.º | Decisión | Recomendación |
|---|---|---|
| 1 | Cuándo quitar el botón «Ask Stash Bot», que abre un servicio de pago de Stash apagado. | **Decidido (26 de diciembre): espera a la fase 5**, como el resto. |
| 2 | Retirar las radios «Aincrad (anterior)» y «Aincrad Clásica» de Ajustes. | Sí, cuando la nueva te convenza. Las dos se apoyaban en Last.fm y ahora solo tienen YouTube Music. La Clásica, a partir de un artista, ya solo pone canciones suyas. |
| 3 | Importar tu historial de Last.fm en Tu registro (decisión 6.2 de la auditoría). | Retirarlo. Necesita leer Last.fm, así que está oculto. El importador de Spotify se queda. |
| 4 | Escuchar juntos, Sesiones y Comunidad. | Borrarlos, y Escuchar juntos el último y en su propio PR. Necesitan el servidor de Stash. Party (v0.5) se puede diseñar aparte. |
| 5 | Stash en la web: cuentas, copia de la biblioteca en un servidor y mando a distancia. | Borrarlo. Cardinal Sync (v0.3) trata de Spotify y YouTube, no de esto. Si v0.5 quiere aprovechar su emparejamiento y su cifrado, quedan en la etiqueta de Git. |

En 4 y 5, la alternativa es dejarlos como están: apagados y sin entrada. No molestan al usar la app, pero siguen dentro del reproductor y hay que mantenerlos en cada cambio.

La decisión 6.1 de la auditoría, sobre las credenciales de spotDL, sigue abierta. Va aparte: no depende de este borrado.

## Lo que todavía se ve de Stash

- **«Ask Stash Bot»**, en la primera pregunta del Mix Builder (`MixBuilderScreen`). Lleva a «Made for you», que solo puede responder que no hay conexión.
- **Los enlaces `stash://track`**, que abren la ficha de una canción compartida desde Stash (`SharedTrackScreen`). Funcionan sin servidor si el enlace lleva todos los datos. Se van con el bloque de compartir.

## Qué se borra: Last.fm

La app solo deja salir cuatro llamadas a Last.fm (`LastFmMethodPolicy`): dos para conectar la cuenta, el scrobble y Now Playing. Todo lo que lee está cortado desde la fase 1.

| Bloque | Qué es | Tamaño | Qué lo sustituye |
|---|---|---|---|
| Radios antiguas | `StashRadioEngine`, `LastFmRadioEngine`, `RadioStationGenerator` y sus dos ayudantes | 5 archivos, 1.027 líneas | `SmartRadioEngine` (fase 4.1) |
| Mezcla «Recommended by Last.fm» | `LastFmRecommendationSource`, `LastFmSourcePreference`, `TagPoolBuilder` | 3 archivos, 395 líneas | Discover Mix y My Taste (fase 4.2) |
| Trabajos diarios | `TagEnrichmentWorker` y `TrackInfoEnrichmentWorker`. Se programan cada día y terminan sin hacer nada | 2 archivos, 441 líneas | Etiquetas de MusicBrainz (fase 3.3). El segundo no tiene sustituto: traía contadores de Last.fm |
| Recap de Last.fm | `lastfm/recap/`, `recap/lastfm/` y el usuario de depuración | 10 archivos, 1.476 líneas | El recap local (fase 2.1) |
| Importar en Tu registro (decisión 3) | `feature/record/lastfm/` | 13 archivos, 3.299 líneas | Nada. Se queda el importador de Spotify |
| Lecturas del cliente | Los métodos de lectura y «me gusta» de `LastFmApiClient`, el proxy, las claves de reserva y ocho ayudantes | 8 archivos, 438 líneas, más buena parte del cliente (1.221) | MusicBrainz, ListenBrainz, Cover Art Archive y Wikipedia (fases 3 y 4) |

Además se quitan ramas sueltas de Last.fm en archivos que se quedan:

- `StashMixRefreshWorker` y `MixPool`: buscaban canciones nuevas. Ahora lo hace `NewSongs` (fase 4.4).
- `ArtBackfillWorker` y `DownloadManager`: buscaban portadas. Siguen con YouTube y Cover Art Archive.
- El «me gusta» hacia Last.fm: `LikeDestinationDispatcher`, `LikedThereCheck`, `LikeCoordinator` y su fila de Ajustes. No se ofrece desde la fase 1.

## Qué se borra: Stash

| Bloque | Qué es | Tamaño | Qué lo sustituye |
|---|---|---|---|
| «Made for you» | Playlists hechas por un servicio de pago de Stash | 9 archivos, 3.105 líneas | Las mezclas de la fase 4 |
| Donaciones | Propinas, carné de donante y la hoja con los enlaces de pago del autor de Stash | 12 archivos, 2.038 líneas | Nada. El crédito a Stash sigue en Acerca de |
| Enviar al ordenador y exportar a la web | Pasaban música y biblioteca a los programas de Stash | 6 archivos, 2.225 líneas | «Guardar en el teléfono» (bloque D) y la copia de seguridad |
| Comunidad y Sesiones (decisión 4) | Publicaciones, emisoras en directo y sus recaps | 56 archivos, 10.641 líneas | Nada |
| Compartir por enlace | Enlaces `stashfm.app` de canciones y mezclas | 15 archivos, 1.781 líneas | Compartir el enlace de Spotify o de YouTube Music, que ya está en la app |
| Escuchar juntos (decisión 4) | Salas para oír lo mismo a la vez | 20 archivos, 5.129 líneas | Nada hasta v0.5 |
| Stash en la web (decisión 5) | Cuentas, emparejar con el navegador, copia de la biblioteca en un servidor y mando a distancia | 64 archivos, 19.705 líneas. `weblink/handoff/` y `weblink/merge/` van aparte: se quedan en parte | Nada |

Fuera de la app:

| Carpeta | Qué es | Tamaño |
|---|---|---|
| `infra/` | El código de diez servidores de Stash, incluido el proxy de Last.fm. Ninguno está desplegado para Aincrad | 247 archivos, 52.700 líneas |
| `web/` | El sitio web de Stash (`stashfm.app`). La auditoría no lo recogía | 119 archivos, 4,8 MB |

Ninguna de las dos entra en el APK ni la usa la CI.

## Qué se queda

- **De Last.fm:** conectar la cuenta, el scrobbling con sus reintentos, Now Playing, tu clave cifrada, el candado de los cuatro métodos y la sección de Ajustes. También las direcciones de portadas de Last.fm: tu biblioteca puede tener portadas guardadas con ellas.
- **De Stash:** «Basado en Stash», la licencia GPL y sus avisos, y la dependencia de `stash-desktop` que necesita la compilación nativa. Los documentos de `docs/superpowers/` también, porque el código los cita.
- **ListenBrainz:** `ListenSink` y lo que envía escuchas no tienen que ver con los servidores de Stash.

### Datos guardados en el teléfono

| Dato | Qué se hace |
|---|---|
| Etiquetas de canciones (`track_tags`), también las que dio Last.fm | Se quedan. Las mezclas las usan. |
| Contadores y «me gusta» de Last.fm en `tracks` | Se quedan. Las mezclas y la búsqueda de duplicados los leen. |
| Escuchas importadas de Last.fm en Tu registro | Se quedan y se siguen viendo, aunque se retire el importador. |
| Playlists guardadas de «Made for you» o seguidas por enlace | Se quedan como playlists normales. |
| La playlist «Recommended by Last.fm», si viene de una copia de Stash | Se queda oculta, como ahora. No se borra. El paso que la oculta se conserva, por si se restaura una copia de Stash. |
| `lastfm_cache` | Es solo una caché. Se puede vaciar más adelante, en una migración aparte y con su prueba. |

La copia de seguridad sigue dejando fuera los archivos antiguos con claves de donante y de Comunidad, aunque su código ya no exista.

## Correcciones a la auditoría

Cuatro piezas marcadas para borrar, o cercanas a ellas, están en uso. Primero se mueven a un sitio neutral, y solo después se borra lo demás:

1. **`weblibrary/` y parte de `weblink/`.** Importar playlists por enlace, por archivo (CSV, M3U, PLS, XSPF o texto) y desde Spotify usa `WebLibraryImporter`, `WebLibraryFile`, `WireSong`, `HandoffWire`, `HandoffSongMatcher` y `matchOccurrences`. Tu registro también, y además lee sus escuchas con `WebLibraryExportDao`. Borrar esas carpetas enteras rompería las importaciones.
2. **`MixPool` y `StationPlan`.** Las mezclas nuevas usan `MixPool.Song`, `MixPool.Built`, `RadioDepth` y el orden por turnos.
3. **Ayudantes con nombre de Last.fm que ya no son de Last.fm.**
   - `LastFmLookupRules` limpia títulos para MusicBrainz y para una migración de la base de datos.
   - `LastFmTag` es el tipo de las etiquetas de MusicBrainz y ListenBrainz.
   - `LastFmEnrichmentBackoff` espacia los reintentos de portadas.
   - Los tres cambian de nombre y se quedan.
4. **`ArtBackfillWorker`.** La auditoría lo daba por sustituir entero. Solo sobra su parte de Last.fm.

## Orden y riesgo

Un PR por corte contra `feat/foundation`, cada uno con la CI en verde. Se puede parar entre cualquiera de ellos.

| Corte | Qué entra | Riesgo | Qué vigilar |
|---|---|---|---|
| — | Etiqueta de Git `antes-fase-5`, para recuperar cualquier pieza | Ninguno | — |
| 0 | «Ask Stash Bot» (decisión 1) | Bajo | Que el Mix Builder siga igual |
| 1 | Mover los tipos compartidos y borrar la mezcla, los trabajos diarios, las portadas y los «me gusta» de Last.fm | Medio | Daily Discover y Mix Builder; cancelar los trabajos ya programados |
| 2 | Radios antiguas (decisión 2) | Bajo | Quien tuviera elegida una vieja pasa a la nueva |
| 3 | Recap de Last.fm e importador de Tu registro (decisión 3) | Bajo | Que lo ya importado se siga viendo |
| 4 | Lecturas del cliente de Last.fm, proxy y claves de reserva | Medio | Scrobble, reintento y Now Playing, en el móvil |
| 5 | «Made for you», donaciones y enviar al ordenador | Bajo | Descargas: `RelaySigner` mira si hay carné de donante |
| 6 | Pantallas de Comunidad y Sesiones | Medio | Navegación y pantalla de reproducción |
| 7 | Stash en la web (decisión 5), después de mover lo que usan las importaciones | Alto | Importar por enlace, archivo y Spotify; Chromecast |
| 8 | Escuchar juntos, compartir por enlace y los datos de Comunidad (decisión 4) | **El más alto** | Reproducir, cola, siguiente, segundo plano, auriculares y Chromecast |
| 9 | `infra/`, `web/`, enlaces de Stash del manifest y sus ajustes de compilación | Bajo | Que la CI compile |

El corte 8 va al final porque Escuchar juntos está metido en el reproductor: aparece en 46 líneas de `PlayerRepositoryImpl` y en 34 de `StashPlaybackService`. Compartir y los datos de Comunidad van con él, porque los usa.

Propongo una pre-release para el móvil después del corte 4 y otra después del 8.

## Cómo se comprueba

- CI `unit`, `debug` y `native` en verde en cada corte, con las cifras reales. El número de pruebas baja: se van las del código borrado, y el PR dice cuántas y cuáles.
- Pruebas nuevas:
  - `LastFmApiClient` solo tiene las cuatro llamadas;
  - no queda ningún host de Stash en el código ni en el manifest, salvo los créditos;
  - una radio vieja guardada en Ajustes pasa a la nueva;
  - los trabajos antiguos se cancelan al actualizar: `stash_tag_enrichment`, `stash_track_info_enrichment`, `stash_track_info_enrichment_oneshot`, `stash_shared_mix_follow`, `stash_shared_mix_publish` y `send_to_computer`.
- Estas pruebas sustituyen a `StashAccountsOffTest`, `StashBackendsOffTest`, `StashServicesOffTest` y `ShareConfigTest`, que hoy vigilan los interruptores.
- Una búsqueda de `lastfm` solo encuentra lo de «Qué se queda».
- En el móvil lo comprueba el propietario. Nada se da por probado sin eso.

## Fuera de esta lista

- Los User-Agent `Stash/…` del audio y las letras. Son un cambio, no un borrado; siguen en [ROADMAP.md](ROADMAP.md).
- Los nombres de paquete `com.stash.*`. La primera versión los conserva.
- La página de Tu registro, que es un paquete web ya compilado de Stash.
