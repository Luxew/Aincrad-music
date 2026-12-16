# Aincrad Music — instrucciones para Codex

## Identidad y objetivo
Aincrad Music es un reproductor Android open source inspirado en la experiencia de inmersión de SAO, no una app oficial. Mantener el nombre visible Aincrad Music y el applicationId objetivo com.luxew.aincradmusic. GitHub: Luxew/Aincrad-music. El dueño decide el alcance y aprueba cambios de identidad.

## Leer primero
- docs/DESIGN.md: especificación visual y flujo de Link Start.
- docs/ROADMAP.md: fases, repositorios y controles de calidad.
- prototype/index.html: demostración web de interfaz, sin servicios musicales reales.

## Flujo de trabajo con Codex
- Antes de comenzar: git status, git log -5 --oneline, revisar esta guía y los archivos afectados. No asumir que la otra herramienta está trabajando en tiempo real.
- Una rama por tarea (feat/, fix/, design/, chore/). No hacer force-push, borrar ramas ajenas, revertir cambios ajenos ni tocar los nueve forks de referencia. No publicar releases ni activar servicios sin autorización.
- Si el árbol contiene cambios no propios, preservarlos. Registrar decisiones, pruebas ejecutadas, archivos tocados y pendientes en el PR o en docs/HANDOFF.md si procede.
- Codex es el agente principal de implementación, refactorización, compilación y pruebas. ChatGPT puede apoyar en diseño, planificación y revisión cuando el propietario lo solicite. No asumir que otra herramienta ejecutó tareas sin evidencia.
- No fusionar los nueve proyectos completos. Importar únicamente la base de Stash desde el commit fijado en docs/ROADMAP.md en una rama de trabajo basada en main, preservando ambos historiales, licencias, atribuciones y documentación existente. Si hay historiales no relacionados, revisar la integración en una rama separada, resolver conflictos explícitamente y abrir un PR. No reescribir main. Verificar compilación antes de refactorizar.
- La primera versión nativa conserva la estructura Gradle original de Stash. No renombrar todos los paquetes ni actualizar todas las dependencias a la vez.
- Kotlin, Compose, Media3, Room, WorkManager. Un solo motor de reproducción. Usar fuentes y APIs autorizadas; no incorporar bypass de DRM, credenciales compartidas, cookies inseguras ni mecanismos no autorizados. La sincronización depende de permisos y políticas de cada servicio.
- Prohibido guardar tokens, claves de firma, cuentas o secretos en Git. Usar configuración local y Android Keystore donde corresponda.
- No distribuir el vídeo, los iconos de referencia ni audio/logotipos de SAO sin comprobar derechos. Crear recursos vectoriales propios, sin copiar material protegido. Mantener atribuciones GPL y avisos de terceros; revisar licencias individuales antes de reutilizar código.
- Los datos del prototipo son ficticios; no presentar la demo como app funcional ni marcar comprobaciones como exitosas sin resultados reales.
- Pruebas mínimas: compilación original de Stash, pruebas unitarias, modo offline, navegación accesible, reducción de movimiento, interrupción de audio, compatibilidad ARM64 y seguridad de cuentas.

## Primera tarea
Leer docs/HANDOFF.md y ejecutar Foundation v0.1 en una rama independiente. Verificar el entorno real (JDK, SDK, NDK, Gradle y espacio disponible); si falta algo, registrar el bloqueo y no afirmar que la compilación pasó. No iniciar la integración de los demás motores ni implementar funciones nuevas antes de establecer una compilación base reproducible. Actualizar el handoff con comandos, resultados, commits y siguiente acción.

## Progreso (16 de diciembre de 2026)
Resumen de dónde está Foundation v0.1. Los comandos, resultados reales y commits están en docs/HANDOFF.md. Actualizar esta sección al cerrar cada tarea.

