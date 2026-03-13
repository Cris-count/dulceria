# API REST mínima AWS – Java 17, Lambda, API Gateway HTTP API

**No se garantiza coste cero.** Solo se minimiza el riesgo de cobro. Uso recomendado: desarrollo/pruebas y tráfico muy bajo.

---

## 1. Resumen de arquitectura

- **Una función Lambda** en Java 17: 128 MB, timeout 6 s, sin VPC, sin concurrencia provisionada. Atiende todas las rutas.
- **API Gateway HTTP API** (no REST API): 1 millón de solicitudes/mes en free tier; más barato que REST API.
- **CloudWatch Logs**: un único Log Group con **retención 1 día** para reducir coste.
- **IAM**: rol creado por SAM con permisos mínimos (ejecución Lambda + escritura en CloudWatch Logs).

No hay Spring, Quarkus, Micronaut, RDS, DynamoDB, S3 de aplicación, VPC, NAT, ECS, ELB, CloudFront, WAF, X-Ray, SQS, SNS, EventBridge ni Step Functions. Solo Lambda + HTTP API + Logs.

---

## 2. Riesgos de costo

| Componente | Riesgo real |
|------------|-------------|
| **Lambda** | Por encima del free tier (1M solicitudes/mes, 400.000 GB-s/mes) si el tráfico o la duración suben. |
| **API Gateway HTTP API** | Cargo si superas 1M solicitudes/mes. |
| **CloudWatch Logs** | Cargo por ingesta/almacenamiento si aumentas retención o volumen de logs. |
| **S3 (bucket de SAM)** | **Advertencia:** SAM usa un bucket S3 para artefactos de despliegue. Si no lo borras al eliminar el stack, puede quedar almacenamiento residual (coste bajo pero no cero). Debes vaciarlo y eliminarlo manualmente si SAM lo creó. |
| **Transferencia de datos** | Salida a internet; con tráfico bajo suele ser despreciable. |

Solo se minimiza el riesgo; no se garantiza coste cero.

---

## 3. Estructura de carpetas

```
serverless-api/
├── template.yaml
├── samconfig.toml
├── pom.xml
├── .gitignore
├── README.md
├── GUIA-COMPLETA.md
└── src/main/java/com/evaluacion/api/
    └── Handler.java
```

---

## 4. Código completo de cada archivo

### 4.1 `template.yaml`

```yaml
# AWS SAM - API mínima para capa gratuita
# Servicios: Lambda + API Gateway HTTP API (sin VPC, sin provisioned concurrency)
AWSTemplateFormatVersion: '2010-09-09'
Transform: AWS::Serverless-2016-10-31
Description: API REST mínima Lambda + HTTP API - solo free tier / mínimo costo

Globals:
  Function:
    Runtime: java17
    Timeout: 6
    MemorySize: 128
    Architectures:
      - x86_64

Resources:
  HttpApi:
    Type: AWS::Serverless::HttpApi
    Properties:
      StageName: dev

  ApiFunction:
    Type: AWS::Serverless::Function
    Properties:
      Handler: com.evaluacion.api.Handler::handleRequest
      CodeUri: .
      Events:
        Health:
          Type: HttpApi
          Properties:
            ApiId: !Ref HttpApi
            Path: /health
            Method: get
        Hello:
          Type: HttpApi
          Properties:
            ApiId: !Ref HttpApi
            Path: /hello
            Method: get
    Metadata:
      BuildMethod: maven

  ApiFunctionLogGroup:
    Type: AWS::Logs::LogGroup
    Properties:
      LogGroupName: !Sub "/aws/lambda/${ApiFunction}"
      RetentionInDays: 1

Outputs:
  ApiUrl:
    Description: URL base de la API (añadir /health o /hello)
    Value: !Sub "https://${HttpApi}.execute-api.${AWS::Region}.amazonaws.com/dev"
    Export:
      Name: !Sub "${AWS::StackName}-ApiUrl"
  ApiFunctionArn:
    Description: ARN de la función Lambda
    Value: !GetAtt ApiFunction.Arn
```

