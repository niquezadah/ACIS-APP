# ACIS en Terreno

Aplicación Android para gestionar órdenes de climatización y refrigeración. Proyecto DSY1105 de **Nicolás Quezada y Claudio Córdova**.

## Ejecutar en un computador nuevo

Guía para Windows 10/11 con Android Studio, Docker Desktop y un emulador Android. Las instrucciones usan las APIs locales del mismo computador y no requieren editar código, crear archivos de configuración manualmente ni publicar servicios externos.

### 1. Instalar herramientas

En PowerShell instala Git, Android Studio, Docker Desktop y Python:

```powershell
winget install --exact --id Git.Git
winget install --exact --id Google.AndroidStudio
winget install --exact --id Docker.DockerDesktop
winget install --exact --id Python.Python.3.13
```

Reinicia Windows si el instalador lo solicita. Inicia Android Studio y Docker Desktop. En Android Studio termina el asistente inicial e instala **Android SDK Platform 37** y **Android SDK Platform-Tools** desde **Tools > SDK Manager**. Abre **SDK Tools** y confirma también **Android SDK Command-line Tools**. Acepta las licencias del SDK. Gradle descargará automáticamente el JDK 25 que declara el proyecto; los contenedores compilan los microservicios con Java 21.

### 2. Clonar y compilar Android

Después de integrar la rama de entrega en `main`, clona el repositorio:

```powershell
git clone https://github.com/niquezadah/ACIS-APP.git
Set-Location ACIS-APP
.\gradlew.bat :app:assembleDebug
```

Abre esa carpeta en Android Studio, espera a que termine Gradle Sync, selecciona la configuración **app** y un emulador, y pulsa **Run**. Android Studio crea `local.properties` para ese computador; no copies ni publiques ese archivo.

### 3. Crear credenciales e iniciar servicios

Inicia Docker Desktop y, en PowerShell desde la raíz del proyecto, ejecuta:

```powershell
.\iniciar-demo.ps1
docker compose ps
```

En la primera ejecución, `iniciar-demo.ps1` genera `.env` con un correo de administración y contraseñas aleatorias, y luego construye e inicia Cuentas, Órdenes y sus dos bases PostgreSQL. Para consultar localmente la cuenta inicial:

```powershell
notepad .env
```

Ingresa ese correo y contraseña en ACIS. No pegues `.env` en chats, capturas ni Git. Si `.env` ya existe, el script lo conserva. La cuenta inicial se crea únicamente cuando la base de Cuentas está vacía; no restablece usuarios en bases existentes.

Comprueba servicios y conectividad:

```powershell
docker compose ps
Invoke-RestMethod http://127.0.0.1:8080/health
Invoke-RestMethod http://127.0.0.1:8081/health
```

Las APIs deben aparecer `running`, las dos PostgreSQL `healthy` y ambas rutas deben responder. No borres volúmenes para solucionar errores. Para detener y reanudar el demo conservando sus bases:

```powershell
docker compose stop
docker compose start
```

### 4. Conectar el emulador o un teléfono de prueba por USB

Conecta el dispositivo por USB, habilita depuración USB y acepta el permiso ADB. Ejecuta:

```powershell
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
& $adb devices
& $adb -s SERIAL reverse tcp:8080 tcp:8080
& $adb -s SERIAL reverse tcp:8081 tcp:8081
```

Sustituye `SERIAL` por el identificador que mostró `adb devices` (por ejemplo, `emulator-5554`). Luego pulsa **Run** en Android Studio. Repite los dos comandos `reverse` si el dispositivo se desconecta o reinicia. Usa un emulador o teléfono de evaluación autorizado; no reinstales ni actualices una instalación de ACIS que contenga datos existentes.

Los puertos Docker solo se publican en `127.0.0.1`. Un teléfono conectado solo por Wi-Fi no puede usarlos; para evaluación local, utiliza emulador o USB con `adb reverse`.

### 5. Verificaciones opcionales

Desde la raíz del proyecto:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
.\acis-microservicio\mvnw.cmd -f cuentas/pom.xml package
.\acis-microservicio\mvnw.cmd -f acis-microservicio/pom.xml package
python verification\servicios.py
python verification\portabilidad.py
```

Las pruebas HTTP usan cuentas ficticias y bases H2 temporales. No ejecutan pruebas instrumentadas ni acceden a los volúmenes PostgreSQL del demo.

## Funcionalidades y arquitectura

- **Jefatura:** administra cuentas, técnicos, locales y equipos; crea, asigna y prioriza órdenes.
- **Técnico:** registra atención, diagnóstico, trabajo, materiales, ubicación y hasta diez fotografías.
- **Cliente:** revisa la visita y registra su conformidad; Jefatura aprueba el cierre.
- La aplicación usa Kotlin, Jetpack Compose, MVVM/StateFlow, SQLite y Retrofit. Cuentas y Órdenes son microservicios Spring Boot independientes, cada uno con su PostgreSQL en Docker Compose.
- Las órdenes descargadas pueden trabajarse sin señal; WorkManager sincroniza los cambios cuando vuelve la conectividad.

## Errores frecuentes

| Síntoma | Solución |
|---|---|
| Gradle pide SDK o falla Sync | En SDK Manager instala Android SDK Platform 37, Platform-Tools y Command-line Tools. Vuelve a abrir el proyecto; no copies `local.properties`. |
| Docker no inicia | Abre Docker Desktop, espera que indique que está listo y vuelve a ejecutar `docker compose ps`. |
| Un puerto 8080/8081 está ocupado | Cierra el servicio que lo ocupa y ejecuta `docker compose up --build -d` otra vez. |
| La app no conecta por USB | Comprueba `adb devices` y repite ambos `adb reverse` con el serial correcto. |
| Cambió un perfil y aparece HTTP 401 | Cierra sesión e inicia sesión de nuevo para renovar los permisos. |
| El servicio aparece unhealthy | Lee `docker compose logs --tail 80 cuentas ordenes postgres postgres-cuentas`; confirma que `.env` exista. No uses `docker compose down --volumes`. |

Las contraseñas, `.env`, `local.properties` y llaves privadas son locales y están excluidos de Git. La demo local usa HTTP únicamente en loopback y el túnel USB de ADB.
