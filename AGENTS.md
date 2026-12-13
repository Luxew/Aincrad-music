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
