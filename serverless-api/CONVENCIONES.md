# Convenciones del proyecto – Java 17 minimalista para Lambda

**Regla obligatoria:** Cualquier uso de Spring Boot, Quarkus, Micronaut, Jakarta EE completo, Hibernate, JPA o contenedores embebidos se considera **incorrecto** en este proyecto.

Este proyecto debe mantenerse como una **implementación Java 17 minimalista para AWS Lambda**:

- Una sola clase que implemente `RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse>`.
- Dependencias permitidas únicamente: `aws-lambda-java-core`, `aws-lambda-java-events`.
- Build: Maven con `maven-shade-plugin` para un único JAR.
- Sin anotaciones de framework, sin contexto de aplicación, sin servidor embebido.

Si en algún momento se propone o se añade Spring Boot o cualquier framework pesado, esa decisión debe rechazarse y sustituirse por la implementación minimalista actual (Handler + Lambda + API Gateway HTTP API).
