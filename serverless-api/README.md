# API REST mínima en AWS (Lambda + HTTP API)

Proyecto listo para desplegar una API REST en AWS con **mínimo costo**, usando solo servicios compatibles con la capa gratuita.

**Importante:** No se puede garantizar coste cero. Lambda, API Gateway y CloudWatch tienen capas gratuitas limitadas; el uso por encima de esos límites genera cargo. Este proyecto está pensado solo para desarrollo/pruebas y tráfico muy bajo.

---

## 1. Resumen de arquitectura

- **Lambda (Java 17)**: una sola función que atiende todas las rutas. Sin VPC, 128 MB, timeout 6 s.
- **API Gateway HTTP API**: no REST API. Más barato y 1 millón de solicitudes/mes gratis.
- **CloudWatch Logs**: retención 1 día para reducir coste.
- **IAM**: rol generado por SAM con permisos mínimos (logs + ejecución).

**Por qué es económica:**  
Solo Lambda + HTTP API + logs. Sin NAT, VPC, RDS, S3, DynamoDB, etc. Diseñada para tráfico bajo (dev/pruebas).

---

## 2. Riesgos de costo

| Componente | Riesgo | Cómo evitarlo |
|------------|--------|----------------|
| **Lambda** | Por encima del free tier (1M req/mes, 400.000 GB-s/mes) | Tráfico bajo; 128 MB y tiempo de ejecución corto. |
| **API Gateway HTTP API** | Por encima de 1M solicitudes/mes | No usar para producción con tráfico alto. |
| **CloudWatch Logs** | Ingesta y almacenamiento tras el free tier | Retención 1 día en el template. No subir retención. |
| **S3 (SAM)** | Almacenamiento del bucket de despliegue | Bucket pequeño; borrar después con el stack. |
| **Transferencia de datos** | Salida a internet | Pocas pruebas; no servir archivos grandes. |

**No hay:** concurrencia provisionada, VPC, X-Ray, dominios propios, certificados, WAF, CloudFront.

---

## 3. Estructura de carpetas

```
serverless-api/
├── template.yaml          # SAM: Lambda + HTTP API + LogGroup
├── samconfig.toml         # Config deploy (stack name, región)
├── pom.xml                # Java 17, aws-lambda-java-core, aws-lambda-java-events, shade
├── README.md              # Este archivo
└── src/main/java/com/evaluacion/api/
    └── Handler.java       # Handler: GET /health, GET /hello
```

---

## 4. Código completo de cada archivo

### `template.yaml`

Ver contenido en la raíz del proyecto (ya creado).

### `pom.xml`

Ver contenido en la raíz del proyecto (Java 17, dependencias mínimas, maven-shade-plugin para fat JAR).

### `src/main/java/com/evaluacion/api/Handler.java`

- Recibe `APIGatewayV2HTTPEvent`, devuelve `APIGatewayV2HTTPResponse`.
- `GET /health` → 200, `{"status":"ok","service":"api-lambda"}`.
- `GET /hello` → 200, `{"message":"Hello from Lambda"}`.
- Cualquier otra ruta → 404.

---

## 5. Pasos de despliegue

Requisitos: **Java 17**, **Maven**, **AWS CLI** configurado, **SAM CLI**.

```powershell
cd serverless-api
```

**5.1.** Compilar y empaquetar (JAR con dependencias):

Si tienes Maven en el PATH:

```powershell
mvn clean package -DskipTests
```

Si no (desde la carpeta `serverless-api`):

```powershell
..\mvnw.cmd clean package -DskipTests
```

**5.2.** Build de SAM (usa el JAR ya generado; no requiere el builder Maven de SAM):

```powershell
sam build
```

Si SAM mostrara `'maven' does not have a supported builder`, el template está configurado para usar el JAR preconstruido (`target/api-lambda.jar`); asegúrate de haber ejecutado antes `mvn clean package -DskipTests`.

**5.3.** Primera vez: despliegue guiado (crea/usa bucket S3, define stack name y región):

```powershell
sam deploy --guided
```

- Stack name: por ejemplo `serverless-api-dev`
- Region: la que uses (ej. `eu-west-1`)
- Confirm changeset: `Y`
- Allow SAM CLI IAM role creation: `Y`
- Disable rollback: `N`
- Save arguments to samconfig.toml: `Y`

**5.4.** Siguientes despliegues (sin guía):

```powershell
sam deploy
```

