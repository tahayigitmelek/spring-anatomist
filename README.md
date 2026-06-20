# Spring Anatomist

Spring Anatomist is an analysis tool that scans Spring Boot projects locally and makes the application's architectural anatomy visible. It aims to examine bean structure, endpoint surface, entity/DTO models, configurations, scheduled jobs, Kafka listeners, and some architectural risk signals through a single dashboard.

The project consists of two main parts:

- `backend`: Analysis engine and web API developed with Java 21 and Spring Boot 3.5.
- `frontend`: Modern analysis interface developed with React, TypeScript, and Vite.

## What is Analyzed?

- Spring beans: `@Component`, `@Service`, `@Repository`, `@Controller`, `@RestController`, `@Configuration`, `@SpringBootApplication`
- Dependency relationships: constructor, field, and Lombok constructor injection usages
- HTTP endpoints: mapping annotations, HTTP method, path, request/response types, and security annotations
- Kafka listeners: topic, group id, container factory, and payload information
- Scheduled jobs: cron, fixed rate, and fixed delay usages
- JPA entities and relationships
- DTO models and DTO-entity mapping traces
- `application.properties` / `application.yml` like configuration values
- Property placeholder usages and missing property references
- Circular dependencies and unused bean candidates
- External service calls and service dependencies
- Module-based view in multi-module or microservice-like architectures

## Technology Stack

| Layer | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5, Maven |
| Parser | JavaParser |
| Web UI | Thymeleaf, React 19, TypeScript, Vite |
| Test | JUnit 5, Spring Boot Test |

## Project Structure

```text
spring-anatomist/
├── backend/
│   ├── anatomist-core/      # Common analysis model records
│   ├── anatomist-parser/    # Project scanning and Java source parsing layer
│   ├── anatomist-spring/    # Spring Boot specific analysis engine
│   ├── anatomist-exporter/  # JSON and OpenAPI export generators
│   └── anatomist-web/       # Spring Boot web application and REST API
└── frontend/
    ├── src/                 # React dashboard
    └── public/              # Static assets
```

## Requirements

- Java 21
- Maven 3.9+
- Node.js 20+ or latest LTS version
- npm

## Quick Start

Run the backend:

```bash
cd backend
mvn spring-boot:run -pl anatomist-web -am
```

The Spring Boot application starts by default at `http://localhost:8080`.

Run the React interface:

```bash
cd frontend
npm install
npm run dev
```

Open the local address shown in the Vite output. The frontend sends requests to the backend at `http://localhost:8080` for the analysis API.

## Usage

1. Start the backend.
2. Optionally start the React frontend or use the Thymeleaf dashboard directly at `http://localhost:8080`.
3. Enter the root directory of the Spring Boot project you want to analyze.
4. Examine the overview, bean, API, entity, DTO, and config views via the dashboard.

Example analysis request:

```bash
curl -X POST http://localhost:8080/api/analyze \
  -H "Content-Type: application/json" \
  -d '{"path":"/absolute/path/to/your/spring-project"}'
```

## Backend API

Core API endpoints used by the React interface:

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/state` | Returns the current analysis state |
| `POST` | `/api/analyze` | Starts analysis for the given project path |
| `POST` | `/api/clear` | Clears the current analysis result |
| `GET` | `/api/modules/{moduleName}` | Filters the analysis result by module |

Additional project APIs:

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/projects/current` | Returns the current `AnalysisResult` output |
| `GET` | `/api/projects/{projectId}/summary` | Returns summary metrics |
| `GET` | `/api/projects/{projectId}/beans` | Returns the bean list |
| `GET` | `/api/projects/{projectId}/endpoints` | Returns the HTTP endpoint list |
| `GET` | `/api/projects/{projectId}/kafka` | Returns the Kafka listener list |
| `GET` | `/api/projects/{projectId}/jobs` | Returns the scheduled job list |
| `GET` | `/api/projects/{projectId}/properties` | Returns the configuration property list |
| `GET` | `/api/projects/{projectId}/graph` | Returns the bean dependency graph output |
| `GET` | `/api/projects/{projectId}/service-graph` | Returns service dependencies |
| `GET` | `/api/projects/{projectId}/external-calls` | Returns external service calls |
| `GET` | `/api/projects/{projectId}/export/json` | Exports the analysis as JSON |
| `GET` | `/api/projects/{projectId}/export/openapi.json` | Generates OpenAPI JSON from endpoint analysis |
| `GET` | `/api/projects/{projectId}/export/openapi.yaml` | Generates OpenAPI YAML from endpoint analysis |

Note: Some `/api/projects/{projectId}/...` endpoints take the `projectId` path variable for route compatibility; the current implementation uses the active analysis result.

## Development Commands

Backend tests:

```bash
cd backend
mvn test
```

Backend packaging:

```bash
cd backend
mvn package
```

Frontend development server:

```bash
cd frontend
npm run dev
```

Frontend lint:

```bash
cd frontend
npm run lint
```

Frontend production build:

```bash
cd frontend
npm run build
```

## Modules

### `anatomist-core`

Contains immutable model records used in the analysis result. Domain models such as `AnalysisResult`, `ProjectSummary`, `BeanModel`, `EndpointModel`, `EntityModel`, `DtoModel` are kept here.

### `anatomist-parser`

Scans the project directory, finds Java source files and configuration files, and generates AST using JavaParser.

### `anatomist-spring`

Contains analysis rules specific to Spring Boot applications. Bean discovery, endpoint extraction, dependency graph, entity/DTO analysis, property references, external call detection, and risk signals are generated in this module.

### `anatomist-exporter`

Used to export the analysis result as JSON and generate OpenAPI JSON/YAML from the endpoint list.

### `anatomist-web`

Contains REST API, Thymeleaf dashboard, and analysis state management. It is the main executable Spring Boot module of the application.

## Notes and Limitations

- Analysis is static; project code is not executed.
- Because it is JavaParser-based, some dynamic Spring behaviors are deliberately not interpreted.
- External service call and DTO mapping detections are extracted from source code patterns; they do not guarantee exact runtime behavior.
- The React frontend currently expects the backend address to be `http://localhost:8080`.

## License

This repo does not have a license file yet. It is recommended to add an appropriate `LICENSE` file before publishing or distributing.
