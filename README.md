# Marcador de vóley

Marcador sencillo para llevar el tanteo de un partido de voleibol desde el móvil: puntos de cada set, sets ganados e historial.

## Qué hace

- Toca la mitad de un equipo para sumarle un punto; el botón **−** lo quita.
- Los sets se cierran solos a 25 puntos con 2 de ventaja (15 en el set de desempate).
- Partidos al mejor de 5 o al mejor de 3.
- Avisos de bola de set, bola de partido y cambio de campo a 8 en el desempate.
- Indicador de saque, cambio de lados y **Deshacer** sin límite.
- Al empezar cada partido pide los nombres y el color de camiseta de cada equipo (también se pueden cambiar durante el partido).
- **Modo marcador**: oculta todo menos los puntos.
- **Vídeo con marcador**: graba con la cámara del móvil y mete el marcador encima de la imagen, como en la tele. Mientras grabas sumas los puntos con dos botones grandes.
  - Tres calidades: Compacto (540p, ≈9 MB/min), Normal (720p, ≈15 MB/min) y Alta (1080p, ≈34 MB/min).
  - **Pausa**: detiene la grabación sin cerrar el archivo; al pulsar **Seguir** continúa en el mismo vídeo. Sirve para quitar tiempos muertos.
  - **Mando Bluetooth de cámara** (los disparadores de selfie baratos): con la cámara abierta, la primera pulsación empieza a grabar y las siguientes ponen **Pausa** y **Seguir**. En el desplegable «Mando BT» se puede cambiar a grabar/parar o desactivarlo. Si el mando tiene dos botones, usa el de Android (manda Intro): en iPhone, Safari no deja a las webs leer el botón de volumen, que es lo que manda el botón de iOS.
  - **Zoom** pellizcando la imagen con dos dedos o con la barra (doble toque para volver a 1×). Usa el zoom de la cámara si el móvil lo permite; si no, zoom digital.
  - **Fin de set**: al acabar un set la grabación **para** sola a los 5 segundos (si deshaces el punto en ese rato, sigue). En el desplegable se puede cambiar a seguir en otro vídeo o en el mismo.
  - **Carpeta automática** (Android con Chrome y ordenador): pulsa **Elegir carpeta** una vez (o directamente **Guardar**, que la pide si falta) y cada vídeo se guarda solo en una subcarpeta con la fecha y las iniciales de los equipos, por ejemplo `2026-11-28 CVG vs CVM/2026-11-28_CVG-CVM_set1.mp4`. En iPhone no es posible; los archivos se guardan con **Guardar** y llevan el mismo nombre.
  - Al parar, la app completa la cabecera del vídeo con su duración e índice. Chrome no lo hace por sí solo y, sin esto, Google Fotos y otros reproductores muestran unos pocos segundos y no dejan avanzar ni unir los vídeos.
  - **Guardar** abre el menú de compartir del móvil (en iPhone, «Guardar vídeo» lo manda a Fotos).
- Guarda el partido en el móvil: si cierras la página, sigue donde estaba.
- Funciona sin conexión una vez abierta (útil en pabellones sin cobertura).

## Publicarlo con GitHub Pages

1. Crea un repositorio nuevo en GitHub (por ejemplo, `voley-marcador`).
2. Sube todos los archivos de esta carpeta a la raíz del repositorio (**Add file → Upload files**).
3. Ve a **Settings → Pages**, en *Source* elige **Deploy from a branch**, rama `main` y carpeta `/ (root)`, y guarda.
4. En un minuto estará en `https://TU-USUARIO.github.io/voley-marcador/`.

## Instalarlo en el móvil (pantalla completa)

Abre la dirección anterior en el móvil y:

> La cámara solo funciona desde esta dirección (https), no dentro de la app de Claude.


- **iPhone (Safari):** botón Compartir → **Añadir a pantalla de inicio**.
- **Android (Chrome):** menú ⋮ → **Instalar aplicación** o **Añadir a pantalla de inicio**.

