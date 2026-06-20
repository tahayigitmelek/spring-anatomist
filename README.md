# Spring Anatomist

Spring Anatomist, Spring Boot projelerini lokal olarak tarayıp uygulamanın mimari anatomisini görünür hale getiren bir analiz aracıdır. Bean yapısını, endpoint yüzeyini, entity/DTO modellerini, konfigürasyonları, zamanlanmış işleri, Kafka listener'larını ve bazı mimari risk sinyallerini tek bir dashboard üzerinden incelemeyi hedefler.

Proje iki ana parçadan oluşur:

- `backend`: Java 21 ve Spring Boot 3.5 ile geliştirilmiş analiz motoru ve web API.
- `frontend`: React, TypeScript ve Vite ile geliştirilmiş modern analiz arayüzü.

## Neler Analiz Edilir?

- Spring bean'leri: `@Component`, `@Service`, `@Repository`, `@Controller`, `@RestController`, `@Configuration`, `@SpringBootApplication`
- Dependency ilişkileri: constructor, field ve Lombok constructor injection kullanımları
- HTTP endpoint'leri: mapping anotasyonları, HTTP method, path, request/response tipleri ve güvenlik anotasyonları
- Kafka listener'ları: topic, group id, container factory ve payload bilgisi
- Scheduled job'lar: cron, fixed rate ve fixed delay kullanımları
- JPA entity'leri ve ilişkileri
- DTO modelleri ve DTO-entity mapping izleri
- `application.properties` / `application.yml` benzeri konfigürasyon değerleri
- Property placeholder kullanımları ve eksik property referansları
- Dairesel bağımlılıklar ve kullanılmayan bean adayları
- Dış servis çağrıları ve servis bağımlılıkları
- Çok modüllü veya mikroservis benzeri yapılarda modül bazlı görünüm

## Teknoloji Yığını

| Katman | Teknolojiler |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5, Maven |
| Parser | JavaParser |
| Web UI | Thymeleaf, React 19, TypeScript, Vite |
| Test | JUnit 5, Spring Boot Test |

## Proje Yapısı

```text
spring-anatomist/
├── backend/
│   ├── anatomist-core/      # Ortak analiz model record'ları
│   ├── anatomist-parser/    # Proje tarama ve Java source parse katmanı
│   ├── anatomist-spring/    # Spring Boot özel analiz motoru
│   ├── anatomist-exporter/  # JSON ve OpenAPI export üreticileri
│   └── anatomist-web/       # Spring Boot web uygulaması ve REST API
└── frontend/
    ├── src/                 # React dashboard
    └── public/              # Statik varlıklar
```

## Gereksinimler

- Java 21
- Maven 3.9+
- Node.js 20+ veya güncel LTS sürüm
- npm

## Hızlı Başlangıç

Backend'i çalıştırın:

```bash
cd backend
mvn spring-boot:run -pl anatomist-web -am
```

Spring Boot uygulaması varsayılan olarak `http://localhost:8080` adresinde açılır.

React arayüzünü çalıştırın:

```bash
cd frontend
npm install
npm run dev
```

Vite çıktısında görünen lokal adresi açın. Frontend, analiz API'si için `http://localhost:8080` adresindeki backend'e istek atar.

## Kullanım

1. Backend'i başlatın.
2. İsterseniz React frontend'i başlatın veya doğrudan `http://localhost:8080` üzerindeki Thymeleaf dashboard'u kullanın.
3. Analiz etmek istediğiniz Spring Boot projesinin kök dizinini girin.
4. Dashboard üzerinden overview, bean, API, entity, DTO ve config görünümlerini inceleyin.

Örnek analiz isteği:

```bash
curl -X POST http://localhost:8080/api/analyze \
  -H "Content-Type: application/json" \
  -d '{"path":"/absolute/path/to/your/spring-project"}'
```

## Backend API

React arayüzünün kullandığı temel API uçları:

| Method | Endpoint | Açıklama |
| --- | --- | --- |
| `GET` | `/api/state` | Mevcut analiz durumunu döner |
| `POST` | `/api/analyze` | Verilen proje path'i için analiz başlatır |
| `POST` | `/api/clear` | Mevcut analiz sonucunu temizler |
| `GET` | `/api/modules/{moduleName}` | Analiz sonucunu modül bazında filtreler |

Ek proje API'leri:

| Method | Endpoint | Açıklama |
| --- | --- | --- |
| `GET` | `/api/projects/current` | Mevcut `AnalysisResult` çıktısını döner |
| `GET` | `/api/projects/{projectId}/summary` | Özet metrikleri döner |
| `GET` | `/api/projects/{projectId}/beans` | Bean listesini döner |
| `GET` | `/api/projects/{projectId}/endpoints` | HTTP endpoint listesini döner |
| `GET` | `/api/projects/{projectId}/kafka` | Kafka listener listesini döner |
| `GET` | `/api/projects/{projectId}/jobs` | Scheduled job listesini döner |
| `GET` | `/api/projects/{projectId}/properties` | Konfigürasyon property listesini döner |
| `GET` | `/api/projects/{projectId}/graph` | Bean dependency graph çıktısını döner |
| `GET` | `/api/projects/{projectId}/service-graph` | Servis bağımlılıklarını döner |
| `GET` | `/api/projects/{projectId}/external-calls` | Dış servis çağrılarını döner |
| `GET` | `/api/projects/{projectId}/export/json` | Analizi JSON olarak export eder |
| `GET` | `/api/projects/{projectId}/export/openapi.json` | Endpoint analizinden OpenAPI JSON üretir |
| `GET` | `/api/projects/{projectId}/export/openapi.yaml` | Endpoint analizinden OpenAPI YAML üretir |

Not: Bazı `/api/projects/{projectId}/...` uçlarında `projectId` path değişkeni route uyumluluğu için alınır; mevcut implementasyon aktif analiz sonucunu kullanır.

## Geliştirme Komutları

Backend testleri:

```bash
cd backend
mvn test
```

Backend paketleme:

```bash
cd backend
mvn package
```

Frontend geliştirme sunucusu:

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

## Modüller

### `anatomist-core`

Analiz sonucunda kullanılan immutable model record'larını içerir. `AnalysisResult`, `ProjectSummary`, `BeanModel`, `EndpointModel`, `EntityModel`, `DtoModel` gibi domain modelleri burada tutulur.

### `anatomist-parser`

Proje dizinini tarar, Java source dosyalarını ve konfigürasyon dosyalarını bulur, JavaParser ile AST üretir.

### `anatomist-spring`

Spring Boot uygulamalarına özel analiz kurallarını içerir. Bean keşfi, endpoint çıkarımı, dependency graph, entity/DTO analizi, property referansları, external call tespiti ve risk sinyalleri bu modülde üretilir.

### `anatomist-exporter`

Analiz sonucunu JSON olarak dışa aktarmak ve endpoint listesinden OpenAPI JSON/YAML üretmek için kullanılır.

### `anatomist-web`

REST API, Thymeleaf dashboard ve analiz state yönetimini içerir. Uygulamanın ana çalıştırılabilir Spring Boot modülüdür.

## Notlar ve Sınırlamalar

- Analiz statiktir; proje kodu çalıştırılmaz.
- JavaParser tabanlı olduğu için bazı dinamik Spring davranışları bilinçli olarak yorumlanmaz.
- Dış servis çağrısı ve DTO mapping tespitleri kaynak kod paternlerinden çıkarılır; runtime davranışının birebir garantisi değildir.
- React frontend şu anda backend adresini `http://localhost:8080` olarak bekler.

## Lisans

Bu repoda henüz lisans dosyası bulunmuyor. Yayınlamadan veya dağıtmadan önce uygun bir `LICENSE` dosyası eklenmesi önerilir.
