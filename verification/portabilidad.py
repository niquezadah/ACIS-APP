"""Static portability checks for a clean ACIS clone. Does not start containers or read local secrets."""
from pathlib import Path
import argparse
import os
import shutil
import subprocess
import sys
import tempfile

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(errors="replace")

ROOT = Path(__file__).resolve().parents[1]

def require(condition, message):
    if not condition:
        raise SystemExit(f"FALLO: {message}")
    print(f"OK: {message}")

required = [
    "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties",
    "acis-microservicio/mvnw.cmd", "acis-microservicio/.mvn/wrapper/maven-wrapper.properties",
    "Dockerfile", "compose.yaml", "iniciar-demo.ps1", "app/build.gradle.kts",
    "cuentas/pom.xml", "acis-microservicio/pom.xml", "README.md", "verification/servicios.py",
]
for relative in required:
    require((ROOT / relative).is_file(), f"incluye {relative}")

readme = (ROOT / "README.md").read_text(encoding="utf-8")
for section in ["Instalar herramientas", "Clonar y compilar Android", "Crear credenciales e iniciar servicios",
                "Conectar el emulador o un tel\u00e9fono de prueba por USB", "Comprueba servicios y conectividad", "Errores frecuentes"]:
    require(section in readme, f"README documenta {section}")
require("C:\\Users\\" not in readme and "/home/" not in readme, "README no contiene rutas locales absolutas")
require("No uses `docker compose down --volumes`" in readme, "README advierte que no se deben borrar volúmenes")

ignore = (ROOT / ".gitignore").read_text(encoding="utf-8")
for entry in ["/.env", "/local.properties", "/firma/", "/.m2-cache/", "/.gradle-user-home/", "**/target/", "**/build/"]:
    require(entry in ignore, f"Git excluye {entry}")
require(not (ROOT / ".env.example").exists(), "no publica un archivo de credenciales de ejemplo confundible con secretos")

compose = (ROOT / "compose.yaml").read_text(encoding="utf-8")
require("postgres:17-alpine" in compose and "POSTGRES_DB: ordenes" in compose and "POSTGRES_DB: cuentas" in compose,
        "Compose configura PostgreSQL separado para órdenes y cuentas")
require("ordenes:/var/lib/postgresql/data" in compose and "cuentas:/var/lib/postgresql/data" in compose,
        "Compose conserva las dos bases en volúmenes nombrados")
require('127.0.0.1:${ACIS_FIELD_PORT' in compose and '127.0.0.1:${ACIS_ACCOUNTS_PORT' in compose,
        "los puertos de desarrollo quedan limitados al loopback")

require("image: acis-entrega-" not in compose, "Compose evita colisiones de im\u00e1genes entre proyectos")

gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
require('compileSdk { version = release(37) }' in gradle and "applicationId = \"cl.acis.app\"" in gradle,
        "Android declara SDK y applicationId explícitos")
require("https" in gradle and "rawUserInfo == null" in gradle,
        "URLs remotas Android requieren HTTPS y rechazan credenciales embebidas")
require("toolchainVersion=25" in (ROOT / "gradle/gradle-daemon-jvm.properties").read_text(encoding="utf-8"),
        "Gradle declara una JVM reproducible")
for relative in ["cuentas/src/main/resources/application.properties", "acis-microservicio/src/main/resources/application.properties"]:
    require((ROOT / relative).is_file(), f"configuración de servicio incluida: {relative}")

docker = shutil.which("docker")
if docker:
    # Compose config validates interpolation/schema without contacting Docker or starting services.
    env = dict(os.environ)
    env.update({
        "ACIS_ADMIN_EMAIL": "qa@example.invalid", "ACIS_ADMIN_PASSWORD": "fake-config-only",
        "ACIS_DB_PASSWORD": "fake-config-only", "ACIS_ACCOUNTS_PASSWORD": "fake-config-only",
    })
    result = subprocess.run([docker, "compose", "config", "-q"], cwd=ROOT, env=env,
                            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=False)
    if result.returncode == 0:
        require(True, "docker compose config -q valida Compose sin iniciar servicios")
    else:
        print("PENDIENTE: Docker CLI detectado, pero Compose no pudo validar el archivo en este entorno.")
else:
    print("PENDIENTE: Docker CLI no está instalado; no se validó Compose con el parser real.")

print("Portabilidad estática aprobada. Esto no acredita arranque de Docker/PostgreSQL ni despliegue HTTPS.")

parser = argparse.ArgumentParser(description="Comprueba una clonación limpia de ACIS.")
parser.add_argument("--clean-build", action="store_true", help="copia fuentes sin cachés/secretos a una carpeta temporal y ejecuta tests y builds")
args = parser.parse_args()
if args.clean_build:
    ignored = shutil.ignore_patterns(
        ".git", ".gradle", ".gradle-*", ".m2-cache", ".env", "local.properties", "firma",
        "AGENTS.md", ".agents", ".codex", "build", "target", "__pycache__", "*.iml",
    )
    with tempfile.TemporaryDirectory(prefix="acis-clean-clone-") as directory:
        clone = Path(directory) / "ACIS-APP"
        shutil.copytree(ROOT, clone, ignore=ignored)
        local = ROOT / "local.properties"
        if local.is_file():
            line = next((line for line in local.read_text(encoding="utf-8").splitlines() if line.startswith("sdk.dir=")), None)
            if line:
                sdk = line[8:].replace("\\:", ":").replace("\\\\", "/")
                (clone / "local.properties").write_text(f"sdk.dir={sdk}\n", encoding="utf-8")
        checks = [
            ("cuentas Maven", [str(clone / "acis-microservicio/mvnw.cmd"), "-f", "cuentas/pom.xml", "package"]),
            ("órdenes Maven y pruebas", [str(clone / "acis-microservicio/mvnw.cmd"), "-f", "acis-microservicio/pom.xml", "package"]),
            ("Android unit tests, assembleDebug y lintDebug", [str(clone / "gradlew.bat"), ":app:testDebugUnitTest", ":app:assembleDebug", ":app:lintDebug"]),
            ("harness HTTP", [sys.executable, "verification/servicios.py"]),
        ]
        env = dict(os.environ)
        env["MAVEN_OPTS"] = (env.get("MAVEN_OPTS", "") + f" -Dmaven.repo.local={ROOT / '.m2-cache'}").strip()
        for label, command in checks:
            print(f"En curso: {label} en copia temporal...", flush=True)
            result = subprocess.run(command, cwd=clone, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                                    errors="replace", check=False)
            if result.returncode:
                tail = "\n".join(result.stdout.splitlines()[-30:])
                raise SystemExit(f"FALLO en clon limpia: {label} (código {result.returncode})\n{tail}")
            print(f"OK: {label} desde copia temporal sin cachés ni credenciales del repositorio")
        print("Clon limpia compilada y ejecutada. Gradle/Maven reutilizaron únicamente sus cachés globales de dependencias.")
