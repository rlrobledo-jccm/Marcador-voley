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
- Guarda el partido en el móvil: si cierras la página, sigue donde estaba.
- Funciona sin conexión una vez abierta (útil en pabellones sin cobertura).

## Publicarlo con GitHub Pages

1. Crea un repositorio nuevo en GitHub (por ejemplo, `voley-marcador`).
2. Sube todos los archivos de esta carpeta a la raíz del repositorio (**Add file → Upload files**).
3. Ve a **Settings → Pages**, en *Source* elige **Deploy from a branch**, rama `main` y carpeta `/ (root)`, y guarda.
4. En un minuto estará en `https://TU-USUARIO.github.io/voley-marcador/`.

## Instalarlo en el móvil (pantalla completa)

Abre la dirección anterior en el móvil y:

- **iPhone (Safari):** botón Compartir → **Añadir a pantalla de inicio**.
- **Android (Chrome):** menú ⋮ → **Instalar aplicación** o **Añadir a pantalla de inicio**.

Al abrirla desde el icono se ve a pantalla completa, sin barras del navegador.

## Archivos

| Archivo | Para qué sirve |
|---|---|
| `index.html` | La aplicación completa (HTML, CSS y JavaScript en un solo archivo) |
| `manifest.webmanifest` | Permite instalarla como app a pantalla completa |
| `sw.js` | Guarda la app para usarla sin conexión |
| `icon-*.png`, `apple-touch-icon.png` | Iconos de la app |

No necesita servidor, base de datos ni instalar nada: son archivos estáticos.