### 4.2 `pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>com.evaluacion</groupId>
    <artifactId>api-lambda</artifactId>
    <version>1.0</version>
    <packaging>jar</packaging>
    <name>api-lambda</name>
    <description>API Lambda mínima - free tier</description>

    <properties>
        <maven.compiler.source>17</maven.compiler.source>
        <maven.compiler.target>17</maven.compiler.target>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <maven.compiler.plugin.version>3.11.0</maven.compiler.plugin.version>
        <maven.shade.plugin.version>3.5.0</maven.shade.plugin.version>
    </properties>

    <dependencies>
        <dependency>
            <groupId>com.amazonaws</groupId>
            <artifactId>aws-lambda-java-core</artifactId>
            <version>1.2.2</version>
        </dependency>
        <dependency>
            <groupId>com.amazonaws</groupId>
            <artifactId>aws-lambda-java-events</artifactId>
            <version>3.11.1</version>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>${maven.compiler.plugin.version}</version>
                <configuration>
                    <source>17</source>
                    <target>17</target>
                </configuration>
            </plugin>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-shade-plugin</artifactId>
                <version>${maven.shade.plugin.version}</version>
                <executions>
                    <execution>
                        <phase>package</phase>
                        <goals>
                            <goal>shade</goal>
                        </goals>
                        <configuration>
                            <createDependencyReducedPom>false</createDependencyReducedPom>
                            <finalName>api-lambda</finalName>
                            <transformers>
                                <transformer implementation="org.apache.maven.plugins.shade.resource.ServicesResourceTransformer"/>
                            </transformers>
                            <filters>
                                <filter>
                                    <artifact>*:*</artifact>
                                    <excludes>
                                        <exclude>META-INF/*.SF</exclude>
                                        <exclude>META-INF/*.DSA</exclude>
                                        <exclude>META-INF/*.RSA</exclude>
                                    </excludes>
                                </filter>
                            </filters>
                        </configuration>
                    </execution>
                </executions>
            </plugin>
        </plugins>
    </build>
</project>
```

### 4.3 `Handler.java`

Ruta completa: `src/main/java/com/evaluacion/api/Handler.java`

```java
package com.evaluacion.api;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;

import java.util.HashMap;
import java.util.Map;

/**
 * Handler único para API Gateway HTTP API (payload 2.0).
 * GET /health y GET /hello.
 */
public class Handler implements RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse> {

    @Override
    public APIGatewayV2HTTPResponse handleRequest(APIGatewayV2HTTPEvent input, Context context) {
        String path = input.getRawPath() != null ? input.getRawPath() : input.getRequestContext().getHttp().getPath();
        if (path.startsWith("/dev")) path = path.substring(4);
        if (path.isEmpty()) path = "/";
        String method = input.getRequestContext().getHttp().getMethod();

        if (!"GET".equalsIgnoreCase(method)) {
            return response(405, "{\"error\":\"Method Not Allowed\"}");
        }

        switch (path) {
            case "/health":
                return response(200, "{\"status\":\"ok\",\"service\":\"api-lambda\"}");
            case "/hello":
                return response(200, "{\"message\":\"Hello from Lambda\"}");
            default:
                return response(404, "{\"error\":\"Not Found\"}");
        }
    }

    private static APIGatewayV2HTTPResponse response(int statusCode, String body) {
        APIGatewayV2HTTPResponse resp = new APIGatewayV2HTTPResponse();
        resp.setStatusCode(statusCode);
        resp.setBody(body);
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        resp.setHeaders(headers);
        return resp;
    }
}
```

### 4.4 `samconfig.toml`

```toml
# Configuración para sam deploy --guided (primera vez) o sam deploy
version = 0.1

[default.deploy.parameters]
stack_name = "serverless-api-dev"
region = "eu-west-1"
capabilities = "CAPABILITY_IAM"
confirm_changeset = true
resolve_s3 = true
s3_prefix = "serverless-api-dev"
parameter_overrides = []
```

### 4.5 `.gitignore`

```
target/
.aws-sam/
*.jar
```

---

## 5. Pasos de despliegue

Requisitos: **Java 17**, **Maven** (o Maven Wrapper), **AWS CLI** configurado, **SAM CLI**.

**5.1** Ir a la carpeta del proyecto:

```powershell
cd serverless-api
```

**5.2** Compilar y generar JAR (con dependencias):

```powershell
mvn clean package -DskipTests
```

Si no tienes Maven en PATH (desde `serverless-api`):

```powershell
..\mvnw.cmd clean package -DskipTests
```

**5.3** Build SAM (usa el JAR en `target/api-lambda.jar`; no usa el builder Maven de SAM):

```powershell
sam build
```

**5.4** Primera vez – despliegue guiado:

```powershell
sam deploy --guided
```

Responder: Stack name (ej. `serverless-api-dev`), Region (ej. `eu-west-1`), Confirm changeset `Y`, Allow SAM CLI IAM role creation `Y`, Disable rollback `N`, Save arguments to samconfig.toml `Y`.

**5.5** Siguientes despliegues:

```powershell
sam deploy
```

La URL base aparece en **Outputs** → `ApiUrl` (ej. `https://xxxx.execute-api.eu-west-1.amazonaws.com/dev`).