Al finalizar, en **Outputs** verás `ApiUrl` (ej. `https://xxxx.execute-api.eu-west-1.amazonaws.com/dev`).

---

## 6. Pruebas

Sustituye `BASE_URL` por el valor de `ApiUrl` del stack:

```powershell
$BASE_URL = "https://XXXXXXXX.execute-api.eu-west-1.amazonaws.com/dev"

# Health
Invoke-RestMethod -Uri "$BASE_URL/health" -Method Get

# Hello
Invoke-RestMethod -Uri "$BASE_URL/hello" -Method Get
```

Con `curl` (Git Bash / WSL):

```bash
curl -s "%BASE_URL%/health"
curl -s "%BASE_URL%/hello"
```

Respuestas esperadas: JSON con `status`/`message` y código 200.

---

## 7. Limpieza de recursos (evitar cobros)

Para eliminar todo el stack y el bucket de SAM (y no dejar recursos cobrando):

**7.1.** Vaciar el bucket de despliegue (SAM crea uno si no indicas otro):

```powershell
aws cloudformation describe-stack-resources --stack-name serverless-api-dev --query "StackResources[?ResourceType=='AWS::S3::Bucket'].PhysicalResourceId" --output text
```

Si devuelve un bucket, vaciarlo y luego borrarlo (o usar la consola). Si usaste un bucket propio, vacíalo.

**7.2.** Borrar el stack:

```powershell
sam delete --stack-name serverless-api-dev --no-prompts
```

O con CloudFormation:

```powershell
aws cloudformation delete-stack --stack-name serverless-api-dev
aws cloudformation wait stack-delete-complete --stack-name serverless-api-dev
```

**7.3.** Si SAM creó un bucket automático, borrarlo cuando esté vacío (nombre tipo `serverless-api-dev-...`):

```powershell
aws s3 rb s3://NOMBRE_BUCKET --force
```

---

## 8. Checklist anti-cobros

- [ ] **Lambda**: sin VPC, sin concurrencia provisionada, 128 MB.
- [ ] **API Gateway**: HTTP API (no REST API), sin dominio personalizado.
- [ ] **CloudWatch Logs**: retención 1 día en el template.
- [ ] **Sin** RDS, NAT, ECS, ELB, CloudFront, WAF, SQS, SNS, EventBridge, Step Functions, DynamoDB, S3 de aplicación (solo el de SAM si aplica).
- [ ] **Presupuesto en AWS**: en Billing → Budgets, crear un presupuesto (ej. 1 USD) con alerta al 80–100 % para detectar gastos inesperados.
- [ ] **Revisar recursos**: en Consola → CloudFormation (stack eliminado), Lambda (sin funciones huérfanas), API Gateway (sin APIs huérfanas), S3 (bucket de SAM vaciado/eliminado), CloudWatch (log groups del stack eliminados con el stack).
- [ ] Uso solo para **desarrollo/pruebas** y tráfico bajo.

---

## Presupuesto y alertas (recomendado)

1. En **AWS Console** → **Billing** → **Budgets** → **Create budget**.
2. Cost budget: por ejemplo **1 USD/mes** (o 0 si solo quieres alertas).
3. Alertas: 80 % y 100 % del presupuesto por email.
4. Así te avisa si algo (p. ej. tráfico o retención de logs) dispara el costo.

---

## Dependencias Java (resumen)

- **aws-lambda-java-core** 1.2.2  
- **aws-lambda-java-events** 3.11.1 (APIGatewayV2HTTPEvent / APIGatewayV2HTTPResponse)  
- Java 17 (compiler y runtime en Lambda).

No se usan Spring, base de datos ni librerías pesadas.

---

## Nota: mensaje de telemetría de SAM

Al ejecutar `sam build` o `sam deploy`, SAM puede mostrar un aviso de que recopila telemetría. Es informativo; no afecta al despliegue. Para desactivarlo (opcional): en PowerShell, antes de usar SAM, ejecuta `$env:SAM_CLI_TELEMETRY=0`; o añade esa variable en las variables de entorno del sistema con valor `0`.

## Requisitos

- **Java 17** (JDK instalado o uso de `..\mvnw.cmd` desde este directorio).
- **AWS CLI** configurado (`aws configure`).
- **SAM CLI** instalado ([instalación](https://docs.aws.amazon.com/serverless-application-model/latest/developerguide/install-sam-cli.html)).
