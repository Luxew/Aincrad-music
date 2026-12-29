# Aincrad Music · registro de Foundation v0.1

## 28 de diciembre de 2026 · `feat/modo-horizontal`: la app con el móvil girado (Claude Code)

### Punto de partida

- Sale de `feat/foundation` (`f11aac8d5`), con la letra grande ya fusionada (PR #94). Su CI pasó en la ejecución 115: 12.755 pruebas, 0 fallos, 4 omitidas.
- Un móvil girado tiene unos 360 dp de alto. Casi todas las pantallas estaban pensadas para 640 o más.

### Qué fallaba

- Reproductor: bajo su barra quedan unos 256 dp, y el título, la barra de progreso y los controles pedían unos 290. La carátula desaparecía y los botones se salían por abajo.
- Álbum, playlist, mezcla y enlaces compartidos: la portada ocupaba todo el ancho, el doble de lo que mide la pantalla de alto. El título y «Reproducir» no se veían sin desplazar.
- Menú abajo: dejaba a la página unos 168 dp.
- Cuadrículas: dos tarjetas por fila, cada una casi tan alta como la pantalla.
- Recap: láminas pensadas para unos 440 dp de alto, cortadas y sin desplazamiento.
- El minirreproductor podía quedar debajo de la cámara, si está en un lado.

### Cambios

- Piezas nuevas en `core/ui` (`com.stash.core.ui.layout`):
  - `WindowShape` y `windowShape()`: `TALL` desde 480 dp de alto, `SIDEWAYS` si es más baja y mide 560 dp de ancho o más, y `SHORT` para lo demás, como media pantalla dividida.
  - `scrollsWhenCut()`: se desplaza solo si no cabe. Cuando cabe no toca los gestos, así que bajar el reproductor con el dedo sigue igual.
  - `CoverHeader` y `CoverFade`: la portada sobre los textos, o al lado con el móvil girado.
  - `CardCells` y `TileRows`: dos, tres o cuatro columnas en vertical, como estaban, y las que quepan en horizontal.
- Reproductor: la carátula a la izquierda y los controles a la derecha, algo más juntos. La letra en directo ocupa el sitio de «A continuación». Con la letra completa, los controles a la izquierda y la letra a la derecha, con toda la altura. La carátula a pantalla completa y su botón no salen en horizontal.
- Menú NerveGear: siempre al lado con el móvil girado, y la sección abierta queda a la vista si no caben las seis. El texto de Ajustes lo dice.
- Portada al lado de los textos en álbum, playlist, canciones que te gustan, mezcla de Tu registro, álbum de Búsqueda, y playlist, canción o enlace compartidos.
- Biblioteca: las pestañas van en la misma línea que los iconos. Cuadrículas de Biblioteca, Inicio, Búsqueda, Sincronizar, el creador de mezclas y la hoja de radio.
- Ficha de artista: la foto baja de 340 a 240 dp.
- Recap: los botones van al lado de la lámina. Una lámina que no cabe se desplaza y no pasa sola a la siguiente, igual que el test sin responder.
- Calendario de escuchas: el mes no pasa de 400 dp de ancho.
- Mensajes centrados de Búsqueda, Descargas, canciones que te gustan, Tu registro, enlaces compartidos y Diagnóstico: se desplazan si no caben. Los de Búsqueda dejan sitio al minirreproductor.

### Lo que también cambia en vertical

- Los mensajes centrados de Búsqueda quedan un poco más arriba, porque ya cuentan con el minirreproductor.
- Una ventana de menos de 480 dp de alto, como media pantalla dividida, usa también las versiones bajas.
- En un móvil de menos de 600 dp de alto, la portada de una página no pasa del 60 % de la altura.

### No se toca

- Lo que se borra en la fase 5: Comunidad, Escuchar juntos, «Made for you», cuentas y enlace web de Stash.
- La imagen del recap que se comparte.
- No se borra ninguna función ni cambian la base de datos, los permisos o las dependencias.

### Comprobado

- Pruebas nuevas:
  - `WindowShapeTest`: qué forma tiene cada tamaño de ventana y cuántas tarjetas caben.
  - `SidewaysTest` de `core/ui`: dibuja la cabecera y los mosaicos en vertical y en horizontal, y comprueba que solo se desplaza lo que no cabe.
  - `SidewaysPlayerTest`: dibuja el reproductor y la letra con piezas del tamaño calculado. Nada se corta, y con una letra grande se llega a los controles desplazando.
  - `SidewaysTest` de `app`: lee el código y falla si aparece una portada a todo el ancho en la cabecera de una página, o una cuadrícula de columnas fijas.
- En Windows no se compiló nada: lo hace la CI del PR.

### Pendiente

- Verlo en un móvil, girándolo en el reproductor, con la letra de una canción abierta, en un álbum, en Biblioteca y en el recap. También con el menú puesto abajo.
- Al girar se cierran las hojas y los diálogos que estuvieran abiertos en el reproductor. Ya pasaba antes.

## 27 de diciembre de 2026 · `feat/letra-grande`: la app con la letra del teléfono al máximo (Claude Code)

### Punto de partida

- Sale de `feat/foundation` (`561cf7345`, tras el PR #93). El propietario pidió empezar por la letra grande; el modo horizontal va en el PR siguiente.
- Android deja subir la letra hasta 2,0. Con ella, un texto de 14 sp mide como uno de 26 a 28.

### Qué fallaba

- Barras, botones y campos con altura fija: cortaban el texto por arriba y por abajo.
- Hojas sin desplazamiento: las últimas opciones, como «Eliminar», quedaban fuera de la pantalla.
- Diálogos: Material corta el texto cuando no cabe entre el título y los botones.
- Etiquetas de una línea: «Biblioteca» se quedaba en «Bibli…», y las acciones de la barra de selección empujaban a las últimas fuera.

### Cambios

- Piezas nuevas en `core/ui` (`com.stash.core.ui.text`):
  - `linesForFont`: una línea más desde la letra 1,3.
  - `heightForFont`: la altura de siempre con la letra normal, y al menos esa con una mayor.
  - `scrollsIfTall` y `scrollingText`: desplazamiento para hojas y para el texto de un diálogo.
  - `drawnLine`: lo que mide de verdad una línea con la letra grande. No es `lineHeight.toDp()`: Android agranda menos los números grandes, y Compose mantiene la proporción de la línea con sus letras.
  - `WholeWordsText`: una etiqueta que crece mientras sus palabras caben enteras, y nunca baja del tamaño normal. Parte del cálculo que ya usaban los mosaicos de Búsqueda, que ahora lo toman de aquí.
- Crecen con la letra: el menú NerveGear, la barra de selección, el minirreproductor, la tarjeta destacada de Inicio, el creador de mezclas, Tu registro, el recap, Sincronizar, la ficha de artista y las hojas de radio y de «Buscar una coincidencia mejor».
- Se desplazan: el menú de una canción, guardar, compartir, el temporizador, la calidad, los filtros, el calendario, las hojas de Ajustes y de Sincronizar, y el texto de los diálogos que lo necesitaban.
- Las columnas de números de las listas se ensanchan con la letra, y los títulos de canciones y álbumes ganan una línea desde 1,3.

### Lo que también cambia con la letra normal

- Barra de selección: cada acción ocupa la misma parte del ancho, y una etiqueta larga pasa a dos o tres líneas en vez de cortarse. «Seleccionar todo» va un poco más junto, para caber en un móvil de 360 dp.
- Unos pocos avisos y títulos de una línea pueden ocupar dos cuando no caben, en lugar de acabar en «…».

### No se toca

- Lo que se borra en la fase 5 (Comunidad, Escuchar juntos, «Made for you», cuentas y enlace web de Stash) y «Ask Stash Bot».
- La historia del recap crece solo hasta 1,3: es una lámina de tamaño fijo. La imagen que se comparte no depende de la letra del teléfono.
- No se borra ninguna función ni cambian la base de datos, los permisos o las dependencias.

### Comprobado

- Pruebas nuevas:
  - `LargeFontTest` dibuja en español, en un móvil de 360 × 640 dp y con seis tamaños de letra de 1,0 a 2,0, el menú NerveGear y la barra de selección. Con 2,0 comprueba el menú de una canción, un diálogo, las tarjetas de álbum y la destacada.
  - `MiniHeightTest`: la altura del minirreproductor.
  - `LargeTextTest` lee el código y falla si aparece una hoja o un diálogo que no se desplaza, o una altura fija con texto dentro.
- En node se ejecutó la lógica de `LargeTextTest` sobre los 1.759 archivos: solo quedan las tarjetas de playlist, con sitio para su nombre, y «Ask Stash Bot». También se midieron las etiquetas con las fuentes de la app; así salió lo de «Seleccionar todo».
- La primera CI del PR (ejecución 114) compiló y pasó todo menos dos casos de `LargeFontTest`, que encontraron dos fallos reales, ya corregidos:
  - «Biblioteca» se seguía cortando desde la letra 1,3: la etiqueta encogía, pero no el espacio entre sus letras.
  - Las tarjetas de álbum de una fila quedaban con alturas distintas, porque la altura de una línea se calculaba corta. El minirreproductor usaba el mismo cálculo.
- En Windows no se compiló nada: lo hace la CI del PR.

### Pendiente

- Verlo en un móvil: Ajustes de Android › Pantalla › Tamaño de letra, al máximo. Mirar el menú, la barra de selección, el minirreproductor, el menú de una canción y los diálogos de Ajustes.
- El modo horizontal.

## 27 de diciembre de 2026 · `chore/prerelease-0.1.7`: versión 0.1.7 para ver los bordes y el español (Claude Code)

### Punto de partida

- Los PR #86 a #90 están fusionados en `feat/foundation`, cada uno con su commit de fusión y su CI en verde. El último es el #90, en `19dee5b`, con el mismo árbol que probó la ejecución 111 (id `52113964975`): 12.740 pruebas, 0 fallos, 4 omitidas.
- `main` estaba en `07b636d`, con la versión 0.1.6.
- El propietario pidió preparar `v0.1.7-debug` el 27 de diciembre. No ha probado `v0.1.6-debug`, así que esta sirve para probarlo todo de una vez.

### Cambios

- `app/build.gradle.kts`: `versionName` 0.1.7 y `versionCode` 168.
- `debug-prerelease.yml`: la etiqueta propuesta pasa a `v0.1.7-debug`.
- AGENTS.md › Progreso y docs/ROADMAP.md.

### Qué añade a `v0.1.6-debug`

- Bordes visibles en los dos temas (PR #86).
- Las descripciones de TalkBack en español (PR #87).
- El reproductor (PR #88), la Biblioteca (PR #89) y las hojas comunes (PR #90) en español.
- No cambia la base de datos, que sigue en la versión 89, ni los permisos ni las dependencias. No borra ningún archivo.

### Qué probar en el móvil

Con el teléfono en español:

1. Bordes de botones, chips, campos de texto e interruptores apagados, en Black Swordsman y en Aincrad Original: si se ven bien y si pesan demasiado donde hay muchos juntos.
2. El reproductor, la cola, el temporizador y las letras: que salgan en español y que ningún texto se corte.
3. La Biblioteca: pestañas, filtros, orden, creador de mezclas e importaciones.
4. El menú de una canción, guardar en playlist, compartir, quitar descargas y la barra de selección. En esta última es donde más fácil es que se corte algo.
5. Con TalkBack: que los botones del reproductor y de la Biblioteca se lean en español.
6. Lo que ya estaba en `v0.1.6-debug`: las listas de «Cierre de la fase 3» y «Cierre de la fase 4», más abajo.

Es normal que siga en inglés buena parte de Ajustes, Inicio, Búsqueda, Sincronizar y Comunidad, y también los nombres de los géneros. No hace falta apuntarlo.

### Publicación

- Hecha el 27 de diciembre, con el sí del propietario a toda la cadena. PR #91 (ejecución 112 en verde) y PR #92 hacia `main` (`80cdecc`, ejecución 113 en verde). Los datos del APK están en AGENTS.md › Progreso.
- «Debug pre-release» se lanzó dos veces a mano desde el navegador, igual que con la 0.1.6. La primera vez el formulario no llegó a enviarse: no hubo petición, ejecución ni etiqueta. La segunda es la ejecución 9. Antes de darla por lanzada, hay que ver el aviso «Workflow run was successfully requested».

### Pendiente

- La prueba del propietario. Se instala encima de cualquiera desde `v0.1.2-debug` (misma clave estable). Si viene de `v0.1.5-debug` o anterior, la base de datos se actualiza a la versión 89 al abrirla; nadie ha visto esa actualización en un teléfono.

## 27 de diciembre de 2026 · `feat/hojas-comunes-espanol`: las hojas comunes, en español (Claude Code)

### Punto de partida

- Sale de `feat/biblioteca-espanol` (`7380bb76f`, [PR #89](https://github.com/Luxew/Aincrad-music/pull/89), sin fusionar), porque usa su `UiText` y su `SpanishTextTest`. Hasta que se fusionen el #87, el #88 y el #89, en ese orden, este PR enseña también sus commits.
- Es lo que la entrada anterior dejó como lo más visible por traducir.

### Qué fallaba

Las hojas y los avisos de `core/ui` salían en inglés desde cualquier pantalla, también desde el reproductor y la Biblioteca, que ya están en español. Tenían 11 recursos sin traducir y los demás textos escritos en el código.

### Cambios

- 45 textos pasan a recursos, con el mismo inglés y su español. Están en el menú de una canción, guardar en playlist y crear una, compartir, quitar descargas, la barra de selección, el origen de una canción («Local», «En la nube»), «Guardar en Google Drive», la tarjeta de error, el aviso sin conexión, la insignia «Fragmento», el filtro de una lista y las duraciones («1 h 23 min»).
- Tienen español los 11 recursos que no lo tenían: la hoja «En línea o sin conexión», los votos y lo que ve un invitado al pedir una canción. Los votos y las peticiones se irán con la fase 5, pero hasta entonces se ven.
- `formatTotalDuration` es ahora `@Composable`. `removeDownloadsTitle`, `removeDownloadsBody` y `sourceIndicatorLabels` devuelven `UiText`. `SAVE_TO_CLOUD_LABEL` pasa a ser `R.string.save_to_cloud`.
- En la hoja de compartir, cada fila recibe su icono. Antes lo elegía mirando si el texto empezaba por «Song», y en español habría salido el que no era.
- Las palabras son las del reproductor y la Biblioteca: «Reproducir a continuación», «Añadir a la cola», «Quitar la descarga».

### No se toca

- «Post to Community», que está en la lista de la fase 5. No se borra nada.
- Los nombres propios (FLAC, Spotify, YouTube, SoundCloud) y la secuencia de arranque («LINK START», «AINCRAD MUSIC»).

### Comprobado

- `SpanishTextTest` vigila ahora `core/ui`, y también los textos que una función lleva como valor por defecto (`title: String = "…"`).
- Pruebas nuevas `TrackOptionsSheetTest` y `DurationFormatTest`, en inglés y en español. `RemoveDownloadsCopyTest` comprueba también el español.
- En node se ejecutó la lógica de `SpanishTextTest` y la búsqueda de `TalkBackTextTest`, sin fallos. Otro script comprobó que cada identificador existe, que cada llamada pasa los datos que pide su texto y que ninguna clave choca con las de otro módulo.
- En Windows no se compiló nada: lo hace la CI del PR.

### Pendiente

- Que la CI termine en verde, y verlo en un móvil: el español es más largo y puede cortarse en la barra de selección, en los botones y en las filas de las hojas.
- `LikeDestinationSheet` está traducida, pero ahora mismo no la abre ninguna pantalla.
- En toda la app quedan 782 recursos sin español, 189 de ellos del reproductor, que se van con la fase 5. El reparto por módulos está en docs/ROADMAP.md.

## 27 de diciembre de 2026 · `feat/reproductor-espanol` y `feat/biblioteca-espanol`: el reproductor y la Biblioteca, en español (Claude Code)

### Punto de partida

- Son dos PR hacia `feat/foundation`: [#88](https://github.com/Luxew/Aincrad-music/pull/88), el reproductor (`6d40d2a35`), y [#89](https://github.com/Luxew/Aincrad-music/pull/89), la Biblioteca (`ab25db1de`). El #89 sale del #88, y el #88 de `feat/talkback-espanol` ([PR #87](https://github.com/Luxew/Aincrad-music/pull/87), sin fusionar). Se fusionan en ese orden: #87, #88 y #89.
- Esta entrada y los cambios de AGENTS.md y ROADMAP.md van en el #89 y cuentan los dos.

### Qué fallaba

Con el teléfono en español, casi todo lo que se ve en el reproductor y en la Biblioteca salía en inglés: 384 recursos no tenían español y unos 236 textos estaban escritos en el código.

### Cambios

- **Reproductor:** 169 recursos que ya existían tienen español y 160 textos salen del código (`np_…`), con los nombres de los botones, que también se ven en su editor.
- **Biblioteca:** 26 recursos traducidos y 303 textos nuevos (`library_…`): pestañas, menús, diálogos, páginas de álbum, artista, playlist y Me gusta, «En este dispositivo», los enlaces y el creador de mezclas.
- **`UiText` (`core/ui`):** el `ViewModel` manda qué decir y con qué datos, y la pantalla lo escribe con `resolve(resources)`. No puede escribirlo el `ViewModel`: por debajo de Android 13 el contexto de la aplicación conserva el idioma del teléfono y no el elegido para la app. Se crea con `uiText`, `uiPlural` o `writtenText` (un texto que llega ya escrito).
- Los plurales en español llevan `one`, `many` y `other`.
- El inglés no cambia, salvo dos fallos de la Biblioteca: el aviso al borrar varias canciones repetía la frase, y algunos textos usaban el plural con un solo elemento («1 artists with 1 track»).

### No se toca

- Lo de la lista de la fase 5: 189 recursos del reproductor (Escuchar juntos, salas, sesiones, «Seguir aquí» y el mando a distancia), Made for you, las mezclas compartidas y Stash Bot. No se borra nada.
- «Bit-perfect», «Hi-Res» y los créditos que piden los servicios palabra por palabra («Lyrics by …», «Data provided by Discogs»).

### Comprobado

- Prueba nueva `SpanishTextTest` (`app`) sobre los dos módulos: falla si a una clave le falta el español, si los marcadores no coinciden, si a un plural le falta una forma o si alguien escribe un texto visible en el código. Lo que se deja en inglés está en sus listas de excepciones.
- Pruebas nuevas `UiTextTest` y `PlayerTextTest`. Las de los `ViewModel` de la Biblioteca comparan ahora el `UiText`.
- La lógica de `SpanishTextTest` se ejecutó en node, y un script comprobó que todos los identificadores existen y que cada llamada de la Biblioteca pasa los datos que pide su texto.
- El #88 pasó la CI (ejecución 108). En Windows no se compiló nada.

### Pendiente

- Que la CI del #89 termine en verde, y verlo en un móvil: el español es más largo y puede cortarse en botones y chips.
- **En estas mismas pantallas aún sale inglés de otros módulos.** Lo que más se nota son las hojas comunes de `core/ui`: opciones de una canción, guardar en playlist, compartir, quitar descargas y la barra de selección. También la duración total («hr»), «Save to cloud», los avisos de la radio y algunos errores al importar.
- La caja «Escríbelo» del creador de mezclas solo entiende inglés, y los nombres de los géneros siguen en inglés.
- En toda la app quedan 793 recursos sin español. El reparto está en docs/ROADMAP.md.

## 26 de diciembre de 2026 · `feat/talkback-espanol`: lo que lee TalkBack, en español (Claude Code)

### Punto de partida

- Sale de `feat/bordes-visibles` (`3286d0ad2`, [PR #86](https://github.com/Luxew/Aincrad-music/pull/86), sin fusionar), para que los documentos no choquen. Hasta que se fusione el #86, este PR enseña también sus dos commits.
- El propietario pidió empezar por aquí mientras corre la CI de ese PR. No se borra nada.

### Qué fallaba

Las descripciones de Biblioteca, el reproductor, Búsqueda y las piezas comunes estaban escritas en inglés dentro del código. Con el teléfono en español, TalkBack decía «Back», «More options» o «Move up». Otras ya eran recursos, pero sin traducción.

### Cambios

- 101 textos pasan del código a recursos, en inglés (sin cambiar una palabra) y en español:
  - 25 comunes en `core/ui` (`cd_…`): volver, cerrar, buscar, reproducir, más opciones, subir, bajar, portada…
  - 18 de Biblioteca (`library_cd_…`), 51 del reproductor (`np_cd_…`) y 7 de Búsqueda (`search_cd_…`).
- Biblioteca y el reproductor estrenan `values-es`, que vale para todas las variantes de español. De momento solo lleva lo que lee TalkBack.
- 33 textos que ya eran recursos tienen ahora español: 8 de Inicio, 9 de Extensiones en Ajustes, 10 del reproductor, 3 de `core/ui`, 2 de Búsqueda y 1 de Biblioteca. Los de Extensiones y algunos del reproductor también se ven en pantalla.
- El temporizador de sueño y la línea «A continuación» montan su frase con recursos y plurales («1 hora 5 minutos»). `sleepTimerSpoken` y `upNextDescription` reciben `Resources`.
- Corregido el botón Aleatorio de las mezclas de Tu registro: en español se leía «['Reproducir … en aleatorio']», con corchetes y comillas.

### No se toca

- Lo que está en la lista de la fase 5: Made for you, mezclas compartidas, Escuchar juntos, «Seguir aquí» y el mando a distancia, además de «Ask Stash Bot», «Stash Bot» y «React».
- Los nombres que también se ven en pantalla, como los de los botones del reproductor en su editor. Van con la traducción de los textos visibles.

### Comprobado

- Prueba nueva `TalkBackTextTest` (`app`): falla si alguien vuelve a escribir en el código un texto para TalkBack, o si a uno de los 101 le falta el español o un marcador. Su lógica se ejecutó en node sobre los 1.756 archivos: no queda ninguno fuera de las excepciones, y en el reproductor de antes habría encontrado 29.
- Prueba nueva `PlayerSpokenTextTest` (Robolectric): las frases del temporizador y de «A continuación», en inglés y en español. Sustituye a los dos casos que tenían `SleepTimerReadoutTest` y `UpNextPeekTest`.
- Un script comparó los 2.527 textos en español con el inglés: ningún marcador distinto y ninguna clave suelta.
- En Windows no se compiló nada: lo hace la CI del PR.

### Pendiente

- Oírlo con TalkBack en un móvil.
- **Los textos visibles también están en inglés en buena parte.** Al mirar esto se contaron 988 recursos sin español (reproductor 358, Ajustes 318, Comunidad 147, Inicio 78 y el resto en otros módulos), y unos 270 textos más escritos en el código, sobre todo en Biblioteca y el reproductor. Parte de ellos se irá con la fase 5. Es una tarea aparte.
- Texto grande y modo horizontal.

## 26 de diciembre de 2026 · `feat/bordes-visibles`: bordes de los controles en los dos temas (Claude Code)

### Punto de partida

- El [PR #85](https://github.com/Luxew/Aincrad-music/pull/85), con la lista de borrado, se fusionó en `feat/foundation` con «Create a merge commit»: `f51a2bf`. Esta rama sale de ahí.
- El propietario todavía no ha probado `v0.1.6-debug`. Decidió avanzar mientras tanto con el pulido y la accesibilidad, en PR pequeños que no borran nada.
- Con el PR #86 ya abierto para los temas oscuros, pidió reforzar también los bordes de Aincrad Original. Va en el mismo PR.
- También decidió que el botón «Ask Stash Bot» espera a la fase 5. Queda anotado en BORRADO_FASE_5.md, ROADMAP.md y AGENTS.md.

### Qué fallaba

WCAG 1.4.11 pide 3:1 para el borde que dice dónde está un control. Sobre el panel de cada tema (`#19232E` y blanco):

| Control | Black Swordsman, antes | Ahora | Aincrad Original, antes | Ahora |
|---|---|---|---|---|
| Botón con borde y chip sin elegir | 1,6:1 | 4,1:1 | 1,6:1 | 4,2:1 |
| Campo de texto e interruptor de Material apagado | 1,2:1 | 4,1:1 | 1,3:1 | 4,2:1 |
| Interruptor de la app apagado (`StashSwitch`) | 3,3:1 | 4,1:1 | 2,5:1 | 4,2:1 |
| Confirmar de un diálogo (azul) | 3,0:1 | 4,9:1 | 5,3:1 | igual |
| Cancelar de un diálogo (magenta) | 2,6:1 | 4,0:1 | 6,1:1 | igual |

Material 1.4.0 dibuja los botones con borde y los chips con `outlineVariant`, y los campos y los interruptores con `outline`. Se leyó en su código, en el commit de esa versión. Los dos colores eran los bordes de cristal de Stash: blanco al 14 % y al 6 % en el oscuro, y el color del texto al 25 % y al 17 % en el claro.

### Cambios

- `StashControlEdge` (`#75838F`) es el `outline` y el `outlineVariant` de Black Swordsman y del negro puro. Da 3,1:1 o más sobre todos sus fondos.
- `StashControlEdgeLight` (`#727E86`, el gris que ya usan los metadatos) hace lo mismo en Aincrad Original, también con 3,1:1 o más en todos. DESIGN.md recoge los dos colores; su `#CDD5DB` sigue en ventanas, tarjetas y divisores.
- `StashSwitch` toma ese borde en lugar del 55 % del gris secundario.
- El botón «Saltar» de Link Start, que siempre es claro, lleva el borde del tema claro.
- `NerveGearPalette.ConfirmEdge` (`#5B96B3`) y `CancelEdge` (`#C95C83`): el borde de los dos botones de los diálogos, solo en los temas oscuros. En el claro el relleno ya destaca (5,3:1 y 6,1:1).
- Los separadores y el borde del menú tomaban `outlineVariant`. Ahora piden `glassBorderBright`, que es el color que ya tenían, para no volverse líneas fuertes.
- Pasan al color del control los botones y campos que pintaban su propio borde: buscar en Ajustes y en la Biblioteca, la hoja de «mejor versión», Aleatorio en los destacados, el botón secundario de la hoja de actualización, los de la tarjeta de apoyo y los de conectar Spotify y YouTube Music. Las tarjetas se quedan con su borde fino.
- `filterChipEdge`: el chip elegido lleva un borde en el color de acento. Material no le pone ninguno, y su relleno puede quedarse en 1,6:1 con algunas portadas, menos que el nuevo borde de los demás.
- TalkBack: la X que borra la búsqueda en «Gestionar playlists» no tenía nombre. Ahora dice «Borrar la búsqueda», con un texto que ya existía.

En los dos temas cambian además el borde de «Descartar todo» en «Canciones sin coincidencia», rojo entero en vez de al 50 %, y un separador del ecualizador que antes no se veía.

### Comprobado

- Los contrastes salen de un script de node con la fórmula de WCAG.
- Pruebas nuevas: `NerveGearDialogEdgeTest` (3) y una en `ColorSchemeTest`, que mide los dos bordes en todos los fondos de los tres esquemas (claro, oscuro y negro puro) con seis portadas.
- En Windows no se compiló nada: lo hace la CI del PR.
- Búsqueda de botones sin nombre para TalkBack en los 1.770 archivos de Kotlin: solo faltaba el de arriba.

### Pendiente

- Verlo en un móvil: si los bordes nuevos pesan demasiado en pantallas con muchos chips o botones.
- TalkBack: unas cien descripciones están escritas en inglés en el código («Back», «More options», «Play»). Con el teléfono en español se leen en inglés. Va en un PR aparte (`feat/talkback-espanol`).
- Texto grande y modo horizontal.

## 26 de diciembre de 2026 · `docs/borrado-fase-5`: lista de borrado de la fase 5 (Claude Code)

### Punto de partida

- El propietario pidió preparar la lista de lo que borraría la fase 5, sin borrar nada. Se hizo sobre `feat/foundation` en `4e15cb8`.

### Cambios

- Nuevo [BORRADO_FASE_5.md](BORRADO_FASE_5.md): qué se borra, qué lo sustituye, qué se queda, cinco decisiones del propietario, el orden en cortes y cómo se comprueba.
- AUDITORIA_SMART_MIX.md, ROADMAP.md y AGENTS.md apuntan a la lista. No cambia ningún archivo de código.

### Hallazgos

- Parte de `weblibrary/` y `weblink/`, marcados para borrar, hace funcionar las importaciones por enlace, por archivo y de Spotify.
- `TagEnrichmentWorker` y `TrackInfoEnrichmentWorker` se siguen programando cada día y terminan sin hacer nada.
- El Mix Builder todavía enseña «Ask Stash Bot», que abre «Made for you», un servicio de Stash apagado.
- Los textos de Ajustes de «Aincrad (anterior)» todavía dicen que encuentra artistas con Last.fm. Ya no puede.
- `web/` es el sitio de Stash (119 archivos). La auditoría no lo recogía.

### Comprobado

- Solo lectura del código: búsquedas de usos, entradas de navegación, manifest, ajustes de compilación, tablas y pruebas. Las cifras de líneas y archivos salen de contar los archivos de cada bloque.
- Sin compilar ni ejecutar pruebas. El PR solo toca documentos, así que la CI no se ejecuta.

### Pendiente

- Que el propietario pruebe `v0.1.6-debug`, tome las cinco decisiones y apruebe la lista. Hasta entonces no se borra nada.

## 26 de diciembre de 2026 · `chore/prerelease-0.1.6`: versión 0.1.6 para probar las fases 3 y 4 (Claude Code)

### Punto de partida

- La fase 4 está en `main`: el PR #81 se fusionó en `06f1c0f` el 26 de diciembre, con la ejecución 102 (id `51888316893`) en verde. `main` y `feat/foundation` quedaron con el mismo árbol.
- El propietario autorizó el 26 de diciembre publicar `v0.1.6-debug` para probar las fases 3 y 4 en su móvil.

### Cambios

- `app/build.gradle.kts`: `versionName` 0.1.6 y `versionCode` 167.
- `debug-prerelease.yml`: la etiqueta propuesta pasa a `v0.1.6-debug`.
- AGENTS.md › Progreso y docs/ROADMAP.md.

### Publicación

- Hecha el 26 de diciembre. PR #82 (ejecución 103 en verde) y PR #83 hacia `main` (`07b636d`, ejecución 104 en verde). Los datos del APK están en AGENTS.md › Progreso.
- «Debug pre-release» se lanzó dos veces a mano desde el navegador. La primera no llegó a crear ninguna ejecución ni etiqueta; la segunda es la ejecución 8.

### Pendiente

- La prueba del propietario con `v0.1.6-debug`, que se instala encima de `v0.1.5-debug` (misma clave estable).
  - Al abrirla por primera vez, la base de datos pasa de la versión 85 a la 89. Las cuatro migraciones no borran nada de la biblioteca: solo la 86→87 quita filas, las de artistas sin géneros encontrados, para volver a preguntar. Tienen sus pruebas JVM, pero nadie ha visto esa actualización en un teléfono.
  - Qué probar está en «Cierre de la fase 3» y «Cierre de la fase 4», más abajo.
  - Lo que quedaba de `v0.1.5-debug`: la fase 2, los bloques C y D y el scrobble de la fase 1.

## 25 de diciembre de 2026 · Cierre de la fase 4 de Smart Mix (Claude Code)

- Las cuatro partes están en `feat/foundation`: PR #76, #77, #78 y #79. El PR de `feat/foundation` a `main` va a continuación.
- La base de datos pasa de la versión 87 a la 89. Las dos migraciones añaden y no borran nada.
- `v0.1.5-debug` no incluye esta fase ni la 3.

### Criterios de SMART_MIX.md

| Criterio | Prueba |
|---|---|
| Artist Radio y Track Radio dan listas válidas | `SmartRadioEngineTest` |
| Genre Mix va por etiquetas, no por nombres parecidos | `SmartMixBuilderTest`, `MixLibraryTest` |
| Discover Mix no pone lo que ya conoces bien | `SmartMixBuilderTest` |
| Weekly Mix sale de los últimos siete días y lo dice | `SmartMixBuilderTest` |
| My Taste sale de lo que te gusta y de lo que más oyes | `SmartMixBuilderTest` |
| Con todas las fuentes caídas siguen saliendo mezclas | `SmartMixBuilderTest`, `SmartRadioEngineTest` |
| Lo que no se puede reproducir va aparte | `SmartMixBuilderTest`, `MixRepositoryTest` |

### Sin comprobar

- **ListenBrainz y MusicBrainz reales.** Cortan la conexión con el equipo de desarrollo, así que ese código solo se ha probado con respuestas simuladas.
- Nada de la fase 4 se ha visto ni oído en un teléfono. Si las mezclas suenan bien es algo que solo puede decir el propietario.

### Pendiente

- El estado de ánimo en «Cómo cambian tus gustos» (fase 2.3): las etiquetas de la fase 3 dan géneros, no ánimos.
- Tras probar: retocar los pesos de la puntuación (`SmartMixEngine`) y los porcentajes de «Familiar», «Equilibrada» y «Variada».

### Qué probar en el móvil

Con `v0.1.6-debug` o posterior. Las mezclas salen del historial: con pocas escuchas puede faltar alguna.

1. Explore enseña Weekly Mix, Discover Mix, My Taste y hasta tres mezclas de género. Cada una suena.
2. Al abrir una mezcla, cada canción dice por qué está, y debajo sale «Descubrimiento» si algo se quedó fuera.
3. «Familiar», «Equilibrada» y «Variada» cambian la mezcla. Al regenerarla se puede volver a la anterior.
4. En el menú de una canción, «Menos de esto en las mezclas» › no me interesa: desaparece de la mezcla y sigue en la biblioteca. Se deshace desde Ajustes › «Lo que no quieres en las mezclas».
5. Radio de un artista y de una canción: empiezan por lo que tienes y siguen con lo parecido.
6. En modo avión, las mezclas y las radios suenan con lo descargado.
7. La página de un artista tiene «Artistas parecidos».
8. Ajustes › Cuentas y sincronización › «Información musical» › «Solo local»: las mezclas siguen saliendo, solo con tu biblioteca.

- CI del PR #79: `unit`, `debug` y `native` en verde, en la ejecución n.º 101, id `51885582027`. Fusionado en `ea36274`.

## 25 de diciembre de 2026 · `feat/smart-mix-fuentes`: fuentes, Daily Discover y artistas parecidos, fase 4.4 (Claude Code)

- La 4.3 se fusionó en `feat/foundation` en `04ce925` (PR #78), con la ejecución 99 en verde.

### Punto de partida

- Daily Discover y las mezclas del Mix Builder buscaban sus canciones nuevas en Last.fm, apagado desde la fase 1. Desde entonces solo salían de la biblioteca.

### Cambios

- **`NewSongs`** busca las canciones que no tienes, para `StashMixRefreshWorker`:
  - cerca de tus artistas o canciones, con las mismas fuentes que las radios;
  - por género, ánimo y años, con `TagSource`: ListenBrainz primero y MusicBrainz si hay pocas. Tienen que cumplir todo lo pedido; si no, la mezcla sale más corta;
  - si ninguna de las dos contesta, un género solo se busca a través de tus artistas de ese género. Un ánimo o unos años no se adivinan.
- **`OutsideSource`, `SourcesPreference`**: qué fuentes están encendidas. Lo comprueba quien pregunta (`SourceHttp` y cada proveedor), no cada pantalla. Si la preferencia no se puede leer, cuenta como «Solo local».
  - Con YouTube Music apagado, una radio sale del motor propio y de la biblioteca. Buscar y reproducir siguen igual: el interruptor es solo para ideas.
- **`SimilarArtists`**: los de la página salen al momento y los demás después. No salen las otras bandas del propio artista ni los que has pedido no recomendar.

### Lo que no cambia

- Ajustes › Last.fm (clave, conexión y scrobbling) y el código que leía de Last.fm, que se retira en la fase 5.

### Comprobado

- Aquí compilan todos los módulos que cambian menos `app`, y pasan 895 pruebas: 357 de `core:data`, 430 de Ajustes, 74 de Tu registro y 34 de Buscar. El resto lo pasa la CI del PR.
- La ejecución 100 falló en `unit` por una sola prueba, `HomeViewModelTest`, que no depende de este cambio:
  - `HomeViewModel` cuenta los «me gusta» en `Dispatchers.Default`. Si una prueba acababa con ese hilo ocupado, volvía a un `Main` que ya no existía y el error caía en la prueba siguiente.
  - Ahora cada prueba cierra sus ViewModels y los espera. Con un hilo lento a propósito, fallaban 20 de 40 rondas; con el arreglo, ninguna.
  - Las pruebas de `LibraryViewModel` también trabajan en `Dispatchers.Default` sin cerrarlo. No han fallado; si pasa, el arreglo es el mismo.

### Sin comprobar

- ListenBrainz y MusicBrainz reales: cortan la conexión con el equipo de desarrollo. Solo se han probado con respuestas simuladas, con la forma que da su documentación.
- Nada de esta parte se ha visto en un teléfono.

### Pendiente

- La radio que sigue sola al acabarse la cola (`autoplayRadioAfter`) no empieza en modo descarga ni con datos móviles restringidos, aunque la radio que pides tú sí puede salir solo del teléfono (`startOnPhone`).

## 25 de diciembre de 2026 · `feat/smart-mix-controles`: controles y porqué, fase 4.3 (Claude Code)

- La 4.2 se fusionó en `feat/foundation` en `81a69ef` (PR #77), con la ejecución 98 en verde.

### Cambios

- **Room 88 → 89**: la tabla `mix_tastes`, con lo que el usuario ha pedido de una canción, un artista o un género, y una columna en `mix_run_songs` para las canciones de «Descubrimiento».
- **`MixTaste`** y **`MixLimits`**: lo que no debe salir y lo que debe salir menos. Lo leen las radios y las mezclas.
- **Controles**, en el menú de cualquier canción: no me interesa, no recomendar este artista, menos de este artista y menos de este género.
  - «No» quita la canción de las mezclas que se ven en el momento. «Menos» se nota desde la siguiente vez que se hacen.
  - Un artista que no quieres que se recomiende sigue sonando si empiezas una radio de él.
  - La lista está en Ajustes › «Lo que no quieres en las mezclas».
- **Pantalla de una mezcla**: cada canción con su motivo y, debajo, «Descubrimiento». Si de una canción no se sabe por qué está, no se dice nada.
- **Familiar, equilibrada o variada** (`MixLeaning`): cuántas canciones de la mezcla son tuyas. En Weekly Mix, el 85, 60 o 35 %; en Discover Mix, el 50, 30 o 10 %; en Genre Mix, el 95, 75 o 50 %.

### Comprobado

- Aquí compilan todos los módulos que cambian menos `app`, y pasan las 118 pruebas de Explore y las 40 de Ajustes que toca. Las de `core:data` y las del resto de módulos las pasa la CI del PR.

### Sin comprobar

- Las pantallas nuevas no se han visto en un teléfono.

## 25 de diciembre de 2026 · `feat/smart-mix-mezclas`: mezclas guardadas, fase 4.2 (Claude Code)

- La 4.1 se fusionó en `feat/foundation` en `d065f07` (PR #76), con la ejecución 95 en verde.

### Cambios

- **Room 87 → 88**, con dos tablas: `mix_runs` (cada vez que se hizo una mezcla: fecha, semilla, de qué se hizo y si es la que se ve) y `mix_run_songs` (sus canciones y las que se quedaron cerca). La migración añade y no cambia nada de lo que había.
- **`SmartMixBuilder`** hace las mezclas:
  - **My Taste**: lo que te gusta y lo que más has oído, con todo tu historial. Nada nuevo.
  - **Weekly Mix**: los artistas y canciones de los últimos siete días y lo que está cerca. Si has oído poco esa semana, mira más atrás y lo dice.
  - **Discover Mix**: canciones que apenas has oído, o nunca, de tus artistas o cercanas a ellos.
  - **Genre Mix**: solo canciones que se sabe que son de ese género, por sus etiquetas o las de su artista.
- **`MixRepository`**: guarda, regenera, vuelve a la anterior y pone la mezcla en una playlist. Si una mezcla sale con menos de diez canciones, se queda la que había.
- **`SmartMixWorker`**: una vez al día, sin exigir conexión. Si no la hay, espera unos días y después hace la mezcla con lo que hay en el teléfono.
- **Explore**: la sección «Mezclas», que se puede mover u ocultar como las demás. Una pulsación abre la mezcla; mantener pulsado, su menú.
- **Status**: My Taste, junto a lo que escuchas.

### Lo que no cambia

- Daily Discover y las mezclas del Mix Builder siguen igual hasta la 4.4.
- Las mezclas no añaden canciones a la biblioteca ni descargan nada. Una canción que no tenías solo se guarda para poder sonar dentro de la mezcla.

### Comprobado

- En este equipo compilan `core:data` y sus pruebas, y queda exportado el esquema 88. La CI del PR ejecuta todas las pruebas y construye el APK: sin ella en verde no se fusiona.

### Sin comprobar

- Ninguna mezcla se ha visto ni oído en un teléfono.

## 25 de diciembre de 2026 · `feat/smart-mix-radios`: radios sin Last.fm, fase 4.1 (Claude Code)

### Punto de partida

- La radio de la app (v2) y la clásica preguntaban a Last.fm quién se parece a quién. Desde la fase 1 no contesta, así que la v2 tiraba solo de YouTube y la clásica no arrancaba.
- En modo Descarga no había radio.

### Cambios

- **`smartmix/`**, en `core/data`:
  - `CandidateProvider`: lo que sabe una fuente. `YouTubeMusicCandidates` da artistas, canciones cercanas y las canciones de un artista. `ListenBrainzCandidates` da solo artistas, por el id de MusicBrainz que la fase 3 ya encontró.
  - `MixLibrary`: la biblioteca con lo que dice de los gustos. Escuchas, «me gusta», saltos, géneros y qué artistas comparten playlist.
  - `SmartMixEngine` y `MixOrder`: la puntuación y el reparto, sin red ni base de datos.
  - `PlayableNow`: si puede sonar todo o solo lo que hay en el teléfono (modo Descarga, sin conexión, o datos móviles sin permiso para reproducir).
  - `SmartRadioEngine`: las dos radios.
- **«Hasta dónde ir»** decide también cuántas canciones son tuyas: cerca, 6 de cada 10; en medio, 4; lejos, 2.
- **Selector de Ajustes**: «Aincrad» es la nueva, «Aincrad (anterior)» la v2. Si la elegida no encuentra nada, se prueba la siguiente.
- **Modo Descarga**: `startRadio` pide la radio del teléfono, y la cola solo crece con canciones descargadas. Si no hay nada parecido, lo dice.
- La vista previa de «Iniciar una radio» es la misma emisora que suena después: no se construye dos veces.

### Cómo decide

- Sale primero la canción o el artista elegido; vuelve 1 de cada 6 puestos al principio y 1 de cada 10 después.
- No repite lo oído en 14 días mientras haya otra cosa. Tampoco pone lo bloqueado ni lo saltado al empezar tres veces, y dos saltos así a un mismo artista lo sacan de la emisora.
- Es la misma todo el día y otra al siguiente.

### Comprobado

- En este equipo, 511 pruebas en verde: las 39 de `smartmix`, todas las de `core:media` y las de radio y ajustes que toca el cambio. El resto de `core:data` y el APK los comprueba la CI.

### Sin comprobar

- ListenBrainz real: corta la conexión con el equipo de desarrollo.
- Cómo suena. Los pesos son los del documento, sin ajustar.

## 25 de diciembre de 2026 · Cierre de la fase 3 de Smart Mix (Claude Code)

- Las cuatro partes están en `feat/foundation`: PR #70, #71, #72 y #73. El PR #75 las llevó a `main` en `021fd4f`, con la ejecución 94 en verde y la traducción al español de Tu escucha y el recap (PR #67).
- La base de datos pasa de la versión 85 a la 87. Las dos migraciones añaden y no borran nada de la biblioteca.
- `v0.1.5-debug` no incluye esta fase.

### Sin comprobar

- **MusicBrainz y Cover Art Archive reales.** Cortan la conexión con el equipo de desarrollo, así que ese código solo se ha probado con respuestas simuladas. Hay que confirmarlo en el móvil o desde otra red.
- Nada de la fase 3 se ha visto en un teléfono.

### Qué probar en el móvil

Con `v0.1.6-debug` o posterior. La primera pasada empieza al abrir la app con wifi y batería, y dura hasta ocho minutos. Después hay una al día: una biblioteca grande tarda varias en completarse.

1. Tras la primera pasada, Tu escucha › Top géneros se va llenando y dice «Géneros de MusicBrainz».
2. Ajustes › Salud de la biblioteca: si hay canciones dudosas, sale «Canciones por confirmar». Elegir una opción la quita de la lista y no vuelve.
3. Una canción que tenía un fotograma de YouTube enseña la portada del álbum. Las portadas del teléfono no cambian.
4. La página de un artista conocido enseña su texto en español, con «Extracto de Wikipedia» y su licencia. Los enlaces se abren.
5. La página de un artista con un nombre repetido (Nirvana, por ejemplo) enseña el texto del correcto, o ninguno.
6. Sin red, todo lo anterior sigue como estaba.

## 25 de diciembre de 2026 · `feat/biografias`: biografías de Wikipedia, fase 3.4 (Claude Code)

### Punto de partida

- La biografía venía de Last.fm, apagada desde la fase 1. Los enlaces del artista salían de MusicBrainz buscando su nombre, y con el nombre se confunden dos artistas.
- YouTube ya dice quién es cada uno: bajo la descripción de su página enlaza el artículo de Wikipedia del que la toma. La app lo ignoraba.

### Cambios

- **`parseWikipediaUrl`** lee ese enlace, y `ArtistProfile.wikipediaUrl` lo guarda. Una descripción escrita por el artista no lo lleva.
- **`ArtistBioProvider`**, y `WikimediaBios` para Wikimedia. Cuatro preguntas seguidas como mucho: la entrada en Wikidata, sus datos, el comienzo del artículo y la foto. El idioma es el del teléfono (el de la app, desde Android 13); si no hay artículo, en inglés y después en español.
- **De quién es la página**, en este orden:
  - el id de MusicBrainz del artista, si la página enseña una canción o un álbum suyo que está en la biblioteca (`SongIdentities.artistOnPage`);
  - el artículo que enlaza YouTube. Si Wikidata le da otro id de MusicBrainz que la biblioteca, son dos artistas y no se toma ninguno.
- **Enlaces**: los de Wikidata, sin los que ya no están en vigor. MusicBrainz solo se pregunta, por id, si Wikidata no tiene ninguno. Se borra `searchByName`.
- **`SourceCredit`**: fuente, dirección, licencia, autor, idioma, id, seguridad y fecha, guardados con cada texto y cada foto. En pantalla: «Extracto de Wikipedia, en español · CC BY-SA 4.0» y «Foto: autor, Wikimedia Commons · licencia». Cada parte abre su enlace.
- **Al actualizar una página**, lo que no llega (texto, enlaces, foto) se queda como estaba. Antes, una respuesta vacía lo borraba. No se conserva si la página resulta ser de otro artista.
- Una biografía guardada antes de este cambio sigue diciendo «via Last.fm».

### Límites

- Un artista sin artículo enlazado y sin canciones en la biblioteca no tiene biografía.
- Por debajo de Android 13, si la app está en otro idioma que el teléfono, manda el del teléfono.

### Pruebas

- En local, solo las clases afectadas: 569 pruebas sin fallos (`feature:search` 317, `core:data` 210, `data:ytmusic` 42). El resto queda para la CI, que además compila `app`.
- CI del PR #73: `unit`, `debug` y `native` en verde a la primera, en la ejecución n.º 93, id `51848126838`. Fusionado en `8f80ac7`.
- `WikimediaBiosTest`: quién es el artista por id y por artículo, dos que no coinciden, idiomas, enlaces que ya no valen, licencias y fotos sin autor.
- `ArtistAboutEnricherTest` y `ArtistCacheAboutTest`: una fuente lenta no cuesta las demás, y una actualización vacía no borra nada.
- Con las webs reales, el 25 de diciembre: Rick Astley por el enlace de YouTube, y los dos Nirvana, el estadounidense y el británico, cada uno por su id y con su artículo. Entre 0,6 y 1,5 segundos en total. También un artículo que cambió de nombre. Las hizo un guion con las mismas direcciones que usa el código, no la app.

### Pendiente

- Ver en el teléfono el texto, la línea de créditos y sus enlaces.

## 25 de diciembre de 2026 · `feat/generos-y-portadas`: géneros y portadas sin Last.fm, fase 3.3 (Claude Code)

### Punto de partida

- Los géneros de los artistas, las etiquetas de las canciones y parte de las portadas venían de Last.fm, y esas lecturas están apagadas desde la fase 1. Las mezclas y Top de géneros se quedaban sin datos nuevos.

### Cambios

- **`LibraryTags`**: pide a MusicBrainz, por id y de 40 en 40, las etiquetas de cada grabación y de cada artista.
  - El peso de una etiqueta son sus votos frente a la más votada. Las que tienen votos en contra no cuentan.
  - Una canción con menos de tres etiquetas propias toma las de su artista, marcadas como suyas.
  - La década sale de la fecha del primer lanzamiento, con poco peso. Sustituye a las fechas que la gente escribe como etiqueta.
  - Un nombre que en la biblioteca son dos artistas se queda sin géneros: el nombre no dice cuál sonó.
- **`LibraryCovers`**: la portada del lanzamiento de la canción o, si no tiene, la de su álbum. Solo cuando la canción no tiene portada o tiene un fotograma de un vídeo, y nunca si hay una imagen en el teléfono. Se guarda la dirección del archivo, que dice de dónde sale.
- **Room 86 → 87**: `track_tags.provider`, `artist_genres.source` y `source_id`, y cuándo se preguntó por las etiquetas y la portada de cada canción. Lo que ya había queda marcado como de Last.fm. Se borran sus «este artista no tiene género», que no dicen nada de MusicBrainz.
- **`SongIdentityWorker`**: cinco minutos para identificar y el resto, hasta ocho, para etiquetas, géneros y portadas. **`ArtistGenreWorker`** pasa a MusicBrainz, y sigue corriendo al abrir Tu escucha.
- Una respuesta vacía no borra géneros, etiquetas ni portadas. Sin respuesta, no se apunta nada y se vuelve a intentar.
- Al sincronizar, un fotograma de YouTube ya no sustituye a una portada encontrada después.
- **Créditos**: Tu escucha y el recap dicen de quién son los géneros que muestran. Ajustes › Acerca de tiene una entrada de MusicBrainz: sus etiquetas tienen licencia CC BY-NC-SA 3.0, que pide citarla y no permite uso comercial (leída ese día en su página «MusicBrainz Database»).

### Límites

- Solo se identifican canciones de la biblioteca, así que un artista que solo se ha oído en streaming, sin guardar nada suyo, no tiene género.
- `TagEnrichmentWorker` y la parte de Last.fm de `ArtBackfillWorker` y de `DownloadManager` siguen en el código, paradas, hasta la fase 5.

### Pruebas

- En local, solo las clases afectadas: 654 pruebas sin fallos (`core:data` 306, `feature:listening` 271, `core:common` 43, `feature:settings` 23, `feature:library` 11). El resto queda para la CI, que además compila `app`.
- CI del PR #72 en verde a la primera (`unit`, `debug` y `native`), en la ejecución n.º 92, id `51845119531`. Fusionado en `4f411c7`.
- `MigrationV86V87Test`: de 86 a 87 y de 85 a 87, contra el esquema exportado. Géneros, etiquetas e identidades siguen y dicen de quién son.
- `MusicBrainzTagsTest`, `LibraryTagsTest` y `LibraryCoversTest`: pesos, votos en contra, décadas, nombres repetidos, respuestas vacías o ausentes y portadas que no se pisan.

### Pendiente

- Comprobar con MusicBrainz real que la búsqueda por varios ids trae las etiquetas y la fecha de cada grabación. Las de artista están confirmadas en una respuesta archivada; las de grabación, solo en su documentación. Si no llegaran, la canción usa las de su artista.
- Ver en el teléfono las portadas nuevas y la línea de créditos.

## 25 de diciembre de 2026 · `feat/identidad-canciones`: qué canción es cada una en MusicBrainz, fase 3.2 (Claude Code)

### Punto de partida

- Géneros, portadas y biografías necesitan saber de quién es cada canción. Last.fm lo decía por el nombre, y con el nombre solo se confunden artistas que se llaman igual.

### Cambios

- **`song_identities`** (Room 85 → 86): una fila por canción preguntada, con la grabación, el artista, el lanzamiento, cómo se supo, la seguridad (0 a 100) y la fecha. Empieza vacía. `tracks.mbid` no se toca ni se copia: no consta con qué seguridad lo dio Last.fm.
- **`RecordingMatching`** decide, sin red:
  - por ISRC, si además coinciden el título o el artista, porque hay códigos mal puestos;
  - sin ISRC, título y artista iguales y, además, la duración (5 s) o el álbum;
  - si aún encajan dos artistas, o la duración se aleja hasta 20 s, es dudoso. Más allá, no es la canción;
  - «en directo», «remix» y similares cuentan como otra grabación, también cuando MusicBrainz lo dice en la nota y no en el título.
- **`IdentityResolver`** pregunta: 25 ISRC por petición; las demás, de una en una, empezando por artistas de los que aún no se sabe nada. Guarda cada respuesta al llegar. Sin respuesta, no guarda nada.
- **`SongIdentityWorker`**: una vez al día, con red sin límite de datos y batería, ocho minutos como mucho. Solo canciones de la biblioteca. No se envía qué se ha oído, cuándo ni cuántas veces.
- **Canciones por confirmar**, en Ajustes › Salud de la biblioteca: cada canción dudosa con hasta tres opciones, o «Ninguna de estas». La tarjeta solo sale si hay alguna. Lo elegido no se vuelve a preguntar.
- Al combinar dos duplicados, la fila que queda conserva su identidad, salvo que el usuario solo hubiera decidido la de la otra.
- Lo que no se encontró se vuelve a preguntar a los 90 días, o antes si cambian el título, el artista, el álbum o el ISRC.

### Pruebas

- En local, solo las clases afectadas: 75 pruebas sin fallos (`core:data` 59, `feature:settings` 16). El resto queda para la CI, que además compila `app`.
- CI del PR #71 en la ejecución n.º 91, id `51840266217`. Intento 1: `unit` falló porque Maven no entregó `nativeruntime-dist-compat-1.0.18.jar`, de Robolectric. Intento 2, solo ese trabajo: `unit`, `debug` y `native` en verde. Fusionado en `9a44ad0`.
- `MigrationV85V86Test`: de 85 a 86 y de 84 a 86, contra el esquema exportado, sin tocar la biblioteca.
- `RecordingMatchingTest`: homónimos, directos, remezclas, duraciones, álbumes e ISRC mal puestos.
- `IdentityResolverTest`: qué se pregunta y en qué orden, qué se guarda, y que sin respuesta no se guarda nada.

### Pendiente

- Comprobar con MusicBrainz real la búsqueda por varios ISRC y la de título y artista. Su documentación describe los campos, pero el servidor no contestó desde este equipo. Si la respuesta no dijera de quién es cada ISRC, se pregunta canción a canción.
- Ver la pantalla en el teléfono.

## 25 de diciembre de 2026 · `feat/fuentes-externas`: una base común para las peticiones, fase 3.1 (Claude Code)

### Punto de partida

- El propietario pidió empezar la fase 3 mientras prueba `v0.1.5-debug`. La reparte docs/ROADMAP.md › Fase 3 en cuatro PR; este es el primero.
- Normas releídas ese día. MusicBrainz: una petición por segundo por dirección, y un 503 a todo si se pasa. Cover Art Archive: un 503 si se le pide demasiado, sin cifra. Discogs: nada con más de seis horas, y su aviso con enlace.

### Cambios

- **`catalogueUserAgent()`** (`core/common`): el nombre con que la app se presenta. Sustituye a `Stash/1.0` en MusicBrainz, Cover Art Archive, Discogs, LRCLIB y la búsqueda de portadas de Tu registro.
- **`SourceGate`** (`core/common/source`): el turno de un proveedor. Separa las peticiones y las corta tras varios fallos seguidos, o al primer «demasiadas peticiones». La pausa empieza en un minuto y se dobla hasta media hora. Hay uno por proveedor para toda la app.
- **`SourceHttp`** (`core/data/source`): tiempo de espera, reintentos y respuestas guardadas. Contesta `Answer`, `Unreachable` o `Paused`, para que quien pregunta no confunda «no existe» con «no contestó».
- **Lo guardado** va en `cacheDir/catalogue_answers`, 20 MB como mucho: MusicBrainz y Cover Art Archive, 7 días; un «no existe», 1 día. Si el proveedor dice otra cosa en su cabecera, manda la suya. Lo guardado se sirve también durante una pausa.
- **Se quedan como estaban**, a propósito: el `Stash/<versión>` de los complementos, que es parte de su protocolo, y los de las otras fuentes de letras y de audio.
- `record_mix_shuffle` en español pasa a «Aleatorio», como en el resto de la app.

### Pruebas

- En local, solo las clases afectadas: 241 pruebas sin fallos (`core:common` 9, `core:data` 151, `data:lyrics` 17, `feature:record` 64). El resto queda para la CI.
- `SourceGateTest`: diez peticiones a la vez salen de una en una; la pausa empieza, se dobla y termina.
- `SourceHttpTest`, con un servidor local: qué se guarda y cuánto, los reintentos, el corte, un teléfono sin red y una petición cancelada.
- Cada cliente comprueba su `User-Agent` en la petición que llega al servidor.

### Pendiente

- ~~La CI de este PR y fusionarlo.~~ PR #70, con la [ejecución 90](https://github.com/Luxew/Aincrad-music/actions/runs/51833797973) en verde (`unit`, `debug` y `native`), fusionado en `feat/foundation` en `8e63bbb`.
- Una petición real a MusicBrainz y Cover Art Archive con este código. Desde este equipo ninguna dirección de MetaBrainz contestó el 25 de diciembre (la conexión se cortaba); las demás fuentes sí. Sus normas se leyeron en copias de Internet Archive de ese mes.

## 25 de diciembre de 2026 · `feat/escucha-en-espanol`: Tu escucha y el recap en español (Claude Code)

### Cambios

- **Textos.** Los que seguían fijos en inglés en `feature/listening` pasan a `values/strings.xml` y `values-es-rES/strings.xml`: 242 cadenas nuevas en cada uno. El inglés no cambia. `recap/lastfm/` no se toca, porque se borra en la fase 5; sí salen de recursos los textos que el recap comparte con él.
- **`ListeningWords`.** Las palabras y el idioma con que se escribe una etiqueta. Las da la pantalla (`listeningWords()`). Los view models guardan datos e identificadores de cadena, y reciben las palabras solo donde un texto sale de la pantalla: la línea «Sonando desde» de la cola y el nombre de la playlist del recap. Por debajo de Android 13, el contexto de la aplicación sigue en el idioma del teléfono, así que un view model no sabe el de la app.
- **Fechas, horas y números.** Siguen el idioma de la app. Los patrones de fecha son cadenas, para que cada idioma ordene el día y el mes. Si el teléfono está en un idioma sin traducir, las fechas salen en inglés, como el resto.
- **Decisiones de redacción:**
  - «reprod.» en los sitios estrechos: a la derecha de una fila y bajo una portada pequeña;
  - «cerca de» para el tiempo aproximado, también donde ya ponía «unos», que no sirve con horas («unos 2 h»);
  - «Crear playlist» en el botón del recap, donde caben unas 16 letras;
  - en español, las franjas del reloj del recap van en 24 horas («desde las 22:00»).
- Los nombres de archivo de las tarjetas que se comparten también siguen el idioma.

### Pruebas

- `:feature:listening:testDebugUnitTest` en local, con la JVM en inglés como en la CI: 271 pruebas sin fallos.
- `TestWords` lee los `strings.xml` de verdad, así que las pruebas de etiquetas comprueban lo que se ve. Los textos esperados en inglés son los de antes.
- `ListeningStringsTest`, nueva: los dos ficheros tienen los mismos nombres, los mismos huecos y las formas de plural de cada idioma, y las etiquetas principales se leen bien en español.

### Pendiente

- Verlo en el teléfono, sobre todo lo que ocupa más en español: los botones del final del recap, las filas del top y las tarjetas que se comparten.
- Un recap guardado como playlist en inglés se busca por su nombre: guardarlo otra vez en español crea una segunda playlist.

## 25 de diciembre de 2026 · `chore/prerelease-0.1.5`: versión 0.1.5 para probar la fase 2 (Claude Code)

### Punto de partida

- La fase 2 está en `main` (PR #64, `5955554`, ejecución 86 en verde). El propietario autorizó el 25 de diciembre publicar `v0.1.5-debug` para probarla en su móvil.

### Cambios

- `app/build.gradle.kts`: `versionName` 0.1.5 y `versionCode` 166.
- `debug-prerelease.yml`: la etiqueta propuesta pasa a `v0.1.5-debug`.
- AGENTS.md › Progreso y docs/ROADMAP.md.

### Publicación

- Hecha el 25 de diciembre. PR #65 (ejecución 87 en verde) y PR #66 hacia `main` (`01f4d55`). Los datos del APK están en AGENTS.md › Progreso.
- La ejecución 88, la del PR #66, falló en su primer intento: Maven Central respondió 429 al descargar `nativeruntime-dist-compat` y `core:media` no llegó a probarse. Se repitió solo `unit` y pasó.

### Pendiente

- La prueba del propietario con `v0.1.5-debug`, que se instala encima de `v0.1.4-debug` (misma clave estable). La base de datos sigue en la v85.
  - Tu escucha: la favorita, la redescubierta y la más saltada.
  - El recap de la semana, desde la tarjeta de Inicio (de lunes a miércoles) o desde los recaps anteriores.
  - Encender y apagar rachas y horarios, en Tu escucha y en Ajustes › Historial de escucha.
  - Borrar un día y ver que las cifras cambian.
  - Cómo cambian tus gustos, cuando haya dos meses con 20 escuchas.
  - Lo que quedaba de `v0.1.4-debug`: los bloques C y D y el scrobble de la fase 1.

## 25 de diciembre de 2026 · `docs/fase-2-cerrada`: cierre de la fase 2 (Claude Code)

- Solo documentos. Las tres partes están en `feat/foundation` (`71db9c1`), con la CI en verde: 2.1 (PR #60, ejecución 83), 2.2 (PR #61, ejecución 84) y 2.3 (PR #62, ejecución 85).
- El árbol fusionado es el mismo que probó la ejecución 85.
- Pendiente: ver la fase en un teléfono. `v0.1.4-debug` no la incluye, así que hace falta otra pre-release, con autorización del propietario.
- Pendiente: traducir los textos fijos en inglés de Tu escucha y del recap.

## 25 de diciembre de 2026 · `feat/evolucion-de-gustos`: fase 2.3, cómo cambian los gustos (Claude Code)

### Cambios

- **`TasteTimeline`.** Kotlin puro, a partir de las escuchas de cada artista por día (`artistDays`, que ya existía). No depende del periodo elegido en Tu escucha: siempre mira seis meses. Los nombres se agrupan por artista principal, como en la Biblioteca.
- **Tu escucha.** Tarjeta «Cómo cambian tus gustos», desde que hay dos meses con 20 escuchas. Textos en español e inglés.
- El género usa la misma regla que los géneros más oídos: solo si se conoce el de la mitad. Hoy esos géneros solo llegan de Last.fm, con una clave configurada (`ArtistGenreWorker`); sin ellos la tarjeta muestra artistas. No se muestra estado de ánimo porque aún no hay de dónde sacarlo.

### Pruebas

- `TasteTimelineTest` y `ListeningStatsViewModelTest`. En local, 258 pruebas de `feature:listening` sin fallos.

### Pendiente

- Verlo en el teléfono con un historial de dos meses. En una instalación nueva no saldrá hasta el segundo mes. El historial importado de Spotify no cuenta aquí: va a Tu registro (`record_plays`), aparte de las escuchas del teléfono.

## 25 de diciembre de 2026 · `feat/estadisticas-y-recap-semanal`: fase 2.2, más cifras y recap semanal (Claude Code)

### Cambios

- **Destacados.** Tu favorita, redescubierta y la más saltada, con sus consultas en `ListeningHistorySql` y la regla de lo redescubierto en `Rediscovery` (Kotlin puro: el SQLite de Android 8 no tiene funciones de ventana).
- **Recap semanal.** `RecapPeriod.WeekOf`, semanas ISO de lunes a domingo. La ruta usa el argumento del mes para el número de semana.
- **Rachas y horarios.** `ListeningHabitsPreference`, apagada de inicio. Sin ella no salen en Inicio, en Tu escucha ni en el recap. Se enciende desde una tarjeta de Tu escucha o en Ajustes.
- **Textos.** Los nuevos van en recursos, en español e inglés. Tu escucha y el recap aún tienen unos 200 textos fijos en inglés, heredados de Stash.

### Pruebas

- `HistoryHighlightsTest` y `RediscoveryTest` (datos), `ListeningHistoryQueryPlanTest` (que las consultas nuevas usen los índices), `RecapAvailabilityTest`, `RecapViewModelTest`, `ListeningStatsViewModelTest` y `YourListeningViewModelTest`.
- En local, sin fallos: 55 pruebas de `core:data` y 249 de `feature:listening`, esta vez con la JVM en inglés, como en la CI. `feature:settings` compila.

### Pendiente

- Verlo en el teléfono: la tarjeta de rachas y horarios, los destacados y el recap de la semana.
- 2.3, y traducir los textos fijos de Tu escucha y del recap.

## 25 de diciembre de 2026 · `feat/historial-local`: fase 2.1, historial íntegro y recap solo local (Claude Code)

### Punto de partida

- El propietario pidió empezar la fase 2 mientras prueba `v0.1.4-debug`. La fase va en tres PR: este, las estadísticas y el recap semanal (2.2) y la evolución de los gustos (2.3).
- La revisión encontró que las lecturas de Last.fm ya estaban cortadas desde la fase 1. Solo quedaba a la vista el grupo «On Last.fm» de los recaps anteriores.
- También encontró dos huecos al borrar historial: los saltos (`track_skip_events`) no se borraban nunca y las mezclas no cambiaban hasta el día siguiente.

### Cambios

- **Recap.** Se quita «On Last.fm» de Tu escucha y el origen de la ruta del recap: siempre cuenta el historial del teléfono. El código de Last.fm se queda sin entradas hasta la fase 5.
- **Borrado.** `ListeningHistoryDao.deleteBetween` y `deleteAll` borran también los saltos. Un salto no guarda su día local, así que el repositorio calcula el principio y el final de esos días en la zona del teléfono.
- **Mezclas.** `MixesAfterClear` pide rehacerlas tras borrar días o todo, si están encendidas. Borrar una sola escucha espera a la actualización diaria.
- **Documento.** `docs/HISTORIAL_LOCAL.md`.

### Pruebas

- `HistoryFiguresMatchEventsTest`: 500 escuchas y 60 saltos inventados con una semilla fija. Cada cifra se calcula aparte, sin el SQL de la app, y se compara en cinco periodos; se repite tras cada tipo de borrado y al cerrar y abrir la base.
- `HistorySurvivesMigrationsTest`: historiales de la v58 y la v59 abiertos con todas las migraciones.
- `ListeningHistoryDaoTest`: los saltos según la medianoche de Lima, y cuándo se rehacen las mezclas.
- `LastFmRecapViewModelTest`: el recap que abre la app no consulta Last.fm, ni con un enlace antiguo que lo pida.
- En local: 70 pruebas de `core:data`, sin fallos. De las 239 de `feature:listening` fallan 5, y solo por el idioma de este equipo: esperan «October» y Windows en español da «octubre». La CI corre en inglés y decide.

### Pendiente

- 2.2 y 2.3. El importador de Last.fm de Tu registro sigue oculto y se decide en la fase 5 (auditoría, 6.2).

## 23 de diciembre de 2026 · `chore/prerelease-0.1.4`: versión 0.1.4 para probar los bloques C y D (Claude Code)

### Punto de partida

- El bloque D está completo en `feat/foundation` (`6b4d7fc`). El propietario autorizó el 23 de diciembre publicar `v0.1.4-debug` para probarlo en su móvil, junto con el bloque C.

### Cambios

- `app/build.gradle.kts`: `versionName` 0.1.4 y `versionCode` 165.
- `debug-prerelease.yml`: la etiqueta propuesta pasa a `v0.1.4-debug`.
- AGENTS.md › Progreso y docs/ROADMAP.md, con la publicación de D.2 y D.3.

### Publicación

- Tras fusionar este PR y llevar `feat/foundation` a `main`, «Debug pre-release» se lanza con el APK de la CI de ese último PR, que construye el mismo árbol que `main`.
- Hecho. El PR #56 pasó la [ejecución 81](https://github.com/Luxew/Aincrad-music/actions/runs/51494284758) en verde y se fusionó en `feat/foundation` en `b9d545c`. El PR #57 pasó la [ejecución 82](https://github.com/Luxew/Aincrad-music/actions/runs/51497994081) y se fusionó en `main` en `e163c7c`, con el mismo árbol que `b9d545c`.
- La [ejecución 6](https://github.com/Luxew/Aincrad-music/actions/runs/51501130149) de «Debug pre-release» (`run_id` 51497994081, etiqueta `v0.1.4-debug`) pasó todos sus pasos y publicó la [pre-release](https://github.com/Luxew/Aincrad-music/releases/tag/v0.1.4-debug).
  - La etiqueta apunta a `b9d545c`; versión 0.1.4, código 165.
  - Firmada con la clave estable: SHA-256 del certificado `2c78cffa60c1c80fa5684b993d6dfbb09b62b74b986284490e50c699a096a4e1`.
  - SHA-256 del APK `f542ef5743861bb8e74fb7f832561ef588447dbccd753cdce52f2b3608075e67` (191 590 129 bytes), el mismo que da GitHub para el archivo.
  - Sin sesión, la descarga responde 302.
- Esta nota de publicación va en su propio PR (`docs/publicacion-0.1.4`), solo de documentación: la CI no corre.

### Pendiente

- La prueba del propietario con `v0.1.4-debug`, que se instala encima de `v0.1.3-debug` (misma clave estable). La base de datos pasa de la v84 a la v85.
  - Guardar una canción y abrirla en otro reproductor: título, artista, álbum y portada.
  - Guardar una playlist y verla allí con sus letras; añadirle una canción y ver que aparece.
  - Encender el interruptor, descargar una canción y ver que se copia sola.
  - Repetir la primera prueba en MP3 y oírla entera.
  - Quitar una copia y ver que en Aincrad la canción sigue sonando.

## 23 de diciembre de 2026 · `feat/guardar-en-mp3`: bloque D.3, copias en MP3 (Claude Code)

### Punto de partida

- Última parte del bloque D. Rama desde D.2, así que su PR va después.
- El `ffmpeg` incluido (youtubedl-android 0.17.2, arm64) trae `libmp3lame`: comprobado en el archivo, no en un móvil.

### Cambios

- **Ajustes.** `PhoneCopyPreference.format`: Original (de inicio) o MP3. Vale para lo que se copie desde entonces; las copias que hay no se rehacen. El espacio de «guardar las que ya tienes» se calcula según el formato. Entrada nueva en la búsqueda.
- **`Mp3Converter`**: una sola pasada de `ffmpeg` a 320 kbps, con ID3v2.3, que es lo que leen los reproductores y coches antiguos. Pone título, artista, álbum y artista del álbum de la biblioteca; la portada y las demás etiquetas salen de la descarga. Si la portada no cabe en un MP3, repite sin ella.
  - El plan decía usar después `MetadataEmbedder`. No hace falta: su pasada consulta un catálogo por internet, y la descarga ya tiene esos datos.
- **`DownloadedSongSource`** convierte en la caché y lo borra al terminar; cada pasada limpia lo que dejó otra cortada. Una descarga en la carpeta elegida con SAF pasa antes por la caché.
  - Antes de usar `ffmpeg` espera a que esté desempaquetado (`YtDlpManager.initialize`). La app lo hace cuando el arranque se asienta, y una copia que lanza el sistema podía adelantarse y contar como fallo. Vale también para los `.webm`, que D.1 ya convertía a `.opus`.
- **`SaveToPhoneCoordinator`** prepara la canción fuera del cerrojo de archivos: «Quitar del teléfono» no espera a una conversión, y la canción quitada no vuelve.
- La copia que se renueva en otro formato ocupa el sitio de la anterior, con su letra y su línea en las listas.

### Resultados locales

En Windows, con el toolchain de `%LOCALAPPDATA%\Aincrad\toolchains`. 109 pruebas, 0 fallos y 1 omitida:

- `:core:data`, 2 clases, 16 pruebas: `PhoneCopyDaoTest` (con el tamaño en MP3) y `PhoneCopyPreferenceTest`.
- `:data:download`, 6 clases, 69 pruebas: `Mp3ConverterTest` (la omitida es la del `ffmpeg` de verdad), `DownloadedSongSourceTest`, `SaveToPhoneCoordinatorTest` (cambio de formato, quitar mientras se convierte, conversión fallida y sin espacio), `PhoneMusicFolderTest`, `PhoneNamesTest` y `WebmAudioRemuxerTest`.
- `:feature:settings`, 3 clases, 24 pruebas: la búsqueda y los mensajes. La hoja para elegir el formato no tiene prueba propia.
- La primera pasada no compiló: faltaba importar `PhoneCopyEntity` en `SaveToPhoneCoordinator`. La segunda: `BUILD SUCCESSFUL in 22m 28s`. El módulo `app` lo comprueba la CI.

### Límites

- MP3 desde Opus o M4A pierde algo de calidad y no recupera la que ya no estaba.
- La prueba con un `ffmpeg` de verdad se omite en este equipo, que no lo tiene. **La CI tampoco lo tenía**: las 7 de `MetadataEmbedderRealFfmpegTest` se omitían siempre (7 de las 11 omitidas de cada ejecución). `foundation.yml` lo instala ahora en `unit`, y corren las 8. Es el de Ubuntu, no el que lleva la app.
- Cuánto tarda una conversión en un móvil, sin medir.

### Pendiente

- ~~La CI de este PR y fusionarlo.~~ PR #54, con la ejecución 79 en verde (12.442 pruebas, 0 fallos y 4 omitidas: las 8 del `ffmpeg` de verdad corrieron), fusionado en `feat/foundation` en `6b4d7fc`. En `main` con el PR #55, `d89d24e`, tras la ejecución 80 en verde.
- En el móvil: guardar una canción en MP3, oírla entera en otro reproductor y ver título, artista, álbum y portada.

## 23 de diciembre de 2026 · `feat/guardar-listas-y-letras`: bloque D.2, álbumes, playlists y letras (Claude Code)

### Punto de partida

- Segunda parte del bloque D. Rama desde `422fdbd` (D.1), así que su PR va después del de D.1.
- Sin cambios de base de datos: `phone_playlists` y las columnas de letras ya venían en la v85.

### Cambios

- **Playlists.** Guardar una apunta la playlist y todas sus canciones, también las que se habían quitado del teléfono. `MusicRepository.setPlaylistDownload` (o `SharedMixRepository.setDownload` en una mezcla seguida) descarga lo que falta y lo que se añada después.
  - `M3uWriter` (`core/data/playlistfile`) escribe la lista: `#PLAYLIST`, `#EXTINF` y rutas relativas. `PhoneCopyDao.PLAYLIST_SONGS` da las canciones que ya están en el teléfono, en el orden de `TrackDao.getByPlaylist`; los dos `ORDER BY` tienen que ir a la par.
  - Se reescribe solo si cambia la huella del texto, y sobre el mismo archivo. Si la playlist cambia de nombre, se crea la lista nueva y se borra la vieja. Dos playlists con el mismo nombre: la segunda lleva «(2)».
  - Quitarla borra su lista y sus copias, menos las que tiene otra playlist guardada.
- **Álbumes.** Son sus canciones, sin lista: los reproductores ya las agrupan.
- **Selección múltiple.** Acción nueva en la biblioteca y en las páginas de playlist, álbum, artista y «Me gusta». Con más de 100 canciones sin descargar pregunta antes.
- **Letras.** `LrcText` (`core/data/lyrics`) sale de `LyricsSidecarWriter` y lo usan los dos. La duración ya no depende de los dígitos del idioma del teléfono. Si la canción cambia de nombre, su letra también.
- **`PhoneMusicFolder`** escribe `.lrc` y `.m3u8` en la colección de archivos de MediaStore, con los tipos que `Music` admite desde Android 11. En Android 10, `takesTexts` es falso y solo van canciones.
- **`SaveToPhoneCoordinator`**: en cada pasada, canciones, letras y listas, en ese orden. El observador también espera letras y listas atrasadas. Una letra o lista que no se puede escribir se deja hasta que cambie su texto, sin contar como canción fallida.
- **Cancelar** suelta también lo pedido que aún se descarga y las playlists a medio guardar (en D.1 se copiaban al llegar).
- Dos canciones con el mismo nombre y distinto formato ya no comparten nombre: la segunda se numera, para que cada una tenga su letra.

### Resultados locales

En Windows, con el toolchain de `%LOCALAPPDATA%\Aincrad\toolchains`. 120 pruebas, 0 fallos, en la primera pasada (`BUILD SUCCESSFUL in 43m 23s`):

- `:core:data`, 5 clases, 58 pruebas: `PhoneCopyDaoTest`, `LrcTextTest`, `M3uWriterTest` (lo que escribe lo vuelve a leer el lector de la app) y las dos del lector de listas.
- `:data:download`, 3 clases, 49 pruebas: `PhoneNamesTest`, `PhoneMusicFolderTest` (MediaStore simulado) y `SaveToPhoneCoordinatorTest` (listas al día, cambio de nombre, quitar, letras tardías, cancelar y Android 10).
- `:data:lyrics` `LyricsSidecarWriterTest`: 11. `:feature:settings` `PhoneMessageTest`: 2.
- `:feature:library` y `:feature:nowplaying` compilan. Las pantallas y el diálogo de «más de 100» no tienen prueba propia. El módulo `app` lo comprueba la CI.

### Límites

- Las mezclas de Stash no se guardan como playlist; sus canciones sí, una a una o por selección.
- Una letra borrada desde otra app vuelve solo si llega una más nueva o se renueva la canción.
- Qué hace cada reproductor con las listas y las letras solo se puede ver en un móvil.

### Pendiente

- ~~La CI de este PR y fusionarlo.~~ PR #52, con la ejecución 77 en verde, fusionado en `feat/foundation` en `5b12975`. En `main` con el PR #53, `320d0c1`, tras la ejecución 78 en verde.
- En el móvil: guardar una playlist y abrirla en otro reproductor con sus letras; añadirle una canción y ver que aparece; cambiarle el nombre; quitarla.

## 23 de diciembre de 2026 · `feat/guardar-en-telefono`: bloque D.1, canciones para cualquier reproductor (Claude Code)

### Punto de partida

- El propietario pidió poder oír su música en otros reproductores, como hace OfflineTune, y aprobó el plan del bloque D. Decidió: una copia en `Music/Aincrad Music` (la app conserva la suya); formato original, con MP3 como opción; botón más interruptor para las descargas nuevas; playlists `.m3u8` y letras `.lrc`.
- OfflineTune no tiene licencia: ni código ni recursos suyos.
- Rama desde `b3e0dba` (`feat/foundation`, con el bloque C).
- Hasta ahora las descargas viven en `filesDir/music`: otras apps no las ven y se borran al desinstalar.

### Cambios

- **Base de datos v85.** `phone_copies` (canción, si se quiere, URI, carpeta, nombre, tamaño, tamaño y sello de etiquetas del origen, intentos y error) y `phone_playlists` (para D.2). `MIGRATION_84_85` solo crea las dos tablas. `schemas/85.json`, exportado por la compilación.
- **Qué falta por copiar** es una consulta, `PhoneCopyDao.PENDING`: lo pedido con el botón, lo de playlists guardadas y, con el interruptor, las descargas propias sin fila. No hay que tocar los sitios que terminan una descarga.
  - `OWN_DOWNLOAD`: con «me gusta» o en una playlist que no sea una mezcla. Lo que las mezclas bajan solas llenaría la carpeta.
  - Al encender el interruptor, lo que ya está descargado queda como «no pedido». Tras restaurar una copia de seguridad se vuelve a anotar (`LibrarySwaps`).
  - Se renueva una copia si cambia el tamaño del archivo o hay etiquetas más nuevas; no si la biblioteca cambia de carpeta.
  - Al unir duplicados (`TrackMerger`), la copia pasa a la fila que queda.
- **Motor**, en `data/download/.../phone/`:
  - `PhoneNames`: nombres legibles, sin caracteres que Android no admite, cortados por bytes y numerados si se repiten.
  - `PhoneMusicFolder`: MediaStore, sin permisos. El archivo queda pendiente hasta estar entero y el antiguo se borra solo entonces.
  - `DownloadedSongSource`: lee la descarga, también de la carpeta elegida con SAF. Un `.webm` pasa antes a `.opus`, porque MediaStore lo trata como vídeo.
  - `SaveToPhoneCoordinator`: espacio libre antes de cada canción (deja 300 MB), tres intentos por canción, compara los bytes escritos con los del origen y nunca borra un archivo que no sea la copia que anotó.
  - `SaveToPhoneWorker`: trabajo único de WorkManager; con cuatro canciones o más muestra progreso.
- **Interfaz.** `LocalSaveToPhone` y `SaveToPhoneOption` en `core/ui`, en `TrackOptionsSheet` (todos los menús de canción) y en el menú ⋮ del reproductor. `SaveToPhoneHost` en `StashScaffold`. Grupo «Otros reproductores» en Ajustes › Biblioteca y almacenamiento, y su resultado en la búsqueda. Textos en inglés y español; los demás idiomas ven el inglés.
- **Todas las canciones.** `ScanRules` salta `Music/Aincrad Music` y no deja añadirla.

### Resultados locales

En Windows, con el toolchain de `%LOCALAPPDATA%\Aincrad\toolchains`. 188 pruebas, 0 fallos en su última ejecución:

- `:core:data`, 8 clases, 58 pruebas: `MigrationV84V85Test` (contra `85.json`, y la cadena 83→85), `MigrationV83V84Test`, `AllMigrationsChainTest`, `PhoneCopyDaoTest` (la consulta de pendientes) y las de unir duplicados, con un caso nuevo para la copia.
- `:data:download`, 5 clases, 72 pruebas: `PhoneNamesTest`, `PhoneMusicFolderTest` (con un MediaStore simulado), `SaveToPhoneCoordinatorTest` (Room en memoria y la carpeta en memoria: cancelar, sin espacio, archivo ilegible, copia borrada desde fuera, mejora de calidad, interruptor y observador), `MediaStoreSendFolderTest` y `SongSenderTest`.
- `:feature:library` (`allsongs`), 4 clases, 27 pruebas. `:feature:settings` (búsqueda, mensajes y Drive), 4 clases, 31 pruebas.
- `:feature:nowplaying` compila.
- La primera pasada (28 min 51 s) falló: apóstrofos sin escapar en los textos en inglés, una importación olvidada en `ScanRules` y una canción de prueba sin sus claves canónicas. La segunda, tras corregirlo: `BUILD SUCCESSFUL in 12m 6s`.
- `SaveToPhoneWorker` no tiene prueba propia. El módulo `app` (el arranque y `StashScaffold`) no se compila aquí: lo comprueba la CI.

### Límites

- Android 10 o superior; en 8 y 9 la opción no aparece. Tarjeta microSD, fuera.
- Tras reinstalar, Android no deja a la app tocar las copias antiguas: al guardar otra vez puede quedar una canción repetida.
- Cancelar deja en paz lo que esperaba copia. Una canción pedida que aún se está descargando se copia al llegar (D.2 lo cambia: también se suelta).

### Pendiente

- ~~La CI de este PR y fusionarlo.~~ PR #50, con la ejecución 75 en verde (`unit`, `debug` y `native`), fusionado en `feat/foundation` en `a642c16` («Create a merge commit»). En `main` con el PR #51, `07078df`. La ejecución 76 falló primero en `unit` porque Maven no sirvió el `android-all` de Robolectric (12 pruebas de `core:media` sin arrancar, el mismo código que la 75); repetido solo ese trabajo, en verde.
- En el móvil: guardar una canción y abrirla en otro reproductor (título, artista, álbum y portada); encender el interruptor y descargar otra; quitar una copia y ver que en Aincrad sigue sonando. Necesita el APK `v0.1.4-debug`, que no se publica sin preguntar al propietario.

## 20 de diciembre de 2026 · `feat/graficos-aincrad`: bloque C.3, gráficos y tonos de Aincrad (Claude Code)

### Punto de partida

- Rama desde `4d2fe31`, la punta de `feat/textos-aincrad` (C.2, PR #46, ya fusionado en `feat/foundation` en `4515395`), porque `DiscordRpcCoordinator` y la prueba de la notificación de actualización también cambian allí.
- Inventario:
  - `ic_stat_stash`, el vinilo de Stash, en las notificaciones de actualización (`UpdateCheckWorker` y `AppUpdater`). Las demás notificaciones usan iconos de Android.
  - La imagen de reserva de Discord apuntaba al `ic_launcher_foreground.png` del repositorio de Stash.
  - El logotipo claro usaba el morado de Stash: `WordmarkPlainLight = #1E0742`.
  - El widget en modo claro usaba los morados de Stash (`#1A0B2E`, `#5B4680`, `#EEE7FC`) y en oscuro sus azules (`#0D0D18`, `#E8E8F0`, `#A0A0B8`, `#1A1A2E`).
  - Tonos fijos `#06060C` y `#0D0D18`: el botón Online/Offline sobre portada, la marca de Spotify en Sync, las caras de Listen Together, dos vistas previas y un comentario de `ChromeGlass`; además el fondo de la página de Tu registro.

### Cambios

- `core/data/.../drawable/ic_stat_aincrad.xml` (nuevo): el anillo y la nota de `ic_launcher_monochrome`, recortados a 75,6 de la cuadrícula de 108 para llenar la zona útil de 20 dp, con el anillo a 3,5 de trazo. Sustituye a `ic_stat_stash.xml`, que se borra. `UpdateCheckWorker`, `AppUpdater` y `UpdateCheckWorkerRunTest` lo usan.
- `docs/brand/aincrad-music-discord.png` (nuevo, 512 px, 15 KB): el icono del lanzador (fondo `#0B1119`, anillo y disco dorados `#EAA600`, nota `#484848`), dibujado con System.Drawing por `docs/brand/render-discord-icon.ps1` a partir de las mismas medidas que `ic_launcher_foreground.xml`. `DiscordRpcCoordinator.FALLBACK_ICON_URL` lo pide a `raw.githubusercontent.com/Luxew/Aincrad-music/refs/heads/main/...`, así que funciona cuando llega a `main`.
- `WordmarkInk.kt`: `WordmarkPlainLight = StashTextPrimaryLight` (`#343D43`). `WordmarkInkTest`: la tinta clara sin canción es `#343d43`; los casos de color conocido se recalculan con la misma regla (`#434749`, `#636a5a`, `#676e72`; un script de node con las fórmulas de `ColorMath.kt` reproduce primero los valores antiguos con `#1E0742`). Los tres de portada comprueban que la tinta cambia y mantiene 4,5:1 en los dos fondos claros.
- `widget_colors.xml`: claro a `#343D43`, `#505C64` y `#E8ECEF`; oscuro a `#19232E`, `#F2F6FA`, `#A8B5C1` y `#212C38` (los de `Color.kt`).
- `StreamingModeChip`: sobre portada, `StashTextPrimary` y `StashBackground` en lugar de `#F4F4F8` y `#06060C`. `SessionUi.FACE_INK`: `StashBackground`. `SyncArt.SpotifyMark`: arcos negros, como la marca de Spotify. `SelectionBars`: las vistas previas sobre `#0B1119`. `ChromeGlass`: comentario.
- `RecordScreen.RECORD_GROUND_ARGB` se queda en `#06060c`: es el fondo del CSS ya compilado de la página de Tu registro, y así no parpadea. El comentario ahora lo explica.
- AGENTS.md › Progreso y docs/ROADMAP.md › Restos de Stash.

### Resultados locales

- `:core:ui` `WordmarkInkTest`: 6 pruebas, 0 fallos.
- `:core:data` `UpdateCheckWorkerRunTest`, `AppUpdaterTest` y `DiscordRpcClientTest`: 28 pruebas, 0 fallos.
- `:feature:nowplaying`, `:feature:sync` y `:feature:record` compilan (`compileDebugKotlin`).
- BUILD SUCCESSFUL en 22 min 47 s. El módulo `app` (colores del widget) no se compila en Windows: lo comprueba la CI.

### Publicación

- PR #48, con la ejecución 73 en verde. Fusionado en `feat/foundation` en `b3e0dba` («Create a merge commit»).
- PR #49, a `main` en `6ab527b`, tras la [ejecución 74](https://github.com/Luxew/Aincrad-music/actions/runs/50691666110) en verde: 12.348 pruebas JVM, 0 fallos y 11 omitidas. El primer intento de `debug` cayó por un 403 de apt (`packages.microsoft.com`) y se relanzó. `main` y `feat/foundation` quedan con el mismo árbol.
- La imagen de reserva de Discord ya responde 200 desde `main` (PNG, 15.348 bytes).

### Pendiente

- Ver en el móvil el icono de la notificación de actualización, el widget en los dos modos y el logotipo claro.

## 20 de diciembre de 2026 · `feat/textos-aincrad`: bloque C.2, la app se llama Aincrad Music en sus textos (Claude Code)

### Punto de partida

- Rama desde `feat/sin-restos-stash` (C.1, PR #44), porque toca los mismos recursos de Ajustes.
- Inventario: 197 cadenas en inglés con «Stash» y sus traducciones en 17 idiomas, más unos 30 textos fijos en Kotlin que se ven o salen del móvil.

### Reglas

- Por defecto, «Stash» como nombre de la app pasa a «Aincrad Music».
- Nombres de función, a «Aincrad»: `settings_stash_mixes_title` («Aincrad Mixes»), `record_in_mixes_subtitle`, `radio_engine_stash` y `radio_engine_classic` (y sus versiones de Ajustes).
- «Not in your Stash yet» (`record_mixes_lost*`) habla de la biblioteca: «library» en inglés, «biblioteca» en español y en polaco.
- Inglés: «a Stash» pasa a «an Aincrad Music». Francés: «de Stash» y «que Stash» pasan a «d’Aincrad Music» y «qu’Aincrad Music».
- No cambian (lista en el script, por clave):
  - el módulo `feature/community` entero;
  - claves de la web de Stash, sus cuentas, el espejo de «me gusta», donaciones y apoyo, «Send to computer», QR, Listen Together, salas, DJ, sesiones, «Play on…», la sección Community de Inicio, `station_share_text`, `home_cd_discord` y los anuncios del ticker;
  - Acerca de: «Based on Stash» y los avisos de código abierto;
  - el Tidal de Stash y sus servidores (`settings_addons_tidal_check*`, `_stash_desc`, `_own_desc`, `_use_stash*`): el relé sigue apagado;
  - `settings_cloud_gdrive_backup_default_subtitle`: la carpeta de Google Drive se llama de verdad «Stash» (`DriveFolders.ROOT_NAME`).
- Textos fijos en Kotlin que cambian: `UnplayableMessages`, la etapa «Stash» de `SignalPath`, «Stash Liked Songs» de `LikeDestinationSheet`, el diagnóstico de trabajo en segundo plano, la cabecera del informe de fallos, el nombre en Discord, el aviso de enlaces de Tidal, `media_player` y `submission_client` de ListenBrainz, `Destination.STASH.serviceName`, el canal de notificación de actualizaciones, `ENCODER=`, `[by:]` de las letras, el filtro «Stash» de Me gusta, el aviso de la carpeta de descargas, el pie y el aviso de privacidad del recap de Last.fm y el aviso de Tidal de la búsqueda.
- No cambian: User-Agent, cabeceras `X-Stash-*`, nombres de wakelock, rutas de carpetas, el nombre del mix sembrado «Stash Discover» (la migración lo busca por ese nombre) y los textos de pantallas que siguen apagadas (Made for you, compartir mezclas, Listen Together).

### Cambios

- 36 archivos de recursos: 833 líneas en 17 idiomas (inglés 108; alemán, francés, portugués de Brasil y chino 91; español 90; coreano 58; italiano 46; gallego 43; ruso 21; árabe, persa, filipino, hindi, maratí y polaco 17; indonesio 1). Siguen 430 líneas con «Stash», todas de la lista de arriba.
- Una frase en español rehecha a mano: «Su versión más reciente necesita una versión de Aincrad Music más reciente que esta».
- 20 archivos Kotlin con textos fijos, o con comentarios que los citan.
- Pruebas actualizadas: `UndecodableAudioTest`, `PlayerRepositoryUndecodableTest`, `SignalPathExplainerTest`, `HiResOutputControllerTest`, `BackgroundWorkDiagnosticsContributorTest`, `UpdateCheckWorkerRunTest`, `AppUpdaterTest`, `MetadataEmbedderArgsTest`, `LyricsSidecarWriterTest`, `LastFmRecapViewModelTest`, `AddonScreensTest`, `AddFromLinkSharedTest`, `FlacUpgradeUiStateTest`, `SpotifyAccountCopyTest`, `CloudAccountCardsTest` y `TasteWordsTest`.
- `LastfmWordsTest` y `HistoryMixesVectorsTest` comparan con los vectores de la web de Stash: siguen leyendo la web y aceptan el nombre de Aincrad («library» en «Not in your Stash yet») donde la web dice «Stash».
- AGENTS.md › Progreso y docs/ROADMAP.md › Restos de Stash.

### Resultados locales

Con JDK 17 y `--max-workers=2`, solo las clases de prueba que tocan textos cambiados (`--tests`):

- `core:data` (diagnóstico, notificaciones de actualización, informe de fallos): 4 clases, 41 pruebas, 0 fallos.
- `core:media`: 4 clases, 58 pruebas, 1 fallo que no viene de este cambio. `SignalPathExplainerTest` › «a fractional reference keeps its decimal» encuentra la etapa por su nombre nuevo, pero este Windows escribe «431,5 Hz» con coma, y la prueba espera «431.5». La CI corre en inglés.
- `data:download` (`MetadataEmbedderArgsTest`): 13 pruebas, 0 fallos. `data:lyrics` (`LyricsSidecarWriterTest`): 11, 0 fallos.
- `feature:settings` (pantallas de complementos, búsqueda, nube, Spotify, FLAC): 7 clases, 99 pruebas, 0 fallos.
- `feature:listening`: 2 clases, 28 pruebas, 1 fallo por la misma causa: «Your septiembre on Last.fm», con el nombre del mes en el idioma de este Windows.
- `feature:record`: 5 clases, 27 pruebas. `HistoryMixesVectorsTest` falló al principio en una tercera comparación con la web («lostPlay»). Se arregló con la misma regla y se repitió: 11 pruebas, 0 fallos, `BUILD SUCCESSFUL in 4m 38s`.
- Compilan sin errores `feature:library`, `feature:search`, `feature:home`, `feature:nowplaying` y `feature:sync`.
- El módulo `app` no se compila aquí: su APK no se puede construir en Windows. La CI lo comprueba, junto con el resto de las pruebas.

### Publicación

- PR #46, con la [ejecución 71](https://github.com/Luxew/Aincrad-music/actions/runs/50686788054) en verde a la primera (`unit`, `debug`, `native`). En inglés, la CI no tuvo los dos fallos de idioma de este Windows.
- Fusionado en `feat/foundation` en `4515395` («Create a merge commit»). El PR #47 lo llevó a `main` en `188bdd1`, con la ejecución 72 en verde.
- Sigue C.3 (gráficos, entrada de arriba).

## 20 de diciembre de 2026 · `feat/sin-restos-stash`: bloque C.1, fuera de Ajustes lo que solo sirve con Stash (Claude Code)

### Punto de partida

- Rama desde `aa6ba4d` (PR #42 fusionado en `feat/foundation`; `main` tiene el mismo árbol en `eee9187`).
- El propietario pidió empezar el bloque C mientras prueba `v0.1.3-debug`. El PR #19 ya había quitado compartir, Listen Together, Community, «Made for you» y la cinta de donantes.
- Inventario de lo que seguía visible con el nombre o los productos de Stash:
  - Ajustes: la tarjeta «Support Stash» arriba del todo (`SupportBanner`, siempre visible), «Star Stash on GitHub» en Acerca de, y en Biblioteca y almacenamiento «Export for / Import from Stash on the web» y «Send to computer» (para Stash de escritorio). «Your Stash» ya estaba oculto (`WEB_LINK_ENABLED` apagado), igual que la oferta de apoyo de Fuentes sin pérdida, aunque la búsqueda aún la encontraba.
  - Textos: unas 230 cadenas en inglés nombran «Stash» (182 en Ajustes), más sus traducciones (unas 110 por idioma en Ajustes de fr, pt-BR, de, es-ES y zh-CN), y unas 130 cadenas fijas en Kotlin. Van en C.2.
  - La meta de donaciones que pide la tarjeta ya no salía a la red: `DonationGoalRepository.injectedUrl()` queda vacía con `ShareConfig.STASH_WORKER_ENABLED` apagado.

### Cambios

- `StashCompanions` (nuevo, `feature/settings`): `SHOWN = false` y las claves de búsqueda que solo llevan a esas filas (`SEND_TO_COMPUTER`, `SUPPORTER_OFFER`).
- `SettingsHubScreen`: la tarjeta de apoyo solo con `SHOWN`; su `SupportCardViewModel` ya no se crea al abrir Ajustes. La búsqueda pasa `stashCompanions = StashCompanions.SHOWN`.
- `SettingsSearch.searchableIndex`: nuevo `stashCompanions` (por defecto `true`, como los demás filtros), que quita esas claves.
- `SettingsLibraryStorageScreen`: las dos filas de Stash on the web y «Send to computer», solo con `SHOWN`.
- `SettingsAboutScreen`: «Star Stash on GitHub» pasa a «Aincrad Music on GitHub» (`github.com/Luxew/Aincrad-music`, clave `ABOUT_SOURCE`) y «Based on Stash» (`github.com/rawnaldclark/Stash · GPL-3.0`, clave `ABOUT_STASH`). Cadenas en inglés y en `values-es-rES`; las direcciones no se traducen.
- `SettingsSearchTargetsTest`: dos pruebas nuevas (Aincrad oculta esas claves y mantiene las de Acerca de; con `stashCompanions = true` no se quita nada).
- AGENTS.md › Progreso (también la publicación de `v0.1.3-debug`) y docs/ROADMAP.md › Restos de Stash.

### Resultados locales

- `gradlew :feature:settings:testDebugUnitTest` (JDK 17, `--max-workers=2`): `BUILD SUCCESSFUL in 11m 37s`. 51 clases y 424 pruebas, 0 fallos, 0 errores, 0 omitidas; `SettingsSearchTargetsTest` pasa sus 8, con las 2 nuevas.
- El módulo `app` no se compiló aquí: su APK no se puede construir en Windows. Lo comprueba la CI.

### Publicación

- PR #44, con la [ejecución 69](https://github.com/Luxew/Aincrad-music/actions/runs/50679200277): el primer intento de `unit` y `debug` falló en unos 30 s por un `429 Too Many Requests` de Maven Central al resolver los plugins de Gradle. Se relanzaron esos dos trabajos y pasaron; `native` pasó a la primera.
- Fusionado en `feat/foundation` en `a84d79f` («Create a merge commit»). El PR #45 lo llevó a `main` en `0bb98f8`, con la [ejecución 70](https://github.com/Luxew/Aincrad-music/actions/runs/50683760602) en verde (`unit`, `debug`, `native`); `main` y `feat/foundation` quedan con el mismo árbol.
- Siguen C.2 (textos, entrada de arriba) y C.3 (gráficos).

## 20 de diciembre de 2026 · `chore/prerelease-0.1.3`: versión 0.1.3 para probar la fase 1 (Claude Code)

### Punto de partida

- La clave en Ajustes (PR #40) se fusionó en `feat/foundation` en `2c2a43f`, con la [ejecución 65](https://github.com/Luxew/Aincrad-music/actions/runs/50666634974) en verde. Su primer intento de `debug` falló en 29 s por un `429 Too Many Requests` de Maven Central al resolver los plugins de Gradle; se relanzó ese trabajo y pasó.
- El PR #41 llevó a `main` el candado, el estado del scrobble y la clave: `2ce96e1`, con la [ejecución 66](https://github.com/Luxew/Aincrad-music/actions/runs/50670147951) en verde (`unit`, `debug`, `native`).
- El propietario autorizó el 20 de diciembre publicar `v0.1.3-debug` para probar la fase 1 en su móvil.

### Cambios

- `app/build.gradle.kts`: `versionName` 0.1.3 y `versionCode` 164. «Debug pre-release» exige que la etiqueta coincida con el `versionName` del APK, y Android y el actualizador solo instalan un `versionCode` mayor.
- `debug-prerelease.yml`: la etiqueta propuesta pasa a `v0.1.3-debug`.
- AGENTS.md › Progreso.

### Publicación

- Tras fusionar este PR y llevar `feat/foundation` a `main`, «Debug pre-release» se lanza con el APK de la CI de ese último PR, que construye el mismo árbol que `main`.
- Hecho. El PR #42 pasó la [ejecución 67](https://github.com/Luxew/Aincrad-music/actions/runs/50672647911) en verde y se fusionó en `feat/foundation` en `aa6ba4d`. El PR #43 pasó la [ejecución 68](https://github.com/Luxew/Aincrad-music/actions/runs/50675064226) en 16 min 40 s y se fusionó en `main` en `eee9187`, con el mismo árbol que `aa6ba4d`.
- La [ejecución 5](https://github.com/Luxew/Aincrad-music/actions/runs/50677190806) de «Debug pre-release» (`run_id` 50675064226, etiqueta `v0.1.3-debug`) pasó todos sus pasos y publicó la [pre-release](https://github.com/Luxew/Aincrad-music/releases/tag/v0.1.3-debug). El primer intento de lanzarla desde el navegador cerró el formulario sin crear ninguna ejecución; el segundo creó solo esta.
  - La etiqueta apunta a `aa6ba4d`; versión 0.1.3, código 164.
  - Firmada con la clave estable: SHA-256 del certificado `2c78cffa60c1c80fa5684b993d6dfbb09b62b74b986284490e50c699a096a4e1`.
  - SHA-256 del APK `a269e8f61a471e871c14a0ce0f5f3dc01c63a8512868b5d90984ecf45f09ec6f` (191 399 551 bytes), el mismo que da GitHub para el archivo.
  - Sin sesión, la descarga responde 302.

### Pendiente

- La prueba del propietario con `v0.1.3-debug`: su clave en Ajustes › Last.fm, conectar, Now Playing, un scrobble y el modo avión con varias escuchas. Se instala encima de `v0.1.2-debug`, firmada con la misma clave estable.

## 20 de diciembre de 2026 · `feat/lastfm-clave-ajustes`: fase 1 de Smart Mix, la clave de Last.fm en Ajustes (Claude Code)

### Punto de partida

- Rama desde `be3a9f1` (el estado del scrobble, PR #39, fusionado en `feat/foundation` en `3fe880f` con la ejecución 64 en verde).
- El plan (fase 1.2, documento v2 §4.3) pide escribir la clave de API y el secreto en Ajustes › Last.fm, cifrados con Android Keystore y con prioridad sobre los del build. Así la pre-release pública no lleva ningún secreto. Es el commit 5 de la auditoría; su commit 6 (`api_key` en `LogRedaction` y Last.fm fuera de los «me gusta») ya llegó con el candado.
- El propietario conserva su clave de Last.fm existente; no se crea otra. La clave del build sigue tal cual (`LASTFM_API_KEY` y `LASTFM_API_SECRET` desde `local.properties` o el entorno) y en la CI está vacía.
- Antes de que una clave permita conectar había que ocultar lo que solo lee Last.fm: con la cuenta conectada, la mezcla «Recommended by Last.fm» y la fuente Last.fm del recap se encendían y fallaban contra el candado.

### Cambios

- **Lo que solo lee Last.fm, oculto.**
  - `LastFmRecommendationSource`: sin lecturas (`LastFmMethodPolicy.readsAllowed`) la receta no se crea ni se activa, conectado o no. Una mezcla que dejara Stash se desactiva y su lista se oculta, sin borrarse. `LastFmRecommendationState.offered` es falso, y la tarjeta de Sync (`SyncHistoryScreen`) solo sale si es verdadero.
  - `LastFmRecapAccount.user` es siempre nulo sin lecturas: el recap no ofrece la fuente Last.fm.
- **La clave del propietario.**
  - `LastFmUserKey` (`LastFmUserKeyStore.kt`): clave y secreto sin los espacios de un pegado. Solo pasan de 16 a 64 letras y dígitos; Last.fm da 32 hexadecimales. `toString` no nombra ninguno.
  - `EncryptedLastFmUserKeyStore`: sella `v1\nclave\nsecreto` con `TinkEncryptionManager` (AES-256-GCM, la clave maestra en Android Keystore, el mismo keyset que las cuentas) y guarda solo los bytes sellados, en Base64, en el DataStore `lastfm_own_key`. Una clave que no abre (Keystore perdido, archivo dañado) se lee como ninguna; el registro dice solo el tipo de error.
  - El archivo queda fuera de la copia en la nube y de la transferencia entre dispositivos (`data_extraction_rules.xml`; `allowBackup` ya es falso) y de la copia propia de la app (`DatabaseBackupManager.NEVER_BACKED_UP`).
  - `LastFmCredentialsSource` da la clave en uso: la del propietario gana a la del build, que conserva sus demás ajustes. `current`, `ready()` (espera a leer la clave guardada), `configured` y `origin` (`OWN`, `BUILD`, `NONE`).
  - `saveOwnKey` devuelve `SAVED`, `INVALID` o `FAILED`. Guardar o quitar una clave que cambia la `api_key` en uso borra la sesión de Last.fm: las sesiones van atadas a la clave que las creó. Corregir solo el secreto la conserva.
- **El cliente y el scrobbler.**
  - `LastFmApiClient` lee la clave en cada petición, así que un cambio vale en la siguiente sin reiniciar. Las pruebas siguen pasando credenciales fijas.
  - `LastFmScrobbler` espera a `ready()` antes de firmar: al arrancar, la sesión puede llegar antes que la clave guardada. Sin clave, la pasada queda retenida sin pedir reintento (la red no lo arregla), el worker no tiene nada que hacer y Now Playing no sale.
- **Ajustes › Last.fm.**
  - Sin clave, la tarjeta pide «Añadir clave» en lugar de desaparecer.
  - Una fila dice de quién es la clave (la tuya, cifrada en este móvil; o la incluida en la app) con «Cambiar» o «Usar la mía», y «Quitar» con confirmación.
  - El diálogo pide la clave y el secreto (oculto). Los campos piden al teclado que no aprenda lo escrito y viven en `remember`, no en el estado guardado. Un error dice si no parece una clave o si no se pudo guardar.
  - Conectado: las escuchas grabadas en Last.fm y las que no aceptó (`scrobbleStatusCounts()`). «Sincronizar ahora» dice cuántas no aceptó si ninguna se grabó.
  - `LastFmKeyViewModel` (nuevo) lleva la clave y el recuento; `SettingsViewModel` usa `configured` y pide la autorización con la clave en uso.
  - Textos en inglés y en español de España.
- AGENTS.md › Progreso.

### Verificación

- Pruebas nuevas:
  - `LastFmCredentialsSourceTest`: la propia gana a la del build, que conserva lo demás; sin ninguna no hay configuración; un cambio vale al momento; los espacios de un pegado; cuándo se cierra la sesión; quitarla; lo que no parece una clave; un fallo al guardar; `ready()` espera; nada impreso muestra la clave ni el secreto.
  - `EncryptedLastFmUserKeyStoreTest` (DataStore real en un archivo temporal, con un sellador de prueba): vuelve tras reiniciar, el archivo no lleva la clave ni el secreto en claro, se borra, y una clave que no abre o una entrada dañada se leen como ninguna.
  - `LastFmApiClientKeyChangeTest`: la clave guardada firma la petición siguiente y al quitarla vuelve la del build, con la firma de cada secreto; el secreto no viaja.
  - `LastFmScrobbleStatusTest`: sin clave las escuchas esperan, nada sale y no se pide reintento, y al guardarla salen; al arrancar, la pasada espera a la clave guardada.
  - `LastFmRecommendationSourceTest`: sin lecturas la mezcla no se crea ni conectado, una mezcla de Stash se oculta sin borrarse, y el estado dice que no se ofrece.
  - `LastFmRecapAccountTest`: sin lecturas no hay usuario de Last.fm.
  - `LastFmKeyViewModelTest` (`:feature:settings`): origen y recuento, guardar, los dos errores, quitar, y un recuento que no se puede leer.
  - `DatabaseBackupExportScopeTest` exige que `lastfm_own_key` quede fuera de las copias.
- Local, en Windows, con el toolchain de `%LOCALAPPDATA%\Aincrad\toolchains` (41 min 29 s, `BUILD SUCCESSFUL`):
  - `:core:data:testDebugUnitTest` con `*LastFm*` y `*DatabaseBackupExportScopeTest`: 29 clases y 214 pruebas, 0 fallos, 0 errores, 0 omitidas. Entre ellas `LastFmCredentialsSourceTest` 11 de 11, `EncryptedLastFmUserKeyStoreTest` 8 de 8, `LastFmApiClientKeyChangeTest` 2 de 2, `LastFmScrobbleStatusTest` 10 de 10, `LastFmRecommendationSourceTest` 13 de 13, `LastFmRecapAccountTest` 6 de 6 y `DatabaseBackupExportScopeTest` 19 de 19.
  - `:feature:settings:testDebugUnitTest` con `LastFmKeyViewModelTest`: 5 de 5. Compilan las pruebas de `:feature:settings`, y `:feature:sync`, `:feature:listening` y `:data:download`.
- No se ejecutó en local la suite completa ni `:app:assembleDebug`. La CI es la referencia.
- Sin dispositivo: falta la prueba del propietario con su clave.

### Pendiente

- Hecho: PR #40, fusionado en `feat/foundation` en `2c2a43f` (ejecución 65), y en `main` con el PR #41 (`2ce96e1`, ejecución 66).
- La prueba en el móvil, con `v0.1.3-debug` (autorizada el 20 de diciembre): añadir su clave en Ajustes › Last.fm, conectar, ver Now Playing, un scrobble, y el modo avión con varias escuchas (cada una llega una vez).
- La clave del build sigue sirviendo a quien compile la app con la suya en `local.properties`.

## 19 de diciembre de 2026 · `feat/lastfm-estado-scrobble`: fase 1 de Smart Mix, el estado del scrobble (Claude Code)

### Punto de partida

- El candado (PR #38) se fusionó en `feat/foundation` en `3ef5883`, con la [ejecución 63](https://github.com/Luxew/Aincrad-music/actions/runs/50517872299) de la CI en verde: `unit` con 12 295 pruebas, 0 fallos y 11 omitidas; `debug`, firmado con la clave estable; `native`.
- Rama desde `3ef5883`. La base de datos estaba en la versión 83.
- El plan (fase 1.3, documento v2 §5.1) pide distinguir pendiente, enviado, rechazado y no elegible, reintentar con WorkManager al volver la red, y enviar cada escucha una sola vez. Son los commits 3 y 4 de la auditoría.
- Ya existían la cola (`listening_events.scrobbled`), el cerrojo entre pasadas, la espera ante fallos y la desconexión si Last.fm rechaza la sesión. Se reutilizan.
- Los códigos de «ignorada» salen de la documentación de `track.scrobble` en last.fm, leída el 19 de diciembre: 1 artista ignorado, 2 pista ignorada, 3 fecha demasiado antigua, 4 fecha demasiado nueva, 5 límite diario superado.

### Cambios

- **Base de datos v84.**
  - `ListeningEventEntity.scrobbleStatus` (columna `scrobble_status`, texto, por defecto `pending`).
  - `ScrobbleStatus` tiene `PENDING`, `SENT`, `REJECTED` e `INELIGIBLE`. Sin valor explícito, una fila nueva toma el que dicen sus otras columnas: de otro dispositivo, no elegible; ya tratada, enviada; si no, pendiente.
  - `MIGRATION_83_84` añade la columna y da su estado a cada escucha: de otro dispositivo, `ineligible`; `scrobbled = 1`, `sent` (la columna antigua no distinguía un rechazo); el resto, `pending`. `scrobbled` y la cola no cambian. `schemas/.../84.json` es el esquema exportado.
  - `ListeningEventDao.markScrobbled(id, status)` saca la escucha de la cola diciendo por qué (por defecto `SENT`). `scrobbleStatusCounts()` da cuántas hay en cada estado.
- **Lo que Last.fm hizo con la escucha.** `LastFmApiClient.scrobble` devuelve `LastFmScrobbleAck` en lugar de `Unit`.
  - Lee `scrobbles.scrobble.ignoredMessage.code` (un objeto, o el primero de un lote) y el contador `@attr.ignored`.
  - Sin `scrobbles` cuenta como grabada, como antes. Un `ignored` sin código cuenta como ignorada por un motivo desconocido.
- **`LastFmScrobbler`.**
  - Grabada: `SENT`. Ignorada (códigos 1 a 4, o desconocido) o con los errores 6 y 7: `REJECTED`, y la pasada sigue.
  - Límite diario (código 5): no se marca, la pasada se detiene y se abre la espera, como sin red.
  - Canción borrada, o sin artista o sin título: `INELIGIBLE`, sin petición. Antes la vacía se enviaba y se marcaba al volver el error 6.
  - Una pasada que termina retenida pide el reintento (`ScrobbleRetryScheduler`). La del propio worker no lo pide: su reintento lo lleva WorkManager.
  - `drainNow()` devuelve lo que hizo su pasada: `submitted` (grabadas) y `refused` (rechazadas o no elegibles). Antes restaba dos recuentos de toda la cola, y contaba los rechazos como enviados.
  - `drainForRetry()`: la pasada del worker. Es un sondeo, como «Sincronizar ahora», así que la espera no la frena.
- **`LastFmScrobbleWorker`** (nuevo, `@HiltWorker`).
  - Necesita conexión, espera de forma exponencial desde 30 s (hasta las 5 h de WorkManager) y reintenta mientras la pasada quede retenida. Termina cuando la pasada pasa, cuando Last.fm quita la sesión o cuando no hay sesión.
  - `WorkManagerScrobbleRetryScheduler` lo encola como trabajo único con `KEEP`: las escuchas grabadas sin red no reinician la espera. Se enlaza en `RepositoryModule`.
- AGENTS.md › Progreso.

### Verificación

- Pruebas nuevas:
  - `LastFmScrobbleOnceTest` (Room en memoria, el cliente real y un Last.fm simulado):
    - en modo avión, tres escuchas y luego dos más: un toque en «Sincronizar ahora» hace una petición; las pasadas automáticas no hacen ninguna; se pide el reintento;
    - al volver la red, la pasada del worker envía las cinco una vez, en orden, y todas quedan enviadas;
    - las pasadas siguientes no reenvían nada;
    - una escucha que Last.fm ignora por antigua queda rechazada y no se reenvía; una de otro dispositivo no se ofrece.
  - `LastFmScrobbleStatusTest`: cada estado, el límite diario, cuándo se pide el reintento y el resultado del worker.
  - `LastFmScrobbleWorkerTest`: espera conexión, espera exponencial desde 30 s, y `KEEP` conserva el reintento en cola o en marcha.
  - `MigrationV83V84Test`: los tres casos de la migración, una fila nueva sin estado, y la cadena 82→84, validados contra `84.json`.
  - `LastFmApiClientSignedPostTest`: grabada, ignorada con su código, el límite diario dentro de un lote, y un `ignored` sin código.
  - `LastFmScrobblerBackoffTest` se adapta: el rechazo por parámetros queda `REJECTED` y las demás `SENT`.
- Local, en Windows, con el toolchain de `%LOCALAPPDATA%\Aincrad\toolchains` (14 min 25 s, `BUILD SUCCESSFUL`): `:core:data:testDebugUnitTest` con las pruebas de Last.fm (`*LastFmScrobbl*`, `*LastFmApiClientSignedPostTest`, `*LastFmApiClientMethodLockTest`), las migraciones 82→83 y 83→84, `*ListeningEventDao*`, `*RemotePlaysDaoTest` y `*RoomMirrorLibraryTest`: 14 clases y 91 pruebas, 0 fallos, 0 errores, 0 omitidas.
  - `LastFmScrobbleOnceTest` 2 de 2, `LastFmScrobbleStatusTest` 8 de 8, `LastFmScrobbleWorkerTest` 2 de 2, `MigrationV83V84Test` 3 de 3, `LastFmApiClientSignedPostTest` 8 de 8, `LastFmScrobblerBackoffTest` 9 de 9.
  - Compilan las pruebas de `:core:media` y `:feature:settings`.
- No se ejecutó en local la suite completa ni `:app:assembleDebug` (el grafo de Hilt con el nuevo enlace se comprueba al compilar la app). La CI es la referencia.
- Sin dispositivo: la prueba en el móvil llega con la clave en Ajustes.

### Pendiente

- Hecho: PR #39, fusionado en `feat/foundation` en `3fe880f` con la [ejecución 64](https://github.com/Luxew/Aincrad-music/actions/runs/50660140738) en verde (`unit`, `debug`, `native`). Llega a `main` con el candado y la clave en Ajustes.
- Fase 1: la clave y el secreto en Ajustes › Last.fm, cifrados con Android Keystore y con prioridad sobre el build. Con ella llegan Ajustes › Last.fm (mostrar los rechazados con `scrobbleStatusCounts()`) y la prueba en el móvil: conectar, Now Playing, un scrobble y el modo avión.
- Antes de esa clave: ocultar la mezcla «Recommended by Last.fm» con su tarjeta de Sync, y la fuente Last.fm del recap.
- Mejora posible, fuera de la fase 1: enviar en lotes de hasta 50 escuchas por petición (`track.scrobble` lo admite). Hoy se envía una por petición.
- Al conectar por primera vez se envía todo el historial pendiente, como hacía Stash. Last.fm ignora las escuchas demasiado antiguas (código 3), que quedan rechazadas tras una petición cada una.

## 19 de diciembre de 2026 · `feat/lastfm-candado`: fase 1 de Smart Mix, el candado de Last.fm (Claude Code)

### Punto de partida

- El propietario pidió empezar la fase 1, lo que aprueba la tabla de la auditoría (`docs/AUDITORIA_SMART_MIX.md`).
- Las tres decisiones de su sección 6 (spotDL, la importación de Last.fm de Tu registro y Discogs) siguen abiertas. No frenan esta fase.
- La auditoría ordena la fase 1 así: primero el candado (sus commits 1, 2 y 6), luego el estado del scrobble y la clave en Ajustes. El candado tiene que llegar antes de que haya clave.
- Rama desde `feat/foundation` en `0df7638`. `main` está en `2c054b1` (PR #37) con el mismo árbol.

### Cambios

- **El candado (commit 1 de la auditoría).**
  - `core/data/.../lastfm/LastFmMethodPolicy.kt` (nuevo): los cuatro métodos que se envían, `auth.getToken`, `auth.getSession`, `track.scrobble` y `track.updateNowPlaying`. `readsAllowed` y `lovesAllowed` son falsos.
  - `LastFmApiClient`: los cuatro caminos de petición (`signedGet`, `signedPost`, `signedReadPost` y `unsignedGet`) llaman primero a `requireAllowed`, antes de la caché y de la red. Un método no permitido, o una petición sin método, falla con `LastFmMethodBlockedException`.
  - `LastFmApiException.kt`: `LastFmMethodBlockedException(method)` hereda de `LastFmRateLimitedException`, que pasa a ser `open`.
    - Es a propósito: sin clave, toda lectura ya fallaba así antes de la red («all keys throttled»), y todos los que llaman lo tratan como «Last.fm ocupado».
    - Así nada se marca como «sin datos», ninguna canción se da por fallida y nada se borra. Con clave, la app se porta igual que hoy sin ella.
  - El constructor que usa Hilt aplica la política. El constructor completo es `internal` y recibe `allowsMethod`; solo lo usan las pruebas de las lecturas que retira la fase 5.
- **Lo que solo existe para leer Last.fm no se ofrece (commit 2).**
  - `LastFmCredentials.canRead` es la clave más `readsAllowed`, que toma su valor de la política. La app nunca lo cambia.
  - Pasan de `isConfigured` a `canRead`:
    - `ArtBackfillWorker`: el pase de portadas, el que marca las canciones sin arte y el pase de metadatos de las pistas solo en streaming;
    - `ArtistGenreWorker`, `TagEnrichmentWorker` y `TrackInfoEnrichmentWorker`;
    - `StashMixRefreshWorker` (perfil de Last.fm, semillas por etiquetas y descubrimiento);
    - el arte de respaldo de `DownloadManager`;
    - `RecordLastfm` y la fila de Last.fm de Tu registro (`YourRecordSettings`).
  - Siguen con `isConfigured` el scrobbler y el estado de la cuenta en Ajustes.
- **«Me gusta» y registros (commit 6).**
  - `LikeCoordinator` solo añade Last.fm como destino si `LastFmMethodPolicy.lovesAllowed`. Con la política, ni un interruptor antiguo encendido lo incluye, y lo que hubiera en cola para Last.fm se descarta (`dropAllBut`).
  - `LastFmAccountCard` ya no muestra «Love on Last.fm» (`loveOffered`).
  - `LogRedaction` tacha también `api_key`.
  - `LastFmCredentials.toString()` ya no imprime la clave, el secreto ni las claves extra; antes la clase de datos los imprimía.
- **Pruebas.**
  - `LastFmApiClientMethodLockTest` (nueva), con el cliente que crea Hilt:
    - conectar envía `auth.getToken` y `auth.getSession`;
    - un scrobble y Now Playing se envían;
    - los demás métodos públicos (22 llamadas, incluidas `track.love` y `track.unlove`) fallan con `LastFmMethodBlockedException`, sin ninguna petición y sin leer la caché;
    - esos fallos cuentan como «limitado» para quien llama;
    - la política tiene exactamente los cuatro métodos;
    - una clave no permite leer, y las credenciales no la imprimen.
  - `LikeCoordinatorTest`: dos casos nuevos sobre Aincrad Music. Last.fm no es destino aunque su interruptor esté encendido, y con solo ese interruptor un «me gusta» no envía nada.
  - `ArtBackfillWorkerTest`: un caso nuevo. Con una clave para scrobbling no se pregunta a Last.fm, la portada de YouTube sigue llegando y una canción sin vídeo espera su turno, como sin clave.
  - `LogRedactionTest`: la clave de la API también se tacha.
  - Pruebas que cubren lecturas o «me gusta» que retira la fase 5:
    - Las cinco pruebas del cliente que prueban lecturas pasan `allowsMethod = { true }`.
    - Las de los workers usan `readsAllowed = true`, o simulan `canRead` en lugar de `isConfigured`.
    - `LikeCoordinatorTest` pasa `lastFmLoves = true`.
- AGENTS.md › Progreso, que además corrige dónde está `feat/foundation` y añade el PR #37 a `main`.

### Verificación

- Local, en Windows, con el toolchain de `%LOCALAPPDATA%\Aincrad\toolchains` (39 min 45 s, `BUILD SUCCESSFUL`):
  - `:core:network:testDebugUnitTest --tests *LogRedactionTest`: 4 pruebas, 0 fallos;
  - `:core:data:testDebugUnitTest` con `*LastFm*`, `*LikeCoordinatorTest`, `*LikeMirrorWorkerTest`, `*ArtBackfillWorkerTest`, `*ArtistGenreWorkerTest`, `*EnrichmentWorker*` y `*StashMixRefresh*`: 41 clases y 295 pruebas, 0 fallos, 0 errores, 0 omitidas;
    - `LastFmApiClientMethodLockTest`: 6 de 6;
    - `LikeCoordinatorTest`: 32 de 32, con los dos casos nuevos de Aincrad Music;
    - `ArtBackfillWorkerTest`: 10 de 10, con el caso nuevo de la clave para scrobbling;
  - compilan las pruebas de `:feature:settings`, `:feature:record` y `:data:download`.
- No se ejecutó en local la suite completa ni `:app:assembleDebug`. La CI es la referencia (`unit`, `debug` y `native`).
- Sin dispositivo: el candado no cambia nada visible mientras no haya clave, y la prueba en el móvil llega con la clave en Ajustes.

### Pendiente

- Hecho: PR #38, fusionado en `feat/foundation` en `3ef5883` con la ejecución 63 en verde. Llega a `main` junto con el estado del scrobble.
- Fase 1, siguientes PR:
  - el estado del scrobble (`feat/lastfm-estado-scrobble`);
  - la clave y el secreto en Ajustes › Last.fm, cifrados con Android Keystore y con prioridad sobre el build.
- Antes de que la clave en Ajustes permita conectar la cuenta, hay que ocultar la mezcla «Recommended by Last.fm» con su tarjeta de Sync, y la fuente Last.fm del recap. Hoy no se ven porque no hay sesión.
- Las radios, la ficha del artista y el recap siguen llamando a lecturas que ahora fallan como «ocupado», igual que hoy sin clave. Las sustituyen las fases 2 a 4.

## 19 de diciembre de 2026 · `fix/prerelease-certificado`: «Debug pre-release» con build-tools 35.0.0 (Claude Code)

### Punto de partida

- El propietario autorizó publicar `v0.1.2-debug` si la ejecución 57 firmó con la clave estable.
- [Resumen de la ejecución 57](https://github.com/Luxew/Aincrad-music/actions/runs/50321749649), leído con sesión el 19 de diciembre:
  - `Signer #1 certificate DN: CN=Aincrad Music Debug, O=Luxew`;
  - SHA-256 del certificado: `2c78cffa60c1c80fa5684b993d6dfbb09b62b74b986284490e50c699a096a4e1`;
  - `unit` con 12.286 pruebas, 0 fallos, 0 errores y 11 omitidas;
  - los tres avisos conocidos de alineación de 4 KiB (`libffmpeg`, `libffprobe`, `libpython`);
  - el artefacto `aincrad-music-debug-apk` pesa 180 MB, con digest `sha256:a6d3a1fb9bb3716c9f5ad28dafb2c550382467d6e1e1bc746076ae85cdf74801`.
- La condición se cumple. Pero «Debug pre-release» ya se había lanzado el 18 de diciembre a las 10:26 ([ejecución 3](https://github.com/Luxew/Aincrad-music/actions/runs/50326503068)) y había fallado en el paso «Read the signing certificate» con «could not read the signing certificate».
- Nadie lo había anotado.
- Ese paso (PR #31) y el de la versión con `aapt2` (PR #32) no habían funcionado nunca.
- Mi lanzamiento del 19 de diciembre no llegó a crear ninguna ejecución: siguen siendo 3.

### Cambios

- `.github/workflows/debug-prerelease.yml`:
  - un paso nuevo, «Prepare build-tools», instala si hace falta `build-tools;35.0.0`, la misma versión con la que Foundation Android leyó el certificado de este APK;
  - los pasos del certificado y de la versión usan esa carpeta y ya no la más nueva de la imagen;
  - si no encuentra el certificado, escribe en el registro las líneas de firmante de `apksigner` (datos públicos) antes de fallar.
- AGENTS.md › Progreso.

### Verificación

- El archivo no tiene retornos de carro (0 CR).
- No se pudo probar el flujo antes de lanzarlo: solo corre a mano y no hay SDK de Android en esta máquina.
- El propietario decidió lanzarlo desde `fix/prerelease-certificado` sin esperar a la fusión. La [ejecución 4](https://github.com/Luxew/Aincrad-music/actions/runs/50499029508) (commit `608ad87`) pasó en 33 s y publicó la [pre-release `v0.1.2-debug`](https://github.com/Luxew/Aincrad-music/releases/tag/v0.1.2-debug):
  - apunta a `df6bbcb`, con la versión 0.1.2 (código 163);
  - firmada con la clave estable, con SHA-256 del certificado `2c78cffa60c1c80fa5684b993d6dfbb09b62b74b986284490e50c699a096a4e1`;
  - el APK `aincrad-music-v0.1.2-debug.apk` pesa 191.342.403 bytes, con SHA-256 `70de73ff9474ea4f4954087816b25e74f3ded542890b45b3c36fbd5172a3cf50`.
- Comprobado sin sesión:
  - `curl -I` al APK responde `302 Found` hacia `release-assets.githubusercontent.com`;
  - `api.github.com/repos/Luxew/Aincrad-music/releases` lista `v0.1.2-debug` como pre-release, no borrador, por encima de `v0.1.1-debug` y `v0.1.0-debug`.
- La causa exacta, qué imprimió el `apksigner` más nuevo, no se puede ver. El registro de la ejecución 3 solo muestra el error, porque la salida iba a un archivo.

### Pendiente

- Fusionar este PR, después del #34 y el #35, para que `main` tenga el flujo arreglado.
- Que el propietario pruebe `v0.1.2-debug` en el móvil. Hay que desinstalar `v0.1.1-debug` una última vez, porque cambia la clave.

## 19 de diciembre de 2026 · `chore/auditoria-smart-mix`: fase 0 de Smart Mix (Claude Code)

### Punto de partida

- Fase 0 de v0.2 Smart Mix ([ROADMAP.md](ROADMAP.md#v02-smart-mix)), solo lectura.
- Rama sobre `chore/plan-smart-mix`, que a su vez sale de `feat/foundation` en `df6bbcb`.

### Cambios

- Un solo archivo nuevo, [AUDITORIA_SMART_MIX.md](AUDITORIA_SMART_MIX.md), con:
  - el mapa de los 21 métodos de Last.fm y quién los usa;
  - la tabla KEEP / REPLACE / REMOVE-LATER / UNKNOWN, que incluye las piezas sociales y de servidores de Stash;
  - el flujo desde la reproducción hasta el scrobble;
  - las credenciales, sin valores;
  - las interfaces de proveedores, sin código;
  - 14 commits pequeños;
  - los riesgos y las pruebas de regresión.
- AGENTS.md › Progreso.
- No se ha tocado código.

### Lo que se hizo para auditar

- Búsquedas con `git grep`:
  - los métodos de la API;
  - quién llama a cada función de `LastFmApiClient`;
  - `LASTFM_*` en `app/build.gradle.kts`, `.github/` y Kotlin;
  - cadenas hexadecimales de 32 caracteres, sin mostrar su valor;
  - los hosts de Stash y el User-Agent `Stash/1.0`.
- Lectura de:
  - `LastFmScrobbler`;
  - `ListeningRecorder`;
  - `ListeningEventEntity`;
  - `StashRadioEngine`;
  - `RealArtistAboutEnricher`;
  - `LastFmRecommendationSource`;
  - `LogRedaction`;
  - `data_extraction_rules.xml`;
  - la copia archivada del flujo de release de Stash.
- No se ejecutó la app ni se hizo ninguna petición de red.

### Hallazgos para el propietario

- Hoy no hay ninguna clave de Last.fm: ni en el árbol, ni en la CI, ni en un `local.properties` de esta copia. Stash la inyectaba desde los secretos de su CI de release.
- `listening_events.scrobbled` no distingue entre una escucha enviada, una rechazada y una cuya canción se borró.
- `StashRadioEngine` no usa servidores de Stash: usa Last.fm y, como respaldo, YouTube Music.
- En debug, `LogRedaction` tapa `sk`, `api_sig` y `token`, pero no `api_key`.
- `SpotifyAuthManager` lleva en el código las credenciales de cliente OAuth de spotDL. Son una credencial compartida de un tercero.

### Pendiente

- Que el propietario decida los tres puntos de la sección 6:
  - spotDL;
  - la importación de Last.fm en Tu registro;
  - Discogs.
- Que apruebe la tabla.
- Después, la fase 1.

## 19 de diciembre de 2026 · `chore/plan-smart-mix`: plan unificado y v0.2 Smart Mix (Claude Code)

### Punto de partida

- El propietario pidió juntar su documento «Aincrad Smart Mix» v2.0 con la planificación anterior.
- El 18 de diciembre otra conversación ya había juntado la especificación v1, el v2 y su propio plan, pero lo dejó guardado solo en esa conversación. Su bloque A está en `main`:
  - yt-dlp y los tokens PO (PR #26);
  - la clave debug estable (PR #31);
  - las actualizaciones desde este repositorio (PR #32);
  - el paso a `main` en el PR #33, fusionado como `27a7c3f`.
- La planificación de la navegación NerveGear de esta conversación ya estaba cumplida por los PR #16 a #21, con el reparto decidido el 17 de diciembre.
- `docs/ROADMAP.md` no recogía Smart Mix.

### Decisiones del propietario (19 de diciembre)

- El plan unificado vive en el repositorio: `docs/ROADMAP.md`, `docs/SMART_MIX.md` y AGENTS.md. Deja de valer el «solo en esta conversación» del 18 de diciembre.
- Smart Mix pasa a ser v0.2. Cardinal Sync pasa a v0.3, Dual Blades / Sword Skills a v0.4 y Yui / Party / Memory Crystal a v0.5.
- Se publica `v0.1.2-debug` si la CI del PR #33 firmó con la clave estable.

### Cambios

- `docs/SMART_MIX.md` (nuevo): resume el documento v2.0 con palabras propias. Cubre:
  - el alcance;
  - Last.fm solo de salida, con los cuatro métodos;
  - el historial local y sus campos;
  - las fuentes de apoyo y sus límites;
  - las seis mezclas y sus pesos iniciales;
  - qué es reproducible y qué va a «Descubrimiento»;
  - la arquitectura, la privacidad y el coste;
  - los criterios de aceptación, los riesgos y las referencias.

  El `.docx` no entra en el repositorio.
- `docs/ROADMAP.md`:
  - el estado real de v0.1;
  - un nuevo v0.2 Smart Mix con:
    - las fases 0 a 6, qué hace falta para avanzar y qué necesita cada una del propietario;
    - la regla «aislar, sustituir, probar y solo entonces retirar»;
    - dónde aparece cada cosa en el menú NerveGear;
    - los restos de Stash que quedan;
    - el orden y cómo se comprueba;
  - las versiones siguientes renumeradas;
  - los pendientes que cruzan versiones: pulido, lo que puede esperar y los requisitos antes de una release.
- AGENTS.md:
  - en «Leer primero», `docs/SMART_MIX.md`;
  - en Progreso:
    - los PR #32 y #33;
    - los dos secretos de firma;
    - la ejecución 57;
    - el plan unificado;
    - el siguiente paso.
- Renumeración en la app:
  - el texto de la pantalla Party (`party_unavailable_body`, en inglés y en `es-rES`) dice ahora versión 0.5;
  - los comentarios de `NerveGearSections.kt` y `TopLevelDestination.kt` dicen v0.5.
  - Ninguna prueba lee ese texto.
- Las entradas anteriores de este registro conservan la numeración antigua.

### Verificación

- Comprobado que existen en el código todas las clases que cita el plan:
  - `LastFmApiClient`, `LastFmScrobbler` y `LastFmCredentialsModule`;
  - `LastFmRecommendationSource`, `LastFmRadioEngine` y `StashRadioEngine`;
  - `ArtistAboutEnricher` y `TagPoolBuilder`;
  - `ListeningStatsCalculator`, `RecapDeck` y `GenreNormalizer`;
  - `DuplicateRules`, `ArtistFamilies`, `Freshness` y `DailyShuffle`;
  - `ic_stat_stash`, `stashSongLink`, `LocalCreateTrackLink` y `Stash/1.0`.
- La CI del PR compila y prueba el cambio de texto de Party.

### Pendiente

- Leer el certificado en el resumen de la ejecución 57, que pide sesión en GitHub, y publicar `v0.1.2-debug`.
- La prueba en el móvil, a cargo del propietario.
- La fase 0 de Smart Mix: `docs/AUDITORIA_SMART_MIX.md`.

## 18 de diciembre de 2026 · `feat/actualizaciones-aincrad`: actualizaciones desde este repositorio (Claude Code)

### Punto de partida

- `UpdateCheckWorker` leía `rawnaldclark/Stash/releases/latest` y estaba apagado (`RELEASE_CHANNEL_ENABLED = false`): una release de Stash es otra app.
- La app llevaba la versión de Stash (`versionName` 0.9.126, `versionCode` 162). Con las etiquetas `v0.1.x-debug`, ninguna release propia parecería más nueva.
- `releases/latest` de GitHub no devuelve pre-releases, y todos los APK de prueba lo son.
- El actualizador (`AppUpdater.verifyApk`) solo instala el mismo paquete, con `versionCode` mayor y la misma firma. Por eso esta rama sale de `feat/firma-debug-estable` (A.6).

### Cambios

- `UpdateCheckWorker`:
  - Lee `api.github.com/repos/Luxew/Aincrad-music`. `RELEASE_CHANNEL_ENABLED = true`.
  - Un build debug pide `releases?per_page=30` y `AppUpdates.newestTestRelease` toma, de las que no son borrador, la de etiqueta `-debug` con la versión más alta (en números: 0.1.10 va después de 0.1.9).
  - Un build release pide `releases/latest`. Un 404 (aún no hay release) cuenta como «al día», sin reintentos.
  - User-Agent `AincradMusic/<versión> (+https://github.com/Luxew/Aincrad-music)`.
  - La notificación abre la página de la release (`AppUpdates.releasePage`), porque `releases/latest` en la web tampoco muestra pre-releases.
  - `cancelPeriodicCheck` para cancelar la comprobación diaria.
- `AppUpdates.parseRelease` acepta una pre-release con `allowPrerelease` (solo los builds debug). `AppUpdates.RELEASES` apunta a este repositorio.
- `AutomaticNetwork`: tarea nueva `UPDATE_CHECK` («GitHub (Luxew/Aincrad-music releases)»), encendida.
  - `StashApplication` programa la comprobación diaria y la del arranque solo con ella, y si no, cancela la diaria.
  - Igual la que lanza `NotificationPermissionRequester` al conceder el permiso.
  - «Buscar actualizaciones» en Ajustes es una acción del usuario y no pasa por el interruptor.
- `app/build.gradle.kts`: `versionName` 0.1.2 y `versionCode` 163.
  - El `versionCode` sigue por encima del 162 de Stash: Android, `BackfillVersionTracker` y el actualizador esperan que solo suba.
  - Cada pre-release nueva sube los dos.
- `debug-prerelease.yml`:
  - Paso «Check the tag against the APK's version»: lee `versionName` y `versionCode` del APK con `aapt2 dump badging` y exige la etiqueta `v<versionName>-debug`. Con otra etiqueta, el aviso de la app se repetiría sin fin o no saldría nunca.
  - La versión va en las notas. La etiqueta por defecto es `v0.1.2-debug`.
- Pruebas:
  - `UpdateCheckChannelTest` ahora comprueba que el canal está encendido, que el arranque deja en cola una comprobación que espera red y que la diaria se programa y se cancela.
  - `AppUpdatesTest`: pre-release en debug, borradores fuera, la versión más alta gana en cualquier orden, lista vacía o error.
  - `AutomaticNetworkTest`: `UPDATE_CHECK` entre las tareas revisadas, cada llamada tras su interruptor y la cancelación de la diaria.

### Lo que verá el móvil

- `v0.1.1-debug` y anteriores no buscan actualizaciones (canal apagado). Van firmados con la clave de la máquina de la CI: para pasar al primer APK con la clave estable hay que desinstalar una última vez.
- Desde el primer APK con la clave estable (`v0.1.2-debug`), cada pre-release `-debug` más nueva avisa con una notificación y se instala desde Ajustes, sin perder la biblioteca.
- Los textos del aviso siguen diciendo «Stash» y el icono es `ic_stat_stash`: Bloque C.

### Verificación

- Local, en Windows: `BUILD SUCCESSFUL in 26m 31s`, 61 casos en 7 clases, 0 fallos, 0 errores, 0 omitidos.
  - `core:data`: `UpdateCheckChannelTest` 3, `UpdateCheckWorkerRunTest` 3, `UpdateCheckWorkerTest` 10, `AppUpdaterTest` 20, `AppUpdatesTest` 9.
  - `feature:settings`: `UpdateViewModelTest` 10.
  - `app`: `AutomaticNetworkTest` 6.
- La expresión de `sed` que lee la versión, probada en Git Bash con una línea `package:` de ejemplo: lee `0.1.2` y `163`; la etiqueta `v0.1.1-debug` no casa.
- CI del PR #32, [ejecución 55](https://github.com/Luxew/Aincrad-music/actions/runs/50313378126), sobre `cdd634b`: `native` 1m8s, `debug` 12m9s y `unit` 15m23s, en verde; 12.286 pruebas, 0 fallos, 11 omitidas.
  - Firmó con la clave del runner (`CN=Android Debug`, SHA-256 `50afe868…b81f14c8`): falta el secreto `AINCRAD_DEBUG_KEYSTORE_PASSWORD`.
- Nada de esto se ha visto en un móvil.

## 18 de diciembre de 2026 · `feat/firma-debug-estable`: clave debug estable (Claude Code)

### Punto de partida

- Hasta `v0.1.1-debug`, cada ejecución de la CI firmaba el APK con la clave debug que AGP genera en esa máquina. Android rechaza instalar un APK encima de otro firmado con otra clave: hay que desinstalar y se pierden biblioteca y ajustes.
- El actualizador de la app (`AppUpdater.verifyApk`) también exige la misma firma.
- Plan del 18 de diciembre, A.6: una clave debug estable como secreto de GitHub, que crea el propietario.

### Cambios

- `app/build.gradle.kts`:
  - `hasStableDebugSigning` lee `AINCRAD_DEBUG_KEYSTORE_FILE`, `AINCRAD_DEBUG_KEYSTORE_PASSWORD` y `AINCRAD_DEBUG_KEY_ALIAS`, o `debugStoreFile`, `debugStorePassword` y `debugKeyAlias` de `keystore.properties` (ignorado por Git).
  - Un valor vacío cuenta como ausente.
  - Con los tres, la configuración `debug` usa esa clave; un PKCS12 lleva una sola contraseña para el almacén y la clave. El build de rendimiento, que firma con `debug`, la sigue.
  - Sin ellos no cambia nada.
- `.github/workflows/foundation.yml`, trabajo `debug`:
  - «Prepare the stable debug key» decodifica `AINCRAD_DEBUG_KEYSTORE_BASE64` en `$RUNNER_TEMP/aincrad-debug.p12` y exporta la ruta y el alias `aincrad-debug`.
  - La contraseña solo llega al paso que compila, desde `secrets` y por el entorno.
  - Sin secretos (un PR desde un fork, o antes de crearlos) deja un aviso y sigue con la clave del runner.
  - «Show the APK's signing certificate» escribe en el resumen el nombre y el SHA-256 del certificado, que son datos públicos.
- `.github/workflows/debug-prerelease.yml`:
  - «Read the signing certificate» lee el certificado del APK con `apksigner` de la imagen del runner.
  - Las notas dicen si es la clave estable o la de la máquina de la CI («CN=Android Debug»), con el SHA-256 del certificado.

### Verificación

- Local, en Windows, con un keystore PKCS12 de prueba desechable (alias `aincrad-debug`, 30 días, borrado después):
  - Su base64, hecho con `[Convert]::ToBase64String` de PowerShell y decodificado con `tr -d '\r\n ' | base64 -d` como en la CI, dio un archivo con el mismo SHA-256.
  - `bash gradlew :app:signingReport :app:validateSigningDebug` con las tres variables: `debug` y el resto de variantes que firman con `debug` usan `decodificado.p12`, alias `aincrad-debug`; `BUILD SUCCESSFUL`.
  - Con las tres variables vacías: `debug` vuelve a `android-user/debug.keystore`, alias `AndroidDebugKey`; `BUILD SUCCESSFUL`.
- La sintaxis de los workflows la valida GitHub al ejecutarlos; no hay intérprete de YAML en esta máquina.
- CI del PR #31, [ejecución 54](https://github.com/Luxew/Aincrad-music/actions/runs/50307675117): `native`, `unit` (12.282 pruebas, 0 fallos) y `debug` en verde.
  - Leyó la clave antes de que existieran los secretos: firmó con la del runner (`CN=Android Debug`, SHA-256 `d76cb15a…dbcc6c13`) y dejó el aviso «No stable debug key in this run». Es el caso sin secretos, comprobado.
  - Fusionado en `feat/foundation` en `9e30f6c`.
- Después el propietario creó `AINCRAD_DEBUG_KEYSTORE_BASE64`. La CI del PR #32 (ejecución 55) siguió con la clave del runner porque falta `AINCRAD_DEBUG_KEYSTORE_PASSWORD` (Ajustes › Secrets and variables › Actions solo lista el primero). El caso con clave queda por ver en una CI con los dos.
- Nada de esto se ha visto en un móvil.

## 18 de diciembre de 2026 · `feat/descargas-de-vuelta`: yt-dlp y tokens PO de vuelta (Claude Code)

### Decisión del propietario

- Aincrad Music es de uso personal y diario, con YouTube Music, Spotify y archivos del móvil como fuentes.
- Vuelven yt-dlp y los tokens PO de YouTube, que el PR #10 había apagado. Qobuz directo sigue apagado.
- Con su documento «Aincrad Smart Mix» v2.0 decidió además:
  - Last.fm se queda solo para scrobbling, Now Playing y conectar la cuenta, y su clave existente no se borra;
  - las estadísticas salen del historial local;
  - las mezclas y radios las hará Aincrad Smart Mix en el móvil;
  - no se despliega ningún servidor de Stash.
- Todo queda anotado en AGENTS.md. Esta rama es el primer bloque del plan: que la app sirva a diario. Smart Mix empieza después con una auditoría sin cambios (fase 0).

### Cambios

- `YtDlpManager.ENABLED = true`: vuelven las descargas, la búsqueda de respaldo, los reintentos de reproducción, la precarga y la actualización diaria. Las comprobaciones de `enabled` se quedan como interruptor único: con `false` todo yt-dlp se vuelve a apagar.
- `BotGuardPoTokenMinter` vuelve a ser `@Singleton @Inject`, y `YTMusicDataModule.providePoTokenMinter` lo entrega en lugar de `PoTokenMinter.None`. El archivo queda igual que antes del commit `3b396e2`.
- `AutomaticNetwork.allowed`: vuelven a salir solas al arrancar las conexiones de YouTube y yt-dlp:
  - los tokens PO;
  - el calentamiento de `music.youtube.com`;
  - la precarga de yt-dlp y su actualización diaria;
  - las fotos de artistas.

  Las mezclas compartidas seguidas siguen apagadas porque usan un servidor de Stash. Batería, red y `StartupSettled` siguen mandando como antes.
- Pruebas:
  - `YtDlpDisabledTest` pasa a `YtDlpSwitchTest`: comprueba que yt-dlp está encendido. Con un gestor que lo da por apagado, sigue comprobando que las descargas, la búsqueda y los reintentos no arrancan nada.
  - `InnerTubeClientVisitorTest` comprueba que Hilt entrega el minter de BotGuard, y que sin minter el cliente sigue sin tokens.
  - `AutomaticNetworkTest` fija las cinco tareas permitidas y deja fuera las mezclas compartidas.
- Documentación: AGENTS.md (excepción, decisión de Smart Mix y Progreso) y FOUNDATION.md.

### Verificación

- Local, en Windows con el toolchain de `%LOCALAPPDATA%\Aincrad\toolchains`: `bash gradlew :data:ytmusic:testDebugUnitTest --tests 'com.stash.data.ytmusic.InnerTubeClientVisitorTest' :data:download:testDebugUnitTest --tests 'com.stash.data.download.ytdlp.*' --tests 'com.stash.data.download.DownloadExecutor*' --tests 'com.stash.data.download.SoundCloudDownloadsTest' --tests 'com.stash.data.download.preview.*' :app:testDebugUnitTest --tests 'com.stash.app.startup.AutomaticNetworkTest' --continue --no-daemon --max-workers=2 --no-parallel`
  - `BUILD SUCCESSFUL` en 23 min 56 s.
  - Los informes XML registran 77 casos en 14 clases, con 0 fallos, 0 errores y 0 omitidos.
  - Clases: `AutomaticNetworkTest` 5, `YtDlpSwitchTest` 3, `InnerTubeClientVisitorTest` 7, `PreviewUrlExtractorTest` 18 y el resto de `preview`, `DownloadExecutor*`, `SoundCloudDownloadsTest` y `YtDlpManagerFreshenTest`.
- [PR #26](https://github.com/Luxew/Aincrad-music/pull/26): la [ejecución 52](https://github.com/Luxew/Aincrad-music/actions/runs/50299378623), sobre `9dfa8f7`, pasó en verde (`native` 1 min 8 s, `debug` 12 min 21 s, `unit` 14 min 13 s) y subió el artefacto `aincrad-music-debug-apk` (188.350.426 bytes). Fusionado en `feat/foundation` con «Create a merge commit»: `11063a1`, con padres `82e25c3` y `9dfa8f7`, y árbol idéntico a `9dfa8f7`.
- Nada de esto se ha visto en un móvil.

### `main` y la pre-release `v0.1.1-debug`

- [PR #27](https://github.com/Luxew/Aincrad-music/pull/27) (solo documentación, sin CI): fusionado en `feat/foundation` en `47cb007`, con padres `11063a1` y `c1be9b1`.
- [PR #28](https://github.com/Luxew/Aincrad-music/pull/28) (`feat/foundation` → `main`): la [ejecución 53](https://github.com/Luxew/Aincrad-music/actions/runs/50302289954), sobre `47cb007`, pasó en verde (`native` 1 min 5 s, `debug` 12 min 55 s, `unit` 17 min 55 s). Fusionado en `main` con «Create a merge commit»: `a466048`, con padres `c388a4f` y `47cb007`, y el mismo árbol que `feat/foundation`.
- «Debug pre-release» [ejecución 2](https://github.com/Luxew/Aincrad-music/actions/runs/50305499321), lanzada a mano en `main` con `run_id` 50302289954 y `tag` `v0.1.1-debug`: verde.
- Resultado: la pre-release [`v0.1.1-debug`](https://github.com/Luxew/Aincrad-music/releases/tag/v0.1.1-debug), marcada como pre-release y no como borrador, con etiqueta en `47cb007`. Su APK `aincrad-music-v0.1.1-debug.apk` pesa 191.340.167 bytes; SHA-256 `68da39476b68619d01f9d4ef0f68c03d8259c256c9ef139777bb1174db4ab547`. Una petición HEAD sin sesión a su enlace de descarga responde 302 hacia `release-assets.githubusercontent.com`.
- Va firmado con la clave debug de la máquina de la CI, distinta de la de `v0.1.0-debug`: para instalarlo puede hacer falta desinstalar la anterior, y se pierden biblioteca y ajustes.

### Pendiente

- Probar `v0.1.1-debug` en el móvil.
- Después: la clave de firma debug estable (el propietario crea el secreto), las actualizaciones contra las releases de `Luxew/Aincrad-music` y la auditoría de la fase 0 de Smart Mix.

## 18 de diciembre de 2026 · `main` y la pre-release `v0.1.0-debug` (Claude Code)

- [PR #23](https://github.com/Luxew/Aincrad-music/pull/23) (workflow «Debug pre-release»): la [ejecución 50](https://github.com/Luxew/Aincrad-music/actions/runs/50202887602) pasó en verde (`native` 1 min 4 s, `debug` 13 min 50 s, `unit` 19 min 27 s). Fusionado en `feat/foundation` con «Create a merge commit»: `26e3963`, con padres `eb617d9` y `f7a4434`, y árbol idéntico a `f7a4434`.
- [PR #1](https://github.com/Luxew/Aincrad-music/pull/1) (`feat/foundation` → `main`): salió de borrador. La [ejecución 49](https://github.com/Luxew/Aincrad-music/actions/runs/50199337776), sobre `eb617d9`, y la [ejecución 51](https://github.com/Luxew/Aincrad-music/actions/runs/50206293905), sobre `26e3963`, pasaron en verde (la 51: `native` 1 min 11 s, `debug` 17 min 24 s, `unit` 19 min 29 s). Con la decisión del propietario se fusionó en `main` con «Create a merge commit»: `f76067e`, con padres `917d5fd` y `26e3963`, y árbol idéntico a `26e3963`. La portada del repositorio ya muestra la app.
- «Debug pre-release» [ejecución 1](https://github.com/Luxew/Aincrad-music/actions/runs/50209738633), lanzada a mano en `main` con `run_id` 50206293905 y `tag` `v0.1.0-debug`: verde en 30 s. GitHub aceptó el archivo del workflow (sin intérprete de YAML local, era lo pendiente).
- Resultado: la pre-release [`v0.1.0-debug`](https://github.com/Luxew/Aincrad-music/releases/tag/v0.1.0-debug), marcada como pre-release y no como borrador, con etiqueta en `26e3963`. Su APK `aincrad-music-v0.1.0-debug.apk` pesa 191.339.303 bytes; SHA-256 `3ca1ca2971e6b030240ddcfefcfffd1591c012e468aa275c677187c39640cd22`. Una petición HEAD sin sesión a su enlace de descarga responde 302 hacia el almacenamiento de GitHub con tipo `application/vnd.android.package-archive`; no se descargó.
- Nada de esto se ha visto en un móvil.
- Este PR solo toca la documentación. La CI no corre con cambios en `**/*.md` ni en `docs/**`.

## 18 de diciembre de 2026 · `chore/debug-prerelease-workflow` (Claude Code)

### Punto de partida

- `feat/foundation` en `eb617d9` (PR #22). `main` sigue en `917d5fd` (13 de diciembre), antepasado de `feat/foundation`, así que la portada del repositorio no muestra la app.
- Decidido por el propietario: llevar todo a `main` fusionando el PR #1 (con «Create a merge commit», si la CI pasa) y publicar el APK debug como pre-release pública `v0.1.0-debug`. GitHub no admite en Git archivos de más de 100 MB, y el APK pesa unos 180 MB; la herramienta de navegador de Claude Code solo adjunta 10 MB, así que el propietario eligió un workflow manual.

### Cambios

- `.github/workflows/debug-prerelease.yml` («Debug pre-release»): solo `workflow_dispatch`, con `run_id` y `tag` (por defecto `v0.1.0-debug`).
  - Comprueba que `run_id` es un número y que la etiqueta tiene la forma `v0.1.0-debug`; las entradas llegan a los scripts solo por el entorno.
  - Exige una ejecución terminada y en verde de «Foundation Android» de este repositorio, y etiqueta su `head_sha`.
  - Descarga `aincrad-music-debug-apk` con `gh run download`, exige un único APK, lo renombra `aincrad-music-<tag>.apk` y calcula su SHA-256.
  - Crea la pre-release con `gh release create --prerelease`, con notas en español: ejecución y commit de origen, firma debug, aviso de desinstalar y SHA-256.
  - Sin acciones de terceros ni checkout. Permisos: `contents: read` para todo el workflow; el trabajo pide `contents: write` y `actions: read`.

### Verificación

- Local: `bash -n` de los cuatro bloques `run`, y prueba en seco de la comprobación de entradas (acepta `50199337776` y `v0.1.0-debug`; rechaza `1; rm -rf` y `v1$(id)`) y de las notas. No hay intérprete de YAML en esta máquina: la sintaxis del archivo la valida GitHub al llegar a `main`.
- `workflow_dispatch` solo aparece cuando el archivo está en la rama por defecto, así que no se ha ejecutado todavía.

### Pendiente

- Fusionar este PR en `feat/foundation`, fusionar el PR #1 en `main` y lanzar el workflow con la ejecución de la CI del PR #1 sobre la cabeza final.

## 17 de diciembre de 2026 · `feat/app-icon-bottom-menu` (Claude Code)

### Punto de partida

- `feat/foundation` en `114c97b` (PR #20, solo documentación, fusionado por decisión del propietario sin CI, que no corre con Markdown).
- El propietario instaló en su móvil el APK de la ejecución 44 y dice que la app funciona. Pidió quitar el icono y el nombre de Stash, que seguían en el lanzador («Stash Debug»), y poder mover el menú abajo como opción.
- Decidido por el propietario: el icono «Botón NerveGear» y el nombre «Aincrad Music» también en el APK de prueba, sin «Debug».

### Cambios

- Icono propio, en vector:
  - `ic_launcher_foreground.xml`: el botón seleccionado del menú NerveGear (anillo dorado `#EAA600` de radio 30, disco dorado de radio 25) con una corchea carbón `#484848` de cortes rectos; la cabeza es un arco inclinado 22°. Todo dentro de la zona segura de 66 dp.
  - `ic_launcher_background.xml`: el azul noche de Black Swordsman, `#0B1119`.
  - `ic_launcher_monochrome.xml`: anillo y corchea, para los iconos temáticos de Android 13.
  - Fuera los PNG del vinilo de Stash (`drawable/ic_launcher_foreground.png` y los diez `mipmap-*dpi/ic_launcher*.png`): con minSdk 26 Android usa siempre el icono adaptativo.
- Nombre: fuera los 20 `app/src/debug/res/values*/strings.xml`, que solo daban `app_name` «Stash Debug» y sus traducciones. El APK de prueba usa el «Aincrad Music» de `main`. `widget_open_stash`, que TalkBack lee en el widget, dice «Aincrad Music» en lugar de «Stash» en los 12 idiomas que lo traducen.
- Menú abajo, como opción:
  - `ThemePreference.menuPosition` (`MenuPosition.SIDE` por defecto, o `BOTTOM`), guardado como `menu_position`; `menuPositionOf` lee un valor ausente o desconocido como `SIDE`.
  - `MainActivity` guarda una copia síncrona en la instantánea del tema, como Link Start, para que el primer fotograma ya ponga el menú donde va.
  - `NerveGearBottomBar`: los seis botones del menú en fila, sobre el panel del tema con un filo fino arriba; llega bajo la barra del sistema. `StashScaffold` la pone bajo el minirreproductor y quita la columna lateral; se aparta al abrir el reproductor con `PlayerSheetMath.tabBarHide` y `tabBarAlpha`, como la barra de Stash que quitó `a4db1eb`. Las páginas se apartan solas: `LocalBottomChromeInset` incluye su altura.
  - Ajustes › Apariencia › Posición del menú: «Al lado» o «Abajo», junto a los nombres de fantasía.

### Verificación

- Local, Windows: `:core:data:testDebugUnitTest --tests ThemeUiScaleTest` 9/9 (dos pruebas nuevas: por defecto «al lado» con ida y vuelta de «abajo», y un valor ausente, desconocido o en minúsculas se lee como «al lado»); `:feature:settings:compileDebugUnitTestKotlin`, `:app:compileDebugKotlin` y `:app:processDebugResources` (vectores del icono y textos sin los de debug) sin errores. BUILD SUCCESSFUL en 49 min 34 s.
- El APK completo solo se construye en la CI (en Windows faltan Rust, cargo-ndk y libclang).
- Nada se ha visto en un móvil.

### Pendiente

- Verlo en el móvil: el icono (también temático), el nombre y el menú abajo con el reproductor abierto y cerrado.
- Cada ejecución de la CI firma el APK debug con la clave que genera esa máquina; Android puede negarse a instalarlo encima del anterior.
- `ic_stat_stash` y la imagen de reserva de Discord siguen siendo el vinilo de Stash.

## 18 de diciembre de 2026 · fusión de `feat/app-icon-bottom-menu` (Claude Code)

- [PR #21](https://github.com/Luxew/Aincrad-music/pull/21) (icono propio, nombre «Aincrad Music» y menú abajo como opción): la [ejecución 47](https://github.com/Luxew/Aincrad-music/actions/runs/50192496079) de la CI pasó en verde. `native` tardó 1 min 14 s, `debug` 12 min 19 s y `unit` 17 min 14 s. Con la aprobación del propietario del plan de esta tarea, se fusionó en `feat/foundation` con «Create a merge commit»: `87c438e`, con padres `114c97b` y `cd8c42e`, y árbol idéntico a `cd8c42e`.
- Artefacto: `aincrad-music-debug-apk`, de 179,6 MiB (188,4 MB), en la ejecución 47, que caduca el 25 de diciembre de 2026 a las 00:39 UTC. Es el APK debug compilado con el mismo árbol que `87c438e`. Solo pueden descargarlo cuentas con sesión en GitHub.
- Nada de lo que trae se ha visto en un móvil. Si Android no deja instalarlo encima del APK de la ejecución 44, hay que desinstalar antes (se pierden biblioteca y ajustes): cada ejecución firma con la clave debug de su máquina.
- Este PR solo toca la documentación. La CI no corre con cambios en `**/*.md` ni en `docs/**`.

## 17 de diciembre de 2026 · cierre del paso 5 (Claude Code)

- [PR #19](https://github.com/Luxew/Aincrad-music/pull/19) (quitar las entradas de Stash apagadas y subir el APK debug): la [ejecución 44](https://github.com/Luxew/Aincrad-music/actions/runs/50083818317) de la CI pasó en verde. `native` tardó 1 min 10 s, `debug` 13 min 49 s y `unit` 16 min 44 s. Con la autorización del propietario para el paso 5, se fusionó en `feat/foundation` con «Create a merge commit»: `b02c3b7`, con padres `3c56c83` y `2d166af`, y árbol idéntico a `2d166af`.
- Primer artefacto: `aincrad-music-debug-apk`, de 188,6 MB, en la ejecución 44, que caduca el 24 de diciembre de 2026 a las 15:19 UTC. Su contenido es el APK debug compilado con el mismo árbol que `b02c3b7`, firmado con la clave debug. Solo pueden descargarlo cuentas con sesión en GitHub.
- Con esto el paso 5 queda hecho en CI. Nada de lo que trae se ha visto en un móvil.
- Este PR solo toca la documentación. La CI no corre con cambios en `**/*.md` ni en `docs/**`.

## 17 de diciembre de 2026 · `feat/remove-stash-entry-points` (Claude Code)

### Punto de partida

- [PR #18](https://github.com/Luxew/Aincrad-music/pull/18) (ajuste Link Start y modo cinematográfico): la ejecución 42 de la CI pasó en verde. `debug` compiló el APK en 12 min 54 s, `unit` pasó en 15 min 58 s y `native` en 1 min 1 s. Con la autorización del propietario para el paso 5, se fusionó en `feat/foundation` con «Create a merge commit»: `3c56c83`, con padres `07c5782` y `418c377`, y árbol idéntico a `418c377`.
- Esta rama sale de `418c377`, que tiene el mismo árbol que `3c56c83`.
- Es el último corte del paso 5: quita de la interfaz lo que Stash ofrecía y Aincrad Music apagó en los PR #4, #7 y #8, que al usarlo fallaba como sin conexión, y los enlaces que llevaban a la comunidad de Stash. Añade también el APK debug como artefacto de la CI, como decidió el propietario.

### Cambios

- Explore (el Home de Stash):
  - Sin la cinta de donantes: la de Ko-fi, apagada en el PR #7, y los tres donantes antiguos de Stash escritos en el código.
  - El nombre «Aincrad Music» sustituye al logotipo de Stash, con la misma tinta (la del color del álbum mientras suena una canción) y anunciado como encabezado.
  - Sin el botón de Discord de Stash. El menú de ayuda pierde «Traducir» (el Weblate de Stash) y el formulario de acceso de traductor; queda «Informar de un problema».
  - Sin las secciones «Made for you» y Community, aunque el orden guardado las tenga: necesitan los servidores de Stash (PR #8). La app ya no pasa la sección de Community a Explore.
  - El menú de una mezcla pierde «Compartir».
- Biblioteca: sin «Share mix» en el menú de una lista ni el botón de compartir en su cabecera. La hoja de compartir mezclas ya no se abre desde ningún sitio.
- Compartir una canción: sin «Stash link», que creaba un enlace `stashfm.app` en el Worker de Stash (apagado en el PR #7) y cuya página ofrecía Stash. Quedan Spotify, YouTube Music y el texto «Artista — Título».
- Reproductor: «Listen together» ya no aparece en la fila ni en ⋮, porque sus salas viven en el Worker de Stash (PR #8). Si estaba fijado, el editor de la fila aún lo lista para poder quitarlo.
- Ajustes › Apariencia › Diseño de Home: lista solo las secciones de Explore. Faltan «Made for you» y Community (servidores de Stash) y «Tu escucha», «Tu registro» y sus mezclas, que son de Status desde el PR #16. El orden guardado las conserva en su sitio. Arrastrar o mover una fila la deja junto a la fila de destino en el orden guardado, haya o no secciones ocultas entre medias. El resumen («N de M») cuenta solo las de la lista.
- «Abrir una incidencia en GitHub», tras la vista previa del diagnóstico, abre el gestor de Aincrad Music (`Luxew/Aincrad-music`) en lugar del de Stash.
- CI: el trabajo `debug` sube el APK como artefacto `aincrad-music-debug-apk`, guardado 7 días, con `actions/upload-artifact` v7.0.2 fijado por commit (`cf430e0`) como las demás acciones. Solo se sube si el APK pasa las comprobaciones de alineación. Es la compilación debug con la clave debug, no una release, y las bibliotecas de 4 KiB siguen bloqueando la distribución.

### Sin tocar

- Las rutas y pantallas de Community, Sessions, estaciones, mezclas compartidas y Listen Together siguen en el código. Ya no hay botón que lleve a ellas, salvo un enlace externo o una sección guardada que la app ya no muestra.
- `stashSongLink`, `LocalCreateTrackLink` y la hoja de compartir mezclas siguen en el código, con sus pruebas, sin que nada los use en pantalla.
- El User-Agent `Stash/1.0` de MusicBrainz, Cover Art Archive, Discogs y LRCLIB, y la pantalla Acerca de, que acredita a Stash. Son trabajo aparte. La comprobación de actualizaciones, que apunta a las versiones de Stash, ya estaba apagada (`RELEASE_CHANNEL_ENABLED = false`): no pone nada en cola.

### Verificación

- Windows, con `--no-daemon`: `:feature:home`, `:feature:library`, `:feature:nowplaying`, `:feature:settings`, `:core:ui` y `:app` compilan sin errores (`compileDebugKotlin`). Un primer intento falló en una prueba que daba por hecho que una canción de la biblioteca ofrece todo lo que un archivo de All Songs oculta, «Listen together» incluido; ya no es así y la prueba lo dice. El segundo pasó en 9 min 7 s.
- `NowPlayingActionsTest` 36 de 36: «Listen together» nunca aparece, y el editor solo lo lista si sigue fijado. `HomeLayoutEntriesTest` 7 de 7, con tres nuevas: el editor deja fuera las cinco secciones, una fila soltada sobre otra queda junto a ella en el orden guardado aunque haya secciones ocultas entre medias, y un destino que no está guardado no mueve nada. `ShareLinksTest` 9 de 9.
- El resto de pruebas, el APK y el artefacto quedan para la CI.

### Pendiente

- Verlo en un móvil: Explore sin la cinta ni el logotipo, el menú ⋮ del reproductor y el editor del diseño de Home al arrastrar.

## 17 de diciembre de 2026 · `feat/nervegear-link-start-modes` (Claude Code)

### Punto de partida

- [PR #17](https://github.com/Luxew/Aincrad-music/pull/17) (diálogos, barra HP e iconos): la ejecución 40 de la CI pasó en verde. `debug` compiló el APK en 17 min 41 s, `unit` pasó en 18 min 5 s y `native` en 1 min 6 s. Con la autorización del propietario para el paso 5, se fusionó en `feat/foundation` con «Create a merge commit»: `07c5782`, con padres `3c4f6d5` y `0ec7bef`, y árbol idéntico a `0ec7bef`.
- Esta rama sale de `0ec7bef`, que tiene el mismo árbol que `07c5782`.
- El propietario compartió en el chat un vídeo de la secuencia Link Start como referencia. No entra en el repositorio ni se reproducen sus fotogramas (AGENTS.md: no distribuir el vídeo sin comprobar derechos). El modo cinematográfico sigue la tabla de etapas de DESIGN.md con el dibujo propio que ya tenía el modo estándar.

### Cambios

- Ajuste Apariencia › Link Start, con tres filas seleccionables: Desactivado («Entra directamente en la app»), Estándar (unos 3 s, el de siempre y el valor por defecto) y Cinemático (unos 22 s). Una nota avisa de que cuenta desde el próximo arranque, de que Saltar funciona siempre y de que con «Quitar animaciones» es un fundido breve.
  - Se guarda en el DataStore del tema (`LinkStartSetting`, clave `link_start`). Un valor que falte o no se reconozca se lee como Estándar.
  - `MainActivity` lo copia en la instantánea del tema, como el modo claro u oscuro, para decidir en el primer fotograma si hay intro y cuál, sin esperar al DataStore. Con Desactivado no hay intro; los demás casos sin intro (restauración, Recientes, enlaces, notificación) no cambian.
- Modo cinematográfico (`LinkStartMode.CINEMATIC`), con los tiempos de DESIGN.md: visor 0–4 s, fundido a blanco 4–6 s, prismas 6–9 s, anillos de diagnóstico 9–13 s, idioma, sesión y perfil 13–18 s, bienvenida 18–20 s y túnel cian 20–22,55 s.
  - La etapa nueva (`SESSION`) muestra tres paneles con borde azul que entran uno tras otro: el idioma del sistema, «Local, en este dispositivo» y el modelo del dispositivo como perfil. Son datos de este arranque, no comprobaciones: ningún panel dice OK, no hay inicio de sesión y no se pide nada. Las etiquetas son `#24739A` sobre blanco (5,26:1).
  - «LINK START» entra en medio segundo también cuando el visor dura 4 s.
  - «Quitar animaciones» manda sobre el ajuste: sigue el fundido de 0,7 s. Saltar, un toque o Atrás terminan cualquier modo al momento.
- Textos nuevos en inglés y español de España en `core:ui` y `feature:settings`.

### Verificación

- Windows, con `--no-daemon`: `:core:data` y `:core:ui` pasan las pruebas de esta parte, y `:feature:settings` y `:app` compilan sin errores (`compileDebugKotlin`), todo en una ejecución de 24 min 33 s. `ThemeUiScaleTest` 7 de 7, con dos nuevas (Estándar por defecto y los tres valores guardados; un valor que falte o no se reconozca se lee como Estándar). `LinkStartTimelineTest` 8 de 8, con tres nuevas (la tabla de DESIGN.md al milisegundo, el título en medio segundo y los paneles uno tras otro solo en su etapa). `LinkStartTest` 5 de 5. El estándar sigue en 3,3 s, dentro de los 2–4 s.
- El resto de pruebas y el APK quedan para la CI.

### Pendiente

- Verlo en un móvil: el modo cinematográfico entero, los paneles con textos largos (nombres de idioma o de modelo largos) y que Desactivado abra la app sin ningún fotograma de la intro.

## 17 de diciembre de 2026 · `feat/nervegear-dialogs-hp` (Claude Code)

### Punto de partida

- [PR #16](https://github.com/Luxew/Aincrad-music/pull/16) (menú de seis secciones): la ejecución 38 de la CI pasó en verde. `debug` compiló el APK en 17 min 11 s, `unit` pasó en 16 min 18 s y `native` en 1 min 17 s. Con la autorización del propietario para el paso 5, se fusionó en `feat/foundation` con «Create a merge commit»: `3c4f6d5`, con padres `4acbb6d` y `a4db1eb`, y árbol idéntico a `a4db1eb`.
- Esta rama sale de `a4db1eb`, que tiene el mismo árbol que `3c4f6d5`.
- El propietario compartió en el chat la lámina «SAO Icons v3.000» que cita DESIGN.md. Se usa solo como referencia de estilo: no entra en el repositorio y no se calca ningún icono (AGENTS.md: no distribuir los iconos de referencia sin comprobar derechos).

### Cambios

- Diálogos: `NerveGearConfirmButton` y `NerveGearCancelButton` en `core:ui`, con los mismos argumentos que el `TextButton` al que sustituyen.
  - Confirmar es azul con un anillo delante de la etiqueta. Cancelar es magenta con una cruz. Así el sí y el no no dependen solo del color.
  - El azul de DESIGN.md, `#287FA8`, da 4,48:1 con texto blanco, justo por debajo de WCAG AA. El relleno es el mismo azul un paso más oscuro, `#24739A` (5,26:1). El magenta `#B72559` da 6,1:1.
  - Las acciones que borran, quitan o desconectan siguen en azul, porque azul es «sí» en toda la app, y llevan un aviso en lugar del anillo. Stash las marcaba solo con texto rojo, y un rojo junto al cancelar magenta parecería otro cancelar.
  - Un script cambió los botones de confirmar y cancelar de los `AlertDialog` de 59 archivos. Quedan 93 de confirmar, 36 de ellos destructivos, y 78 de cancelar. Los «Cancelar» que Stash ponía en el hueco de confirmar pasan a ser magenta. A mano: los dos de `FailedMatchesScreen`, el de `MirrorSection` y el «Aceptar» de la copia de seguridad, más dos cuyo rojo dependía de una condición.
  - Sin tocar: `InboxPrompt`, del enlace web, que está apagado (PR #4). Tiene una columna de cuatro acciones.
- Barra de reproducción tipo HP (`GlowingProgressBar`): el riel pasa de 4 a 8 dp. Es un marco con el extremo derecho cortado en diagonal, marcado en décimos, con el relleno en el color del álbum recortado al marco. Mide el tiempo de la canción, no la salud, así que no cambia de color al acercarse al final. Arrastre, toques, la burbuja de tiempo, TalkBack (posición, `setProgress` y ±10 s) y los tiempos no cambian. La usan la pantalla de reproducción y la sala de Sessions. El mini-player conserva su línea de 2 dp.
- Iconos del menú, con el lenguaje de la lámina:
  - Inventory pasa de cofre a bolsa, y Explore de brújula a mapa plegado con un punto marcado. Status (persona), Party (dos personas) y System (engranaje) ya coincidían. Todos son dibujos propios.
  - Los círculos inactivos son carbón `#484848` con el glifo blanco (9,2:1) en Aincrad Original, como los botones oscuros de la lámina. En Black Swordsman el carbón casi desaparece sobre el panel (1,7:1), así que allí siguen en el gris `#6B757C`.
  - El seleccionado sigue dorado con doble anillo y glifo oscuro: blanco sobre `#EAA600` daría 2:1.
  - La página de Party usa el mismo círculo.

### Verificación

- Windows, con `--no-daemon` y un módulo detrás de otro: `:core:ui` y los nueve módulos `feature` tocados (`community`, `home`, `library`, `listening`, `nowplaying`, `record`, `search`, `settings` y `sync`) compilan sin errores (`compileDebugKotlin`, 11 min 33 s). Fue antes de los iconos nuevos y las marcas de los botones. Con ellos, `:core:ui` y `:app` compilan sin errores (12 min 39 s), y las pruebas de `:core:ui` pasan: 252 en 38 clases, 0 fallos.
- Los contrastes salen de un script de node con la fórmula de WCAG.

### Pendiente

- Verlo en un móvil: los diálogos con dos botones rellenos en pantallas estrechas (con etiquetas largas pasan a otra fila), la barra HP sobre portadas claras y oscuras y los iconos nuevos a 20 dp.
- Los bordes de los botones sobre el panel de Black Swordsman dan 3,0:1 (azul) y 2,6:1 (magenta). La etiqueta blanca identifica el botón, pero conviene mirarlo en pantalla.

## 17 de diciembre de 2026 · `feat/nervegear-navigation` (Claude Code)

### Punto de partida

- [PR #14](https://github.com/Luxew/Aincrad-music/pull/14) (temas NerveGear): CI de la ejecución 36 en verde sobre `1561aba`. Se fusionó en `feat/foundation` con «Create a merge commit»: `4acbb6d`. Esta rama sale de `4acbb6d`.
- El propietario pidió terminar el paso 5 y, al final, generar un APK.

### Decisiones del propietario (17 de diciembre)

- Reparto de las pantallas de Stash en las seis secciones:
  - Status: tu escucha, el historial y los resúmenes.
  - Inventory: la Biblioteca. Link Start entra aquí.
  - Explore: Buscar, más las mezclas y el descubrimiento de Home.
  - Skills: ecualizador, transiciones y calidad.
  - Party: una pantalla vacía y honesta hasta v0.4.
  - System: Sincronización y Ajustes.
- Nombres del menú: de fantasía por defecto (Status, Inventory, Explore, Skills, Party, System), sin traducir. Un interruptor en Ajustes > Apariencia los cambia por los convencionales, traducidos: Perfil, Biblioteca, Explorar, Sonido, Grupo y Sistema.
- Fusiones: Claude puede fusionar cada PR del paso 5 con «Create a merge commit» si la CI pasa. Si falla, se corrige antes.
- APK: la CI sube el APK debug como artefacto durante unos 7 días. El propietario acepta que cualquiera con sesión en GitHub pueda descargarlo, como excepción a «no publicar APK hasta la revisión de seguridad». No es una release.

### Cambios

- La barra inferior de cinco pestañas de Stash (`StashNavigationBar.kt`, borrado) pasa a ser el menú vertical NerveGear (`NerveGearRail`), a la izquierda de la página:
  - Mide 64 dp de ancho, dentro de los 56–64 dp de DESIGN.md, y tiene un botón circular por sección. La página ocupa el resto.
  - Se pliega en una tira de 28 dp que entera es el botón para abrirlo. La sección se marca también en las páginas de dentro (una playlist de Inventory, Buscar en Explore).
  - Se desplaza si no caben los seis (móvil en horizontal). No sale con la selección múltiple ni en las pantallas completas (Tu registro, Recap, cuenta).
  - El mini-player sigue fijo abajo, ahora sobre el margen de la barra del sistema.
- Iconos propios en `core:ui` (`NerveGearIcons`), dibujados con círculos, curvas y polígonos en una cuadrícula de 24: persona, cofre, brújula, faders, dos personas y engranaje. No se calcó la lámina de referencia.
- `NerveGearMenuButton`:
  - Círculo gris `#6B757C` con el glifo blanco (4,8:1) cuando está inactivo. Cuando está seleccionado, círculo dorado `#EAA600` con el glifo carbón, un segundo anillo y la etiqueta en negrita.
  - La selección no depende solo del color: está el anillo, la negrita y el estado de pestaña seleccionada para TalkBack.
  - En tema claro el anillo va en `#B37F00`, porque `#EAA600` sobre blanco da 2:1.
  - Mide 48 dp. La selección tarda 200 ms, y nada con «Quitar animaciones».
- Secciones (`TopLevelDestination`):
  - Status: página nueva con «Historial de escucha» y «Tu escucha» siempre a mano. Debajo, las tarjetas de Tu escucha, Tu registro y las mezclas del registro, que salen de Home.
  - Inventory: la Biblioteca.
  - Explore: Home, con un botón con aspecto de campo de búsqueda que abre Buscar.
  - Skills: página nueva con Ecualizador, Transiciones y reproducción (la página Reproducción, donde está el crossfade) y Calidad de audio.
  - Party: dice que no está disponible y que está prevista para la versión 0.4. No tiene botones.
  - System: Ajustes, con una fila «Sincronización» arriba. Sync deja de ser pestaña y pasa a ser una página de System.
- Inicio en Inventory: `StartTab` por defecto pasa de `HOME` a `LIBRARY`. «Abrir Aincrad Music en» ofrece Inventory o Explore. Un «Buscar» ya guardado abre Explore. Prueba `HomeSectionsStartTabTest` ajustada al nuevo valor por defecto.
- Ajuste nuevo `fantasyMenuNames` en `ThemePreference`, encendido por defecto, en Apariencia > Tema. `MainActivity` lo pasa al scaffold, y el menú y las páginas de sección lo leen de `LocalFantasyMenuNames`.
- Las páginas de Ajustes que comparten el ViewModel del hub lo buscaban con `getBackStackEntry(SettingsRoute)`, que falla si Ajustes no está debajo. Desde Skills no lo está, así que ahora lo buscan en Ajustes, después en Skills y, si no, en su propia entrada (`settingsOwner`).
- Los botones de la biblioteca vacía («Sincronizar» y «Buscar») cambian de sección y abren la página, como antes cambiaban de pestaña.
- Textos en inglés y español. Los nombres de fantasía son `translatable="false"`.

### Verificación

- Windows, con `--no-daemon` y un módulo detrás de otro, compilan sin errores `:core:data`, `:core:ui`, `:feature:home`, `:feature:settings` y `:app` (`compileDebugKotlin`): 7 min 40 s los dos primeros y 17 min 43 s los demás. Los avisos de anotación en `TopLevelDestination` ya salían con el enum de Stash.
- `HomeSectionsStartTabTest`: 2 pruebas, 0 fallos. `SettingsViewModelTest`: 35 pruebas, 0 fallos.
- El resto de pruebas y el APK, en la CI del PR.

### Pendiente

- Ajustes > Diseño de Inicio aún lista Tu escucha, Tu registro y las mezclas del registro, que ya no salen en Home.
- Nadie ha visto el menú en un móvil: ancho real en pantallas estrechas, TalkBack, texto grande (una etiqueta larga se corta con puntos suspensivos) y el modo horizontal.

## 16 de diciembre de 2026 · `feat/nervegear-themes` (Claude Code)

### Punto de partida

- [PR #13](https://github.com/Luxew/Aincrad-music/pull/13) (Link Start): CI de la ejecución 34 en verde en 14 min 28 s. `native` en 1 min 11 s. `debug` compiló el APK, con el aviso conocido de alineación de 4 KiB en `libffmpeg`, `libffprobe` y `libpython`. `unit` pasó 12.270 pruebas con 0 fallos y 11 omitidas, 10 más que antes: las de Link Start. Con autorización del propietario se fusionó en `feat/foundation` con «Create a merge commit»: `b1629ca`, padres `df87d1c` y `437698d`, árbol idéntico a `437698d`.
- El propietario eligió como siguiente corte del paso 5 los temas NerveGear. Esta rama sale de `b1629ca`.

### Decisiones del propietario (16 de diciembre)

- Tema por defecto: el del sistema. Aincrad Original con el móvil en modo claro y Black Swordsman en oscuro. DESIGN.md llama predeterminado a Aincrad Original, pero nadie con el móvil en oscuro recibe un fondo blanco al abrir la app.
- Negro puro (AMOLED): apagado por defecto. En Stash estaba encendido y habría tapado el fondo azul noche de Black Swordsman. Sigue como opción en Ajustes.
- Nombres en Ajustes > Apariencia: «Aincrad Original (claro)», «Black Swordsman (oscuro)» y «Según el sistema».

### Cambios

- `core/ui/.../theme/Color.kt`: las constantes de los fondos de Stash toman los valores de DESIGN.md. No se renombran, para no tocar los cientos de usos.
  - Aincrad Original: fondo `#F1F3F5`, panel `#FFFFFF`, elevado `#E8ECEF`, texto `#343D43`, secundario `#505C64` y terciario `#727E86`. Los tintes y bordes de cristal son el color del texto con poca opacidad; el borde queda como el `#CDD5DB` de DESIGN.md sobre el fondo.
  - Black Swordsman: fondo `#0B1119`, panel `#19232E`, elevado `#212C38`, texto `#F2F6FA`, secundario `#A8B5C1` y terciario `#6E7D8B`. El gris elevado del negro puro pasa a `#111821`.
  - El secundario `#65727A` de DESIGN.md da 4,45:1 sobre `#F1F3F5`, por debajo de WCAG AA. Se oscurece en el mismo tono a `#505C64`: 6,2:1 sobre el fondo y 5,8:1 sobre el elevado.
- `Theme.kt`: se fijan los colores de diálogos, hojas y menús (`surfaceContainer*`, `surfaceDim`, `surfaceBright` e `inverseSurface`) en los tonos de cada tema. Con los de Material habrían salido lilas.
- El color del álbum no cambia: la matemática de `AccentRoles.kt` sigue igual y comprueba los colores contra los fondos nuevos. Las bases de la pantalla de reproducción (`AmbientBackground`, `ClassicAmbientBackground` y `LiveLyricsBar`) y su papel claro en `AccentRoles` pasan de `#06060C` y `#F4F1FA` a `#0B1119` y `#F1F3F5`.
- Negro puro apagado por defecto en `ThemePreferencesManager`, en la instantánea de arranque de `MainActivity` y en `SettingsUiState`.
- Ajustes > Apariencia: el control de tres segmentos no cabe con los nombres nuevos. Pasa a tres filas seleccionables, con Aincrad Original primero; TalkBack las anuncia como botones de opción. Nombres cambiados en inglés, español, alemán, francés, gallego, italiano, coreano, portugués y chino, conservando la palabra traducida entre paréntesis. La búsqueda de Ajustes encuentra el tema por «aincrad original», «black swordsman» y «nervegear».
- El dorado `#EAA600` y los colores de confirmación y cancelación no se usan todavía. Llegan con la navegación, los iconos y los diálogos.

### Verificación

- Un script de node calculó los contrastes con las mismas fórmulas que `ColorMath.kt`. Con los colores nuevos, el texto supera 9:1 y el secundario 5,7:1 en todas las bases. La franja del color del álbum llega a la misma opacidad que con los fondos de Stash (hasta 0,12 en claro y 0,16 en oscuro).
- Pruebas ajustadas:
  - `ThemeUiScaleTest`: el negro puro empieza apagado.
  - `SettingsHubSummariesTest`: los nombres nuevos en el resumen.
  - `WordmarkInkTest`: tres colores del logotipo que estaban en el límite de 4,5:1 bajan un paso más. Los valores (`#8c8cc6`, `#8d8d96` y `#6d5e84`) salen del mismo script, que reproduce los de Stash con sus fondos.
- No se compiló en Windows: quedaban 1,9 GB de memoria libre, y `org.gradle.jvmargs` pide 4 GB. La compilación y las pruebas quedan para la CI del PR. Nadie ha visto los temas en un móvil.

### Pendiente

- Ver los dos temas en un móvil: contraste real, las pantallas de Stash que pintan colores propios y la pantalla de reproducción.
- Quedan en el código otros tonos fijos de Stash (`#06060C` y `#0D0D18`) como tinta sobre portadas, en Listen Together, en Record y en el arte de Sync. Se revisan cuando se rehagan esas pantallas.
- El logotipo claro sigue en el morado de Stash (`#1E0742`).

## 16 de diciembre de 2026 · `feat/nervegear-link-start` (Claude Code)

### Punto de partida

- [PR #12](https://github.com/Luxew/Aincrad-music/pull/12) (keystore propia): solo documentación, sin CI. Con autorización del propietario se fusionó en `feat/foundation` con «Create a merge commit»: `df87d1c`, padres `3780317` y `675fccc`, árbol idéntico a `675fccc`. Con él se cerró el paso 4.
- El propietario pidió empezar el paso 5. Primer corte elegido: Link Start, porque DESIGN.md lo especifica entero y no toca ninguna pantalla de Stash. Esta rama sale de `df87d1c`.

### Cambios

- `core/ui/.../nervegear/NerveGearPalette.kt`: los colores de DESIGN.md (Aincrad Original, Black Swordsman y diagnósticos). DESIGN.md no da valor al verde menta: `#8FE3C6` es provisional.
- `core/ui/.../nervegear/LinkStartTimeline.kt`: la línea de tiempo, en Kotlin puro.
  - Estándar, 3,3 s: visor 0,5 s; fundido a blanco 0,4 s; prismas 0,65 s; diagnósticos 0,65 s; bienvenida 0,6 s; túnel 0,5 s.
  - Reducido, 0,7 s: solo la bienvenida.
  - Ni la etapa de idioma y perfil ni el modo cinematográfico de 22,55 s están hechos.
- `core/ui/.../nervegear/LinkStart.kt`: el composable, dibujado en Canvas y sin recursos del anime.
  - Cada frame se calcula con `withFrameMillis`; el composable solo se recompone al cambiar de etapa, y lo demás se lee en las fases de dibujo y de capa.
  - Lo terminan, una sola vez, el final de la secuencia, «Saltar» (botón de 48 dp como mínimo, sobre los márgenes del sistema) o un toque en cualquier parte.
  - Con «Quitar animaciones» (`rememberReducedMotion`) usa el modo reducido, que se dibuja sobre el fondo del tema de la app. Bajo Ahorro de batería no se reduce, igual que las demás transiciones de un solo disparo de Stash.
  - Los anillos de diagnóstico no llevan textos de estado: DESIGN.md prohíbe inventar OK.
  - Los títulos («LINK START», «WELCOME TO AINCRAD MUSIC», «AINCRAD MUSIC») son marca y no se traducen.
- `core/ui/src/main/res`: «Skip» y «Link Start intro» (TalkBack) en `values`, y «Saltar» e «Introducción Link Start» en un `values-es` nuevo, que cubre todas las variantes de español. El resto de `core:ui` no tiene español: si se activa lint, `MissingTranslation` lo señalará.
- `app/.../MainActivity.kt`: Link Start va sobre `StashScaffold` cuando la actividad se crea desde el lanzador (`ACTION_MAIN` + `CATEGORY_LAUNCHER`), sin estado guardado y sin venir de Recientes. Los enlaces, la notificación multimedia y lo compartido entran directos. Atrás lo salta. El scaffold va en un `Box(propagateMinConstraints = true)` para conservar el tamaño exacto que tenía como raíz.
- Pruebas nuevas:
  - `LinkStartTimelineTest` (JVM): orden y duración de las etapas, fotogramas, opacidades y títulos sin «OK».
  - `LinkStartTest` (Robolectric, con el reloj movido a mano): termina sola y una vez; el modo reducido acaba en menos de 1 s; «Saltar» y un toque la terminan al momento; el botón mide al menos 48 dp y TalkBack tiene la descripción.

### Verificación

- No se compiló en Windows: falta Rust, cargo-ndk y libclang para el APK completo, y la máquina tiene 7,75 GiB de RAM. La compilación y las pruebas quedan para la CI del PR.
- Link Start no se ha visto en un dispositivo: falta comprobar el aspecto, la fluidez, la batería, TalkBack y el escalado de texto.

### Pendiente

1. CI del PR y fusión, si el propietario la autoriza.
2. Que el propietario decida cómo se reparten las pantallas de Stash (Home, Library, Search, Sync, Settings) entre Status, Inventory, Explore, Skills, Party y System, y si se ven los nombres de fantasía o los convencionales.
3. Los temas Aincrad Original y Black Swordsman sobre `StashTheme`; después, los iconos propios, la barra tipo HP, los diálogos NerveGear, el modo cinematográfico con su ajuste, y quitar las pantallas de Stash apagadas.

## 16 de diciembre de 2026 · `chore/foundation-release-signing` (Claude Code)

### Punto de partida

- [PR #11](https://github.com/Luxew/Aincrad-music/pull/11) (decisión sobre InnerTube y las cuentas por cookies): no tuvo CI, porque «Foundation Android» ignora los cambios que solo tocan `**/*.md`, `docs/**` y `prototype/**`. Con autorización del propietario se fusionó en `feat/foundation` con «Create a merge commit»: `3780317`, padres `4ec6f40` y `68d32db`, árbol idéntico a `68d32db`.
- Esta rama sale de `3780317`. Solo cambia documentación: registra la keystore propia, lo último que quedaba del paso 4.

### Keystore

- La creó el propietario en su terminal, con el `keytool` del JDK 17 del proyecto. La contraseña la escribió él y no pasó por el agente:

  ```powershell
  & "$env:LOCALAPPDATA\Aincrad\toolchains\jdk-17.0.21.1+2\bin\keytool.exe" -genkeypair -v -keystore "$env:USERPROFILE\.aincrad\aincrad-release.jks" -storetype PKCS12 -alias aincrad -keyalg RSA -keysize 4096 -validity 10000 -dname 'CN=Aincrad Music, O=Luxew'
  ```

- Resultado: `%USERPROFILE%\.aincrad\aincrad-release.jks`, fuera del repositorio. PKCS12, RSA de 4.096 bits, firma SHA384withRSA, alias `aincrad`, válida del 16 de diciembre de 2026 al 3 de mayo de 2054. Certificado autofirmado `CN=Aincrad Music, O=Luxew`, SHA-256 `E2:BC:0B:21:84:FE:B6:2C:7A:02:7E:4C:23:FB:78:C6:61:64:20:A8:ED:74:FF:17:13:D1:23:B4:B6:B2:24:C6`. La huella es pública: va en cada APK firmado y la pedirán los `assetlinks.json` si algún día se activan los App Links.
- `keystore.properties`, en la raíz del repositorio y en `.gitignore`, tiene `storeFile`, `keyAlias`, `storePassword` y `keyPassword`, que en PKCS12 coinciden. `app/build.gradle.kts` lo lee antes que las variables `STASH_KEYSTORE_*` y, con las cuatro claves, firma la variante `release` con esta clave. `debug` y `benchmark` siguen con la clave debug de cada máquina.

### Verificación

- Un script de Node leyó `keystore.properties` como `java.util.Properties` (ISO-8859-1, escapes) sin imprimir la contraseña. Resultados: las cuatro claves están; no queda el texto de ejemplo; las dos contraseñas coinciden; no llevan caracteres fuera de ASCII ni espacios en los extremos; el archivo no tiene BOM; `storeFile` existe.
- `keytool -list -v -alias aincrad -storepass:env …`, con la contraseña del archivo pasada por una variable de entorno: código 0, entrada `PrivateKeyEntry` con los datos de arriba.
- `git check-ignore` confirma que Git ignora `keystore.properties`, y `git status` sigue limpio.
- No se ha compilado ni firmado ningún APK release. En Windows falta Rust, cargo-ndk y libclang para el APK completo, y CI no tiene los secretos ni un flujo de release. Tampoco se ha ejecutado Gradle con este archivo.

### Pendiente

1. Antes de distribuir, que requiere autorización del propietario: compilar `:app:assembleRelease` con esta firma, comprobarla con `apksigner verify --print-certs` y probar el APK en un dispositivo.
2. Copia de seguridad de `aincrad-release.jks` y de su contraseña fuera de esta máquina. Es tarea del propietario; sin ellas no se pueden publicar actualizaciones con la misma firma.
3. Paso 5 (NerveGear UI y Link Start).

## 16 de diciembre de 2026 · `chore/foundation-sources-decision` (Claude Code)

### Punto de partida

- [PR #9](https://github.com/Luxew/Aincrad-music/pull/9), ejecución 30 de «Foundation Android», sobre `b3e5ddd`:
  - Intento 1: pasaron native (1 min 10 s) y debug, con los 3 avisos conocidos de alineación. `unit` falló en 12 min 39 s sin ninguna prueba fallida: un `429` de Maven Central al descargar `org.robolectric:nativeruntime-dist-compat:1.0.18` paró `:core:media:hiltAggregateDepsDebugUnitTest`. La caché de Robolectric de esa rama estaba vacía. Corrieron 10.322 pruebas, con 0 fallos, entre ellas las de `:data:lyrics`, `:core:mornye` y `:data:cloud`.
  - Intento 2, con el trabajo fallido relanzado: pasaron los tres trabajos (17 min 1 s en total). `unit` tardó 15 min 36 s, con `{'tests': 12260, 'failures': 0, 'errors': 0, 'skipped': 11}`.
- Con autorización del propietario, el PR #9 se marcó como listo y se fusionó en `feat/foundation` con «Create a merge commit»: `4ec6f40`, padres `4b700d4` y `b3e5ddd`, árbol idéntico a `b3e5ddd`.
- Esta rama sale de `4ec6f40`. Solo cambia documentación: registra la decisión del propietario sobre InnerTube y las cuentas por cookies, el último punto del paso 4 que dependía de él, salvo la firma.

### Inventario que se presentó

| Pieza | Para qué la usa la app |
|---|---|
| InnerTube (`data/ytmusic`, `ext/ytmusic`), la API interna de YouTube Music (`search`, `browse`, `next`) | Búsqueda en el catálogo, páginas de álbum y artista, filas de Home (estados de ánimo, novedades de artistas, «porque te gusta»), radio, importación de enlaces, sincronización de la biblioteca y de los «me gusta» con YouTube Music, historial de reproducción, emparejado y vistas previas de descargas, letras de YouTube y `YouTubeStreamResolver`, el último recurso del streaming. Lo usan unas 35 clases fuera de `data/ytmusic` |
| Cuenta de YouTube (`YouTubeLoginWebView`, `YouTubeCookieHelper`) | Cookies `SAPISID` y `__Secure-3PAPISID`, capturadas en un WebView, para firmar las peticiones de InnerTube con la cuenta del usuario |
| Cuenta de Spotify (`core/auth/spotify`, `data/spotify`) | Cookie `sp_dc` del navegador. Con ella y un TOTP cuyo secreto se saca de la web de Spotify se piden tokens del reproductor web (`open.spotify.com/api/token`) y se consulta la API GraphQL privada (`api-partner.spotify.com`) |
| Cuenta de SoundCloud (`core/auth/soundcloud`) | Sesión del navegador |
| Cuenta de Discord (`core/auth/discord`) | Token del usuario con cabeceras que imitan al cliente de escritorio |

Sin InnerTube ni esas cuentas quedaban los archivos del dispositivo (la pestaña «On this device» de la biblioteca) y las canciones ya descargadas. La API oficial de YouTube no da audio. La Web API oficial de Spotify, con OAuth y un *client id* propio, solo da metadatos.

### Decisión del propietario

- Se mantienen InnerTube como en Stash, con la cuenta de YouTube del usuario, y las cuentas de Spotify, YouTube, SoundCloud y Discord por cookies o tokens.
- Se le advirtió que AGENTS.md no lo admitía y que el riesgo de bloqueo recae en las cuentas de los usuarios. Eligió esto frente a apagarlas todas (la opción recomendada) o dejar InnerTube solo en modo anónimo.

### Cambios

- `AGENTS.md`:
  - Nueva excepción, justo debajo de la regla de fuentes autorizadas, que sigue igual. La excepción nombra lo que se mantiene, exige que sea solo la cuenta de cada usuario, cifrada en el dispositivo, recuerda que yt-dlp, los tokens PO y Qobuz directo siguen apagados (PR #10) y pide una nueva decisión para ampliarla.
  - Progreso: base en `4ec6f40`, la decisión anotada, las cuatro pruebas corregidas y el siguiente paso.
- No cambia código.

### Pendiente

1. Probar en un dispositivo qué se reproduce desde YouTube sin tokens PO ni yt-dlp. Stash firmaba la reproducción con BotGuard, que el PR #10 apagó.
2. Firma propia: falta la keystore del propietario. Es lo último del paso 4.
3. No se revisaron en esta pasada las demás fuentes del streaming y de las descargas *lossless*: el relé de Tidal (BitChord) que viene en la configuración firmada de Stash, los complementos de Stash y las extensiones de Mornye.

## 16 de diciembre de 2026 · `fix/foundation-flaky-tests`, puesta al día (Claude Code)

### Punto de partida

- [PR #10](https://github.com/Luxew/Aincrad-music/pull/10), ejecución 28 de «Foundation Android», sobre `c9a0e3c`, con 18 min 40 s en total. Pasaron los tres trabajos:
  - native, en 51 s;
  - debug, con los 3 avisos conocidos de alineación de 4 KiB;
  - unit, en 17 min 23 s, con `{'tests': 12260, 'failures': 0, 'errors': 0, 'skipped': 11}`.
- Con autorización del propietario, el PR #10 se marcó como listo y se fusionó en `feat/foundation` con «Create a merge commit»: `4b700d4`, padres `2e84e31` y `c9a0e3c`, árbol idéntico a `c9a0e3c`.
- [PR #9](https://github.com/Luxew/Aincrad-music/pull/9) (`fix/foundation-flaky-tests`, `8e9a650` sobre `b42f4f0`), ejecución 24:
  - Intento 1, el 13 de diciembre: `unit` acabó con 2.841 fallos de 12.241 pruebas. No se leyó la traza; el segundo intento lo deja atrás.
  - Intento 2, relanzado el 16 de diciembre: `unit` falló con `{'tests': 12241, 'failures': 1, 'errors': 0, 'skipped': 11}`. El fallo es `LyricsRepositoryCacheTest > a definitive miss across every source is remembered`, un `NullPointerException`, en una prueba que el PR no toca. Las dos que arregla pasaron.
  - Además, el PR chocaba con la base en `AGENTS.md` y en este registro, que los PR #8 y #10 también cambian.
- La rama local `fix/foundation-flaky-tests` la tiene ocupada el worktree `.claude/worktrees/festive-gould-b4c782` de la otra copia (`Documents/Aincrad-music`). La puesta al día se hizo en `fix/foundation-flaky-tests-sync`, que sale de `8e9a650`, y se sube a `fix/foundation-flaky-tests` sin forzar.

### Cambios

- `368b825` fusiona `feat/foundation` (`4b700d4`). `AGENTS.md` se queda con la sección de progreso de la base. Este registro conserva las secciones de los dos lados, de la más reciente a la más antigua.
- `LyricsRepositoryCacheTest` › «a definitive miss across every source is remembered»:
  - **Fallo.** `repo.cached(query(0L))!!` dio `null` justo después de `resolveTransient`.
  - **Causa, en la app.** `LyricsRepository.sharedWalk` guardaba la respuesta en memoria desde un `invokeOnCompletion`. En kotlinx.coroutines, el `Deferred` consta como terminado antes de que corran sus manejadores, y `await()` puede devolver el resultado en ese hueco sin suspenderse. Si las fuentes responden al instante, quien pregunta lee la memoria antes de que el manejador, en un hilo de `Dispatchers.IO`, la escriba. Unas ocho pruebas de la clase dan por hecho que la respuesta ya está guardada al volver. En la app el efecto es pequeño: una pantalla que vuelve a preguntar enseguida puede repetir la búsqueda en la red.
  - **Corrección (`8fe22a4`).** La propia búsqueda guarda su respuesta, con el mismo control de `generation`, antes de devolverla. El manejador solo retira la entrada de `inFlight`. Las pruebas no cambian.
- `MornyeKeeperTest` › «two keeps run at once when the limit allows it»: entra `bed73d8`, de otra sesión del 16 de diciembre que no lo había subido, como `039dc96`. Ya no espera 200 ms fijos: espera, con un máximo de 15 s, a que las dos descargas hayan arrancado, y al final comprueba que se liberaron las dos.

### Verificación

- No se compiló en Windows: la máquina tiene 7,75 GiB. La comprobación es la CI del PR #9.
- Revisado en el código:
  - Un fallo de las fuentes sale de `walkSourcesNotingApple` antes de guardar nada, así que sigue sin recordarse.
  - Al cambiar la preferencia de letras (`generation++`, `recent.clear()`, `inFlight.clear()`), las búsquedas que ya estaban en marcha siguen sin guardarse.
  - Los imports que `bed73d8` deja de usar en esa prueba (`CoroutineScope`, `cancel`, `delay`) se siguen usando en otras de la clase.

### Pendiente

1. Ver la CI del PR #9 y, si pasa, fusionarlo cuando lo autorice el propietario.
2. Sigue lo pendiente de la sección del 13 de diciembre sobre esta rama: `CrossfadeEngineTuningTest` y `ResolveFirstMediaSourcePlayerTest` comparten la premisa que hacía fallar a `ResolvedManifestCrossfadeTest`.
3. La rama local `fix/foundation-flaky-tests` del worktree de la otra copia se queda en `8e9a650`.

## 16 de diciembre de 2026 · `feat/foundation-sources-off` (Claude Code)

### Punto de partida

- Con autorización del propietario, el [PR #8](https://github.com/Luxew/Aincrad-music/pull/8) se marcó como listo y se fusionó en `feat/foundation` con «Create a merge commit»: `2e84e31`, padres `b42f4f0` y `338787f`, árbol idéntico a `338787f`.
- La CI del PR #8, ejecución 25 sobre `338787f`:
  - Intento 1: `unit` falló por un `429` de Maven Central al descargar `junit:junit:4.13.2` y `kotlinx-coroutines-test:1.10.1`, en `:core:auth:checkDebugUnitTestAarMetadata`, antes de ejecutar ninguna prueba.
  - Intento 2, relanzado el 16 de diciembre: pasaron los tres trabajos. `unit` tardó 13 min 54 s con `{'tests': 12248, 'failures': 0, 'errors': 0, 'skipped': 11}`, así que esta vez `MornyeKeeperTest` pasó.
- El repositorio se copió a `Documents/aincrad definitivo/Aincrad-music`. En esa copia, la rama local `feat/foundation-source-isolation` estaba en `bed73d8`, un arreglo de `MornyeKeeperTest` que no se ha subido y que también está en `fix/foundation-mornye-concurrency`. Encima había 34 cambios sin commit, de otra sesión, fechados el 16 de diciembre entre las 14:26 y las 14:28. Apagan yt-dlp, Qobuz directo y los tokens PO de YouTube, pero no tenían entrada en este registro.
- Esta rama sale de `2e84e31` y lleva esos cambios, revisados y corregidos, sin `bed73d8`. Las dos ramas locales y `bed73d8` siguen intactas. Cierra lo que el paso 4 tenía anotado: las fuentes que AGENTS.md no admite.

### Inventario

| Fuente heredada | Qué hacía | Estado en esta rama |
|---|---|---|
| yt-dlp (youtubedl-android, con QuickJS) | Descargas de YouTube y SoundCloud, búsqueda de respaldo en YouTube, reintentos de reproducción, precarga al arrancar y actualización diaria desde GitHub | Apagado con `YtDlpManager.ENABLED = false`. Cada punto de entrada lo comprueba antes de tocar cookies, archivos o red. Las descargas acaban con un error que `DownloadFailureClassifier` da por definitivo y no se reintentan. La búsqueda de respaldo devuelve una lista vacía. La reproducción solo usa InnerTube. La actualización diaria no se programa, y un trabajo que haya quedado de una instalación anterior termina sin hacer nada |
| Qobuz directo (`qbdlx`) | Catálogo anónimo con el `app_id` del reproductor web, `app_id` y secreto sacados de la web de Qobuz, inicio de sesión con contraseña o token, y URLs FLAC firmadas | Apagado con `QobuzConfig.DEFAULT` (`enabled = false`). No hay ajuste ni preferencia que lo encienda. Home y la búsqueda omiten sus filas sin mostrar «sin conexión». Los álbumes y listas guardados, y las URLs de archivo, lanzan `IllegalStateException` antes de firmar nada. Ajustes oculta el inicio de sesión y el descubrimiento de Qobuz. Una cuenta ya guardada solo se muestra para poder desconectarla, sin usarla ni migrarla |
| Tokens PO de YouTube (BotGuard en un WebView sin interfaz) | Se firmaban las peticiones de reproducción y las URLs de audio | Apagado. Hilt inyecta `PoTokenMinter.None`, y `BotGuardPoTokenMinter` pasa a ser privado y queda fuera del grafo. Sin generador no hay calentamiento ni consulta de `visitor_id`, y las peticiones de reproducción salen sin `serviceIntegrityDimensions` |

### Cambios

- Lo que traían los cambios sin commit:
  - `data/download`:
    - `YtDlpManager`: `ENABLED`, `DISABLED_MESSAGE` y `UpdateResult.Disabled`.
    - Corte de yt-dlp en `DownloadExecutor`, `SoundCloudDownloads`, `YouTubeSearchExecutor`, `PreviewUrlExtractor` y `YtDlpUpdateWorker`.
    - `QobuzConfig`, nuevo, se inyecta en `QbdlxApiClient`, `QbdlxCredentialStore`, `QbdlxQobuzSource`, `QobuzLoginClient` y `QobuzWebCredentialsClient`, y `QbdlxModule` lo provee.
  - `data/ytmusic`: `YTMusicDataModule` provee `PoTokenMinter.None`. `InnerTubeClient` no genera tokens ni pide el `visitor_id` cuando no hay generador.
  - `feature/home` y `feature/settings`: el descubrimiento de Qobuz en Home, sus filas en Ajustes y sus entradas en la búsqueda de Ajustes dependen de `QobuzConfig`.
  - Pruebas:
    - `YtDlpDisabledTest` y `QobuzDisabledTest` son nuevas.
    - `SoundCloudDownloadsTest`, `QbdlxCredentialStoreTest`, `InnerTubeClientVisitorTest` y `SettingsSearchTargetsTest` ganan casos.
    - Las demás pruebas de Qobuz y de `DownloadExecutor` construyen sus objetos encendidos, como antes.
- Lo que corrige esta sesión:
  - `YtDlpDisabledTest` no compilaba: usaba `Called` sin importarlo.
  - Stash solo desempaquetaba ffmpeg dentro de `YtDlpManager.initialize()`, y con yt-dlp apagado esa función ya no hacía nada. En una instalación nueva no lo habrían encontrado `LoudnessMeasurer`, `TuningMeasurer`, `MetadataEmbedder`, `WebmAudioRemuxer`, `DashFlacDownloader` ni Mornye. Para eso, ahora:
    - `initialize()` desempaqueta siempre los paquetes que trae el APK (`unpackBundledPackages`). `FFmpegBridgeImpl` y `MetadataEmbedder` le pasan a ffmpeg las bibliotecas de los paquetes de Python y de ffmpeg, así que se desempaquetan los dos. Desempaquetar es local: no ejecuta yt-dlp ni hace peticiones.
    - Limpiar cookies y buscar QuickJS sigue ocurriendo solo con yt-dlp encendido.
    - `StashApplication` llama a `initialize()` en cuanto se asienta el arranque (`StartupSettled`), sin depender de la red. La precarga sigue detrás de `AutomaticNetwork`.
  - Por eso `YtDlpDisabledTest` ahora comprueba que, con yt-dlp apagado, `initialize()` desempaqueta una sola vez y no hace nada más.

### Verificación

- No se compiló en Windows: la máquina tiene 7,75 GiB. La comprobación es la CI del [PR #10](https://github.com/Luxew/Aincrad-music/pull/10).
- Ejecución 27 de «Foundation Android», sobre `3b396e2`, con 16 min 53 s en total:

  | Trabajo | Resultado |
  |---|---|
  | native | Pasó en 53 s |
  | debug | Pasó: el APK compila con los interruptores. Siguen los 3 avisos conocidos de alineación de 4 KiB (`libffmpeg`, `libffprobe`, `libpython`) |
  | unit | Falló: `{'tests': 12260, 'failures': 2, 'errors': 0, 'skipped': 11}`, en 16 min 2 s |

  Los dos fallos estaban en `feature:home` y venían de este cambio: `HomeViewModelTest > discovery rows load for All genre on init` y `onSelectGenre re-fetches rows with that genre id`. Las dos daban por hecho que el descubrimiento de Qobuz en Home estaba encendido. Ahora comprueban lo contrario: aunque la preferencia esté activa y el catálogo tenga filas, Home no muestra ninguna, y ni el arranque ni un chip de género consultan el catálogo. El siguiente commit lanza otra ejecución.
- Revisado en el código:
  - Las firmas y constructores que usan las pruebas nuevas existen.
  - Fuera de `YtDlpManager`, `YoutubeDL.getInstance()` solo se llama en caminos que ya pasan por el interruptor: `DownloadExecutor.runYtDlp`, `PreviewUrlExtractor.extractViaYtDlp` y `YouTubeSearchExecutor.search`.
  - Todas las funciones públicas de `QbdlxApiClient` pasan por `config`.
  - `AutomaticNetworkTest` sigue encontrando `ytDlpManager.prewarm()` detrás de su interruptor.
- No se probó en un dispositivo.

### Pendiente

1. Probarlo en un dispositivo:
   - en una instalación nueva y sin red, que la medición de volumen y las etiquetas encuentren ffmpeg;
   - qué pistas se siguen reproduciendo sin yt-dlp ni tokens PO.
2. Si ffmpeg no necesita las bibliotecas del paquete de Python, dejar de desempaquetar yt-dlp.
3. youtubedl-android, QuickJS y el código de Qobuz y BotGuard siguen en el APK, apagados. Retirarlos es otra tarea. `libffmpeg` y `libffprobe` vienen del mismo paquete, así que hace falta otro ffmpeg. Esas bibliotecas, junto con `libpython`, son las tres con alineación de 4 KiB.
4. InnerTube, la API no pública de YouTube Music, se sigue usando para buscar y reproducir, igual que las cookies de YouTube y Spotify de `core/auth`. El propietario debe decidir qué fuentes admite Aincrad.
5. Firma propia: falta la keystore del propietario.

## 13 de diciembre de 2026 · `feat/foundation-stash-backends` (Claude Code)

### Punto de partida

- Con autorización del propietario, el [PR #7](https://github.com/Luxew/Aincrad-music/pull/7) se marcó como listo y se fusionó en `feat/foundation` con «Create a merge commit»: `b42f4f0`, padres `b31d97f` y `63289f6`, árbol idéntico a `63289f6`. El código era el de `ed4dbf1`, verificado en la ejecución 20. La 21, solo de documentación, seguía en curso.
- Esta rama sale de `b42f4f0`, en el worktree `../Aincrad-music-isolation`. Cierra lo que el PR #7 dejó pendiente: los servicios de Stash a los que la app llegaba cuando el usuario abría una función de Stash.

### Inventario

| Servicio de Stash | Quién lo llama | Estado en esta rama |
|---|---|---|
| Worker de compartir (`stashfm.app`, y `stash-share.rawnaldclark.workers.dev` si el primero no responde) | `ShareApiClient` (mixes y enlaces de canción), `RoomApiClient` y `RoomClient` (Listen Together), `CommunityApiClient`, `StationsApiClient` (Sessions) | Apagado. `ShareConfig.STASH_WORKER_ENABLED = false`: `API_BASE_URLS` queda vacío y cada cliente falla al momento, sin petición. Una build debug puede seguir usando su propio Worker con `share.baseUrl` en `local.properties` |
| Meta de donaciones (`stashfm.app/goal.json`) | `DonationGoalRepository`, desde la tarjeta de apoyo de Ajustes | Apagada. La instancia de la app recibe una URL vacía y no pregunta nada |
| «Made for you» (`playlists.stashfm.app`) | `MadeForYouClient` al abrir la pantalla: envía el pase de donante o un id de instalación | Apagado. `PLAYLISTS_BASE_URL` vacío en release, y en debug salvo que `local.properties` nombre otro Worker. `MadeForYouClient` responde `Unreachable` sin construir la petición |

### Cambios

- `core/model/.../share/ShareLinks.kt`: `ShareConfig.STASH_WORKER_ENABLED` y `API_BASE_URLS` vacío con él apagado. `PRODUCTION_BASE_URLS`, `HOSTS` y `BASE_URL` siguen igual, así que los enlaces de Stash se siguen reconociendo y construyendo.
- `core/data/.../listen/RoomClient.kt`: sin servidores, el bucle se rinde al momento (`Closed(GAVE_UP)`). Antes, `bases[host]` con la lista vacía habría lanzado `IndexOutOfBoundsException`.
- `core/data/.../madeforyou/MadeForYouClient.kt`: `MadeForYouConfig.enabled`. Sin Worker, `allowance()` y `playlist()` devuelven `Unreachable`. Antes, `Request.Builder().url("/v1/…")` habría lanzado `IllegalArgumentException`.
- `core/data/.../tipjar/DonationGoalRepository.kt`: `injectedUrl()` vacío con el Worker apagado. `fetch()` ya trataba la URL vacía.
- `app/build.gradle.kts`: `playlistsReleaseBaseUrl = ""` y el debug sin respaldo hacia Stash. `MadeForYouConfigModule` actualiza su descripción.
- Pruebas:
  - `ShareConfigTest` y `ShareLinksTest` cambian lo que esperaban de `API_BASE_URLS`.
  - `RoomClientTest`, `MadeForYouTest` y `DonationGoalRepositoryTest` ganan un caso cada una: sin servidor no hay petición.
  - `StashBackendsOffTest`, nueva en `app`, lee `app/build.gradle.kts` y comprueba el interruptor y la URL de la meta.

### Verificación

- [PR #8](https://github.com/Luxew/Aincrad-music/pull/8), ejecución 23 de «Foundation Android», sobre `753534f` (merge de prueba `ebed0a1` en `b42f4f0`). Primera ejecución del PR: caché de Gradle y de Robolectric vacías.

  | Trabajo | Resultado |
  |---|---|
  | native | Pasó en 52 s |
  | debug | Pasó: el APK compila con los interruptores. Siguen los 3 avisos conocidos de alineación de 4 KiB (`libffmpeg`, `libffprobe`, `libpython`) |
  | unit | Falló en 21 min 4 s: `{'tests': 12248, 'failures': 1, 'errors': 0, 'skipped': 11}`. Las 7 pruebas nuevas suben el total de 12.241 a 12.248 |

- El único fallo es `MornyeKeeperTest > two keeps run at once when the limit allows it`, en `core:mornye` (78 pruebas, 1 fallo; `ComparisonFailureWithFacts` en `MornyeKeeperTest.kt:229`). Esta rama no toca `core:mornye`, y la prueba pasó en la ejecución 20 del PR #7. Espera 200 ms y comprueba que las dos descargas arrancaron a la vez: en un runner lento y con la caché fría, la segunda puede no haber llegado. Se trata como intermitente. Este commit, solo de documentación, vuelve a lanzar la CI sobre el mismo código.
- No se compiló en Windows: la máquina tiene 7,75 GiB y otra sesión compilaba en local. No se probó en un dispositivo.
- Revisado en el código: ningún cliente de compartir usa `first()`, `[0]` ni `single()` sobre la lista de servidores. `ShareHttp.exchange` con la lista vacía lanza `IOException("no share host")`, que `shareCall` y `CommunityHttp.call` ya convierten en error. Las pruebas de los clientes fijan su propio `baseUrls` con `MockWebServer`.

### Pendiente

1. La interfaz de Stash sigue ofreciendo compartir, Listen Together, Sessions, Community, «Made for you» y la píldora de donantes: al usarlas, fallan como sin conexión. Ocultarlas encaja con el paso 5 (NerveGear UI), que sustituye esas pantallas.
2. La hoja de compartir aún puede construir enlaces largos de canción en `stashfm.app/t?…` sin pedir nada al Worker. Quien los abre llega a la web de Stash.
3. Firma propia: falta la keystore del propietario.
4. `MornyeKeeperTest > two keeps run at once when the limit allows it` depende del tiempo (`delay(200)` antes de comprobar). Si vuelve a fallar, estabilizarla como las del PR #9: esperar a que ocurra lo que se comprueba, sin plazo fijo.

## 13 de diciembre de 2026 · `fix/foundation-flaky-tests` (Claude Code)

### Punto de partida

- Rama desde `b42f4f0` (fusión del PR #7), en el worktree `.claude/worktrees/festive-gould-b4c782`. Se empezó sobre `d0c0665` y se rebasó antes de publicar. Los PR #6 y #7 no tocan `:core:media` ni `:data:cloud`.
- Encargo: explicar y estabilizar las dos pruebas heredadas de Stash que fallaron en las ejecuciones 12 y 13 con código que pasó en la 10, la 11, la 15 y la 16.
- Las trazas completas se leyeron en el paso «Count JUnit results» de cada ejecución.

### `CloudUploadsTest` › «removing another account never starts a surprise upload of what was saved to it»

- **Fallo.** Ejecución 13 (`41f689a`): `expected: 1 but was: 2` en `assertThat(runner.kicks).isEqualTo(kicks)`, la línea 250 de entonces.
- **Causa.** `CloudUploads.start()` lanza el vigilante en `Dispatchers.IO`. Antes de vigilar el interruptor de copia, hace una primera pasada que retoma la cola: si `countQueuedUploads` da más de 0, llama a `kick()`. La prueba llamaba a `start()` y enseguida guardaba una canción en la segunda cuenta. Entre `save` y `finishUpload` esa fila está en `QUEUED`. Si el recuento de la primera pasada caía en ese hueco, el vigilante arrancaba una subida desde su propio hilo, y ese arranque podía llegar después de que la prueba contara `kicks`. No viene de quitar la cuenta: tras quitarla, la canción queda en `EXISTING` en la cuenta de la copia, como comprueban las aserciones anteriores, que pasaron.
- **Defecto de la prueba, no de la app.** En la app `start()` se llama una vez al arrancar, antes de que el usuario guarde nada, y retomar la cola al arrancar es lo esperado.
- **Corrección.** `watcherAwake()` espera, con tiempo real y un máximo de 15 s, a que el vigilante se suscriba a `backupAccountId` (`subscriptionCount > 0`). Eso pasa justo al acabar su primera pasada. La prueba lo llama tras `start()`, antes de guardar nada. Las aserciones no cambian.
- **Comprobación con un experimento temporal, que no está en el commit.** Primero, con el orden antiguo, se forzó la primera pasada entre `save` y `finishUpload` y se retuvieron 500 ms los arranques que no venían del hilo de la prueba. Falló con el mismo `expected: 1 but was: 2`, con 1 arranque desde el vigilante. Después, con el orden nuevo y la misma retención, hubo 0 arranques desde el vigilante y pasó.

### `ResolvedManifestCrossfadeTest` › «the fade into it starts, and the next song plays on from where the fade had it»

- **Fallo.** Ejecución 12 (`24948eb`). La traza completa señala la línea 179, no la 156. La 156 es donde se declara la prueba con `runTest`. Allí estaba `assertThat(swapped).isSameInstanceAs(spare)`, con `but was: null`: el fundido no llegó a intercambiar los reproductores.
- **Causa.** En Media3 1.9.2, `TestPlayerRunHelper.playUntilPosition` no pausa el reproductor ([`untilPosition`](https://github.com/androidx/media/blob/1.9.2/libraries/test_utils_robolectric/src/main/java/androidx/media3/test/utils/robolectric/TestPlayerRunHelper.java#L509-L541)): deja `playWhenReady` en `true` y retiene su hilo de reproducción en esa posición hasta la siguiente espera de Media3. [`RobolectricUtil.runLooperUntil`](https://github.com/androidx/media/blob/1.9.2/libraries/test_utils_robolectric/src/main/java/androidx/media3/test/utils/robolectric/RobolectricUtil.java#L213) lo suelta al empezar. La prueba llevaba la canción 1 al segundo 14. Después esperaba a que el hueco 2 mostrara el manifiesto y a que el reproductor de reserva estuviera `READY`. La primera de esas esperas soltaba al principal, que seguía sonando con un `FakeClock` que avanza solo. Si la canción 1, de 20 s, se acababa antes de `performTransition`, el principal pasaba solo a la canción 2. Entonces el fundido veía que su siguiente canción ya no era la del reproductor de reserva (`incomingIndexIn` nulo) y lo devolvía al saliente (`handBackToOutgoing`), sin intercambio. Que ocurra depende de cuánto avance el hilo de reproducción frente al de la prueba.
- **Es el defecto que `2b6eb9bdb` corrigió en `CrossfadeEngineRunOutTest`.** El motor se comporta bien: devolver el fundido cuando la cola ya no coincide es lo que debe hacer.
- **Corrección.** La prueba prepara la cola y espera al manifiesto con la canción 1 al principio. El reproductor lee por adelantado la canción 2 en cuanto tiene cargada la 1. Luego prepara el reproductor de reserva. Solo entonces lleva el principal al segundo 14 con `playUntilPosition` y lanza el fundido, sin otra espera de Media3 entre medias. Las otras pruebas de la clase y todas las aserciones quedan igual.
- **Comprobación con un experimento temporal, que no está en el commit.** Con el montaje antiguo, la prueba se detuvo 1,5 s tras la espera del manifiesto. El principal seguía sonando (`playWhenReady=true`, 13.990 ms). En una ejecución llegó al final de la canción 1 sin que el cambio llegara al hilo principal, y el fundido salió bien. En otra, cuando el reproductor de reserva estuvo listo ya iba por la canción 2 (`onMediaItemTransition` automático). Esa ejecución falló con el mensaje de la CI: `expected specific instance: ExoPlayerImpl@… but was: null`. Con el montaje nuevo y dos pausas de 1,5 s, el fundido empezó las dos veces con el principal retenido en 13.990 ms y pasó.

### Verificación local

En Windows, con el toolchain de `%LOCALAPPDATA%\Aincrad\toolchains` (sección del 13 de diciembre sobre `feat/foundation`, más abajo) y un módulo cada vez, sobre el commit de la corrección:

```bash
bash gradlew :data:cloud:testDebugUnitTest --tests 'com.stash.data.cloud.upload.CloudUploadsTest' --rerun --no-daemon --max-workers=2 --no-parallel --console=plain -Pkotlin.compiler.execution.strategy=in-process '-Dorg.gradle.jvmargs=-Xmx2304m -Dfile.encoding=UTF-8'
bash gradlew :core:media:testDebugUnitTest --tests 'com.stash.core.media.streaming.ResolvedManifestCrossfadeTest' --rerun --no-daemon --max-workers=2 --no-parallel --console=plain -Pkotlin.compiler.execution.strategy=in-process '-Dorg.gradle.jvmargs=-Xmx2304m -Dfile.encoding=UTF-8'
```

| Clase | Ejecuciones | Resultado de cada una | La prueba corregida |
|---|---|---|---|
| `CloudUploadsTest` | 5 | 44 pruebas, 0 fallos, 0 errores, 0 omitidas | Pasó las 5, en unos 7 s |
| `ResolvedManifestCrossfadeTest` | 5 | 4 pruebas, 0 fallos, 0 errores, 0 omitidas | Pasó las 5, en 0,8-1,3 s |

- La primera compilación de cada módulo tardó unos 15 min. Con `--rerun`, cada repetición tardó entre 1,5 y 7 min.
- **Sin comprobar.** No se ejecutó la suite completa en Windows, solo estas dos clases. Cinco ejecuciones sin fallos no demuestran que no falle nunca. Lo que lo respalda es que los experimentos reprodujeron cada fallo y que el orden nuevo elimina el hueco.

### Pendiente

1. Ver la CI del PR y, si pasa, fusionar con «Create a merge commit» cuando lo autorice el propietario.
2. `CrossfadeEngineTuningTest` y `ResolveFirstMediaSourcePlayerTest` también esperan después de `playUntilPosition`. No han fallado, y sus aserciones admiten que el reproductor avance un poco, pero tienen la misma premisa: creen que el reproductor queda quieto.

## 13 de diciembre de 2026 · `feat/foundation-stash-services` (Claude Code)

### Punto de partida

- Con autorización del propietario, el [PR #6](https://github.com/Luxew/Aincrad-music/pull/6) (progreso en `AGENTS.md`) se fusionó en `feat/foundation` con «Create a merge commit»: `b31d97f`, padres `d0c0665` y `58b8823`, árbol idéntico a `58b8823`.
- Esta rama sale de `b31d97f`, en el worktree `../Aincrad-music-isolation`. Continúa el paso 4 del roadmap: servicios de Stash que la app aún alcanzaba sin que el usuario los pidiera.

### Inventario

| Servicio | Cuándo se conectaba | Estado en esta rama |
|---|---|---|
| *Tip jar* de Stash (`stash-tipjar.rawnaldclark.workers.dev`) | `HomeViewModel` pedía la lista de donantes en cada arranque en frío y al volver a Home si tenía más de 15 minutos | Apagado: `SUPPORTERS_JSON_URL` vacío. `TipJarRepository.refresh()` no pide nada y `SupporterRepository` responde `NotConfigured` |
| Verificación de App Links de `stashfm.app` y `stash-share.rawnaldclark.workers.dev` | Al instalar, Android pedía su `assetlinks.json` por `android:autoVerify`. Ese archivo nombra `com.stash.app`, así que la verificación solo podía fallar | Sin `autoVerify` en ningún filtro, incluido el alias `/link` del PR #4 |
| Enlaces de mixes, canciones, Listen Together y estaciones | Un enlace de Stash abría Aincrad Music | Filtro movido de `MainActivity` al alias `.ShareLinksAlias`, apagado en release y debug (`stashShareLinksEnabled`). Esos enlaces se abren en el navegador |
| Permiso `CAMERA` | Solo lo pedía el escáner QR del enlace web, que el PR #4 apagó | Retirado del manifiesto fusionado con `tools:node="remove"`, junto con `android.hardware.camera.any` |
| «Made for you» (`playlists.stashfm.app`) | Al abrir la pantalla, `allowance()` envía el id de instalación | Sin cambios: solo al navegar a ella. Ver pendientes |
| API de compartir (`stashfm.app`) | Al compartir una mix o canción, Listen Together, Sessions y Community | Sin cambios: solo por acción del usuario. Ver pendientes |

### Cambios

- `app/build.gradle.kts`: `SUPPORTERS_JSON_URL` vacío y `manifestPlaceholders["stashShareLinksEnabled"] = "false"` en release y debug. Los tipos `benchmark` y `nonMinifiedBenchmark` lo heredan de release con `initWith`.
- `app/src/main/AndroidManifest.xml`: el permiso de cámara se retira, el filtro de enlaces de Stash pasa a `.ShareLinksAlias` y ningún filtro lleva `android:autoVerify`.
- `app/src/test/kotlin/com/stash/app/StashServicesOffTest.kt`, prueba nueva. Comprueba que `BuildConfig.SUPPORTERS_JSON_URL` y `TipJarModule` den una URL vacía. Lee el manifiesto como XML: ningún filtro con `autoVerify`, cada `<data>` con un host de Stash dentro de un `activity-alias` cuyo `android:enabled` sale de un placeholder que vale `false` en release y debug, y `CAMERA` con `tools:node="remove"`.

### Verificación real

[PR #7](https://github.com/Luxew/Aincrad-music/pull/7), ejecución 20 de Foundation Android sobre `ed4dbf1` (fusión de prueba `b8a594e`):

| Intento | unit | debug | native |
|---|---|---|---|
| 1 | Falló a los 21 s, al configurar `build-logic`: no pudo descargar `kotlin-stdlib` y `kotlin-gradle-plugin` 2.0.21 del portal de plugins de Gradle. Antes de compilar nada. Cachés vacías: es un PR nuevo y `app/build.gradle.kts` cambió la clave (`1de0f9c2…`) | Pasó en unos 12 min. Compiló el APK debug con el manifiesto nuevo y guardó `gradle-Linux-debug-1de0f9c2…` | Pasó, 59 s |
| 2 (solo unit) | Pasó: `BUILD SUCCESSFUL in 14m`, 12.241 pruebas, 0 fallos, 0 errores, 11 omitidas. Son 5 más que en la ejecución 16, las de `StashServicesOffTest`. Restauró la caché de debug (716 MB) por la clave de respaldo, no recibió `429` y guardó `robolectric-Linux-bfc8dbf0…` y `gradle-Linux-unit-1de0f9c2…` | — | — |

- El fallo del intento 1 es de red, como los `429` de `kotlin-stdlib` 2.0.21 en las ejecuciones 12 y 13, y no tiene relación con este cambio.
- No se compiló en Windows ni se instaló en un dispositivo: no se ha visto que un enlace de `stashfm.app` se abra en el navegador ni medido que la instalación no pida `assetlinks.json`.
- Revisado en el código: con la URL vacía, `TipJarRepository.refresh()` vuelve antes de crear la petición y `SupporterRepository.post` devuelve `NotConfigured`. Ningún código lanza un `Intent` dirigido a la propia app con un enlace de Stash. `QrScanner` ya trata el permiso denegado, y ninguna pantalla lleva a él.

### Pendiente

1. «Made for you» y la API de compartir siguen apuntando a servicios de Stash. Hacen falta interruptores de compilación como los del PR #4 y ocultar sus entradas en la interfaz: Home, Biblioteca, la hoja de compartir, Listen Together, Sessions y Community.
2. Home aún muestra la píldora de donantes de Stash con su lista incluida en el APK y el enlace a su Ko-fi.
3. Firma propia: la build ya lee la clave de release de `keystore.properties` o de las variables `STASH_KEYSTORE_*`, fuera de Git. Falta que el propietario cree su keystore. Sin ella, el código no asigna firma a la release, así que `assembleRelease` saldría sin firmar. El comentario de cabecera de `app/build.gradle.kts` dice que usa la clave de depuración, pero eso no se ha comprobado con una build.

## 13 de diciembre de 2026 · `feat/foundation-ci-cache` (Claude Code)

### Punto de partida

- Con autorización del propietario, el [PR #4](https://github.com/Luxew/Aincrad-music/pull/4) se marcó como listo y se fusionó en `feat/foundation` con «Create a merge commit»: `41f689a`, padres `fc1d080` y `24948eb`, árbol idéntico a `24948eb`. El código era el de `c36af20`, que pasó la CI en la ejecución 11. Después solo cambió `docs/HANDOFF.md`.
- Esta rama sale de `41f689a`, en el mismo worktree `../Aincrad-music-isolation`.
- El propietario pidió la caché de CI. Motivo: Maven Central respondió `429 Too Many Requests` en la ejecución 8 al resolver dependencias de Gradle, y en la 9 hizo fallar 2.842 pruebas de Robolectric al descargar sus JAR de Android.

### Cambios

En `.github/workflows/foundation.yml`, dos pasos de `actions/cache` v6.1.0, fijado por SHA como las demás acciones, antes de cualquier llamada a Gradle:

| Caché | Rutas | Clave | Trabajos |
|---|---|---|---|
| Descargas de Gradle | `~/.gradle/caches/modules-2`, `~/.gradle/wrapper/dists` | `gradle-<SO>-<trabajo>-` más el hash de `**/*.gradle.kts`, `gradle/libs.versions.toml`, `gradle-wrapper.properties` y `build-logic/**/*.kt` | `unit` y `debug`, cada uno con su clave; sin la suya, restaura la del otro |
| JAR de Robolectric | `~/.m2/repository/org/robolectric` | `robolectric-<SO>-` más el hash de `gradle/libs.versions.toml` | `unit` |

- **Qué se guarda.** Solo lo descargado, no las transformaciones ni la caché de compilación. El objetivo es pedir menos a Maven Central, no compilar más rápido.
- **Cuándo se guarda.** `actions/cache` guarda solo si todo el trabajo pasa y la clave exacta no existía. Así un intento cortado por un `429` no deja una caché a medias que bloquee la buena.
- **Si cambian los ficheros de compilación**, la clave cambia, se restaura la caché anterior por prefijo y, si el trabajo pasa, se guarda la nueva.
- **Alcance.** La caché de una ejecución de PR solo la ven ese PR y sus reintentos. El primer intento de un PR nuevo sigue descargándolo todo. Para compartirla entre PR haría falta una ejecución sobre `feat/foundation` o `main`, y el disparador `push` se quitó en `7571594` para no duplicar trabajos. No se ha vuelto a añadir.
- **Fuera de alcance:** las descargas de `sdkmanager` (NDK, plataformas), Rust y `cargo-ndk`, que no vienen de Maven Central.

### Verificación real

PR: [#5](https://github.com/Luxew/Aincrad-music/pull/5), borrador, `feat/foundation-ci-cache` → `feat/foundation`.

| Ejecución | Commit | `unit` | `debug` |
|---|---|---|---|
| [16](https://github.com/Luxew/Aincrad-music/actions/runs/49183989746), PR #5 | `6460216` | **Pasó** a la primera: 12.236 pruebas, 0 fallos, 0 errores, 11 omitidas. Restauró `gradle-Linux-unit` (1.105 MB) y `robolectric-Linux` (669 MB) con la clave exacta, sin volver a guardarlas. Ningún `429` | **Pasó**: compilación en 11m23s. Restauró su caché con la clave exacta y no volvió a guardarla |
| [15](https://github.com/Luxew/Aincrad-music/actions/runs/49179466274), PR #5, intento 2 (solo `unit`) | `14009d4` | **Pasó**: 12.236 pruebas, 0 fallos, 0 errores, 11 omitidas. Partió de la caché de `debug` y guardó `gradle-Linux-unit-a5caadcb…` y `robolectric-Linux-bfc8dbf0…` | No se relanzó |
| [15](https://github.com/Luxew/Aincrad-music/actions/runs/49179466274), PR #5, intento 1 | `14009d4` | **Falló** en 7m13s: partió de la caché de `debug` (716 MB), pero las dependencias de prueba (`junit`, `mockk`, `kotlinx-coroutines-test`, `robolectric`) dieron `429` | Pasó en 16m20s. Restauró su caché con la clave exacta y no volvió a guardarla |
| [14](https://github.com/Luxew/Aincrad-music/actions/runs/49177413636), PR #5 | `a587f2e` | **Falló**: sin caché (primer intento, lo esperado) y `429` al resolver con Gradle `org.robolectric:nativeruntime-dist-compat:1.0.18` para `:core:media`. Las 10.298 pruebas que corrieron pasaron | Pasó en 16m19s. Sin caché al empezar; guardó `gradle-Linux-debug-a5caadcb…` al terminar |
| [13](https://github.com/Luxew/Aincrad-music/actions/runs/49176767125), PR #1 | `41f689a` | **Falló**: 12.236 pruebas, 1 fallo en `CloudUploadsTest` | **Falló** a los 30 s: `429` en `kotlin-stdlib:2.0.21` para `build-logic` |
| [12](https://github.com/Luxew/Aincrad-music/actions/runs/49176642778), PR #4 ya fusionado | `24948eb` | **Falló**: 12.236 pruebas, 1 fallo en `ResolvedManifestCrossfadeTest` | **Falló**: `429` en `kotlin-stdlib:2.0.21` y otros POM de Kotlin |

- **Guardado y restauración comprobados.** Un trabajo que falla no guarda nada (ejecución 14, `unit`). Uno que pasa guarda su caché (14, `debug`; 15 intento 2, `unit`). Con la clave exacta se restaura sin volver a guardar (15, `debug`; 16, los dos). Sin caché propia, `unit` parte de la de `debug` (15). Con las tres cachés, la ejecución 16 pasó a la primera.
- **Tamaño.** Página de cachés del repositorio, todas en `refs/pull/5/merge`: `gradle-Linux-unit` 1,1 GB, `robolectric-Linux` 670 MB y `gradle-Linux-debug` 720 MB, unos 2,5 GB por PR. El límite del repositorio es 10 GB. Con más de tres PR activos a la vez, GitHub borrará las menos usadas, y también las que lleven 7 días sin usarse.
- **Ajuste tras la ejecución 14.** `unit` no podía partir de la caché que guardó `debug`, porque cada trabajo solo buscaba su propio prefijo. Ahora, si no hay caché del mismo trabajo, se restaura la del otro (`gradle-Linux-`). Las dependencias que comparten ya no se piden a Maven Central.
- **Fusión.** Con autorización del propietario, el PR #5 se marcó como listo y se fusionó en `feat/foundation` con «Create a merge commit»: `d0c0665`, padres `41f689a` y `265c4fa`, árbol idéntico a `265c4fa`. El código era el de `6460216`, verificado en la ejecución 16. La 17, solo de documentación, seguía en curso. El progreso resumido pasa a `AGENTS.md` (rama `chore/foundation-progress`).
- **Lo que no resuelve.** En el primer intento de un PR nuevo todo sale de Maven Central. Mientras ningún `unit` haya pasado en el PR, las dependencias de prueba y los JAR de Robolectric también. En las ejecuciones 12 a 15, Maven Central respondió `429` en casi todos los trabajos sin caché.
- **Dos pruebas heredadas de Stash fallan a veces, sin relación con estos cambios.** El código de `24948eb` y `41f689a` es el mismo que pasó en la ejecución 11 (`c36af20`), con 0 fallos.
  - `com.stash.data.cloud.upload.CloudUploadsTest` › «removing another account never starts a surprise upload of what was saved to it». Esperaba 1 arranque de subida y hubo 2 (línea 250). La prueba espera con tiempo real (`realTime { delay(WATCHER_PASS_MS) }`) a un vigilante que corre aparte. Probablemente un arranque tardío cae después de contar.
  - `com.stash.core.media.streaming.ResolvedManifestCrossfadeTest` › «the fade into it starts, and the next song plays on from where the fade had it» (línea 156). No se ha analizado.

### Pendiente

1. Decidir si se calienta la caché para los PR nuevos, con una ejecución sobre `feat/foundation` o `main`. Es lo que más ayudaría con los `429`, porque hoy cada PR nuevo empieza sin nada.
2. Estabilizar `CloudUploadsTest` y `ResolvedManifestCrossfadeTest`, o al menos entender por qué fallan a veces en la CI.

## 13 de diciembre de 2026 · `feat/foundation-accounts-off` (Claude Code)

### Punto de partida

- Con autorización del propietario, el [PR #3](https://github.com/Luxew/Aincrad-music/pull/3) se marcó como listo y se fusionó en `feat/foundation` con «Create a merge commit»: `fc1d080`, padres `0979c18` y `fb64fa4`, árbol idéntico a `fb64fa4`. El código era el de `3f06329`, que pasó la CI. Al fusionar seguía en curso la ejecución 9 (`fb64fa4`, solo documentación) y la fusión lanzó la 10 del PR #1 sobre `fc1d080`. Las dos seguían en curso al escribir esto.
- Esta rama sale de `fc1d080`, en el mismo worktree `../Aincrad-music-isolation`.
- El propietario pidió apagar las cuentas de Stash y el enlace web, que seguían en `true`.

### Qué controlan los interruptores

Revisado en el código, no en un dispositivo:

| Interruptor | Qué apaga |
|---|---|
| `WEB_LINK_ENABLED` | Llega a `WebLinkConfig.enabled`. Con `false` no hacen nada `WebLinkInbox`, `WebRemote`, `HandoffOffers`, `HandoffPublisher`, `LibraryChangeSignal` ni la exportación a la web. `StashNavHost` no ofrece «Your Stash» desde Ajustes ni desde la búsqueda, y `MainActivity` ignora los enlaces de emparejamiento |
| `ACCOUNTS_ENABLED` | Llega a `WebLinkConfig.accounts`, que solo es cierto si los dos están encendidos. Con `false`, `AccountPageViewModel` no carga ni llama a nada y no hay ruta hacia el flujo de cuenta |
| `manifestPlaceholders["webLinkEnabled"]` | Desactiva `.WebLinkAlias`, así que `https://stashfm.app/link` ya no abre la app |

El espejo web (`MirrorSyncWorker`) solo se programa con un navegador vinculado, y sin el enlace no se puede vincular ninguno. `LikeMirrorWorker` envía los «me gusta» a Spotify y YouTube Music si el usuario los conecta, no a las cuentas de Stash, así que no cambia.

### Cambios

- `app/build.gradle.kts`: `WEB_LINK_ENABLED`, `ACCOUNTS_ENABLED` y `webLinkEnabled` pasan a `false` en release y debug. `SYNC_BASE_URL` se queda como está: sin el interruptor no se usa.
- Comentarios del manifiesto y de `WebLinkConfigModule` al día.
- `StashAccountsOffTest` (JUnit, tres pruebas) comprueba los valores compilados de debug, que `WebLinkConfigModule` entrega los dos apagados y, leyendo `build.gradle.kts`, que release y debug los ponen en `false`.

### Verificación real

PR: [#4](https://github.com/Luxew/Aincrad-music/pull/4), borrador, `feat/foundation-accounts-off` → `feat/foundation`, commits `f2f355e0b` y `c36af2011`.

| Ejecución | Commit | `unit` | `debug` | `native` |
|---|---|---|---|---|
| [11](https://github.com/Luxew/Aincrad-music/actions/runs/49174768722), PR #4 | `c36af20` | Pasó en 14m35s: 12.236 pruebas, 0 fallos, 0 errores, 11 omitidas | Pasó en 13m5s | Pasó (1m12s) |
| [10](https://github.com/Luxew/Aincrad-music/actions/runs/49174118286), PR #1 | `fc1d080` | Pasó en 15m34s: 12.233 pruebas, 0 fallos, 11 omitidas, y la repetición del crossfade | Pasó en 12m27s | Pasó (1m4s) |
| [9](https://github.com/Luxew/Aincrad-music/actions/runs/49173841235), PR #3 ya fusionado | `fb64fa4` | **Falló** en 13m14s: 12.233 pruebas, 2.842 fallos | Pasó en 16m34s | Pasó (1m9s) |

- **Las 3 pruebas nuevas cuentan.** 12.236 son las 12.233 de `fc1d080` más las tres de `StashAccountsOffTest`. Se deduce del recuento.
- **La ejecución 9 falló por la red, no por el código.** Su árbol es el mismo que el de `fc1d080`, que pasó en la 10. Los 2.842 fallos son pruebas de Robolectric en `core:common`, `core:auth`, `core:data` y varios `feature:*`, todas con `AssertionError at MavenArtifactFetcher.java:129`. Es el punto donde Robolectric descarga de Maven Central el JAR de Android que necesita. El registro no da el código HTTP. Lo más probable es el mismo límite de peticiones que dio los `429` de la ejecución 8. No se relanzó: el PR #3 ya estaba fusionado.
- **Sin comprobar.** No se compiló en Windows ni se probó en un dispositivo, así que no se ha visto que Ajustes ya no muestre «Your Stash» ni la cuenta.

### Pendiente

1. El permiso `CAMERA` del manifiesto solo lo usa el escáner QR del enlace web. Ya no se pide, porque el escáner no es accesible. Si el enlace sigue apagado al distribuir, conviene quitarlo.
2. Otros servicios de Stash siguen configurados y no se han revisado aquí: `PLAYLISTS_BASE_URL` (`playlists.stashfm.app`), el servicio de compartir y las App Links de `stashfm.app` para mixes y canciones.
3. La caché de CI propuesta en `feat/foundation-isolation` debería cubrir también `~/.m2/repository/org/robolectric`, que es donde Robolectric guarda los JAR de Android. Sin ella, cada ejecución de `unit` los descarga de Maven Central.

## 13 de diciembre de 2026 · `feat/foundation-isolation` (Claude Code)

### Punto de partida

- Con autorización del propietario, el [PR #2](https://github.com/Luxew/Aincrad-music/pull/2) se fusionó en `feat/foundation` con «Create a merge commit» (`0979c18`, padres `bbdd00751` y `f22309d14`). El árbol fusionado es idéntico al de `f22309d14`. Cuando se fusionó, la ejecución de CI de ese último commit seguía en curso. Solo cambiaba `docs/HANDOFF.md` respecto a `43707710c`, que había pasado. La fusión lanzó la CI del PR #1 sobre `0979c18`, y la de `f22309d14` terminó después: las dos pasaron (tabla de abajo).
- Esta rama sale de `0979c18` en el worktree `../Aincrad-music-isolation`. Ahí `core.autocrlf=true` deja los archivos con CRLF, así que los commits usan la normalización por defecto y no `core.autocrlf=false`.

### Inventario del arranque

Se revisó `StashApplication.onCreate` y lo que cada tarea contacta con la configuración por defecto de la build, sin cuentas ni `local.properties`.

| Tarea | Destino | Estado en esta rama |
|---|---|---|
| Tokens PO (`innerTubeClient.warmPoTokens`) | YouTube, BotGuard en un WebView | Apagada |
| `HEAD https://music.youtube.com/` | `music.youtube.com` | Apagada |
| Precarga de yt-dlp (`ytDlpManager.prewarm`) | GitHub (binario nocturno) y YouTube | Apagada |
| `YtDlpUpdateWorker`, diario | GitHub | Apagada y cancelada si existía |
| `ArtistImageBackfillWorker` | `music.youtube.com` | Apagada al arrancar. Una sincronización del usuario la vuelve a programar |
| `SharedMixFollowWorker` | Servicio de compartir de Stash | Apagada |
| `TagEnrichment`, `TrackInfoEnrichment`, `ArtBackfill`, `ArtistGenre` | Last.fm | No consultan Last.fm: `LASTFM_API_KEY` está vacío y comprueban `credentials.isConfigured`. `ArtBackfill` solo construye la URL de la miniatura de YouTube, sin pedirla |
| `StashMixRefreshWorker` y `StashDiscoveryWorker` | Last.fm y búsqueda de YouTube | El descubrimiento revisado en `StashMixRefreshWorker` exige `lastFmConfigured`. No se verificó si otra fuente puede llenar la cola que vacía `StashDiscoveryWorker` |
| Configuración lossless, índice de add-ons, pase de Tidal, cuota | Relay de Stash | Inactivos: `LOSSLESS_CONFIG_URL` vacío |
| Avisos de primer plano del enlace web | `sync.stashfm.app` | Inactivos sin un navegador vinculado. `WEB_LINK_ENABLED` y `ACCOUNTS_ENABLED` siguen en `true` |
| Comprobación de actualizaciones | GitHub de Stash | Ya apagada en `feat/foundation-identity` |

### Cambios

- [`AutomaticNetwork`](../app/src/main/kotlin/com/stash/app/startup/AutomaticNetwork.kt) enumera las seis tareas con su destino. `allowed` queda vacío y el arranque registra en el log cuáles omite. Volver a activar una es un cambio de código revisable.
- `StashApplication` consulta `AutomaticNetwork.allows(...)` antes de cada una. `YtDlpUpdateWorker.cancelPeriodicUpdate` borra el trabajo diario que hubiera dejado una build anterior. Una descarga sigue actualizando yt-dlp por su cuenta (`ensureFreshened`).
- `AutomaticNetworkTest` (JUnit, cuatro pruebas) comprueba que ninguna tarea está permitida, que cada una nombra su destino y, leyendo `StashApplication.kt`, que cada llamada aparece una sola vez con su interruptor como máximo cuatro líneas antes y que el arranque cancela la actualización diaria.

### Verificación real

PR: [#3](https://github.com/Luxew/Aincrad-music/pull/3), borrador, `feat/foundation-isolation` → `feat/foundation`, commits `1a13a88e9` y `3f06329b4`.

| Ejecución | Commit | `unit` | `debug` | `native` |
|---|---|---|---|---|
| [8](https://github.com/Luxew/Aincrad-music/actions/runs/49169973037), PR #3, intento 3 | `3f06329` | Pasó en 14m13s: 12.233 pruebas, 0 fallos, 0 errores, 11 omitidas | Pasó en 12m22s (intento 2) con el aviso ARM64 conocido | Pasó (1m9s) |
| [7](https://github.com/Luxew/Aincrad-music/actions/runs/49168967963), PR #1 | `0979c18` | Pasó en 19m15s: 12.229 pruebas, 0 fallos, 11 omitidas, y la repetición del crossfade | Pasó en 13m1s | Pasó (1m9s) |
| [6](https://github.com/Luxew/Aincrad-music/actions/runs/49168723070), PR #2 ya fusionado | `f22309d` | Pasó en 21m53s | Pasó en 12m7s | Pasó (1m16s) |

- **Las 4 pruebas nuevas cuentan.** 12.233 son las 12.229 de `0979c18` más las cuatro de `AutomaticNetworkTest`. Se deduce del recuento: el registro de Gradle no lista nombres de prueba.
- **Fallo de infraestructura en la ejecución 8.** En los intentos 1 y 2, `unit` falló a los 31 s sin compilar: Maven Central respondió `429 Too Many Requests` al resolver `kotlin-stdlib:2.0.21` para `build-logic`. El workflow no guarda en caché las dependencias de Gradle, así que cada trabajo descarga todo y depende de la IP del runner. En el intento 1 se canceló `debug` a mitad para relanzar los dos juntos. El intento 3 pasó sin cambios de código.
- **Sin comprobar.** No se compiló en Windows: había 884 MB libres. No se instaló en un dispositivo, así que no se ha visto el log `automatic connections off` ni se ha medido el tráfico real del arranque.
- **Efecto esperado y no medido.** La primera reproducción por YouTube tardará más sin los tokens precalentados (Stash midió 13,8 s cayendo a yt-dlp) y la primera búsqueda pagará su propio TLS.

### Pendiente

1. Decidir con el propietario si `WEB_LINK_ENABLED` y `ACCOUNTS_ENABLED` pasan a `false` para Aincrad. Hoy solo esperan a una vinculación del usuario.
2. Revisar las fuentes heredadas que `AGENTS.md` no admite: tokens PO y BotGuard, extracción con yt-dlp y el grupo de tokens de `qbdlx` documentado en `docs/superpowers/plans/2026-06-29-qbdlx-qobuz-source.md`, que equivale a credenciales compartidas. Esta rama solo evita que arranquen solas.
3. Valorar una caché de dependencias de Gradle en `.github/workflows/foundation.yml` (por ejemplo `cache: gradle` en `setup-java`) para reducir los `429` de Maven Central. Afecta a la CI de todos los PR de Foundation.
4. Comprobar en un dispositivo, con un proxy o los registros de red, que un arranque en frío no abre ninguna de las seis conexiones.

## 13 de diciembre de 2026 · `feat/foundation-identity` (Claude Code)

### Punto de partida verificado

- Se leyeron `AGENTS.md`, `README.md`, este registro, `docs/DESIGN.md`, `docs/ROADMAP.md`, `docs/FOUNDATION.md` y `prototype/index.html`. `feat/foundation` estaba limpia en `bbdd00751`, igual que `origin/feat/foundation`. La importación de Stash ya estaba hecha (`450d6574a`) y no se repitió.
- [Ejecución 4 de Actions](https://github.com/Luxew/Aincrad-music/actions/runs/49143686708) sobre `bbdd00751`: `unit` correcto en 21 min 27 s, incluidas las tres repeticiones de `CrossfadeEngineRunOutTest`; `debug` correcto con el aviso ARM64 conocido; `native` correcto en 52 s. Los recuentos de JUnit de esa ejecución solo se ven con sesión iniciada en GitHub y no se copiaron.

### Cambios (paso 4 del roadmap, identidad controlada)

| Commit | Contenido |
|---|---|
| `e25b2afab` | `applicationId` `com.luxew.aincradmusic` (`.debug` en depuración). Nombre «Aincrad Music» en `values` y en los 15 idiomas. El atajo «Reanudar reproducción», el perfil base y las notas `adb` apuntan al nuevo paquete. El espacio de nombres `com.stash.app` no cambia. Nueva `AincradIdentityTest`. |
| `a344f11c0` | `UpdateCheckWorker.RELEASE_CHANNEL_ENABLED = false`. El comprobador leía las releases de `rawnaldclark/Stash`, que con el nuevo paquete son otra app. Ninguna ruta encola la comprobación y se cancela la periódica heredada. Ajustes oculta «Buscar actualizaciones» y su entrada de búsqueda. Nuevas `UpdateCheckChannelTest` y `CheckUpdatesSearchTest`. `doWork` y sus pruebas no cambian. |
| `0288795a6` | El flujo de Foundation también se ejecuta en PR apilados sobre `feat/foundation`. Antes solo lo hacía en PR hacia `main`. |

### Verificación real

- **Comprobado.** Los 20 XML modificados se analizan sin errores con `[xml]` en PowerShell. `git diff bbdd00751 HEAD` abarca 39 archivos.
- **PR y CI.** La rama se publicó en `43707710c` y el propietario abrió el [PR #2](https://github.com/Luxew/Aincrad-music/pull/2) contra `feat/foundation`. Quedó abierto, no en borrador. Esta sesión no pudo crearlo: no hay `gh` instalado y el navegador integrado aún no tenía sesión en GitHub.
- **Comprobado en Actions.** La [ejecución 5](https://github.com/Luxew/Aincrad-music/actions/runs/49165637093) sobre `43707710c` terminó con éxito en 14 min 23 s.

  | Trabajo | Resultado verificado |
  |---|---|
  | [`unit`](https://github.com/Luxew/Aincrad-music/actions/runs/49165637093/job/151244393548) | Éxito en 14 min 18 s, de los que 13 min 39 s fueron `testDebugUnitTest` en todos los módulos. 12.229 casos, 0 fallos, 0 errores y 11 omitidos. La ejecución sobre `618ce3189` registró 12.220. La diferencia coincide con los 9 casos nuevos (3 por clase), aunque el resumen no los identifica por nombre. La repetición de `CrossfadeEngineRunOutTest` no corre en este PR, porque el flujo la reserva para el PR de Foundation. |
  | [`debug`](https://github.com/Luxew/Aincrad-music/actions/runs/49165637093/job/151244393523) | Éxito en 12 min 18 s. Rust en 55 s y APK debug con todas las ABI en 10 min 43 s. Sigue la advertencia conocida: `libffmpeg.so`, `libffprobe.so` y `libpython.so` con alineación de 4 KiB. No distribuir el APK. |
  | `native` | Éxito en 1 min 5 s. |

- **Sin comprobar.** Nada se compiló en Windows. No se instaló el APK en ningún dispositivo, así que el nombre en el lanzador, el atajo y la ausencia de «Buscar actualizaciones» en Ajustes no se han visto en pantalla.
- **Incidente de concurrencia.** La compilación local completa que Codex lanzó a las 12:18 (`:app:assembleDebug testDebugUnitTest --continue`, PID 18364) seguía en marcha a las 14:45 sobre el mismo checkout. Esta sesión editó ese árbol entre las 14:05 y las 14:30 y lanzó en él otra compilación a las 14:27. En esa compilación fallaron `:app:processDebugResources` y `:core:data:bundleLibRuntimeToJarDebug` antes de que Gradle imprimiera la causa. Lo más probable es que fallaran al escribir JAR que la JVM de pruebas de Codex mantenía abiertos, pero no está demostrado. Se detuvo solo la compilación de esta sesión, se guardaron los cambios en commits, el checkout principal volvió a `feat/foundation` y la verificación se trasladó al worktree `../Aincrad-music-identity`.
- **Consecuencia.** El resultado final del `android.log` de Codex no mide limpiamente `feat/foundation`. Las clases de `:core:data` pudieron venir de la compilación de esta sesión. Hasta las 14:45 su registro mostraba fallos en `SignalPathExplainerTest` («a fractional reference keeps its decimal», posiblemente por la configuración regional es-MX de Windows) y en dos casos de `AddonStreamCheckPlayerTest` (`StuckPlayerException`). Hay que repetirlos en una ejecución limpia antes de tratarlos como defectos.
- **Recursos.** El equipo tiene 7,75 GiB de RAM. Con un solo daemon de Gradle de 2,3 GiB, Windows llegó a 44 MB libres y a 3,4 GB en compresión de memoria. No ejecutar dos compilaciones a la vez.

### Bloqueos y siguiente acción

1. Decisión del propietario: fusionar el PR #2 en `feat/foundation` con «Create a merge commit», para que el PR #1 lleve toda la Foundation, o fusionarlo después del #1 cambiando su base a `main`.
2. Repetir en Windows, en una ejecución limpia sin otra compilación en marcha, los fallos que mostró el registro de Codex (`SignalPathExplainerTest` y `AddonStreamCheckPlayerTest`). En Actions esos casos pasan.
3. APK completo en Windows: siguen faltando Rust 1.100.0, cargo-ndk 4.1.2 y libclang (ver `core/mornye/rust/README.md`).
4. Aislar el resto de conexiones automáticas que `StashApplication` programa al arrancar. Son `YtDlpUpdateWorker` (descarga binarios de yt-dlp), el calentamiento de `music.youtube.com`, la sincronización diaria, `StashMixRefreshWorker`, `TagEnrichmentWorker` y `StashDiscoveryWorker` (Last.fm), `SharedMixFollowWorker` (`stashfm.app`), el *tip jar* (`workers.dev`) y los App Links de `stashfm.app`. Después vienen la firma de distribución propia y los textos de la interfaz que todavía dicen Stash.

## 13 de diciembre de 2026 · `feat/foundation`

### Integración

- Se leyeron `AGENTS.md`, `README.md`, este documento, `docs/DESIGN.md`, `docs/ROADMAP.md` y `prototype/index.html`. `git status` mostró el árbol limpio y `git log -5 --oneline` situó `main` en `917d5fd`, igual a `origin/main`.
- Se importó solo Stash. `git merge-base` no encontró un antecesor común. El merge `450d6574a` conserva los dos historiales. Se comprobó la igualdad del archivo de licencia, del README original de Stash y de las fuentes Android mediante comparación de blobs y `git diff`. `git fsck --connectivity-only --no-dangling` terminó con código 0.
- El commit `1c7035dc6` añadió la [validación de GitHub Actions](../.github/workflows/foundation.yml), actualizó la portada y corrigió la estrategia de integración en el roadmap. El [informe de Foundation](FOUNDATION.md) detalla archivos, diferencias de firma, dependencias, licencias y servicios externos. No se escribió en ninguno de los nueve forks ni se activaron cuentas musicales.
- Tras errores HTTP 408 en el envío del historial completo se transfirieron los antecesores en tramos. Se verificó que `origin/feat/foundation` contiene el SHA fijado y se retiró la referencia temporal de la transferencia. `main` quedó en `917d5fd`. [PR #1 en borrador](https://github.com/Luxew/Aincrad-music/pull/1).
- La apertura del PR no generó una ejecución visible. En `618ce3189` se añadió el evento de actualización de la rama. GitHub agrupó las dos ejecuciones y canceló el duplicado de push. Las comprobaciones corresponden al [evento del PR](https://github.com/Luxew/Aincrad-music/actions/runs/49139754681). En `7571594fe` se dejó únicamente el disparador del PR y se amplió la inspección ARM64 a todos los binarios del APK.

Comandos clave de la integración ya realizada, para trazabilidad

```powershell
git switch -c feat/foundation main
git fetch --no-tags --no-recurse-submodules https://github.com/Luxew/Stash.git b473b6e6fbfd2b15ca0f85b5172872f5deb6c4a6
git -c core.autocrlf=false merge --allow-unrelated-histories --no-commit --no-ff b473b6e6fbfd2b15ca0f85b5172872f5deb6c4a6
# Tras resolver README.md y separar firma y automatizaciones
git log -1 --format='%H %P' 450d6574a
git diff --exit-code b473b6e6f 450d6574a -- LICENSE app/src core data feature ext build-logic gradle gradlew gradlew.bat
```

### Entorno de Windows

Windows 11 x64, 8 procesadores lógicos, 7,75 GiB de RAM y 254,8 GiB disponibles en C al inicio. No había JDK, SDK, Gradle global, NDK, CMake, Rust, cargo-ndk ni libclang detectados en las rutas habituales. Se instaló Temurin 17.0.21.1+2 tras comprobar el SHA-256 de Adoptium. El wrapper se verificó contra [Gradle 8.12](https://services.gradle.org/distributions/gradle-8.12-wrapper.jar.sha256). `java -version`, `javac -version` y `.\gradlew.bat --version` funcionaron.

Se instalaron los paquetes estables de Google y se cotejaron sus sumas con el catálogo oficial. Se verificaron SDK 35 revisión 2, Build Tools 35.0.0, Platform Tools 37.0.3, herramientas de línea de comandos 24.0, NDK 27.0.12077973 con Clang 18.0.1 y CMake 3.22.1. El SDK y las cachés están en el perfil local, fuera de Git. Los registros locales de Gradle se guardan en `%LOCALAPPDATA%\Aincrad\logs`. Para repetir la comprobación en este equipo, abrir PowerShell en el repositorio y establecer las variables de la sesión

```powershell
$root = Join-Path $env:LOCALAPPDATA 'Aincrad\toolchains'
$env:JAVA_HOME = "$root\jdk-17.0.21.1+2"
$env:ANDROID_HOME = "$root\sdk"
$env:GRADLE_USER_HOME = "$root\gradle"
$env:ANDROID_USER_HOME = "$root\android-user"
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:Path"
.\gradlew.bat :app:dependencies --configuration debugRuntimeClasspath --no-daemon --max-workers=2 --console=plain
.\gradlew.bat :app:assembleDebug testDebugUnitTest --continue --no-daemon --max-workers=2 --no-parallel --console=plain '-Pkotlin.compiler.execution.strategy=in-process' '-Dorg.gradle.jvmargs=-Xmx2304m -Dfile.encoding=UTF-8'
```

### Resultados

| Comprobación en Ubuntu 24.04 sobre `618ce3189` | Resultado verificado |
|---|---|
| [APK debug](https://github.com/Luxew/Aincrad-music/actions/runs/49139754681/job/151161698152) · `bash gradlew :app:assembleDebug --no-daemon` | Éxito en 10 min 26 s. Se generó `app/build/outputs/apk/debug/app-debug.apk` con Mornye. Las dos bibliotecas propias `libstash_tuning.so` y `libstash_mornye_jni.so` del APK pasaron la comprobación ARM64 de 16 KiB. No se publicó ni se conservó el APK del runner. |
| [JUnit](https://github.com/Luxew/Aincrad-music/actions/runs/49139754681/job/151161698203) · `bash gradlew testDebugUnitTest --continue --no-daemon` | Éxito en 18 min 56 s. Los informes XML de 26 módulos registraron 12.220 casos, 12.209 aprobados, 11 omitidos, 0 fallos y 0 errores. El resumen no identifica los casos omitidos. |
| [C++ y Rust](https://github.com/Luxew/Aincrad-music/actions/runs/49139754681/job/151161697940) | `ctest --test-dir build/tuning-host --output-on-failure -V` aprobó 1/1 para tono y latencia a 44,1 y 96 kHz. Desde `core/mornye/rust`, `cargo +1.100.0 test --locked -j 2` aprobó 11/11, sin omisiones. |

- En `7571594fe`, [la segunda compilación](https://github.com/Luxew/Aincrad-music/actions/runs/49141344177/job/151166768989) pasó en 12 min 53 s. La inspección del APK encontró 9 bibliotecas ELF ARM64 con alineación suficiente de 12 examinadas. **Bloqueo de distribución** por `libffmpeg.so`, `libffprobe.so` y `libpython.so` con 4 KiB. El flujo admite explícitamente estas tres excepciones durante Foundation y emite una advertencia. El detalle de los AAR está en [FOUNDATION.md](FOUNDATION.md#compatibilidad-arm64).
- En la [segunda ejecución de JUnit](https://github.com/Luxew/Aincrad-music/actions/runs/49141344177/job/151166768817) falló un caso de `CrossfadeEngineRunOutTest` que antes había pasado con las mismas fuentes. Fueron 12.208 aprobados, 11 omitidos y 1 fallo. El caso comprueba que una orden de reproducción tras el final de la canción saliente no reinicie la entrante. El registro solo identificó el inicio de `runTest`, sin la aserción concreta.
- En la rama local `fix/foundation-crossfade-test`, incorporada a `feat/foundation` en `2b6eb9bdb`, se corrigió el orden de preparación de la [prueba](../core/media/src/test/kotlin/com/stash/core/media/service/CrossfadeEngineRunOutTest.kt). Según [Media3 1.9.2](https://github.com/androidx/media/blob/1.9.2/libraries/test_utils_robolectric/src/main/java/androidx/media3/test/utils/robolectric/TestPlayerRunHelper.java#L1007-L1027), esperar a otro reproductor libera el hilo que se detuvo en la posición elegida. Ahora se prepara primero el entrante y se detiene el saliente en el segundo 14 justo antes del fundido. Es una causa plausible del fallo observado. Se mantuvieron las aserciones y el motor. La CI registra detalles de fallos y repite la clase tres veces, sin sumarlas al total de la suite, con `bash gradlew :core:media:testDebugUnitTest --rerun --tests 'com.stash.core.media.service.CrossfadeEngineRunOutTest' --no-daemon`. Los resultados finales se registran en el [PR #1](https://github.com/Luxew/Aincrad-music/pull/1).
- Windows, código Android de `1c7035dc6`. `:app:dependencies --configuration debugRuntimeClasspath` finalizó con código 0 en 18 min 4 s. En `deps.log` no se encontraron entradas `FAILED`. Se resolvieron Media3 1.9.2, Room 2.7.1, WorkManager 2.10.1, Compose BOM 2026.03.00, Hilt 2.58 y los artefactos de youtubedl-android 0.17.2. Kotlin stdlib se resolvió a 2.3.10 y el plugin de Kotlin sigue en 2.3.0.
- Windows, `android.log`. Falló `:core:mornye:cargoNdk`. Faltan Rust, cargo-ndk y libclang para el APK completo local. No se usó `-Pstash.mornye=skip`. CMake sí produjo `libstash_tuning.so` para arm64-v8a, armeabi-v7a, x86 y x86_64 y las cuatro superaron la inspección de alineación. Se toma Ubuntu como referencia reproducible de compilación. Consultar el PR para el cierre de la ejecución local con `--continue`.
- Las advertencias del build incluyen la proyección incompleta de `LibraryTrackRow.cloud_uri` en [TrackDao.kt](../core/data/src/main/kotlin/com/stash/core/data/db/dao/TrackDao.kt#L786). Revisar si la consulta necesita ese campo. Además, `llvm-strip` no reconoce los archivos comprimidos `libffmpeg.zip.so` y `libpython.zip.so` y AGP los empaqueta sin procesarlos.
- No se detectaron interfaces ADB de Android ni dispositivos virtuales configurados. No se instaló ni abrió la app. Continúan pendientes las pruebas en hardware ARM64, arranque y navegación sin conexión, TalkBack, reducción de movimiento, interrupciones de audio y seguridad de cuentas con servicios autorizados.

### Pruebas auxiliares

- En Windows, Python 3.13.15 ejecutó `python tools/check-elf-alignment.py app/src/main/jniLibs/arm64-v8a/libc++_shared.so data/download/src/main/jniLibs/arm64-v8a/libqjs.so`. Ambas bibliotecas superaron la comprobación ELF de 16 KiB. Se midieron los dos archivos del repositorio, antes del empaquetado.
- Node 24.21.0 aprobó 868 pruebas de Workers con `fetch` bloqueado. Pasaron 529 de share-worker, 143 de sync-worker, 178 de tipjar-worker y 18 de lastfm-proxy. Se repitió tipjar-worker completo para incluir las tres pruebas de CLI que escriben datos ficticios temporales. Estas cifras son independientes de Android.

```powershell
$guard = "data:text/javascript,globalThis.fetch%3Dasync()%3D%3E%7Bprocess.exitCode%3D1%3Bthrow%20new%20Error('offline')%7D"
foreach ($worker in 'share-worker','sync-worker','tipjar-worker','lastfm-proxy') {
    Push-Location "infra/$worker"
    try {
        node --no-warnings --import $guard --test --test-reporter=tap --test-concurrency=2 'test/*.test.js'
        if ($LASTEXITCODE) { throw "Pruebas fallidas en $worker" }
    } finally { Pop-Location }
}
```

### Siguiente acción

Revisar el PR preservando ambos padres. Antes de distribuir, aislar las conexiones automáticas de Stash y revisar qué dependencias de descarga se pueden retirar o sustituir para resolver los tres fallos de alineación. Repetir la validación del APK y comprobar el funcionamiento en ARM64. La identidad nativa de Aincrad, la firma de distribución, NerveGear UI y Link Start quedan para ramas posteriores. No se portó código de los otros ocho proyectos.

---

## Transferencia inicial a Codex · estado previo a la importación

Fecha: 2026-12-13. El propietario ha decidido continuar la implementación en Codex. AGENTS.md es la guía principal.

### Estado de partida
- Los nueve forks de referencia existen en Luxew; revisiones fijadas en docs/ROADMAP.md. Auditoría estática de arquitectura, licencias principales GPL-3.0, dependencias y archivos seleccionados.
- Aincrad-music contiene documentación y prototype/index.html, no una aplicación Android importada. La demo no reproduce audio, no conecta cuentas y usa datos ficticios.
- No hay build ni pruebas Android verificadas.
- docs/DESIGN.md es la referencia visual: dorado/gris, paneles blancos, iconos circulares, tema Black Swordsman y secuencia Link Start de referencia de 22,55 s. Los medios originales aportados en chat no están en GitHub; si se necesitan, solicitar referencias al propietario. No redistribuirlos sin permiso.
- Objetivo: Android primero, paquete com.luxew.aincradmusic; preservar base Stash y no duplicar motores. Mantener sincronización de Spotify y YouTube Music en la medida autorizada por cada servicio.

### Encargo original de Foundation v0.1
1. Leer AGENTS.md, README.md, DESIGN.md y ROADMAP.md; comprobar git status y HEAD, permisos y entorno de compilación.
2. En rama feat/foundation, integrar historial de Stash fijado en b473b6e6fbfd2b15ca0f85b5172872f5deb6c4a6 sin destruir el historial de main; preservar documentación y avisos. Revisar conflictos y workflows antes de ejecutar o publicar. No escribir en los forks.
3. Comprobar JDK 17, SDK 35, NDK 27.0.12077973 y CMake 3.22.1 según configuración original; confirmar necesidades reales en workflows. Ejecutar gradlew :app:assembleDebug y testDebugUnitTest (gradlew.bat en Windows). Registrar salida, errores y dependencias faltantes.
4. Entregar rama/PR revisable con resultados reales y lista de bloqueos. No iniciar portado de otros proyectos hasta validar la base.
5. Después, identidad de paquete/firma, NerveGear UI y Link Start nativos según roadmap. Mantener recursos originales de terceros fuera de distribución hasta revisar derechos.

### Comunicación
Actualizar este documento al concluir cada fase con fecha, rama, commit, pruebas y siguiente tarea. No afirmar que un agente externo trabaja simultáneamente. No publicar releases ni fusionar cambios destructivos sin autorización.
