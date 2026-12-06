# Flipdeck para Android

Prototipo Android nativo, independiente del bundle de parches Facemoji de este repositorio. Toma como referencia la idea general de practicar trucos de skate con el movimiento del teléfono; **no incluye código, personajes, marca ni recursos gráficos de Skate-It!**. La identidad y el arte vectorial son originales.

## Qué incluye

- Foto original de una tabla de skate en la pantalla principal.
- Detección continua por giroscopio: inicia al mover el teléfono y cierra el truco al terminar el giro, sin botón de captura.
- Clasificación aproximada de kickflips, heelflips, shuvits y combinaciones, con multiplicador ×2/×3 según las vueltas detectadas.
- Puntos por aterrizaje, grados aproximados de giro, combo, monedas, vibración, trucos descubiertos y progreso guardado en el dispositivo.
- Batalla local contra un bot, a cinco puntos.
- Cuatro estilos de tabla y un libro de trucos.
- Controles visibles y accesibles, sin conexión ni cuenta.

Es una primera versión jugable, no una reproducción completa: no hay multijugador online, inicio de sesión, compras ni tabla de clasificación. La detección se basa en sensores Android y requiere calibración/pruebas en varios teléfonos.

## Compilar e instalar

Abre `android-game/` en Android Studio con Android SDK 35 y JDK 17 instalados y genera `app` → `assembleDebug`, o desde esa carpeta ejecuta:

```bash
./gradlew :app:assembleDebug
```

El APK de depuración queda en `android-game/app/build/outputs/apk/debug/app-debug.apk`.

## Controles seguros

Entra en **Free Skate** y haz un giro suave de muñeca con el teléfono bien sujeto; el juego detecta el movimiento y puntúa el aterrizaje automáticamente. No lances ni sueltes el teléfono: el original usa una mecánica de lanzamiento, pero este prototipo la sustituye por un control deliberadamente más seguro. Si el teléfono no tiene giroscopio, la detección de trucos no está disponible.
