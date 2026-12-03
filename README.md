# Lens

Escáner de documentos personal para **Android 17 (API 37)**, **100% libre de anuncios y telemetría**, con edición no destructiva, exportación limpia y respaldo opcional en Google Drive.

## Características principales (v1.0.0)
- **Cámara inteligente (CameraX):** enfoque táctil (*tap-to-focus*), compensación de exposición (EV), flash/linterna, cuadrícula 3x3, detección automática de bordes en vivo y 4 modos tipo Microsoft Lens (`Documento`, `Pizarra`, `Foto`, `ID / Credencial`) con captura multipágina por lotes.
- **Motor OpenCV y edición no destructiva:** recorte manual de 4 esquinas con **lupa circular 2.5x**, rotación 90°, 6 filtros (`Original`, `Color Mágico`, `B/N Nítido`, `Grises`, `Sin Sombras`, `Pizarra`) y ajuste de brillo/contraste conservando el original intacto en almacenamiento privado.
- **Biblioteca local:** carpetas, etiquetas, búsqueda por título/etiqueta, reordenamiento de páginas y papelera con retención de 30 días.
- **Exportación limpia:** PDF multipágina y JPG hacia Descargas/Galería (`MediaStore`) o Share Sheet (`FileProvider`) con **limpieza automática de metadatos EXIF/GPS**.
- **Seguridad:** permiso de cámara *just-in-time*, importación por Photo Picker sin permisos de galería, bloqueo biométrico/PIN opcional (`BiometricPrompt`) y bloqueo de capturas (`FLAG_SECURE`).
- **Google Drive (`drive.file`):** subida manual y automática en segundo plano (`WorkManager`) a la carpeta `Lens/`.
- **Actualizaciones OTA:** verificación silenciosa y manual desde **Configuración** contra **GitHub Releases**, con descarga por streaming y selección automática del APK por arquitectura (`arm64-v8a` / `universal`).

## Stack Técnico
- **Kotlin + Jetpack Compose (Material 3 Dynamic Color)**
- **Android SDK:** `compileSdk = 37`, `targetSdk = 37`, `minSdk = 31`
- **Gradle `9.3.1` / AGP `9.1.1` / KSP `2.3.6`**
- **CameraX `1.7.0` · OpenCV `4.12.0` · Room `2.8.5` · WorkManager `2.12.0` · DataStore `1.3.0`**

## Compilación y Pruebas
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease lintDebug
```
