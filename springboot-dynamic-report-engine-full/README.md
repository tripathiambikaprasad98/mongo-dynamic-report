# Dynamic Report Engine (Spring Boot + MongoDB)

A generic reporting service that executes **parameterized MongoDB aggregation pipelines** with:
- ✅ Typed placeholders (`int`, `double`, `bool`, `date`, `objectId`, `string`)
- ✅ Defaults & single-ref expressions (`now-30d`, `{{startDate}}+30d`)
- ✅ Required param enforcement (must be present in request)
- ✅ Optional param → stage auto-removed if not provided
- ✅ Pagination via `$facet` (data + total)
- ✅ CSV export (`export=true`) → no pagination

## Quickstart

1. **Configure Mongo URI** in `src/main/resources/application.properties` (defaults to `mongodb://localhost:27017/reportdb`).

2. **Seed a sample report definition**:
```bash
mongosh --eval "load('src/main/resources/samples/seed_reports.js')"
```

3. **Run the app**:
```bash
mvn spring-boot:run
```

4. **Endpoint**: `POST http://localhost:8080/report/execute`

### Request Body (Map-style)
- Must include: `reportName`
- Optional: report params (`startDate`, `endDate`, `status`, etc.), `page`, `size`, `export`

### Examples

#### 1) Paginated request (default)
```bash
curl -X POST http://localhost:8080/report/execute \  -H "Content-Type: application/json" \  -d '{
    "reportName": "activeUsers",
    "startDate": "2025-08-01",
    "endDate": "2025-08-22",
    "status": "active",
    "minLogins": "5",
    "page": 1,
    "size": 10
  }'
```
**Response:**
```json
{
  "page": 1,
  "size": 10,
  "total": 42,
  "data": [ { "_id": "...", "name": "...", "ordersCount": 3 }, ... ]
}
```

#### 2) CSV export (no pagination)
```bash
curl -X POST http://localhost:8080/report/execute \  -H "Content-Type: application/json" \  -d '{
    "reportName": "activeUsers",
    "export": true
  }' --output report.csv
```

### Param schema documentation

Each param supports:

| Field            | Type                                                     | Default       | Description |
|------------------|----------------------------------------------------------|---------------|-------------|
| `type`           | `string`\|`int`\|`double`\|`bool`\|`date`\|`objectId` | `string`      | Target type for the param |
| `required`       | `bool`                                                   | `false`       | If `true`, the param **must be provided in the request**; defaults are ignored for presence |
| `default`        | `string\|number`                                        | —             | Fallback value; supports expressions: `now`, `now±Xd/M/y`, `firstDayOfMonth`, `lastDayOfMonth`, and **single-reference** `{{param}}+30d` |
| `min` / `max`    | `number`                                                 | —             | Bounds for numeric params |
| `allowedValues`  | `array`                                                  | —             | Allowed set (checked after casting) |

### Placeholders in pipeline
Use `{{type:paramName}}` inside the pipeline JSON.

- If the placeholder’s param is **missing** and the param is not required → the **entire stage** is removed before execution.
- If the param is **required and missing**, the request fails during validation.

**Types mapping:**
- `date` → BSON Date from `Instant`
- `objectId` → `ObjectId` constructed from hex string
- `int` / `double` / `bool` / `string` → corresponding BSON types

### Files
- `controller/ReportController.java` – `/report/execute`
- `service/ReportService.java` – validation, substitution, optional-stage removal, pagination, export
- `util/ParamValidator.java` – required=true presence check, defaults, casting, validation
- `util/ExpressionEvaluator.java` – date/number expression engine (single-ref only)
- `util/PipelineSubstitutor.java` – deep typed substitution across documents/arrays
- `util/CsvExporter.java` – robust CSV generation
- `resources/samples/seed_reports.js` – sample report definition

---

Happy reporting! ✨
