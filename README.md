# Tipografía Típica de Santander

Backend REST para el catálogo de tipografías, desarrollado con Java, Spring Boot, Spring Data JPA y PostgreSQL.

## Requisitos

- JDK 21 o compatible con la versión configurada en `pom.xml`.
- PostgreSQL accesible desde la aplicación.
- Maven Wrapper incluido en el proyecto (`mvnw.cmd` en Windows y `mvnw` en Linux/macOS).

## Ejecutar localmente

La configuración activa de `src/main/resources/application.properties` conecta con PostgreSQL en `localhost:5432`, base `tipografia_tipica_santander`, usuario `juan_admin`, y valida que las tablas ya existan (`spring.jpa.hibernate.ddl-auto=validate`). La contraseña se lee de `DB_PASSWORD`; la aplicación escucha en el puerto 8080. Para el arranque completo, incluidos JWT, Supabase y Python, consulta la sección `Arrancar el backend en PowerShell`.

En PowerShell, desde la carpeta del proyecto:

```powershell
$env:DB_PASSWORD = Read-Host "Contraseña de PostgreSQL para juan_admin"
$env:JWT_SECRET = Read-Host "JWT_SECRET nuevo (mínimo 32 bytes)"
$env:SUPABASE_SECRET_KEY = Read-Host "Secret key de Supabase"
.\mvnw.cmd spring-boot:run
```

En Linux o macOS:

```bash
export DB_PASSWORD='contraseña_local'
export JWT_SECRET='secreto_local_de_al_menos_32_bytes'
export SUPABASE_SECRET_KEY='secret_key_de_supabase'
./mvnw spring-boot:run
```

No incluyas credenciales reales en commits ni en documentación. `application-example.properties` documenta la configuración por variables de entorno.

## Configuración local

El backend usa Supabase Storage (bucket privado `fuentes-tipograficas` para fuentes completas y bucket público `fuentes-previews` para previews). La clave secreta se lee exclusivamente desde la variable de entorno `SUPABASE_SECRET_KEY`; nunca se guarda en el repositorio.

Define la variable en la misma terminal antes de arrancar la aplicación. Usa tu Secret key real (formato `sb_secret_...`); el placeholder `sb_secret_xxx` solo es un ejemplo:

PowerShell:

```powershell
$env:SUPABASE_SECRET_KEY="sb_secret_xxx"
.\mvnw.cmd spring-boot:run
```

Linux o macOS:

```bash
export SUPABASE_SECRET_KEY=sb_secret_xxx
./mvnw spring-boot:run
```

Si `SUPABASE_SECRET_KEY` no está definida, la aplicación falla al arrancar con un error de validación que indica la propiedad faltante. No agregues la publishable key ni claves reales a archivos versionados; `.gitignore` ya excluye `.env`, `application-local.properties` y `application-secret.properties`.

## Arquitectura

El backend es un monolito organizado por dominio. El módulo de tipografías implementa el flujo completo HTTP → DTO y validación → servicio transaccional → repositorios JPA. El módulo de artistas sigue esa separación para su CRUD. Otros dominios tienen actualmente entidades y algunos repositorios, y se completarán según los casos de uso requeridos.

```text
com.miproyecto.backend
├── artista/       controller, dto, model, repository, service
├── categoria/     model, repository
├── compra/        model
├── descarga/      model
├── licencia/      model
├── peso/          model, repository
├── tipografia/    controller, dto, model, repository, service
└── usuario/       model
```

Las variantes y archivos de fuentes son entidades del dominio de tipografías. El detalle de compra pertenece a `compra`.

## API disponible

Base URL: `http://localhost:8080`

### Tipografías

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/tipografias` | Lista tipografías |
| GET | `/api/tipografias/{id}` | Consulta por ID |
| POST | `/api/tipografias` | Crea una tipografía (201) |
| PUT | `/api/tipografias/{id}` | Actualiza una tipografía |
| DELETE | `/api/tipografias/{id}` | Elimina una tipografía (204) |

Cuerpo de ejemplo para `POST` y `PUT`:

```json
{
  "nombre": "Santander Serif",
  "slug": "santander-serif",
  "descripcion": "Serif elegante",
  "imagenPreview": "previews/santander-serif.png",
  "precioFamilia": 48000.00,
  "categoriaId": 1,
  "artistaId": 1,
  "estado": "OCULTA"
}
```

`nombre` y `slug` son obligatorios. `categoriaId` y `artistaId` deben identificar registros existentes. `precioFamilia` es opcional y, si se envía, debe ser mayor que cero. `estado` acepta `PUBLICADA` u `OCULTA`; si se omite, se usa `OCULTA`.

### Artistas

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/artistas` | Lista artistas |
| GET | `/api/artistas/{id}` | Consulta por ID |
| POST | `/api/artistas` | Crea un artista (201) |
| PUT | `/api/artistas/{id}` | Actualiza un artista |
| DELETE | `/api/artistas/{id}` | Elimina un artista (204) |

Cuerpo de ejemplo para `POST` y `PUT`:

