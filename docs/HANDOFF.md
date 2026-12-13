# Transferencia a Codex — Aincrad Music

Fecha: 2026-12-13. El propietario ha decidido continuar la implementación en Codex. AGENTS.md es la guía principal.

## Estado comprobado
- Los nueve forks de referencia existen en Luxew; revisiones fijadas en docs/ROADMAP.md. Auditoría estática de arquitectura, licencias principales GPL-3.0, dependencias y archivos seleccionados.
- Aincrad-music contiene documentación y prototype/index.html, no una aplicación Android importada. La demo no reproduce audio, no conecta cuentas y usa datos ficticios.
- No hay build ni pruebas Android verificadas.
- docs/DESIGN.md es la referencia visual: dorado/gris, paneles blancos, iconos circulares, tema Black Swordsman y secuencia Link Start de referencia de 22,55 s. Los medios originales aportados en chat no están en GitHub; si se necesitan, solicitar referencias al propietario. No redistribuirlos sin permiso.
- Objetivo: Android primero, paquete com.luxew.aincradmusic; preservar base Stash y no duplicar motores. Mantener sincronización de Spotify y YouTube Music en la medida autorizada por cada servicio.

## Tarea inmediata: Foundation v0.1
1. Leer AGENTS.md, README.md, DESIGN.md y ROADMAP.md; comprobar git status y HEAD, permisos y entorno de compilación.
2. En rama feat/foundation, integrar historial de Stash fijado en b473b6e6fbfd2b15ca0f85b5172872f5deb6c4a6 sin destruir el historial de main; preservar documentación y avisos. Revisar conflictos y workflows antes de ejecutar o publicar. No escribir en los forks.
3. Comprobar JDK 17, SDK 35, NDK 27.0.12077973 y CMake 3.22.1 según configuración original; confirmar necesidades reales en workflows. Ejecutar gradlew :app:assembleDebug y testDebugUnitTest (gradlew.bat en Windows). Registrar salida, errores y dependencias faltantes.
4. Entregar rama/PR revisable con resultados reales y lista de bloqueos. No iniciar portado de otros proyectos hasta validar la base.
5. Después, identidad de paquete/firma, NerveGear UI y Link Start nativos según roadmap. Mantener recursos originales de terceros fuera de distribución hasta revisar derechos.

## Comunicación
Actualizar este documento al concluir cada fase con fecha, rama, commit, pruebas y siguiente tarea. No afirmar que un agente externo trabaja simultáneamente. No publicar releases ni fusionar cambios destructivos sin autorización.
