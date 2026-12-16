# Foundation v0.1 · procedencia y límites de la base

## Qué se integró

La fusión `450d6574a89920b4cc57edb6d7427b6a507ee4eb` tiene dos padres. El primero es Aincrad Music en `917d5fdda21bd4be71fd46c73f68c3a5e179ca25`. El segundo es [Luxew/Stash](https://github.com/Luxew/Stash/commit/b473b6e6fbfd2b15ca0f85b5172872f5deb6c4a6) con 3.487 commits alcanzables. Para que estos commits sigan siendo antecesores de `main`, usar **Create a merge commit** cuando se apruebe el PR. Un squash perdería esa relación.

El único conflicto fue el alta simultánea de `README.md`. Se mantuvo la portada de Aincrad y se guardó el archivo de Stash íntegro en [README.stash.md](../README.stash.md). Los enlaces de ese archivo a las políticas de colaboración originales corresponden ahora al [archivo de Stash](upstream/stash/). Allí se guardan asimismo su configuración del editor y [sus automatizaciones](upstream/stash/github/). Los flujos originales publicaban artefactos, usaban secretos o gestionaban el repositorio de origen. El [flujo de Aincrad](../.github/workflows/foundation.yml) solo lee el repositorio, compila, ejecuta pruebas y comprueba las bibliotecas ARM64. No sube APK ni firma releases.

Se comparó el contenido de `LICENSE`, los módulos Android, las fuentes, los recursos y las versiones de Gradle contra el segundo padre. No se cambiaron fuentes de reproducción, paquetes ni dependencias. La excepción de configuración está en [app/build.gradle.kts](../app/build.gradle.kts). Se quitó la firma debug compartida y se dejó que Android genere una clave de desarrollo local. El `debug.keystore` público de Stash permanece en su historial inmutable y está excluido del árbol actual por [.gitignore](../.gitignore). No reutilizarlo para firmar distribuciones.

Los otros ocho forks se consultaron en modo de lectura. En las revisiones exactas del [roadmap](ROADMAP.md), BitChord, Echo-Music, YumaPlayer, Meld, Natune, melo, Spotifeur y ArchiveTune devolvieron un archivo `LICENSE` con cabecera GPL versión 3. La revisión de la licencia de cada recurso o componente precederá a cualquier portado.

## Dependencias de compilación

| Componente | Revisión declarada y evidencia |
|---|---|
| Android | [Aplicación](../app/build.gradle.kts) con minSdk 26, compileSdk y targetSdk 35. [27 módulos](../settings.gradle.kts) y compilación incluida de `build-logic`. |
| Build | JDK 17, [wrapper Gradle 8.12](../gradle/wrapper/gradle-wrapper.properties), AGP 8.9.1, Kotlin 2.3.0, KSP 2.3.6. Repositorios Google, Maven Central y Gradle Plugin Portal para plugins. |
| Aplicación | [Catálogo de versiones](../gradle/libs.versions.toml) con Compose BOM 2026.03.00, Hilt 2.58, Media3 1.9.2, Room 2.7.1, WorkManager 2.10.1 y Tink 1.12.0. Estas son versiones declaradas. El grafo de ejecución puede resolver otras versiones transitivas. |
| Audio nativo | [core/media](../core/media/build.gradle.kts) fija NDK 27.0.12077973 y CMake 3.22.1. Tuning usa las cabeceras de Signalsmith con el parche descrito en [CMakeLists.txt](../core/media/src/main/cpp/CMakeLists.txt). |
| Extensiones | [Mornye](../core/mornye/rust/README.md) necesita libclang, Rust 1.100.0 y cargo-ndk 4.1.2 según la [CI original](upstream/stash/github/actions/setup-mornye-rust/action.yml). El [lockfile](../core/mornye/rust/Cargo.lock) fija `rawnaldclark/stash-desktop` en `2e947437a840fb6882fc9b07a77d65319a9d9962`. El APK debug incluye por defecto arm64-v8a, armeabi-v7a y x86_64 para esta biblioteca. `-Pstash.mornye=skip` omite el módulo nativo y solo sirve de diagnóstico. |

## Identidad, cuentas y conexiones antes de distribuir

Esta rama reproduce una base técnica de Stash para evaluarla. Evitar abrirla con cuentas reales. Su [política de privacidad](../PRIVACY.md) y [arranque](../app/src/main/kotlin/com/stash/app/StashApplication.kt) describen tareas de red y comprobaciones de actualizaciones incluso sin una sesión iniciada.

| Superficie | Qué revisar antes de habilitarla en Aincrad |
|---|---|
| Identidad y actualizaciones | En `feat/foundation-identity` la app se instala como `com.luxew.aincradmusic` (`.debug` en desarrollo) con el nombre Aincrad Music en el lanzador y en las 16 carpetas de idioma. El espacio de nombres del código sigue siendo `com.stash.app`. El atajo «Reanudar reproducción» y el perfil base apuntan al nuevo paquete. El comprobador de actualizaciones queda apagado (`UpdateCheckWorker.RELEASE_CHANNEL_ENABLED`) porque leía las releases de Stash, que son otra app. Pendiente: firma de distribución propia, canal de releases de Aincrad y textos de la interfaz que siguen diciendo Stash. |
| Conexiones automáticas al arrancar | En `feat/foundation-isolation`, [`AutomaticNetwork`](../app/src/main/kotlin/com/stash/app/startup/AutomaticNetwork.kt) apaga las seis tareas que, con la configuración por defecto de la build, llegan a un servidor en el arranque sin acción del usuario: los tokens de YouTube (BotGuard), el calentamiento de `music.youtube.com`, la precarga de yt-dlp (GitHub y YouTube), su actualización diaria (también se cancela si quedó programada), las fotos de artistas (`music.youtube.com`) y las mixes compartidas seguidas. Sin claves ni vinculación no hacen nada Last.fm, el relay lossless con su índice de add-ons ni el enlace web. Siguen funcionando las acciones del usuario: buscar, reproducir, descargar y sincronizar. Pendiente: revisar una por una si alguna debe volver y retirar las fuentes que AGENTS.md no admite. |
| Enlaces verificados | Los hosts de Stash (`stashfm.app` y `stash-share.rawnaldclark.workers.dev`) no se verifican para Aincrad: su `assetlinks.json` nombra `com.stash.app`. En `feat/foundation-stash-services` ningún filtro lleva `android:autoVerify`, así que instalar la app no pide ese archivo, y los enlaces de compartir pasan al alias `.ShareLinksAlias`, apagado en release y debug (`stashShareLinksEnabled`). Se abren en el navegador. |
| Sesiones de música | [core/auth](../core/auth/src/main/kotlin/com/stash/core/auth/) y el README original documentan cookies de Spotify y YouTube Music. El almacenamiento cifrado por sí solo no autoriza su uso. Aislar esas rutas, la automatización de Discord y las fuentes de descarga heredadas. En `feat/foundation-sources-off` se apagan yt-dlp (`YtDlpManager.ENABLED = false`: descargas, búsqueda de respaldo, reintentos de reproducción, precarga y actualización diaria), Qobuz directo (`QobuzConfig.DEFAULT`: catálogo, inicio de sesión y URLs firmadas) y los tokens PO de YouTube (`PoTokenMinter.None`, sin BotGuard). El ffmpeg incluido se sigue desempaquetando sin red, porque lo usan la medición de volumen, las etiquetas y Mornye. Siguen pendientes InnerTube y las cookies. Para Cardinal Sync validar OAuth, permisos y operaciones admitidas por proveedor antes de habilitar cuentas. |
| Backends y secretos | En `feat/foundation-accounts-off` se apagan en release y debug el enlace web con `sync.stashfm.app` y las cuentas de Stash (`WEB_LINK_ENABLED`, `ACCOUNTS_ENABLED` y el alias `/link` del manifiesto). En `feat/foundation-stash-services` se vacía `SUPPORTERS_JSON_URL`: Home ya no pide la lista de donantes al *tip jar* de Stash en cada arranque, y se retira el permiso de cámara, que solo usaba el escáner del enlace web. En `feat/foundation-stash-backends` se apagan las listas «Made for you» (`PLAYLISTS_BASE_URL` vacío; en debug, solo un Worker propio de `local.properties`) y el Worker de compartir de Stash (`ShareConfig.STASH_WORKER_ENABLED = false`: mixes, enlaces de canción, Listen Together, Sessions, Community y la meta de donaciones). Los clientes fallan sin hacer peticiones; la interfaz de Stash que los ofrece se sustituye en el paso 5. Revisar también la telemetría de red, las extensiones y los servicios de letras. No pasar secretos de Last.fm u otros proveedores a BuildConfig ni reutilizar infraestructura ajena. |
| OAuth y enlaces | [Manifest](../app/src/main/AndroidManifest.xml) con redirecciones de OneDrive y Dropbox, esquema `stash` y dominios de Stash. Verificar las URI registradas y la asociación de paquete y certificado para Google Drive al cambiar la identidad. |

## Compatibilidad ARM64

Se ejecutó [check-elf-alignment.py](../tools/check-elf-alignment.py) sobre los binarios locales y los AAR descargados por Gradle para depuración. Cada fila resume el resultado de inspeccionar las cabeceras ELF. El script devuelve 1 si algún segmento de carga falla la comprobación de 16 KiB.

| Procedencia | Bibliotecas ARM64 | Alineación observada | Resultado |
|---|---|---|---|
| `app/src/main/jniLibs` | `libc++_shared.so` | 16 KiB | Pasa |
| `data/download/src/main/jniLibs` | `libqjs.so` | 64 KiB | Pasa |
| `org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1` | `libffmpegJNI.so` | 16 KiB | Pasa |
| `io.github.junkfood02.youtubedl-android:ffmpeg:0.17.2` | `libffmpeg.so`, `libffprobe.so` | 4 KiB | Fallan ambas |
| `io.github.junkfood02.youtubedl-android:library:0.17.2` | `libpython.so` | 4 KiB | Falla |

Para repetirlo, ejecutar `python tools/check-elf-alignment.py --only /arm64-v8a/ <archivo.aar>` por cada dependencia o pasar el APK completo. Las tres excepciones de 4 KiB se muestran como advertencia en la validación de Foundation y bloquean la distribución. Las bibliotecas propias deben pasar siempre. Antes de publicar se debe decidir qué integraciones conservar, retirar los binarios innecesarios o usar versiones compatibles y repetir la prueba sobre el APK sin excepciones. No se modificaron las dependencias para obtener este resultado.

## Atribuciones y pruebas pendientes

Stash © 2026 Rawnald Clark se declara GPL-3.0-or-later en su [aviso original](../README.stash.md#license). Se conservan la [GPL](../LICENSE), los avisos MIT de [Signalsmith Linear](../core/media/src/main/cpp/third_party/signalsmith-linear/LICENSE.txt) y [Stretch](../core/media/src/main/cpp/third_party/signalsmith-stretch/LICENSE.txt), así como los avisos SIL OFL de [Inter](../feature/record/src/main/assets/record-fonts/OFL-Inter.txt) y [Space Grotesk](../feature/record/src/main/assets/record-fonts/OFL-SpaceGrotesk.txt).

Antes de distribuir, completar el inventario de binarios y licencias de FFmpeg, yt-dlp, QuickJS, runtimes nativos, fuentes, marcas, imágenes y muestras de prueba. Medir en hardware ARM64 el arranque sin red, navegación con TalkBack, reducción de movimiento, foco e interrupciones de audio y protección de cuentas. La alineación de segmentos ELF por sí sola no demuestra funcionamiento en el dispositivo. Los resultados de esta revisión están en [HANDOFF.md](HANDOFF.md).
