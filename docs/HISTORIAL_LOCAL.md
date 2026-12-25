# Historial local: qué cuenta en cada cifra

Lo que muestran Tu escucha, el recap y las mezclas sale de lo que ha sonado en Aincrad, guardado en el teléfono. No se lee nada de Last.fm. Este documento cumple el punto de [SMART_MIX.md](SMART_MIX.md) que pide dejar escrito qué evento cuenta para cada métrica y qué dispara el scrobble. Si cambia una regla, se cambia aquí en el mismo PR.

## Los eventos

Los escribe `ListeningRecorder` mientras suena la música. Cada uno se guarda una sola vez, con su id.

| Evento | Tabla | Cuándo se escribe |
|---|---|---|
| Escucha | `listening_events` | Ha sonado la mitad de la canción, con un mínimo de 30 segundos y un máximo de 4 minutos. |
| Salto | `track_skip_events` | Se pasa a otra canción antes de llegar a ese punto, y no en los últimos 15 segundos. |

Detalles de la escucha:

- Solo cuenta el tiempo que suena: en pausa o cargando, la cuenta se para. Se mide en tiempo de canción, así que a 2x la mitad sigue siendo la mitad.
- Si no se sabe la duración, bastan 30 segundos. Una canción de menos de 30 segundos no llega al mínimo al oírla una vez entera, y tampoco es un salto.
- Con «repetir una», cada vuelta es una escucha.
- Guarda el día y la hora del lugar donde se oyó. Un viaje no cambia los días pasados. La que cruza la medianoche es del día en que empezó.
- Después sigue sumando el tiempo que suena de verdad (`listened_ms`), hasta que acaba o se cambia de canción.

El historial importado de Spotify se guarda aparte, en Tu registro (`record_plays`), y no entra en estas cifras.

No dejan ningún evento: el historial en pausa (Ajustes › Biblioteca y almacenamiento), los archivos de «Todas las canciones» y la música de fondo del recap.

## Las cifras

Todas se calculan al momento con `ListeningHistoryDao`; no hay totales guardados que se puedan descuadrar.

| Cifra | Cómo se calcula |
|---|---|
| Reproducciones | Número de escuchas del periodo. |
| Tiempo escuchado | Suma del tiempo real de cada escucha. Si falta, cuenta la duración de la canción y la pantalla dice «cerca de» («about» en inglés). |
| Top de canciones, artistas y álbumes | Por número de escuchas. En un empate gana lo que sonó más tarde. |
| Géneros | Tiempo escuchado de cada artista, repartido entre sus géneros conocidos. Solo se muestra si se conoce el género de una parte suficiente. |
| Días y racha | Días con al menos una escucha, y cuántos van seguidos. |
| Horas | Hora local en que empezó cada escucha. |
| Tu favorita | La canción con «me gusta» que más ha sonado en el periodo, desde 2 veces. El porcentaje es la parte de las escuchas que son de canciones con «me gusta» ahora mismo. |
| Redescubierta | Una canción que vuelve tras 90 días o más sin sonar y que desde entonces ha sonado al menos 3 veces. Si está dos veces en la biblioteca, cuentan las dos copias. |
| Cómo cambian tus gustos | De los últimos seis meses, los que tengan 20 escuchas: los tres artistas más oídos y qué parte de las escuchas del mes es del primero. Lo que sube y lo que baja compara los dos últimos meses por porcentaje, desde 5 puntos, así un mes a medias se puede comparar con uno entero. El género del mes solo sale si se conoce el de la mitad de sus escuchas. |
| La más saltada | La canción con más saltos en el periodo, desde 3. Los días van de medianoche a medianoche en la zona del teléfono, porque un salto no guarda su día. |
| Canciones nuevas | Las que no tienen ninguna escucha antes del periodo. |
| La más repetida en un día | La canción con más escuchas en un mismo día. |
| Recap | Las mismas consultas, en una semana de lunes a domingo, un mes o un año natural. Necesita 20 escuchas. |
| Número de reproducciones en la Biblioteca y señales de las mezclas | Solo las escuchas de este teléfono (`origin_device` vacío). Tu escucha y el recap cuentan también las que llegan de otro dispositivo propio. |

**Rachas y horarios están apagados** hasta que el usuario los enciende, en Tu escucha o en Ajustes › Biblioteca y almacenamiento › Historial de escucha. Apagados, no aparecen en Inicio, en Tu escucha ni en el recap. Solo cambia lo que se muestra: cada escucha guarda su hora igual, y al encenderlos cuentan también las anteriores.

## El scrobble

- Lo dispara la misma escucha: al guardarse, entra en la cola de Last.fm. No hay una segunda regla.
- Los reintentos trabajan sobre esa cola (`scrobble_status`: pendiente, enviado, rechazado o no elegible) y nunca crean otra escucha.
- No se envía si falta el título o el artista, ni si la escucha llegó de otro dispositivo.
- Sin clave, sin sesión o sin red, las escuchas se guardan igual y las cifras no cambian.

## Al borrar

| Qué se borra | Qué se va | Qué se recalcula |
|---|---|---|
| Una escucha | Ese evento, también de la cola de scrobbles. | Cifras y número de reproducciones, al momento. Las mezclas, en su actualización diaria. |
| Un día o un rango | Las escuchas y los saltos de esos días. | Lo mismo, y las mezclas se rehacen en cuanto hay conexión. |
| Todo | Todas las escuchas y todos los saltos, los géneros guardados de tus artistas y las secciones de Inicio hechas con ellos. | Lo mismo que al borrar un rango. |
| Una canción de la biblioteca | Sus escuchas y sus saltos. | Las cifras, al momento. |

- Lo que ya se envió a Last.fm, ListenBrainz o YouTube Music no se toca.
- Al unir canciones repetidas, sus escuchas pasan a la que se queda.
- Una canción que sale de una mezcla o de una playlist sincronizada conserva su fila si tiene escuchas o saltos, y con ella su historial.

## Privacidad

El historial completo no sale del teléfono hacia ningún proveedor de metadatos. Los scrobbles son la excepción que elige el usuario, y van uno a uno.

## Cómo se comprueba

- `HistoryFiguresMatchEventsTest`: calcula cada cifra a partir de la lista de eventos, sin el SQL de la app, y exige que coincidan. Lo repite en varios periodos, tras borrar una escucha, un día, un rango y todo, y al cerrar y abrir la base.
- `HistorySurvivesMigrationsTest`: abre un historial escrito por una versión antigua (v58 y v59 de la base) con todas las migraciones y comprueba las cifras.
- `HistoryHighlightsTest` y `RediscoveryTest`: la favorita, la más saltada y la redescubierta.
- `TasteTimelineTest`: los gustos de cada mes y lo que sube y baja.
- `ListeningHistoryDaoTest`: los borrados, también los saltos según la medianoche del teléfono.
- `ListeningRecorderListenTimeTest`, `ListeningRecorderPauseTest` y `ListeningRecorderSkipTest`: el tiempo que suena de verdad, el historial en pausa y qué es un salto.
