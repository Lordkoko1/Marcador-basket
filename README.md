# Marcador Baloncesto (Android)

App de marcador solo para baloncesto:

- Botones +1, +2, +3 y -1 para cada equipo, y "Deshacer".
- Hasta **6 tiempos** (flechas ◀ ▶ para cambiar de tiempo).
- Nombres de equipo editables.
- Pantalla siempre encendida y estado guardado si se cierra la app.
- **Finalizar y generar PDF**: crea un PDF en la carpeta *Descargas* con los puntos de cada tiempo
  y el marcador acumulado al final de cada uno, el total y el ganador. Se puede abrir o compartir.

Requiere Android 10 (API 29) o superior. No necesita permisos.

## Obtener el APK

### Opcion A: Android Studio
1. Abrir esta carpeta con Android Studio (File > Open).
2. Esperar a que termine la sincronizacion de Gradle.
3. Menu **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. El archivo queda en `app/build/outputs/apk/debug/app-debug.apk`.

### Opcion B: linea de comandos (con Android SDK y Gradle 8.7+)
```
gradle assembleDebug
```

### Opcion C: sin instalar nada (GitHub Actions)
Subir esta carpeta a un repositorio de GitHub. En la pestana **Actions**, el flujo
"Compilar APK" genera el APK y lo ofrece para descargar como *artifact*.

## Instalar en el movil
Copiar `app-debug.apk` al telefono, abrirlo y permitir "Instalar apps de origen desconocido" si lo pide.