---

## 6. Pruebas

Sustituir `BASE_URL` por el valor de `ApiUrl`:

```powershell
$BASE_URL = "https://XXXXXXXX.execute-api.eu-west-1.amazonaws.com/dev"
Invoke-RestMethod -Uri "$BASE_URL/health" -Method Get
Invoke-RestMethod -Uri "$BASE_URL/hello" -Method Get
```

Con curl (Git Bash / WSL):

```bash
curl -s "https://XXXXXXXX.execute-api.eu-west-1.amazonaws.com/dev/health"
curl -s "https://XXXXXXXX.execute-api.eu-west-1.amazonaws.com/dev/hello"
```

Esperado: JSON 200 con `status`/`message`.

---

## 7. Limpieza de recursos

**7.1** Borrar el stack (elimina Lambda, API Gateway, Log Group, rol IAM):

```powershell
sam delete --stack-name serverless-api-dev --no-prompts
```

Alternativa con CloudFormation:

```powershell
aws cloudformation delete-stack --stack-name serverless-api-dev
aws cloudformation wait stack-delete-complete --stack-name serverless-api-dev
```

**7.2** Revisar y eliminar el bucket S3 de artefactos de SAM (puede quedar residual y generar coste de almacenamiento):

Listar buckets del stack (si el bucket era recurso del stack, se borra con el stack; si SAM lo creó aparte, puede quedar):

```powershell
aws s3 ls
```

Identificar el bucket usado por SAM (nombre tipo `serverless-api-dev-...` o el que hayas indicado). Vaciar y borrar:

```powershell
aws s3 rm s3://NOMBRE_BUCKET --recursive
aws s3 rb s3://NOMBRE_BUCKET
```

**7.3** Comprobar que no queden recursos: CloudFormation (sin stack), Lambda (sin función), API Gateway (sin API), S3 (sin bucket de este proyecto), CloudWatch Logs (sin log group de esta Lambda).

---

## 8. Checklist anti-cobros

- [ ] **Lambda**: 128 MB, timeout 6 s, sin VPC, sin concurrencia provisionada.
- [ ] **API Gateway**: HTTP API (no REST API), sin dominio personalizado.
- [ ] **CloudWatch Logs**: retención 1 día (configurado en el template).
- [ ] **Sin** Spring, Quarkus, Micronaut, RDS, DynamoDB, S3 de aplicación, VPC, NAT, ECS, ELB, CloudFront, WAF, X-Ray, SQS, SNS, EventBridge, Step Functions.
- [ ] **Bucket S3 de SAM**: vaciado y eliminado tras borrar el stack si quedó creado.
- [ ] **AWS Budget**: crear un Cost budget (ej. 1 USD/mes) con alertas por email al 80 % y 100 %. Los presupuestos en sí son gratuitos; las alertas por email no tienen costo adicional.
- [ ] Uso solo para **desarrollo/pruebas** y tráfico bajo.

---

## Minimización de costos

- **Lambda:** 128 MB y 6 s limitan GB-s; tráfico bajo mantiene invocaciones dentro del free tier.
- **API Gateway HTTP API:** 1M solicitudes/mes gratis; no usar para tráfico alto.
- **CloudWatch Logs:** retención 1 día reduce almacenamiento; no subir retención.
- **Bucket S3:** eliminar tras el desarrollo para no dejar almacenamiento residual.

## AWS Budget (recomendado)

1. **AWS Console** → **Billing** → **Budgets** → **Create budget**.
2. Tipo: **Cost budget**.
3. Presupuesto mensual: por ejemplo **1 USD** (o el mínimo que permita la consola).
4. Alertas: 80 % y 100 % del presupuesto, por email.
5. Crear presupuesto. **Los presupuestos y las alertas por email no tienen costo adicional.**

No uses acciones avanzadas (por ejemplo, “stop/notify” sobre recursos) salvo que revises en la documentación de AWS si tienen coste; para solo “alertar por email” no hay cargo.
