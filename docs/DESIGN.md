# NerveGear UI — diseño híbrido v0.2

## Referencias y decisión
El propietario aportó una lámina SAO Icons v3.000 (iconos dorados/grises, siluetas blancas, botones circulares de doble contorno, confirmación azul y cancelación magenta) y un vídeo Link Start de 22,55 s a 1272×720, ~30 FPS. Se combinan con el concepto previo de Aincrad Music: reproductor musical moderno, tarjetas de álbumes, mini reproductor, barras de estado y temas. No incluir los archivos originales en el repositorio sin verificar derechos.

## Lenguaje visual
Tema predeterminado Aincrad Original: fondo #F1F3F5, panel #FFFFFF, texto #343D43, secundario #65727A, bordes #CDD5DB (ventanas, tarjetas y divisores), bordes de control #727E86 (botones, campos, chips e interruptores), dorado #EAA600 (selección), gris carbón #484848, confirmación #287FA8, cancelación #B72559. Diagnósticos de arranque: #00A9D7, #A4E9F1, #A69BD8, verde menta. Tema Black Swordsman: fondo #0B1119, panel #19232E, texto #F2F6FA, bordes de control #75838F, acento dorado y cian. El borde de un control mantiene 3:1 o más sobre todos los fondos de su tema. Reservar el arcoíris para Link Start; no sobrecargar la biblioteca.
- Ventanas limpias con borde fino, divisores, esquinas discretas 4–12 dp; efecto cristal solo donde no perjudique contraste.
- Iconos propios, simples, circulares (48 dp mínimo de toque), seleccionado dorado y doble anillo, inactivo gris. No depender solo del color para comunicar selección.
- Tipografía de títulos condensada/futurista con licencia válida; cuerpo legible, escalado de fuente. Usar system sans provisional.
- Barra de progreso inspirada en HP: tiempo de reproducción, no salud; etiquetas y controles accesibles. Portadas musicales mantienen sus colores originales.
- Menú vertical de iconos y panel contextual, inspirado en SAO. En móvil: 56–64 dp de ancho cuando desplegado, contenido restante; en pantallas pequeñas puede colapsarse. Con el móvil en horizontal el menú va siempre al lado, aunque el usuario lo haya puesto abajo. Mini-player fijo inferior; vista de reproducción completa con arte, cola, letras y controles. En tablet/PC panel lateral y detalle.
- Animaciones de panel 160–240 ms, sin bloquear acciones. Respetar ajustes de reducción de movimiento y contraste; evitar destellos intensos.

## Navegación
Status: perfil, historial y estadísticas; Inventory: canciones, playlists, álbumes y archivos autorizados; Explore: búsqueda y descubrimiento; Skills: ecualizador, transiciones y calidad; Party: sesiones y dispositivos; System: cuentas, sincronización, privacidad, apariencia y actualizaciones. El usuario elige tema y si muestra etiquetas de fantasía o nombres convencionales.

## Inicio Link Start
Referencia observada: visor oscuro inicial, transición a negro/blanco, explosión radial multicolor, anillos de diagnóstico celestes/violetas, ventanas azules y túnel de inmersión azul. Adaptación original sin personajes, metraje, voces ni logotipos del anime.
| Etapa | Modo cinemático orientativo |
|---|---|
| Visor NerveGear y Link Start | 0–4 s |
| Fundido a blanco | 4–6 s |
| Prismas y rayos multicolor | 6–9 s |
| Diagnósticos circulares | 9–13 s |
| Idioma / sesión local / perfil | 13–18 s |
| Welcome to Aincrad Music | 18–20 s |
| Túnel cian y entrada a Inventory | 20–22,55 s |
Modo estándar 2–4 s como objetivo, cinematográfico opcional; botón Saltar siempre disponible, modo reducido con fundido breve. Los estados de arranque reales (base de datos, audio, biblioteca local, sesión, red) son asíncronos; no inventar OK ni exigir sesión de Spotify/YouTube para entrar. Indicar modo offline o errores recuperables. No pedir credenciales dentro de animaciones.
Implementación nativa: Canvas/Compose, animaciones basadas en tiempo y lifecycle; Android SplashScreen solo como arranque breve, secuencia propia después de splash. Render 60 FPS objetivo y hasta 120 Hz cuando resulte viable. Medir batería y jank en el POCO X7 Pro; no prometer 120 FPS sin medición.

## Criterios de aceptación
- Identidad reconocible con los dos temas y coherencia entre iconos, menús, diálogos y reproductor.
- Saltar y reducir movimiento no bloquean navegación; no se recrean destellos agresivos.
- TalkBack, escalado de texto, controles táctiles y contraste adecuados.
- El prototipo usa datos ficticios; implementar reproducción real y persistencia en fases posteriores.
