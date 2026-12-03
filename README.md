# Lens

Escáner de documentos de código abierto para **Android** (**100% libre de anuncios, suscripciones y telemetría**), con procesamiento local en el dispositivo, filtros de alta definición, OCR offline, PDF ligero y respaldo opcional en Google Drive.

## Características principales (v1.2.0)

- **Cámara inteligente (CameraX):** selección automática de lente trasera con autofocus real, enfoque táctil (*tap-to-focus*) con indicador visual, compensación de exposición (EV), zoom por pellizco y chips rápidos (`1x / 1.5x / 2x`), linterna, cuadrícula 3x3, auto-captura al estabilizarse el documento y **5 modos** (`Documento`, `Libro (2 págs.)`, `Pizarra`, `Foto`, `ID / Credencial`).
- **Motor OpenCV y edición no destructiva:** detección multi-estrategia de bordes, recorte manual de 4 esquinas con **lupa circular 2.5x** (totalmente compatible con rotación 90°), 6 filtros HD (`Original`, `Color Mágico`, `B/N Nítido`, `Grises`, `Sin Sombras`, `Pizarra`), ajuste de brillo/contraste y botón **"Aplicar a todas"** conservando el original intacto.
- **OCR offline + PDF con texto buscable:** reconocimiento de texto en el dispositivo con Google ML Kit (copiar/compartir texto y búsqueda interna en la biblioteca) incrustado como capa de texto invisible estándar dentro del PDF exportado.
- **PDF ligero y compartición rápida:** escritor JPEG `/DCTDecode` nativo con selector de calidad **Normal / Comprimido** y estimación de tamaño antes de exportar o compartir en 1 toque.
- **Biblioteca local:** carpetas, etiquetas, búsqueda por título/etiqueta/contenido OCR, selección múltiple para borrar y papelera con retención de 30 días.
- **Respaldo en Google Drive (`drive.file`):** vinculación en 1 toque para respaldo automático en tu carpeta `Lens/`, además de exportación directa por selector del sistema (SAF) y limpieza automática de metadatos EXIF/GPS.
- **Privacidad:** bloqueo opcional de capturas de pantalla (`FLAG_SECURE`), cero analíticas y cero servidores propios.
- **Actualizaciones automáticas (OTA):** búsqueda y descarga directa desde **GitHub Releases** públicos, seleccionando el APK adecuado por arquitectura (`arm64-v8a` / `armeabi-v7a` / `x86_64` / `universal`).

## Instalación

1. Ve a la sección de [**Releases**](https://github.com/OscarAcosta17/Lens/releases/latest).
2. Descarga el APK firmado (`app-arm64-v8a-release.apk` recomendado para teléfonos modernos, o `app-universal-release.apk`).
3. Instálalo en tu Android (Android 12 / API 31 o superior). Las futuras actualizaciones pueden descargarse e instalarse directamente desde **Configuración → Actualizaciones**.

## Stack Técnico

- **Kotlin + Jetpack Compose (Material 3 Dynamic Color)**
- **Android SDK:** `compileSdk = 37`, `targetSdk = 37`, `minSdk = 31`
- **Gradle `9.3.1` · AGP `9.1.1` · KSP `2.3.6`**
- **CameraX `1.7.0` · OpenCV `4.12.0` · ML Kit Text Recognition `16.0.1` · Room `2.8.5` · WorkManager `2.12.0` · DataStore `1.3.0`**

## Compilación y Pruebas

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

## Privacidad y Licencia

- **Política de privacidad:** [https://oscaracosta17.github.io/Lens/privacy.html](https://oscaracosta17.github.io/Lens/privacy.html)
- **Licencia:** [MIT](LICENSE)