Al abrirla desde el icono se ve a pantalla completa, sin barras del navegador.

## Archivos

| Archivo | Para qué sirve |
|---|---|
| `index.html` | La aplicación completa (HTML, CSS y JavaScript en un solo archivo) |
| `manifest.webmanifest` | Permite instalarla como app a pantalla completa |
| `sw.js` | Guarda la app para usarla sin conexión |
| `icon-*.png`, `apple-touch-icon.png` | Iconos de la app (se generan con `tools/logo.js`) |

No necesita servidor, base de datos ni instalar nada: son archivos estáticos.

## App Android

La carpeta `android/` convierte esta misma web en una app Android instalable. Hace lo mismo que la web y además:

- **El mando Bluetooth de cámara funciona con el botón de volumen.** Chrome no deja a las webs leer ese botón; la app sí. Con la cámara abierta (y el «Mando BT» activado) el botón de volumen graba/pausa y no cambia el volumen. Con la cámara cerrada, el volumen funciona normal.
- **Los vídeos se guardan solos en la galería**, en `Películas/Voley/<fecha> <equipos>/`, en cuanto se para la grabación (o al cortar cada set).
- **Control por voz con un auricular Bluetooth** (ver abajo).
- Funciona sin conexión: la web va dentro de la app.
- La pantalla no se apaga mientras la cámara está abierta. El botón «atrás» cierra la cámara y no deja salir mientras se graba.

### Control por voz

Con el móvil en el trípode y un auricular Bluetooth con micro puesto, abre **Vídeo** y espera a que ponga «Voz lista». Di la palabra sola, con una pausa antes y después:

| Palabra | Qué hace |
|---|---|
| **LOCAL** / **VISITANTE** | Suma un punto a ese equipo |
| **DESHACER** | Quita el último cambio |
| **GRABA** | Empieza a grabar, o sigue si estaba en pausa |
| **PAUSA** | Pone la grabación en pausa |

- La app contesta por el auricular con el tanteo (primero el local). Si no contesta, no ha entendido la orden: repítela.
- Mientras contesta no escucha. Dos puntos dichos en menos de 3 segundos cuentan como uno.
- «El equipo local saca» no suma: la palabra tiene que ir sola.
- Si se corta el Bluetooth, la voz deja de funcionar y se avisa en pantalla. No pasa a escuchar por el micro del móvil, para que no puntúe el público. El vídeo sigue grabando.
- El mando Bluetooth y los botones siguen funcionando igual.
- El sonido del vídeo debería salir del micro del móvil, pero eso lo decide cada teléfono. La app lo comprueba y lo enseña junto a «Voz lista».

El reconocimiento es [Vosk](https://alphacephei.com/vosk/), dentro de la app y sin internet; por eso el APK ocupa bastante más. Las palabras y el nivel de exigencia están en `VoiceWords.java`, y la acción «Prueba de voz» de GitHub los mide con voces sintéticas y ruido (`tools/voz`).

### Instalarla en el móvil

1. En el móvil, abre <https://github.com/rlrobledo-jccm/marcador-voley/releases/latest> y toca **marcador-voley.apk**.
2. Al abrir el archivo, Android pedirá permiso para «instalar apps desconocidas» desde Chrome (o la app de Archivos). Acéptalo e instala.
3. Si Play Protect avisa de que la app es desconocida, toca **Más detalles → Instalar igualmente**.
4. La primera vez que abras la cámara te pedirá permiso de cámara y micrófono.

Cada vez que cambia `index.html` en `main`, GitHub compila un APK nuevo (pestaña **Actions**, «App Android») y lo publica en *Releases*. Para actualizar, descarga el nuevo e instálalo encima: el partido guardado se conserva.

La clave con la que se firma el APK (`android/app/voley.keystore`) está en el repositorio a propósito, para que cada versión se pueda instalar encima de la anterior. Es una app personal que no va a Play Store.