- **Ramas.** `feat/foundation` integra Stash (`b473b6e`) y es la base de trabajo. Está en `2e84e31` y llega a `main` por el PR #1, que sigue abierto. Las tareas van en ramas propias con PR contra `feat/foundation`, fusionados con «Create a merge commit».
- **Pasos 1 a 3 del roadmap: hechos en CI, no en Windows.** Importación con historial y avisos GPL, compilación con el toolchain de Stash, `:app:assembleDebug` y `testDebugUnitTest`. GitHub Actions compila el APK debug y ejecuta 12.248 pruebas JVM y las pruebas nativas. En Windows falta Rust, cargo-ndk y libclang para el APK completo, y `SignalPathExplainerTest` y `AddonStreamCheckPlayerTest` fallaron allí, pero pasan en Actions.
- **Paso 4 (auditoría e identidad): en curso.**
  - Hecho: `applicationId` `com.luxew.aincradmusic` y nombre visible (PR #2); conexiones automáticas de Stash apagadas al arrancar (PR #3); enlace web y cuentas de Stash apagados (PR #4); *tip jar* de Home, verificación de App Links, enlaces de compartir de Stash y permiso `CAMERA` apagados (PR #7); Worker de compartir de Stash (mixes, enlaces de canción, Listen Together, Sessions, Community y meta de donaciones) y «Made for you» apagados, con los clientes fallando al momento y sin petición (PR #8).
  - En revisión (PR #10, `feat/foundation-sources-off`, sobre `2e84e31`): yt-dlp (descargas, búsqueda de respaldo, reintentos de reproducción, precarga y actualización diaria), Qobuz directo (catálogo, inicio de sesión y URLs firmadas) y los tokens PO de YouTube (BotGuard) apagados. Una cuenta de Qobuz ya guardada solo se puede desconectar. El ffmpeg incluido se sigue desempaquetando al arrancar, sin red, para la medición de volumen, las etiquetas y Mornye. Los cambios los dejó sin commit otra sesión; esta los revisó y corrigió (una prueba que no compilaba y ffmpeg sin preparar). En la ejecución 27 pasan debug y native; unit falló en dos pruebas de Home que esperaban Qobuz encendido, ya corregidas.
  - Falta: firma propia (la build ya la lee de `keystore.properties` o `STASH_KEYSTORE_*`; falta la keystore del propietario). El propietario debe decidir si Aincrad admite InnerTube, la API no pública de YouTube Music con la que se busca y reproduce, y las cookies de YouTube y Spotify de `core/auth`. Retirar del APK youtubedl-android, QuickJS y el código de Qobuz y BotGuard, que siguen ahí apagados, exige otro ffmpeg.
  - La interfaz de Stash aún ofrece compartir, Listen Together, Sessions, Community, «Made for you» y la píldora de donantes; al usarlas fallan como sin conexión. Se quitan con el paso 5, que sustituye esas pantallas.
- **Paso 5 (NerveGear UI y Link Start): sin empezar.**
- **CI.** Caché de descargas de Gradle y de Robolectric (PR #5) contra los `429` de Maven Central. El primer intento de un PR nuevo aún descarga todo. `CloudUploadsTest`, `ResolvedManifestCrossfadeTest` y `MornyeKeeperTest` fallan a veces (las dos primeras se arreglan en el PR #9, abierto); antes de tocarlas, mirar si hay una rama o PR abierto que ya las esté arreglando.
- **Bloqueos para distribuir el APK.** Sin firma propia. `libffmpeg`, `libffprobe` y `libpython` llevan alineación de 4 KiB en ARM64. Nada se ha probado en un dispositivo: arranque sin red, qué se reproduce sin yt-dlp ni tokens PO, TalkBack, reducción de movimiento ni interrupciones de audio.
- **Siguiente paso.** Fusionar `feat/foundation-sources-off` si su CI pasa. Con eso, del paso 4 quedan la firma propia y la decisión sobre InnerTube y las cookies, que dependen del propietario. Después, el paso 5.
