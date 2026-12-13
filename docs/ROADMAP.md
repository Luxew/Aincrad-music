# Plan de implementación compartido

Estado: repositorio nuevo; revisión estática de nueve forks, no hay todavía compilación Android verificada ni integración. El prototipo de interfaz no es un reproductor funcional.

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
1. Conservar el historial y avisos GPL de Stash. Crear una rama de importación desde el commit fijado, incorporar mediante cherry-pick los commits de documentación/prototipo de Aincrad (resolver conflictos manualmente). Abrir PR; si hay historiales no relacionados, decidir estrategia de integración sin force-push.
2. Compilar sin modificaciones funcionales usando el toolchain declarado por Stash: Java 17, SDK 35, AGP 8.9.1, Kotlin 2.3.0, Media3 1.9.2; revisar NDK y CMake requeridos por sus workflows. No actualizar a ciegas.
3. Ejecutar gradlew :app:assembleDebug y testDebugUnitTest (en Windows gradlew.bat). Registrar resultados reales, no prometer que pasan.
4. Auditar dependencias, servicios externos, marca, OAuth/redirects y licencias; cambiar applicationId y nombre de manera controlada, usando una firma propia. Mantener espacio de nombres internos temporalmente.
5. Portar NerveGear UI y Link Start a Compose bajo feature o core:ui sin reemplazar el servicio de audio. Validar accesibilidad y navegación.

## v0.2 Cardinal Sync
Biblioteca local, identificadores de proveedor, sincronización autorizada, conversión de playlists con revisión de coincidencias dudosas, conflictos y backup. No asumir que Spotify o YouTube permiten sincronización bidireccional completa: validar capacidades, términos y permisos primero.

## v0.3 Dual Blades / Sword Skills
Conservar Media3 y el motor doble de Stash; comparar DSP de YumaPlayer y BitChord con pruebas A/B. Bit-perfect y AutoMix son modos incompatibles cuando hay DSP activo. Medir batería, latencia, estabilidad.

## v0.4 Yui / Party / Memory Crystal
Reconocimiento musical autorizado, letras con derechos adecuados, IA opcional, sincronización de dispositivos con emparejamiento y cifrado, copias de seguridad. KMP/TV/Wear OS después de Android estable.

## Entrega por fase
PR pequeño, revisión mutua, resultado de build y tests, notas de riesgos, atribuciones y pasos reproducibles. No usar archivos de medios del anime sin licencia. No publicar APK hasta una revisión de seguridad y pruebas de dispositivo.
