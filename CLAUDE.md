# Aincrad Music — colaboración de desarrollo

## Identidad y objetivo
Aincrad Music es un reproductor Android open source inspirado en la experiencia de inmersión de SAO, no una app oficial. Mantener el nombre visible Aincrad Music y el applicationId objetivo com.luxew.aincradmusic. GitHub: Luxew/Aincrad-music. El dueño decide el alcance y aprueba cambios de identidad.

## Leer primero
- docs/DESIGN.md: especificación visual y flujo de Link Start.
- docs/ROADMAP.md: fases, repositorios y controles de calidad.
- prototype/index.html: demostración web de interfaz, sin servicios musicales reales.

## Trabajo compartido ChatGPT / Claude Code
- Antes de comenzar: git status, git log -5 --oneline, revisar esta guía y los archivos afectados. No asumir que la otra herramienta está trabajando en tiempo real.
- Una rama por tarea (feat/, fix/, design/, chore/). No hacer force-push, borrar ramas ajenas, revertir cambios ajenos ni tocar los nueve forks de referencia. No publicar releases ni activar servicios sin autorización.
- Si el árbol contiene cambios no propios, preservarlos. Registrar decisiones, pruebas ejecutadas, archivos tocados y pendientes en el PR o en docs/HANDOFF.md si procede.
- ChatGPT: diseño, especificaciones, revisión de cambios, propuesta de pruebas. Claude Code: implementación local, refactorización, compilación, pruebas y commits revisables. Roles flexibles según disponibilidad; ninguna herramienta debe afirmar que otra ejecutó algo sin evidencia.
- No fusionar ocho aplicaciones completas. Partir del historial de Stash en una rama de importación, conservar licencias y atribuciones, aplicar estos archivos de diseño sobre esa base y verificar compilación antes de refactorizar.
- La primera versión nativa conserva la estructura Gradle original de Stash. No renombrar todos los paquetes ni actualizar todas las dependencias a la vez.
- Kotlin, Compose, Media3, Room, WorkManager. Un solo motor de reproducción. Usar fuentes y APIs autorizadas; no incorporar bypass de DRM, credenciales compartidas, cookies inseguras ni mecanismos no autorizados. La sincronización depende de permisos y políticas de cada servicio.
- Prohibido guardar tokens, claves de firma, cuentas o secretos en Git. Usar configuración local y Android Keystore donde corresponda.
- No distribuir el vídeo, los iconos de referencia ni audio/logotipos de SAO sin comprobar derechos. Crear recursos vectoriales propios, sin copiar material protegido. Mantener atribuciones GPL y avisos de terceros; revisar licencias individuales antes de reutilizar código.
- Los datos del prototipo son ficticios; no presentar la demo como app funcional ni marcar comprobaciones como exitosas sin resultados reales.
- Pruebas mínimas: compilación original de Stash, pruebas unitarias, modo offline, navegación accesible, reducción de movimiento, interrupción de audio, compatibilidad ARM64 y seguridad de cuentas.
