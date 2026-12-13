# Aincrad Music

Reproductor musical open source en desarrollo, inspirado en interfaces de inmersión virtual de Sword Art Online. Proyecto independiente y no oficial.

## Estado
Foundation v0.1 en validación. La base Android procede de [Luxew/Stash en b473b6e](https://github.com/Luxew/Stash/commit/b473b6e6fbfd2b15ca0f85b5172872f5deb6c4a6) y conserva su estructura Gradle y su interfaz. Desde `feat/foundation-identity` se instala como Aincrad Music con el identificador `com.luxew.aincradmusic` (`com.luxew.aincradmusic.debug` en depuración), separada de Stash. El código mantiene por ahora el espacio de nombres `com.stash.app`. El prototipo web sigue usando datos ficticios y no reproduce audio ni conecta cuentas.

**Solo para validar la compilación.** La base heredada puede iniciar conexiones externas al abrirse y contiene integraciones mediante cookies. No conectes cuentas ni distribuyas el APK. La sincronización autorizada de Aincrad Music está pendiente.

## Compilación y pruebas
Usa JDK 17, Android SDK 35, Build Tools 35.0.0, NDK 27.0.12077973 y CMake 3.22.1. Para el APK completo se necesitan además [Rust, cargo-ndk y libclang](core/mornye/rust/README.md). Configura `JAVA_HOME` y `ANDROID_HOME`. La firma debug la genera Android en cada máquina.

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat testDebugUnitTest --continue
```

En Linux usa `bash gradlew` en lugar de `.\gradlew.bat`. Consulta los [resultados y bloqueos](docs/HANDOFF.md) y el [flujo de validación](.github/workflows/foundation.yml).

## Documentación
- [Diseño NerveGear UI](docs/DESIGN.md)
- [Roadmap y repositorios de referencia](docs/ROADMAP.md)
- [Instrucciones para Codex](AGENTS.md)
- [Estado de transferencia y próxima tarea](docs/HANDOFF.md)
- [Auditoría de la base Android y atribuciones](docs/FOUNDATION.md)
- [Prototipo web](prototype/index.html): descargar y abrir localmente.

## Licencias
Stash © 2026 Rawnald Clark y colaboradores, bajo [GPL-3.0 o posterior](LICENSE). Se conservan el [README y los créditos originales](README.stash.md), los [avisos de privacidad de Stash](PRIVACY.md), sus [documentos de colaboración y automatizaciones archivadas](docs/upstream/stash/) y las licencias de terceros. Los recursos del anime aportados como referencia no se redistribuyen.