```json
{
  "nombre": "Ana Gómez",
  "pais": "Colombia",
  "biografia": "Diseñadora tipográfica.",
  "fotoUrl": "https://ejemplo.com/ana-gomez.jpg",
  "estado": "ACTIVO"
}
```

`nombre` y `pais` son obligatorios. `estado` acepta `ACTIVO` o `INACTIVO` y, si se omite, se usa `ACTIVO`. No se puede eliminar un artista que tenga tipografías asociadas (409). Los IDs inexistentes responden 404.

## Conversión de previews

Instala Python desde [python.org](https://www.python.org/downloads/), no la versión de Microsoft Store: Java debe poder iniciar el ejecutable como un proceso hijo. Instala `fonttools` y `brotli` usando ese mismo `python.exe`:

```powershell
& "C:\Users\TU_USUARIO\AppData\Local\Programs\Python\Python311\python.exe" -m pip install fonttools brotli
```

Copia `src/main/resources/application-local.properties.example` como `src/main/resources/application-local.properties` y ajusta la ruta de `font.converter.python` al `python.exe` instalado. El archivo local está ignorado por Git; el `.example` permanece versionado. `FONT_CONVERTER_PYTHON` y la propiedad Java `-Dfont.converter.python` también permiten seleccionar el ejecutable.

Arranca con el perfil local:

```powershell
.\mvnw.cmd -Dspring-boot.run.profiles=local spring-boot:run
```

Al iniciar, la aplicación comprueba `fontTools`. Si no está disponible, registra un aviso y continúa sin generar previews.

## Arrancar el backend en PowerShell

Requisitos: JDK 21 o compatible, PostgreSQL con el esquema ya creado y Python instalado desde [python.org](https://www.python.org/downloads/) para generar previews. No uses el alias de Microsoft Store como ruta de `FONT_CONVERTER_PYTHON`. Instala `fonttools` y `brotli` con el mismo intérprete que configurará la aplicación:

```powershell
$pythonPath = "C:/Users/TU_USUARIO/AppData/Local/Programs/Python/Python311/python.exe"
& $pythonPath -m pip install fonttools brotli
& $pythonPath --version
```

Desde la carpeta del proyecto, define las credenciales localmente en la sesión actual. `JWT_SECRET` debe tener al menos 32 bytes; no pegues secretos reales en el README ni en el chat:

```powershell
$env:DB_PASSWORD = Read-Host "Contraseña de PostgreSQL para juan_admin"
$env:JWT_SECRET = Read-Host "JWT_SECRET nuevo (mínimo 32 bytes)"
$env:SUPABASE_SECRET_KEY = Read-Host "Secret key de Supabase"
$env:FONT_CONVERTER_PYTHON = $pythonPath
```

`FONT_CONVERTER_PYTHON` es opcional. Si no la defines, el conversor usa `python` desde `PATH`. Una propiedad `-Dfont.converter.python` o un valor configurado en `application-local.properties` tiene prioridad sobre la variable de entorno. Para comprobar la configuración antes de iniciar:

```powershell
if ($env:FONT_CONVERTER_PYTHON) {
    & $env:FONT_CONVERTER_PYTHON -m fontTools.subset --help
} else {
    python -m fontTools.subset --help
}
```

Arranca el backend:

```powershell
.\mvnw spring-boot:run
```

Las variables `$env:...` solo duran mientras esa ventana de PowerShell siga abierta; vuelve a definirlas en una terminal nueva. La aplicación debe mostrar `Started BackendApplication` y Tomcat escuchando en el puerto 8080. Si Python/fontTools no se pueden ejecutar, se registra un `WARN` y el backend arranca sin previews.

Como alternativa, copia `src/main/resources/application-local.properties.example` a `src/main/resources/application-local.properties`, edita ahí la ruta de Python y arranca con el perfil local:

```powershell
Copy-Item src/main/resources/application-local.properties.example src/main/resources/application-local.properties
.\mvnw "-Dspring-boot.run.profiles=local" spring-boot:run
```

El archivo `application-local.properties` está excluido de Git; el `.example` se versiona.

## Persistencia

Hibernate está configurado para validar el esquema, no para crearlo ni actualizarlo. La base debe estar preparada antes de iniciar la aplicación. Hay un script de normalización PostgreSQL en `src/main/resources/db/normalizar_tipos_postgresql.sql`; revisa su contenido y respáldate antes de aplicarlo a una base con datos.

## Configuración relevante

- `src/main/resources/application.properties`: valores de configuración activa.
- `src/main/resources/application-example.properties`: referencia de configuración con contraseña por variable de entorno.
- `pom.xml`: versión de Java, Spring Boot y dependencias.
- `ANALISIS_ARQUITECTURA.md`: revisión de fortalezas, riesgos y recomendaciones.

En producción, configura credenciales y orígenes CORS mediante el entorno de despliegue, desactiva el registro detallado de SQL y habilita autenticación y autorización antes de exponer endpoints.

$ mvn clean package
java -jar ./target/demo-0.0.1-SNAPSHOT.jar
