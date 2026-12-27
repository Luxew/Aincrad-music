# Auditoría de la fase 0 · Last.fm y preparación de Smart Mix

Esta es la fase 0 de [v0.2 Smart Mix](ROADMAP.md#v02-smart-mix), con la especificación de [SMART_MIX.md](SMART_MIX.md). Es **solo lectura**: no se ha cambiado, movido ni borrado código, ni se ha actualizado ninguna dependencia. El propietario la revisa y aprueba la tabla de la sección 2 antes de empezar la fase 1.

- **Fecha:** 19 de diciembre de 2026.
- **Árbol revisado:** `feat/foundation` en `df6bbcb`. Es `main` (`27a7c3f`) más los documentos del plan.
- **Método:** `git grep` y lectura de las clases. No se ejecutó la app ni se hizo ninguna petición de red.
- **Valores:** no se muestra ningún secreto, clave, token ni sesión. Donde había uno, se anota solo que existe y dónde está.

> **26 de diciembre de 2026.** La lista de borrado de la fase 5 está en [BORRADO_FASE_5.md](BORRADO_FASE_5.md). Corrige esta tabla en cuatro puntos: parte de `weblibrary/` y `weblink/`, tipos de `MixPool` y `StationPlan`, tres ayudantes con nombre de Last.fm y `ArtBackfillWorker` siguen en uso.

## Resumen

1. **El volumen coincide con lo que comunicó el propietario.** 223 archivos de producción nombran Last.fm y otros 161 son pruebas.
   - `core/data`: 113.
   - `feature/record`: 36.
   - `feature/settings`: 14.
   - `feature/listening`: 13.
   - El resto está repartido en 15 módulos (sección 2.5).
2. **El cliente usa 21 métodos de la API.** Se quedan los cuatro que permite el plan: `auth.getToken`, `auth.getSession`, `track.scrobble` y `track.updateNowPlaying`. Los otros 17 se dividen así:
   - **15 lecturas.** Alimentan radios, mezclas, etiquetas, portadas, biografías, el recap y Tu registro.
   - **`track.love` y `track.unlove`.** Llevan los «me gusta» a Last.fm.
3. **Hoy no hay ninguna clave de Last.fm.**
   - Ni en el árbol, ni en los flujos de la CI, ni en un `local.properties` de esta copia. El APK de la CI se compila con la clave y el secreto vacíos.
   - Según el código, cada lectura falla sin tocar la red: `LastFmReadKeySelector` devuelve `null` si la lista de claves está vacía.
   - Por eso hoy no hay scrobbling, y las radios y mezclas que dependen de Last.fm van con lo que tengan en caché o con YouTube Music.
4. **El scrobbling ya está casi como pide el plan.**
   - Una cola en la base de datos y un candado para que dos envíos no se pisen.
   - Esperas cada vez más largas si falla.
   - Desconexión si Last.fm rechaza la sesión.
   - Los envíos van directos a `ws.audioscrobbler.com`.
   - **Falta:** `listening_events.scrobbled` es un booleano. Marca igual una escucha enviada, una rechazada y una cuya canción ya no existe.
5. **`StashRadioEngine` no usa servidores de Stash.**
   - Toma de Last.fm los artistas y canciones similares, los tops y las etiquetas.
   - Si Last.fm no conoce al artista, recurre a la radio de YouTube Music.
   - Su diseño se puede reutilizar tal cual:
     - varias semillas;
     - familias de artistas;
     - frescura de 14 días;
     - profundidad;
     - lo que enseñan los saltos.
6. **Hallazgo fuera de Last.fm, que necesita decisión del propietario.** `core/auth/.../SpotifyAuthManager.kt` lleva en el código las credenciales de cliente OAuth de spotDL, otro proyecto.
   - Son el `client_id` y el `client_secret`, y sirven para pedir datos públicos a la Web API de Spotify con el flujo `client_credentials`.
   - Es una credencial compartida de un tercero. Queda fuera de la excepción del 16 de diciembre, que solo cubre la cuenta de cada usuario.
   - No se ha tocado (sección 6).

## 1. Los 21 métodos y quién los usa

La columna «Plan» usa las categorías de la sección 2: KEEP, REPLACE y REMOVE-LATER.

| Método | Función de `LastFmApiClient` | Lo usan | Plan |
|---|---|---|---|
| `auth.getToken` | `getAuthToken` | `SettingsViewModel` | KEEP |
| `auth.getSession` | `getSession` | `SettingsViewModel` | KEEP |
| `track.scrobble` | `scrobble` | `LastFmScrobbler` | KEEP |
| `track.updateNowPlaying` | `updateNowPlaying` | `LastFmScrobbler.notifyNowPlaying`, llamado por `ListeningRecorder` | KEEP |
| `track.love`, `track.unlove` | `setLoved` | `social/LikeDestinationDispatcher` | REMOVE-LATER |
| `track.getInfo` | `getTrackInfo` | `TrackInfoEnrichmentWorker`, `ArtBackfillWorker`, `DownloadManager` (portada de reserva), `madeforyou/MadeForYou`, `social/LikedThereCheck`, `lastfm/recap/LastFmRecapRemote` | REPLACE |
| `track.getTopTags` | `getTrackTopTags` | `TagEnrichmentWorker`, `mix/v2/MixPool` | REPLACE |
| `track.getSimilar` | `getSimilarTracks` | `MixSeedStrategy`, `mix/v2/MixPool`, `RadioStationGenerator`, `StashRadioEngine` | REPLACE |
| `artist.getTopTags` | `getArtistTopTags`, `getArtistTopTagsAnswer` | `TagEnrichmentWorker`, `ArtistGenreWorker`, `mix/v2/MixPool`, `StashRadioEngine`, `LastFmRecapRemote` | REPLACE |
| `artist.getInfo` | `getArtistInfo` | `cache/ArtistAboutEnricher` (biografía y MBID) | REPLACE |
| `artist.getSimilar` | `getSimilarArtists` | `MixSeedStrategy`, `RadioStationGenerator`, `StashRadioEngine` | REPLACE |
| `artist.getTopTracks` | `getArtistTopTracks` | `MixSeedStrategy`, `mix/v2/MixPool`, `RadioStationGenerator`, `StashRadioEngine`, `MadeForYou` | REPLACE |
| `tag.getTopArtists` | `getTagTopArtists` | `mix/v2/MixPool`, `StashRadioEngine` | REPLACE |
| `tag.getTopTracks` | `getTagTopTracks` | `MixSeedStrategy`, `TagPoolBuilder`, `mix/v2/MixPool` | REPLACE |
| `user.getTopArtists`, `user.getTopTracks` | `getUserTopArtists`, `getUserTopTracks` | `StashMixRefreshWorker`, mediante `LastFmPersonas` | REPLACE |
| `user.getRecentTracks` | `getUserRecentTracks` y sus variantes firmadas o en JSON | `LastFmRecapRemote`, `feature/record/lastfm/LastfmPages` | REPLACE |
| `user.getInfo` | `getUserRegisteredAt` | `LastFmRecapRemote` | REMOVE-LATER |
| `user.getLovedTracks` | `getUserLovedTracks` | Nadie | REMOVE-LATER |

## 2. Tabla KEEP / REPLACE / REMOVE-LATER / UNKNOWN

- **KEEP:** se queda tal cual o con un cambio pequeño.
- **REPLACE:** se sustituye por un proveedor de Smart Mix y luego se retira lo de Last.fm.
- **REMOVE-LATER:** se borra en la fase 5, con su sustituto ya probado.
- **UNKNOWN:** necesita una decisión o más revisión.

### 2.1 Last.fm

| Pieza | Plan | Motivo y fase |
|---|---|---|
| `LastFmApiClient`: auth, scrobble y Now Playing | KEEP | Se le pone un candado que solo deja salir los cuatro métodos (fase 1). |
| `LastFmApiClient`: las lecturas y `setLoved` | REMOVE-LATER | Fallan al momento desde la fase 1. Se borran en la 5. |
| `LastFmScrobbler` | KEEP | Se reutilizan su cola, el candado y la espera. Se añade `scrobble_status` y un reintento con WorkManager (fase 1). |
| `LastFmSessionPreference` | KEEP | La sesión vive en un DataStore propio. Más adelante se puede cifrar (fase 1, opcional). |
| `LastFmApiException`, `LastFmRateLimitGate` | KEEP | También los usan las escrituras. |
| `app/di/LastFmCredentialsModule`: `apiKey` y `apiSecret` | KEEP | Se añade como fuente preferente la clave escrita en Ajustes, guardada con Android Keystore (fase 1). |
| `LastFmCredentialsModule`: `extraReadApiKeys` y `proxyUrl` | REMOVE-LATER | Son claves extra para lecturas y el proxy (Worker) de Stash. Hoy están vacías y sin lecturas no hacen falta. |
| `LastFmReadKeySelector`, `LastFmEnrichmentBackoff`, `LastFmCachedMiss`, `LastFmCacheKey`, `LastFmLookupRules` | REMOVE-LATER | Solo sirven a las lecturas. |
| `LastFmArtistInfo`, `LastFmTrackInfo`, `LastFmRecentTracks`, `LastFmPeriod`, `LastFmPersonas` | REMOVE-LATER | Son los modelos de las lecturas. |
| `LastFmSourcePreference` y `mix/LastFmRecommendationSource` | REPLACE | La mezcla «Recommended by Last.fm» pasa a ser Discover Mix y My Taste (fase 4). |
| `lastfm/recap/*` (7 clases) y `feature/listening/recap/lastfm/*` (3) | REPLACE | El recap sale del historial local. La fuente `LASTFM` se oculta en la fase 2 y se borra en la 5. |
| `feature/record/lastfm/*` (13 clases) | UNKNOWN | Importa a Tu registro el historial de Last.fm (`user.getRecentTracks`). Sin Pro deja de funcionar. Decisión 6.2. |
| `social/LikeDestinationDispatcher` (parte de Last.fm) y `social/LikedThereCheck` | REMOVE-LATER | Last.fm deja de recibir los «me gusta». Los demás destinos de esa clase se quedan. |
| `feature/settings/components/LastFmSection` | KEEP | Se queda: conectar, scrobbling y Now Playing sí o no, «solo el primer artista», «sincronizar ahora» y desconectar. Se añade la clave (fase 1). |
| `app/src/debug/.../DebugLastFmRecapUser` y `LastFmRecapDebugModule` | REMOVE-LATER | Herramienta de depuración del recap de Last.fm. |

### 2.2 Mezclas, radios y enriquecimiento

| Pieza | Plan | Motivo y fase |
|---|---|---|
| `radio/RadioEngine` y `RadioEngines` | KEEP | Son el contrato y el selector de motor. Smart Mix entra como un motor más y se conservan sus dos reglas de respaldo. |
| `radio/LastFmRadioEngine` y `RadioStationGenerator` (radio v1, «Stash Classic») | REPLACE | Se dejan de ofrecer cuando Artist Radio y Track Radio de Smart Mix estén probadas (fases 4 y 5). |
| `radio/v2/StashRadioEngine` | REPLACE | Solo cambian las llamadas a Last.fm, por candidatos de MusicBrainz, ListenBrainz y la biblioteca. Se mantienen el diseño y el respaldo de YouTube Music (fase 4). |
| `ext/ytmusic/.../YouTubeMusicRadioEngine` | KEEP | Es el motor de YouTube Music, dentro de la excepción de InnerTube. |
| `mix/MixSeedStrategy`, `mix/TagPoolBuilder`, `mix/v2/MixPool` | REPLACE | Sus llamadas a Last.fm pasan a proveedores de candidatos (fase 4). |
| `mix/MixGenerator`, `MixSlots`, `recs.ArtistFamilies`, `Freshness`, `DailyShuffle`, `DuplicateRules`, `GenreNormalizer`, `ArtistGenreRepository` | KEEP | Se reutilizan en Smart Mix. |
| `sync/workers/StashMixRefreshWorker` | REPLACE | Sus tops de Last.fm salen del historial local (fases 2 y 4). |
| `sync/workers/TagEnrichmentWorker`, `ArtistGenreWorker` | REPLACE | Pasan a usar las etiquetas de MusicBrainz (fase 3). |
| `sync/workers/TrackInfoEnrichmentWorker`, `ArtBackfillWorker` y la portada de reserva de `DownloadManager` | REPLACE | Pasan a Cover Art Archive y a la portada incrustada o local (fase 3). |
| `cache/ArtistAboutEnricher` (la interfaz) | KEEP | Se conserva el contrato. |
| `RealArtistAboutEnricher` | REPLACE | Hoy toma la biografía y el MBID de `artist.getInfo`, los enlaces de MusicBrainz y las imágenes de Spotify. Pasará a MusicBrainz más Wikipedia, Wikidata y Commons (fase 3). |
| `madeforyou/MadeForYou` y `app/di/MadeForYouConfigModule` | REMOVE-LATER | Ya está apagado (`PLAYLISTS_BASE_URL` vacío). También llama a Last.fm. |

### 2.3 Historial, escuchas y destinos

| Pieza | Plan | Motivo y fase |
|---|---|---|
| `core/media/.../ListeningRecorder` | KEEP | Es el «Playback Event Collector» del plan. |
| `ListeningEventEntity` y `ListeningEventDao` | KEEP | Se añade `scrobble_status` en una migración de Room (fase 1). |
| `TrackSkipEventEntity`, `TrackBlocklistEntity` | KEEP | Son las señales negativas de Smart Mix. |
| `ListeningHistoryRepository`, `ListeningStatsCalculator`, `RecapViewModel`, `RecapDeck` | KEEP | Son la base de las estadísticas y el recap locales (fase 2). |
| `youtube/YouTubeHistoryScrobbler` (`yt_scrobbled`) | KEEP | Lleva las escuchas al historial de la cuenta de YouTube del usuario, dentro de la excepción del 16 de diciembre. Es otro destino de salida y no lee nada para recomendar. |
| `listenbrainz/ListenBrainzApiClient`, `ListenBrainzSink`, `ListenSubmissionDao` | KEEP | Solo usan `1/validate-token` y `1/submit-listens`. El plan pide que enviar escuchas sea opcional y venga apagado; se comprueba en la fase 1. |
| `listen/ListenSinkCoordinator` | KEEP | Reparte Now Playing a los destinos. |

### 2.4 Fuentes abiertas y User-Agent

| Pieza | Plan | Motivo y fase |
|---|---|---|
| `musicbrainz/MusicBrainzClient` e `Impl` | KEEP | Ya tiene una cola con al menos 1000 ms entre peticiones (`MIN_INTERVAL_MS`) y reintenta los 503. Cambia el User-Agent (fase 3). |
| `backcover/CoverArtArchiveClient` | KEEP | Cambia el User-Agent (fase 3). |
| `backcover/DiscogsClient` | UNKNOWN | No está entre las fuentes del plan. Se usa para contraportadas. Decisión 6.3. |
| User-Agent `Stash/1.0` | REPLACE | Está en `MusicBrainzClientImpl`, `CoverArtArchiveClient`, `DiscogsClient` y `feature/record/art/OkHttpArtHttp`. Pasa a `AincradMusic/<versión> (https://github.com/Luxew/Aincrad-music)` (fase 3). |

### 2.5 Otros archivos que nombran Last.fm

La mayoría solo nombran Last.fm de pasada y siguen a la pieza que usan. Se revisan uno a uno en la fase 5, con una búsqueda de `lastfm` que debe quedar vacía salvo en lo KEEP.

| Módulo | Archivos | Qué hacen con Last.fm |
|---|---|---|
| `core/network` | `LogRedaction`, `ArtFallbackInterceptor` | Ocultan `sk`, `api_sig` y `token` en los registros. Usan las URL de imágenes de Last.fm como respaldo. |
| `core/common`, `core/ui` | `ArtUrlSizer`, `ArtUrlUpgrader`, `ArtSizeInterceptor`, `ArtistCredits`, `PlaylistSourceMarks`, `Color`, `ic_brand_lastfm.xml` | Tamaños de imagen de Last.fm, la marca de origen de las listas y el color de la marca. |
| `core/model` | `Track`, `ShareLinks` | Campos y enlaces. |
| `core/media` | `PlayerRepositoryImpl`, `StashPlaybackService`, `AutoBrowse`, `RecapAudio`, `RecapPreviewEngine`, `SizedArtBitmapLoader`, `YouTubeStreamResolver` | Menciones de origen y de portada. En `StashPlaybackService`, `updateNowPlaying` es de Discord, no de Last.fm. |
| `data/download` | `DownloadManager`, `AlbumArtCache`, `EmbedArtScaler`, `LosslessSource*` | La portada de reserva de `track.getInfo` (2.2) y URL de imágenes. |
| `data/ytmusic`, `data/lyrics` | `InnerTubeClient`, `KugouLyricsSource` | Comentarios y normalización de nombres. |
| `feature/home`, `feature/library`, `feature/sync`, `feature/search`, `feature/nowplaying` | Pantallas y textos | La tarjeta de la fuente Last.fm en Sincronización, los géneros y la ficha del artista. Siguen a `LastFmRecommendationSource` y a `ArtistAboutEnricher`. |
| `app` | `StashApplication`, `StashNavHost`, `StashScaffold`, `TopLevelDestination`, `AutomaticNetwork`, `CloudConfigModule`, `NpSpacingModule`, `data_extraction_rules.xml`, `baseline-prof.txt` | Arranca el scrobbler y define las rutas del recap y Tu registro. Excluye la sesión de las copias de seguridad. |

### 2.6 Piezas sociales y servidores de Stash

Todas están ya apagadas por interruptor (PR #4, #7, #8 y #19). Ninguna tiene una entrada en la interfaz.

| Pieza | Plan |
|---|---|
| `core/model/share/ShareLinks`, `core/data/share/ShareHttp`, `ShareConfig.STASH_WORKER_ENABLED` (mezclas y enlaces de compartir) | REMOVE-LATER |
| `core/data/listen/RoomClient` (Listen Together, Sessions) | REMOVE-LATER |
| `tipjar/DonationGoalRepository`, `TipJarRepository`, `supporter/SupporterRepository`, `SUPPORTERS_JSON_URL` | REMOVE-LATER |
| `app/di/WebLinkConfigModule`, `weblink/mirror/*`, `weblibrary/WebLibraryImporter`, `WEB_LINK_ENABLED`, `ACCOUNTS_ENABLED` y el alias `/link` del manifiesto | REMOVE-LATER |
| `stashShareLinksEnabled` y los hosts `stashfm.app` y `*.workers.dev` del manifiesto y de `app/build.gradle.kts` | REMOVE-LATER |

## 3. De la reproducción al scrobble

```
Reproductor (StashPlaybackService / Media3)
  └─ ListeningRecorder (core/media)
       • Cuenta solo el tiempo sonando: la mitad de la canción, entre 30 s y 4 min.
       • Al cambiar de canción antes del umbral → TrackSkipEventEntity (señal negativa).
       • Al empezar una canción → Now Playing:
            ├─ LastFmScrobbler.notifyNowPlaying → track.updateNowPlaying
            └─ ListenSinkCoordinator.notifyNowPlaying → otros destinos
       • Al cruzar el umbral → ListeningEventEntity (Room v83)
            columnas: track_id, started_at, scrobbled, yt_scrobbled, completed_at,
            origin_device, local_day, local_minute, listened_ms, played_from_*
            ├─ LastFmScrobbler (cola = scrobbled = 0, del más antiguo al más nuevo)
            │    • éxito → scrobbled = 1
            │    • canción borrada → scrobbled = 1      ← no se distingue
            │    • parámetros o recurso no válidos → scrobbled = 1   ← no se distingue
            │    • sesión no válida → desconecta Last.fm
            │    • red, 5xx, límite → se queda pendiente y reintenta con espera
            ├─ YouTubeHistoryScrobbler → historial de YouTube (yt_scrobbled)
            └─ ListenBrainzSink → 1/submit-listens (ListenSubmissionDao)
  └─ ListeningStatsCalculator / RecapViewModel → estadísticas y recap locales
```

**Disparadores del envío:**

- arranque de la app (`StashApplication` llama a `lastFmScrobbler.start()`);
- cada escucha nueva, porque el scrobbler observa cuántas hay pendientes;
- el botón «Sincronizar ahora» de Ajustes (`drainNow`).

**Lo que pide el plan y falta:**

- `scrobble_status`, con cuatro estados en vez del booleano;
- un reintento con WorkManager al volver la red;
- un identificador estable por evento para no duplicar. Hoy es el `id` de la fila, que ya es estable.

## 4. Credenciales

| Credencial | Origen | Se inyecta en | Estado hoy | ¿De quién? |
|---|---|---|---|---|
| Clave API de Last.fm | `lastfm.apiKey` de `local.properties` o la variable `LASTFM_API_KEY` | `BuildConfig.LASTFM_API_KEY` y de ahí `LastFmCredentialsModule` | Vacía: no hay `local.properties` con esa clave en esta copia, y ningún flujo de `.github/` define la variable | No se puede saber desde el repositorio. Stash la inyectaba desde los secretos de su CI de release ([copia archivada](upstream/stash/github/workflows/release.yml)), así que su clave nunca estuvo en el código. |
| Secreto de Last.fm | `lastfm.apiSecret` o `LASTFM_API_SECRET` | `BuildConfig.LASTFM_API_SECRET` | Vacío | Igual que la clave. |
| Claves extra de lectura | `lastfm.extraApiKeys` o `LASTFM_EXTRA_API_KEYS` | `BuildConfig.LASTFM_EXTRA_API_KEYS` | Vacías | REMOVE-LATER. |
| Proxy de Last.fm | `lastfm.proxyUrl` o `LASTFM_PROXY_URL` | `BuildConfig.LASTFM_PROXY_URL` | Vacío | Era un Worker de Stash (`stash-lastfm-proxy…workers.dev`). REMOVE-LATER. |
| Sesión del usuario | `auth.getSession` | DataStore propio (`LastFmSessionPreference`) | Solo existe si el usuario conecta su cuenta. Las copias de seguridad la excluyen (`data_extraction_rules.xml`). | Del usuario. |
| Cliente OAuth de spotDL | Constantes en `SpotifyAuthManager` | El flujo `client_credentials` de la Web API de Spotify | Presente en el código, heredado de Stash | De un tercero (spotDL). Decisión 6.1. |

**Si la clave antigua aparece.** Antes de usarla hay que saber si es de Stash (de su autor) o de Aincrad. Si es de Stash, no se usa sin permiso expreso. No se crea una clave nueva, porque exige Pro.

**Lo que puede acabar en los registros.**

- Las URL HTTP se registran a nivel BASIC solo en debug (`NetworkModule`).
- `LogRedaction` tapa en esas URL `sk`, `api_sig` y `token`, pero no `api_key`.
  - La clave API no es secreta (identifica la app), pero el plan pide no exponerla. Propuesta para la fase 1: añadir `api_key` a la lista.
- El secreto nunca viaja en una petición: solo firma.
- Los envíos son POST y BASIC no registra el cuerpo.
- `DiagnosticsRedactor` tapa `api_key` y los tokens en el paquete de diagnóstico.
- `LastFmScrobbler` registra la excepción de un fallo (`Log.w`), con el código y el mensaje de error de Last.fm, sin parámetros. Se comprueba con una prueba en la fase 1.

## 5. Interfaces de proveedores (propuesta, sin código)

| Interfaz | Responsabilidad | Implementaciones | Sustituye o envuelve |
|---|---|---|---|
| `ScrobbleDestination` | Now Playing y envío de una escucha, con su resultado: enviado, rechazado o reintentar. | Last.fm, ListenBrainz (opcional) y el historial de YouTube | Lo que hoy reparten `LastFmScrobbler` y `ListenSinkCoordinator`. |
| `IdentityResolver` | De una pista local a MBID de grabación, artista y release, con nivel de confianza. Orden: MBID propio, luego ISRC, luego título y artista normalizados. Nunca un homónimo solo por el nombre. | MusicBrainz | Lo nuevo de la fase 3. |
| `MetadataProvider` | Etiquetas, relaciones y géneros por MBID, con procedencia (fuente, id, fecha, confianza). | MusicBrainz y Wikidata | `TagEnrichmentWorker`, `ArtistGenreWorker`. |
| `ArtworkProvider` | Portada por MBID de release o release-group. Si no hay, nada: se queda la que había. | Cover Art Archive; después la incrustada o la local | `TrackInfoEnrichmentWorker`, `ArtBackfillWorker`, la reserva de `DownloadManager`. |
| `ArtistBioProvider` | Biografía e imagen, con idioma, URL, licencia y atribución. | Wikipedia, Wikidata y Commons | El proveedor de `RealArtistAboutEnricher`; el contrato `ArtistAboutEnricher` se queda. |
| `CandidateProvider` | Grabaciones candidatas a partir de una semilla: artista, canción, etiqueta o perfil. | Biblioteca local, relaciones de MusicBrainz y radio de ListenBrainz | Las llamadas a Last.fm de `MixPool`, `MixSeedStrategy`, `TagPoolBuilder` y `StashRadioEngine`. |
| `SmartMixEngine` | Puntúa, filtra y ordena según los pesos y la diversidad. Da una razón por canción. | Una | `LastFmRecommendationSource`, `RadioStationGenerator`. Se ofrece como un `RadioEngine`. |
| `MixRepository` | Guarda fecha, semilla, parámetros y candidatos. Al regenerar no pierde la mezcla anterior. | Room | Lo nuevo de la fase 4. |

Reglas comunes:

- cada proveedor tiene tiempo de espera, límite de frecuencia, caché y un corte automático si falla seguido;
- un 404 o una respuesta vacía nunca borra lo que ya hay.

## 6. Decisiones que necesita el propietario

1. **Credenciales de spotDL en `SpotifyAuthManager`.**
   - Son una credencial compartida de un tercero, en un repositorio público. AGENTS.md prohíbe las credenciales compartidas, y la excepción del 16 de diciembre solo cubre la cuenta de cada usuario.
   - Opciones:
     - **(a)** apagar el flujo `client_credentials` y dejar solo la sesión del usuario (`sp_dc`);
     - **(b)** que el propietario registre su propia app de Spotify y la configure en local, fuera de Git;
     - **(c)** mantenerlo, como decisión anotada.
   - Antes de decidir hay que medir qué deja de funcionar con (a).
2. **Tu registro › importar de Last.fm** (`feature/record/lastfm`, 13 clases). Sin Pro no puede leer el historial. Opciones:
   - **(a)** retirarlo en la fase 5;
   - **(b)** cambiarlo para importar una exportación propia del usuario (CSV o JSON), que el plan permite.
3. **Discogs.** No está entre las fuentes del plan. Hoy aporta contraportadas.
   - Mantenerlo como fuente de apoyo, con el User-Agent propio.
   - O retirarlo.
   - Releídas sus [condiciones](https://support.discogs.com/hc/en-us/articles/360009334593-API-Terms-of-Use) el 25 de diciembre: no se puede mostrar nada con más de seis horas y hay que poner «Data provided by Discogs» con enlace. La app ya cumple las dos cosas y deja apagarlo en Ajustes. La fase 3.1 lo mantiene.
4. **Aprobar la tabla de la sección 2.** Con eso empieza la fase 1.

## 7. Plan en commits pequeños

Cada línea es uno o varios PR a `feat/foundation`, con CI en verde. Ninguno borra nada hasta la fase 5.

| # | Commit | Fase | Pruebas |
|---|---|---|---|
| 1 | Candado en `LastFmApiClient`: solo los cuatro métodos salen. El resto devuelve un fallo sin red. | 1 | Una prueba JVM por método permitido y por método bloqueado, sin servidor. |
| 2 | Quien dependía de una lectura usa lo guardado o no muestra nada, nunca un error. | 1 | Pruebas de los workers con el cliente bloqueado. |
| 3 | Migración de Room de v83 a v84 con `scrobble_status`. Las filas con `scrobbled = 1` pasan a «enviado», porque no se sabe cuáles fueron rechazadas. | 1 | Prueba de migración y del mapeo. |
| 4 | El scrobbler escribe los cuatro estados y reintenta con WorkManager al volver la red. | 1 | Modo avión simulado: cada escucha se envía una sola vez. |
| 5 | Clave y secreto en Ajustes › Last.fm, cifrados con Android Keystore y con prioridad sobre el build. | 1 | Prueba del orden de prioridad. Ningún valor en los registros. |
| 6 | `api_key` entra en `LogRedaction`. Last.fm deja de ser destino de «me gusta». | 1 | Pruebas de `LogRedaction` y `LikeDestinationDispatcher`. |
| 7 | El recap y Tu registro solo usan el historial local, y la fuente `LASTFM` se oculta. | 2 | Las estadísticas cuadran con los eventos, también tras borrar historial. |
| 8 | User-Agent `AincradMusic/<versión>` en MusicBrainz, Cover Art Archive, Discogs y el arte de Tu registro. | 3 | Prueba del valor de la cabecera. |
| 9 | `IdentityResolver` y la caché con procedencia (migración de Room). | 3 | Nunca un homónimo, un 404 no borra nada, se respeta el límite de una petición por segundo. |
| 10 | Etiquetas de MusicBrainz y portadas de Cover Art Archive en los workers. | 3 | Pruebas de cada worker. |
| 11 | `ArtistBioProvider` con Wikipedia, Wikidata y Commons. | 3 | Licencia y atribución guardadas. |
| 12 | `CandidateProvider` y `SmartMixEngine` como `RadioEngine`. | 4 | Artist Radio y Track Radio válidas, y mezcla local con todo caído. |
| 13 | Los seis tipos, «Descubrimiento», el porqué y los controles. | 4 | Los criterios de SMART_MIX.md. |
| 14 | Etiqueta de referencia en Git y retirada de lo REMOVE-LATER aprobado. | 5 | Build limpio. La búsqueda de `lastfm` solo encuentra lo KEEP, y no queda ningún host de Stash. |

## 8. Riesgos e incógnitas

- **Clase compartida.** `LastFmApiClient` mezcla escrituras y lecturas en una sola clase. El candado del commit 1 debe probarse método por método, porque un fallo rompería el scrobbling.
- **Fallos ya silenciosos.** Con la clave vacía, muchas rutas ya fallan sin avisar. Al poner una clave, las lecturas volverían a intentarse hasta que exista el candado. Por eso **el candado va antes que la clave en Ajustes.**
- **Migración de `scrobbled`.** Las filas antiguas no dicen si se enviaron o se rechazaron. Se marcan como «enviado» para no reenviarlas.
- **Volumen de pruebas.** 161 archivos de prueba nombran Last.fm. Muchos se reescribirán o borrarán en la fase 5, y hay que vigilar que la cobertura de reproducción, biblioteca, Ajustes e historial no baje.
- **Radio sin Last.fm.** `StashRadioEngine` pierde su fuente principal de similitud. Hasta la fase 4, sus estaciones se apoyan en la radio de YouTube Music y en lo que tenga en caché.
- **Las fuentes cambian.** El endpoint de recomendaciones de ListenBrainz es experimental. Las políticas de Last.fm y MusicBrainz pueden cambiar: hay que releerlas al empezar cada fase.

## 9. Pruebas de regresión necesarias

- **Reproducción.**
  - Una escucha se registra al cruzar el umbral.
  - Con Last.fm apagado, desconectado o fallando, la reproducción sigue igual.
- **Ajustes.** Conectar y desconectar Last.fm, los interruptores y «Sincronizar ahora».
- **Historial.**
  - Las migraciones de Room de v83 en adelante.
  - Las estadísticas por periodo.
  - El recap local con la fuente `LASTFM` oculta.
- **Biblioteca y descargas.** Sin la portada de Last.fm, una descarga sigue teniendo portada (miniatura de YouTube o Cover Art Archive).
- **Radios.** Con el candado puesto, una estación sigue arrancando (respaldo de YouTube Music).
- **CI.** `unit`, `debug` y `native` en verde, con las cifras reales, en cada PR.
